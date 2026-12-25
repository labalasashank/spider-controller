"""Automated tests for Spider Controller PC Receiver.

Verifies:
- Local IPv4 detection & public IP rejection
- Protocol serialization, normalization, bounds clamping, malformed rejection
- PIN pairing: correct PIN accepted, wrong PIN rejected, brute-force lockout, token auth
- WebSocket end-to-end: unauthenticated state rejected, pairing, movement, buttons,
  continuous triggers, right-stick mouse tick, disconnect releases all held inputs,
  heartbeat timeout releases all held inputs, reconnection with token works
- KeyboardMouseBackend dry-run transitions and deadzone math
- Xbox 360 backend graceful fallback when driver/package is unavailable
"""

from __future__ import annotations

import asyncio
import json
import sys
from pathlib import Path
from typing import Any, List, Tuple

import pytest
from websockets.asyncio.client import connect

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from config import ReceiverConfig
from controller import ControllerManager, create_backend
from keyboard_mouse import KeyboardMouseBackend, apply_radial_deadzone
from network_utils import get_primary_local_ip
from pairing import PairingManager
from protocol import (
    BUTTON_NAMES,
    DPAD_NAMES,
    ControllerState,
    ProtocolError,
    parse_controller_state,
    parse_json_message,
)
from server import SpiderControllerServer, is_local_client_ip


def _make_state_payload(
    seq: int = 1,
    lx: float = 0.0,
    ly: float = 0.0,
    rx: float = 0.0,
    ry: float = 0.0,
    lt: float = 0.0,
    rt: float = 0.0,
    buttons: dict | None = None,
    dpad: dict | None = None,
) -> str:
    b = {name: False for name in BUTTON_NAMES}
    if buttons:
        b.update(buttons)
    d = {name: False for name in DPAD_NAMES}
    if dpad:
        d.update(dpad)
    return json.dumps(
        {
            "type": "controller_state",
            "sequence": seq,
            "timestamp": 1000 + seq,
            "left_stick": {"x": lx, "y": ly},
            "right_stick": {"x": rx, "y": ry},
            "buttons": b,
            "triggers": {"LT": lt, "RT": rt},
            "dpad": d,
        }
    )


def test_local_ip_detection_and_filtering() -> None:
    ip = get_primary_local_ip()
    assert isinstance(ip, str) and len(ip.split(".")) == 4
    assert is_local_client_ip("127.0.0.1") is True
    assert is_local_client_ip("192.168.55.104") is True
    assert is_local_client_ip("10.0.0.5") is True
    assert is_local_client_ip("172.16.1.2") is True
    assert is_local_client_ip("::ffff:192.168.1.42") is True
    assert is_local_client_ip("8.8.8.8") is False
    assert is_local_client_ip("1.1.1.1") is False
    assert is_local_client_ip("not-an-ip") is False


def test_protocol_validation_and_clamping() -> None:
    raw = _make_state_payload(seq=42, lx=2.5, ly=-3.0, lt=-0.5, rt=1.8, buttons={"A": True, "X": True})
    parsed = parse_controller_state(parse_json_message(raw))
    assert parsed.sequence == 42
    assert parsed.left_stick.x == 1.0
    assert parsed.left_stick.y == -1.0
    assert parsed.triggers["LT"] == 0.0
    assert parsed.triggers["RT"] == 1.0
    assert parsed.buttons["A"] is True
    assert parsed.buttons["X"] is True
    assert parsed.buttons["B"] is False

    # Reject malformed payloads
    with pytest.raises(ProtocolError):
        parse_json_message("not json {")
    with pytest.raises(ProtocolError):
        parse_json_message(json.dumps([1, 2, 3]))
    with pytest.raises(ProtocolError):
        parse_json_message(json.dumps({"hello": "world"}))
    with pytest.raises(ProtocolError):
        parse_controller_state({"type": "controller_state", "buttons": {"A": "yes"}})
    with pytest.raises(ProtocolError):
        parse_controller_state({"type": "controller_state", "left_stick": {"x": float("nan"), "y": 0.0}})


def test_deadzone_math() -> None:
    assert apply_radial_deadzone(0.05, 0.05, 0.12) == (0.0, 0.0)
    dx, dy = apply_radial_deadzone(1.0, 0.0, 0.12)
    assert dx == pytest.approx(1.0, abs=1e-4)
    assert dy == pytest.approx(0.0, abs=1e-4)
    dx2, dy2 = apply_radial_deadzone(0.56, 0.0, 0.12)
    assert dx2 == pytest.approx(0.5, abs=1e-3)
    assert dy2 == 0.0


def test_pairing_accept_reject_and_lockout() -> None:
    pm = PairingManager(pin_length=6, max_attempts=3, lockout_sec=10.0)
    pin = pm.current_pin
    assert len(pin) == 6 and pin.isdigit()

    wrong_pin = "000000" if pin != "000000" else "999999"
    ok, sess, msg = pm.verify_pin_and_create_session(wrong_pin, "192.168.1.50")
    assert not ok and sess is None and "2 attempts" in msg

    ok, sess, _ = pm.verify_pin_and_create_session(pin, "192.168.1.50", "Pixel 8")
    assert ok and sess is not None
    assert pm.validate_token(sess.token) is not None
    assert pm.validate_token("forged-token") is None

    # Lockout after 3 consecutive failures from a different IP
    for _ in range(3):
        ok, _, msg = pm.verify_pin_and_create_session(wrong_pin, "192.168.1.99")
        assert not ok
    assert "Locked" in msg
    # Even correct PIN rejected while locked out
    ok, _, msg = pm.verify_pin_and_create_session(pin, "192.168.1.99")
    assert not ok and "Too many failed attempts" in msg


