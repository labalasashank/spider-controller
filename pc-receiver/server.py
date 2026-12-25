"""Asyncio WebSocket server for Spider Controller PC Receiver.

Security & Reliability:
- Rejects non-private/public source IPs by default (local Wi-Fi / hotspot / loopback only).
- Enforces PIN-based pairing (constant-time compare + brute-force lockout).
- Rejects any controller_state message from an unauthenticated client.
- Strictly validates all incoming JSON messages via protocol.py.
- Runs a configurable 60 Hz camera tick loop for smooth right-stick mouse movement.
- Monitors client heartbeats and automatically resets/releases all held inputs
  on disconnect, timeout, malformed spam, or server shutdown.
"""

from __future__ import annotations

import asyncio
import ipaddress
import logging
import time
from dataclasses import dataclass
from typing import Callable, Optional

from websockets.asyncio.server import Server, ServerConnection, serve
from websockets.exceptions import ConnectionClosed

from config import ReceiverConfig
from controller import ControllerManager
from pairing import PairingManager, PairingSession
from protocol import (
    ProtocolError,
    build_error_message,
    build_heartbeat_ack,
    build_pair_response,
    parse_controller_state,
    parse_json_message,
    parse_pair_request,
)

logger = logging.getLogger(__name__)


def is_local_client_ip(ip_str: str) -> bool:
    """Allow only loopback, private LAN (RFC1918), or link-local addresses."""
    if not ip_str:
        return False
    clean = ip_str
    if clean.startswith("::ffff:"):
        clean = clean[7:]
    try:
        addr = ipaddress.ip_address(clean)
    except ValueError:
        return False
    return bool(addr.is_loopback or addr.is_private or addr.is_link_local)


@dataclass
class ServerSnapshot:
    running: bool = False
    connected: bool = False
    device_name: str = ""
    client_ip: str = ""
    backend: str = "keyboard_mouse"
    packets_per_sec: float = 0.0
    total_packets: int = 0
    invalid_packets: int = 0
    last_message_age_ms: float = -1.0
    left_stick: tuple = (0.0, 0.0)
    right_stick: tuple = (0.0, 0.0)
    lt: float = 0.0
    rt: float = 0.0
    held_inputs: tuple = ()
    send_ok: int = 0
    send_fail: int = 0
    last_send_error: int = 0


