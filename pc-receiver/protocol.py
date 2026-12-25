"""Strict protocol schema, serialization, and validation for Spider Controller.

Matches the Android Kotlin client byte-for-byte in JSON field names and ranges.
"""

from __future__ import annotations

import json
import math
from dataclasses import dataclass, field
from typing import Any, Dict, Optional, Tuple

BUTTON_NAMES: Tuple[str, ...] = (
    "A", "B", "X", "Y",
    "LB", "RB", "L3", "R3",
    "START", "SELECT",
)

TRIGGER_NAMES: Tuple[str, ...] = ("LT", "RT")
DPAD_NAMES: Tuple[str, ...] = ("up", "down", "left", "right")

MAX_MESSAGE_BYTES = 4096
PROTOCOL_VERSION = 1


class ProtocolError(ValueError):
    """Raised when an incoming WebSocket message is malformed or out of spec."""


@dataclass
class StickState:
    x: float = 0.0
    y: float = 0.0


@dataclass
class ControllerState:
    sequence: int = 0
    timestamp: int = 0
    left_stick: StickState = field(default_factory=StickState)
    right_stick: StickState = field(default_factory=StickState)
    buttons: Dict[str, bool] = field(
        default_factory=lambda: {name: False for name in BUTTON_NAMES}
    )
    triggers: Dict[str, float] = field(
        default_factory=lambda: {name: 0.0 for name in TRIGGER_NAMES}
    )
    dpad: Dict[str, bool] = field(
        default_factory=lambda: {name: False for name in DPAD_NAMES}
    )

    @classmethod
    def neutral(cls, sequence: int = 0, timestamp: int = 0) -> "ControllerState":
        return cls(sequence=sequence, timestamp=timestamp)


def _clamp_finite_float(value: Any, low: float, high: float, field_name: str) -> float:
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise ProtocolError(f"Field '{field_name}' must be a number.")
    fval = float(value)
    if not math.isfinite(fval):
        raise ProtocolError(f"Field '{field_name}' must be finite.")
    return max(low, min(high, fval))


def _require_bool(value: Any, field_name: str) -> bool:
    if not isinstance(value, bool):
        raise ProtocolError(f"Field '{field_name}' must be a boolean.")
    return value


def parse_json_message(raw: str | bytes) -> Dict[str, Any]:
    if isinstance(raw, bytes):
        if len(raw) > MAX_MESSAGE_BYTES:
            raise ProtocolError("Message exceeds maximum allowed size.")
        try:
            raw = raw.decode("utf-8")
        except UnicodeDecodeError as exc:
            raise ProtocolError("Invalid UTF-8 payload.") from exc
    elif isinstance(raw, str):
        if len(raw.encode("utf-8")) > MAX_MESSAGE_BYTES:
            raise ProtocolError("Message exceeds maximum allowed size.")
    else:
        raise ProtocolError("Message must be text JSON.")

    try:
        data = json.loads(raw)
    except json.JSONDecodeError as exc:
        raise ProtocolError(f"Malformed JSON: {exc.msg}") from exc

    if not isinstance(data, dict):
        raise ProtocolError("JSON root must be an object.")

    msg_type = data.get("type")
    if not isinstance(msg_type, str) or not msg_type:
        raise ProtocolError("Missing or invalid 'type' field.")

    return data


def parse_pair_request(data: Dict[str, Any]) -> Tuple[str, str, Optional[str]]:
    """Return (pin, device_name, session_token) from a 'pair' message."""
    pin = data.get("pin", "")
    token = data.get("token")
    device_name = data.get("device_name", "Android Device")

    if pin is not None and not isinstance(pin, str):
        raise ProtocolError("'pin' must be a string.")
    if token is not None and not isinstance(token, str):
        raise ProtocolError("'token' must be a string.")
    if not isinstance(device_name, str):
        raise ProtocolError("'device_name' must be a string.")

    return (pin or "").strip(), device_name.strip()[:64], token


def parse_controller_state(data: Dict[str, Any]) -> ControllerState:
    """Validate and normalize a 'controller_state' payload."""
    sequence = data.get("sequence", 0)
    timestamp = data.get("timestamp", 0)
    if isinstance(sequence, bool) or not isinstance(sequence, int) or sequence < 0:
        raise ProtocolError("'sequence' must be a non-negative integer.")
    if isinstance(timestamp, bool) or not isinstance(timestamp, int) or timestamp < 0:
        raise ProtocolError("'timestamp' must be a non-negative integer.")

    ls_raw = data.get("left_stick", {})
    rs_raw = data.get("right_stick", {})
    if not isinstance(ls_raw, dict) or not isinstance(rs_raw, dict):
        raise ProtocolError("'left_stick' and 'right_stick' must be objects.")

    left_stick = StickState(
        x=_clamp_finite_float(ls_raw.get("x", 0.0), -1.0, 1.0, "left_stick.x"),
        y=_clamp_finite_float(ls_raw.get("y", 0.0), -1.0, 1.0, "left_stick.y"),
    )
    right_stick = StickState(
        x=_clamp_finite_float(rs_raw.get("x", 0.0), -1.0, 1.0, "right_stick.x"),
        y=_clamp_finite_float(rs_raw.get("y", 0.0), -1.0, 1.0, "right_stick.y"),
    )

    buttons_raw = data.get("buttons", {})
    if not isinstance(buttons_raw, dict):
        raise ProtocolError("'buttons' must be an object.")
    buttons = {
        name: _require_bool(buttons_raw.get(name, False), f"buttons.{name}")
        for name in BUTTON_NAMES
    }

    triggers_raw = data.get("triggers", {})
    if not isinstance(triggers_raw, dict):
        raise ProtocolError("'triggers' must be an object.")
    triggers = {
        name: _clamp_finite_float(triggers_raw.get(name, 0.0), 0.0, 1.0, f"triggers.{name}")
        for name in TRIGGER_NAMES
    }

    dpad_raw = data.get("dpad", {})
    if not isinstance(dpad_raw, dict):
        raise ProtocolError("'dpad' must be an object.")
    dpad = {
        name: _require_bool(dpad_raw.get(name, False), f"dpad.{name}")
        for name in DPAD_NAMES
    }

    return ControllerState(
        sequence=sequence,
        timestamp=timestamp,
        left_stick=left_stick,
        right_stick=right_stick,
        buttons=buttons,
        triggers=triggers,
        dpad=dpad,
    )


def build_pair_response(
    success: bool,
    message: str,
    token: Optional[str] = None,
    backend: str = "keyboard_mouse",
    profile_name: str = "",
    target_hz: int = 60,
) -> str:
    payload: Dict[str, Any] = {
        "type": "pair_result",
        "protocol_version": PROTOCOL_VERSION,
        "success": success,
        "message": message,
        "backend": backend,
        "profile_name": profile_name,
        "target_hz": target_hz,
    }
    if token:
        payload["token"] = token
    return json.dumps(payload, separators=(",", ":"))


def build_heartbeat_ack(timestamp: int = 0) -> str:
    return json.dumps(
        {"type": "heartbeat_ack", "timestamp": timestamp},
        separators=(",", ":"),
    )


def build_error_message(message: str, code: str = "bad_request") -> str:
    return json.dumps(
        {"type": "error", "code": code, "message": message},
        separators=(",", ":"),
    )