def test_keyboard_mouse_backend_dry_run_and_reset() -> None:
    events: List[Tuple[str, Any]] = []
    cfg = ReceiverConfig()
    backend = KeyboardMouseBackend(cfg, dry_run=True, event_sink=lambda k, v: events.append((k, v)))

    state = ControllerState(
        sequence=1,
        timestamp=1,
        buttons={n: (n in ("A", "X")) for n in BUTTON_NAMES},
        triggers={"LT": 0.8, "RT": 0.1},
        dpad={n: (n == "up") for n in DPAD_NAMES},
    )
    state.left_stick.x = -0.9  # 'a'
    state.left_stick.y = -0.9  # 'w'
    state.right_stick.x = 0.8
    state.right_stick.y = 0.0

    backend.apply_state(state)
    held = backend.held_inputs
    assert {"space", "mouse_left", "mouse_right", "up", "a", "w"}.issubset(held)

    backend.tick_camera(1.0 / 60.0)
    mouse_moves = [v for k, v in events if k == "mouse_move"]
    assert len(mouse_moves) == 1 and mouse_moves[0][0] > 0

    backend.reset()
    assert backend.held_inputs == set()


def test_xbox_backend_or_fallback() -> None:
    from xbox_backend import check_vgamepad_availability
    cfg = ReceiverConfig(backend="xbox360")
    available, _ = check_vgamepad_availability()
    backend, warning = create_backend("xbox360", cfg, dry_run=True)
    if available:
        assert backend.name == "xbox360"
        assert warning is None
        backend.close()
    else:
        assert backend.name == "keyboard_mouse"
        assert warning is not None and "Falling back" in warning


@pytest.mark.asyncio
async def test_websocket_end_to_end_pairing_inputs_disconnect_and_reconnect() -> None:
    events: List[Tuple[str, Any]] = []
    cfg = ReceiverConfig(host="127.0.0.1", port=0, heartbeat_timeout_sec=0.8, target_hz=60)
    pairing = PairingManager(pin_length=6)
    controller = ControllerManager(cfg, dry_run=True, event_sink=lambda k, v: events.append((k, v)))
    server = SpiderControllerServer(cfg, controller, pairing)

    port = await server.start()
    run_task = asyncio.create_task(server.run_forever())
    uri = f"ws://127.0.0.1:{port}"

    try:
        # 1. Unauthenticated controller_state must be rejected
        async with connect(uri) as ws:
            await ws.send(_make_state_payload(seq=1, buttons={"A": True}))
            resp = json.loads(await ws.recv())
            assert resp["type"] == "error" and resp["code"] == "unauthorized"

            # 2. Wrong PIN must be rejected
            wrong = "000000" if pairing.current_pin != "000000" else "999999"
            await ws.send(json.dumps({"type": "pair", "pin": wrong, "device_name": "TestPhone"}))
            resp = json.loads(await ws.recv())
            assert resp["type"] == "pair_result" and resp["success"] is False

            # 3. Correct PIN succeeds and returns session token
            await ws.send(json.dumps({"type": "pair", "pin": pairing.current_pin, "device_name": "TestPhone"}))
            resp = json.loads(await ws.recv())
            assert resp["type"] == "pair_result" and resp["success"] is True
            token = resp["token"]
            assert isinstance(token, str) and len(token) > 10

            # 4. Send held button + left stick + continuous trigger + right stick
            await ws.send(_make_state_payload(seq=2, lx=0.9, ly=-0.8, rx=0.7, rt=0.9, buttons={"A": True, "X": True}))
            await ws.send(json.dumps({"type": "heartbeat", "timestamp": 555}))
            ack = json.loads(await ws.recv())
            assert ack["type"] == "heartbeat_ack" and ack["timestamp"] == 555

            # Give tick loop a moment to emit mouse move
            await asyncio.sleep(0.08)
            assert "space" in controller._backend.held_inputs
            assert "mouse_left" in controller._backend.held_inputs
            assert "shift" in controller._backend.held_inputs
            assert "w" in controller._backend.held_inputs and "d" in controller._backend.held_inputs
            assert any(k == "mouse_move" for k, _ in events)

            # 5. Graceful disconnect releases EVERY held input
            await ws.send(json.dumps({"type": "disconnect"}))
            await asyncio.sleep(0.05)
            assert controller._backend.held_inputs == set()

        # 6. Reconnect using issued session token
        async with connect(uri) as ws2:
            await ws2.send(json.dumps({"type": "pair", "token": token, "device_name": "TestPhone"}))
            resp2 = json.loads(await ws2.recv())
            assert resp2["type"] == "pair_result" and resp2["success"] is True

            # Hold button, then go silent -> heartbeat timeout MUST release all inputs!
            await ws2.send(_make_state_payload(seq=3, buttons={"B": True}, ly=-1.0))
            await asyncio.sleep(0.1)
            assert "ctrl" in controller._backend.held_inputs
            assert "w" in controller._backend.held_inputs

            await asyncio.sleep(0.95)
            assert controller._backend.held_inputs == set()
            assert server.snapshot().connected is False
    finally:
        server.request_stop()
        await asyncio.wait_for(run_task, timeout=3.0)
        controller.close()
