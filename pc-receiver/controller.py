"""Interchangeable input backend manager and controller state coordinator."""

from __future__ import annotations

import logging
import threading
from typing import Any, Callable, Dict, Optional, Protocol, Set, Tuple

from config import ReceiverConfig
from ds4_backend import DS4Backend
from keyboard_mouse import KeyboardMouseBackend
from protocol import ControllerState
from xbox_backend import Xbox360Backend

logger = logging.getLogger(__name__)


class InputBackend(Protocol):
    name: str

    def apply_state(self, state: ControllerState) -> None: ...
    def tick_camera(self, dt_sec: float) -> None: ...
    @property
    def held_inputs(self) -> Set[str]: ...
    def reset(self) -> None: ...
    def close(self) -> None: ...


def probe_backends() -> Dict[str, Tuple[bool, str]]:
    """Report availability status for each supported backend without side effects."""
    return {
        "keyboard_mouse": KeyboardMouseBackend.is_available(),
        "xbox360": Xbox360Backend.is_available(),
        "ds4": DS4Backend.is_available(),
    }


def create_backend(
    backend_name: str,
    config: ReceiverConfig,
    dry_run: bool = False,
    event_sink: Optional[Callable[[str, Any], None]] = None,
) -> Tuple[InputBackend, Optional[str]]:
    """Create the requested input backend, falling back safely to keyboard_mouse."""
    if backend_name == "ds4":
        try:
            return DS4Backend(config), None
        except RuntimeError as exc:
            warning = f"{exc} Falling back to 'keyboard_mouse' backend."
            logger.warning(warning)
            return KeyboardMouseBackend(config, dry_run=dry_run, event_sink=event_sink), warning

    if backend_name == "xbox360":
        try:
            return Xbox360Backend(config), None
        except RuntimeError as exc:
            warning = f"{exc} Falling back to 'keyboard_mouse' backend."
            logger.warning(warning)
            return KeyboardMouseBackend(config, dry_run=dry_run, event_sink=event_sink), warning

    return KeyboardMouseBackend(config, dry_run=dry_run, event_sink=event_sink), None


class ControllerManager:
    """Thread-safe wrapper owning the active backend and latest controller state."""

    def __init__(
        self,
        config: ReceiverConfig,
        dry_run: bool = False,
        event_sink: Optional[Callable[[str, Any], None]] = None,
    ) -> None:
        self.config = config
        self._dry_run = dry_run
        self._event_sink = event_sink
        self._lock = threading.Lock()
        self._latest_state = ControllerState.neutral()
        self._last_sequence = -1

        backend, warning = create_backend(
            config.backend, config, dry_run=dry_run, event_sink=event_sink
        )
        self._backend: InputBackend = backend
        self.last_warning: Optional[str] = warning

    @property
    def active_backend_name(self) -> str:
        with self._lock:
            return self._backend.name

    @property
    def latest_state(self) -> ControllerState:
        with self._lock:
            return self._latest_state

    def diagnostics(self) -> Dict[str, Any]:
        with self._lock:
            st = self._latest_state
            held = sorted(self._backend.held_inputs)
            send_ok = int(getattr(self._backend, "send_ok_count", 0))
            send_fail = int(getattr(self._backend, "send_fail_count", 0))
            last_err = int(getattr(self._backend, "last_error_code", 0))
            return {
                "left_stick": (st.left_stick.x, st.left_stick.y),
                "right_stick": (st.right_stick.x, st.right_stick.y),
                "lt": float(st.triggers.get("LT", 0.0)),
                "rt": float(st.triggers.get("RT", 0.0)),
                "held_inputs": held,
                "send_ok": send_ok,
                "send_fail": send_fail,
                "last_send_error": last_err,
            }

    def switch_backend(self, backend_name: str) -> Tuple[str, Optional[str]]:
        """Safely release all inputs, close current backend, and activate the new one."""
        with self._lock:
            self._backend.reset()
            self._backend.close()
            self.config.backend = backend_name
            new_backend, warning = create_backend(
                backend_name, self.config, dry_run=self._dry_run, event_sink=self._event_sink
            )
            self._backend = new_backend
            self.last_warning = warning
            self._latest_state = ControllerState.neutral()
            self._last_sequence = -1
            return self._backend.name, warning

    def apply_state(self, state: ControllerState) -> bool:
        """Apply incoming validated state; ignores strictly out-of-order packets."""
        with self._lock:
            # Allow sequence wrap-around or reset to 0 after reconnect
            if state.sequence != 0 and self._last_sequence >= 0 and state.sequence < self._last_sequence:
                if (self._last_sequence - state.sequence) < 1000:
                    return False
            self._last_sequence = state.sequence
            self._latest_state = state
            self._backend.apply_state(state)
            return True

    def tick_camera(self, dt_sec: float) -> None:
        with self._lock:
            self._backend.tick_camera(dt_sec)

    def reset(self) -> None:
        with self._lock:
            self._latest_state = ControllerState.neutral()
            self._last_sequence = -1
            self._backend.reset()

    def close(self) -> None:
        with self._lock:
            self._latest_state = ControllerState.neutral()
            self._backend.close()