class SpiderControllerServer:
    """Manages WebSocket connections, pairing, heartbeat watchdog, and input tick loop."""

    def __init__(
        self,
        config: ReceiverConfig,
        controller: ControllerManager,
        pairing: PairingManager,
        on_status: Optional[Callable[[ServerSnapshot], None]] = None,
        on_event: Optional[Callable[[str], None]] = None,
        allow_non_local: bool = False,
    ) -> None:
        self.config = config
        self.controller = controller
        self.pairing = pairing
        self._on_status = on_status
        self._on_event = on_event
        self._allow_non_local = allow_non_local

        self._ws_server: Optional[Server] = None
        self._stop_event: Optional[asyncio.Event] = None
        self._loop: Optional[asyncio.AbstractEventLoop] = None

        self._active_ws: Optional[ServerConnection] = None
        self._active_session: Optional[PairingSession] = None
        self._last_activity_mono: float = 0.0

        self._total_packets = 0
        self._invalid_packets = 0
        self._window_packets = 0
        self._window_start = time.monotonic()
        self._pps = 0.0

    def _emit_event(self, text: str) -> None:
        logger.info(text)
        if self._on_event:
            try:
                self._on_event(text)
            except Exception:
                pass

    def snapshot(self) -> ServerSnapshot:
        age_ms = -1.0
        if self._active_ws is not None and self._last_activity_mono > 0:
            age_ms = (time.monotonic() - self._last_activity_mono) * 1000.0
        diag = self.controller.diagnostics()
        return ServerSnapshot(
            running=self._ws_server is not None,
            connected=self._active_ws is not None,
            device_name=self._active_session.device_name if self._active_session else "",
            client_ip=self._active_session.client_ip if self._active_session else "",
            backend=self.controller.active_backend_name,
            packets_per_sec=round(self._pps, 1),
            total_packets=self._total_packets,
            invalid_packets=self._invalid_packets,
            last_message_age_ms=round(age_ms, 1) if age_ms >= 0 else -1.0,
            left_stick=diag["left_stick"],
            right_stick=diag["right_stick"],
            lt=diag["lt"],
            rt=diag["rt"],
            held_inputs=tuple(diag["held_inputs"]),
            send_ok=diag["send_ok"],
            send_fail=diag["send_fail"],
            last_send_error=diag["last_send_error"],
        )

    def _notify_status(self) -> None:
        if self._on_status:
            try:
                self._on_status(self.snapshot())
            except Exception:
                pass

    def _get_peer_ip(self, ws: ServerConnection) -> str:
        addr = ws.remote_address
        if isinstance(addr, tuple) and len(addr) >= 1:
            return str(addr[0])
        return "unknown"

    def _release_active_client(self, reason: str, ws: Optional[ServerConnection] = None) -> None:
        if ws is not None and self._active_ws is not ws:
            return
        if self._active_ws is not None or self._active_session is not None:
            dev = self._active_session.device_name if self._active_session else "client"
            self._emit_event(f"Disconnected ({dev}): {reason}. All inputs released.")
        self._active_ws = None
        self._active_session = None
        self._last_activity_mono = 0.0
        self.controller.reset()
        self._notify_status()

    async def _handle_connection(self, ws: ServerConnection) -> None:
        client_ip = self._get_peer_ip(ws)
        if not self._allow_non_local and not is_local_client_ip(client_ip):
            logger.warning("Rejected non-local connection attempt from %s", client_ip)
            await ws.close(code=1008, reason="Local network connections only")
            return

        authenticated_session: Optional[PairingSession] = None
        consecutive_errors = 0

        try:
            async for raw_msg in ws:
                now = time.monotonic()
                try:
                    data = parse_json_message(raw_msg)
                except ProtocolError as exc:
                    self._invalid_packets += 1
                    consecutive_errors += 1
                    await ws.send(build_error_message(str(exc), code="invalid_message"))
                    if consecutive_errors >= 10:
                        await ws.close(code=1003, reason="Too many malformed messages")
                        break
                    continue

                consecutive_errors = 0
                msg_type = data["type"]

                # --- Pairing handshake ---
                if msg_type == "pair":
                    try:
                        pin, device_name, token = parse_pair_request(data)
                    except ProtocolError as exc:
                        await ws.send(build_pair_response(False, str(exc)))
                        continue

                    session: Optional[PairingSession] = None
                    msg = ""
                    ok = False

                    if token:
                        existing = self.pairing.validate_token(token)
                        if existing is not None:
                            ok = True
                            session = existing
                            session.client_ip = client_ip
                            if device_name:
                                session.device_name = device_name
                            msg = "Reconnected with valid session token."

                    if not ok:
                        ok, session, msg = self.pairing.verify_pin_and_create_session(
                            submitted_pin=pin,
                            client_ip=client_ip,
                            device_name=device_name,
                        )

                    if not ok or session is None:
                        self._emit_event(f"Rejected pairing from {client_ip}: {msg}")
                        await ws.send(build_pair_response(False, msg))
                        continue

                    # Replace previous active connection safely if a new paired session connects
                    if self._active_ws is not None and self._active_ws is not ws:
                        prev_ws = self._active_ws
                        self._release_active_client("Replaced by new paired session", prev_ws)
                        try:
                            await prev_ws.close(code=1000, reason="Replaced by new session")
                        except Exception:
                            pass

                    authenticated_session = session
                    self._active_ws = ws
                    self._active_session = session
                    self._last_activity_mono = now
                    self.controller.reset()

                    profile_name = self.config.get_active_profile().get("name", self.config.active_profile)
                    await ws.send(
                        build_pair_response(
                            success=True,
                            message=msg,
                            token=session.token,
                            backend=self.controller.active_backend_name,
                            profile_name=profile_name,
                            target_hz=self.config.target_hz,
                        )
                    )
                    self._emit_event(
                        f"CONNECTED: {session.device_name} ({client_ip}) | backend={self.controller.active_backend_name}"
                    )
                    self._notify_status()
                    continue

                # --- Reject unauthenticated clients ---
                if authenticated_session is None or self._active_ws is not ws:
                    self._invalid_packets += 1
                    await ws.send(build_error_message("Authentication required. Pair with PIN first.", code="unauthorized"))
                    continue

                self._last_activity_mono = now
                authenticated_session.last_seen = now

                # --- Heartbeat ---
                if msg_type == "heartbeat":
                    ts = data.get("timestamp", 0)
                    ts_int = ts if isinstance(ts, int) and not isinstance(ts, bool) and ts >= 0 else 0
                    await ws.send(build_heartbeat_ack(ts_int))
                    continue

                # --- Explicit disconnect ---
                if msg_type == "disconnect":
                    self._release_active_client("Client disconnected gracefully", ws)
                    await ws.close(code=1000, reason="Disconnected")
                    return

                # --- Controller input state ---
                if msg_type == "controller_state":
                    try:
                        state = parse_controller_state(data)
                    except ProtocolError as exc:
                        self._invalid_packets += 1
                        await ws.send(build_error_message(str(exc), code="invalid_state"))
                        continue

                    self.controller.apply_state(state)
                    self._total_packets += 1
                    self._window_packets += 1
                    continue

                # Unknown message type
                self._invalid_packets += 1
                await ws.send(build_error_message(f"Unknown message type '{msg_type}'.", code="unknown_type"))

        except ConnectionClosed as exc:
            self._release_active_client(f"Connection closed (code={exc.code})", ws)
        except Exception as exc:
            logger.exception("Unexpected error in WebSocket handler for %s: %s", client_ip, exc)
            self._release_active_client(f"Handler error: {exc}", ws)
        finally:
            self._release_active_client("Socket closed", ws)

    async def _tick_and_watchdog_loop(self) -> None:
        """Runs at config.target_hz for smooth mouse look and heartbeat timeout checking."""
        tick_interval = 1.0 / max(10, self.config.target_hz)
        last_tick = time.monotonic()
        last_status_push = last_tick

        assert self._stop_event is not None
        while not self._stop_event.is_set():
            await asyncio.sleep(tick_interval)
            now = time.monotonic()
            dt = min(0.1, max(0.001, now - last_tick))
            last_tick = now

            if self._active_ws is not None:
                # Heartbeat timeout check
                if (now - self._last_activity_mono) > self.config.heartbeat_timeout_sec:
                    stale_ws = self._active_ws
                    self._release_active_client(
                        f"Heartbeat timeout ({self.config.heartbeat_timeout_sec:.1f}s)", stale_ws
                    )
                    try:
                        await stale_ws.close(code=1001, reason="Heartbeat timeout")
                    except Exception:
                        pass
                else:
                    self.controller.tick_camera(dt)

            # Update packet rate and push live telemetry snapshot
            elapsed = now - self._window_start
            if elapsed >= 0.25:
                self._pps = self._window_packets / max(elapsed, 0.001)
                self._window_packets = 0
                self._window_start = now
            if now - last_status_push >= 0.12:
                last_status_push = now
                self._notify_status()

    async def start(self) -> int:
        """Start the WebSocket server and return the actual bound port."""
        self._loop = asyncio.get_running_loop()
        self._stop_event = asyncio.Event()
        self._ws_server = await serve(
            self._handle_connection,
            host=self.config.host,
            port=self.config.port,
            max_size=8192,
            ping_interval=None,  # We manage explicit app-level heartbeats
        )
        bound_port = self.config.port
        if self._ws_server.sockets:
            bound_port = int(self._ws_server.sockets[0].getsockname()[1])
        self._notify_status()
        self._emit_event(f"WebSocket server listening on {self.config.host}:{bound_port}")
        return bound_port

    async def run_forever(self) -> None:
        if self._ws_server is None:
            await self.start()
        assert self._stop_event is not None
        tick_task = asyncio.create_task(self._tick_and_watchdog_loop())
        try:
            await self._stop_event.wait()
        finally:
            tick_task.cancel()
            try:
                await tick_task
            except asyncio.CancelledError:
                pass
            await self.stop()

    def request_stop(self) -> None:
        """Thread-safe stop request."""
        if self._loop and self._stop_event and not self._stop_event.is_set():
            self._loop.call_soon_threadsafe(self._stop_event.set)

    async def stop(self) -> None:
        if self._active_ws is not None:
            ws = self._active_ws
            self._release_active_client("Server shutting down", ws)
            try:
                await ws.close(code=1001, reason="Server shutting down")
            except Exception:
                pass
        else:
            self.controller.reset()

        if self._ws_server is not None:
            self._ws_server.close()
            await self._ws_server.wait_closed()
            self._ws_server = None
            self._emit_event("Server stopped safely.")
        self._notify_status()
