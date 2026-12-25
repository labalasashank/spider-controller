"""Windows native Keyboard & Mouse input backend using ctypes SendInput.

Features:
- Uses hardware scan codes (KEYEVENTF_SCANCODE) for reliable detection in
  DirectX / DirectInput games including Marvel's Spider-Man: Miles Morales.
- Relative mouse movement (MOUSEEVENTF_MOVE) with sub-pixel fractional
  accumulation for smooth camera look from the right analog stick.
- Continuous held-key state diffing (only sends keydown/keyup on transitions).
- Guaranteed release of all held keys and mouse buttons on disconnect/reset.
- Zero external third-party driver requirement.
- Supports dry_run mode for automated testing without sending OS inputs.
"""

from __future__ import annotations

import ctypes
import logging
import math
import sys
from ctypes import wintypes
from typing import Any, Callable, Dict, List, Optional, Set, Tuple

from config import ReceiverConfig
from protocol import BUTTON_NAMES, DPAD_NAMES, ControllerState

logger = logging.getLogger(__name__)

# Windows SendInput constants
INPUT_MOUSE = 0
INPUT_KEYBOARD = 1

KEYEVENTF_EXTENDEDKEY = 0x0001
KEYEVENTF_KEYUP = 0x0002
KEYEVENTF_SCANCODE = 0x0008

MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_RIGHTDOWN = 0x0008
MOUSEEVENTF_RIGHTUP = 0x0010
MOUSEEVENTF_MIDDLEDOWN = 0x0020
MOUSEEVENTF_MIDDLEUP = 0x0040

MAPVK_VK_TO_VSC = 0

# Virtual-Key codes for supported bindings
VK_CODES: Dict[str, int] = {
    "backspace": 0x08,
    "tab": 0x09,
    "enter": 0x0D,
    "return": 0x0D,
    "shift": 0xA0,   # Left Shift (preferred by games)
    "lshift": 0xA0,
    "rshift": 0xA1,
    "ctrl": 0xA2,    # Left Ctrl
    "lctrl": 0xA2,
    "rctrl": 0xA3,
    "alt": 0xA4,     # Left Alt
    "lalt": 0xA4,
    "ralt": 0xA5,
    "capslock": 0x14,
    "esc": 0x1B,
    "escape": 0x1B,
    "space": 0x20,
    "pageup": 0x21,
    "pagedown": 0x22,
    "end": 0x23,
    "home": 0x24,
    "left": 0x25,
    "up": 0x26,
    "right": 0x27,
    "down": 0x28,
    "insert": 0x2D,
    "delete": 0x2E,
    "minus": 0xBD,
    "equals": 0xBB,
    "comma": 0xBC,
    "period": 0xBE,
    "slash": 0xBF,
    "semicolon": 0xBA,
    "quote": 0xDE,
    "lbracket": 0xDB,
    "rbracket": 0xDD,
    "tilde": 0xC0,
}

# Letters a-z and digits 0-9
for _ch in range(ord("a"), ord("z") + 1):
    VK_CODES[chr(_ch)] = _ch - 32  # Windows VK_A..VK_Z = 0x41..0x5A
for _d in range(0, 10):
    VK_CODES[str(_d)] = 0x30 + _d
for _fn in range(1, 13):
    VK_CODES[f"f{_fn}"] = 0x6F + _fn

EXTENDED_VKS: Set[int] = {
    0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27, 0x28, 0x2D, 0x2E, 0xA3, 0xA5,
}

MOUSE_BUTTONS: Dict[str, Tuple[int, int]] = {
    "mouse_left": (MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP),
    "mouse_right": (MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP),
    "mouse_middle": (MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP),
}

SUPPORTED_BINDINGS: List[str] = sorted(list(VK_CODES.keys()) + list(MOUSE_BUTTONS.keys()))


if sys.platform == "win32":
    ULONG_PTR = ctypes.c_uint64 if ctypes.sizeof(ctypes.c_void_p) == 8 else ctypes.c_uint32

    class _MOUSEINPUT(ctypes.Structure):
        _fields_ = [
            ("dx", wintypes.LONG),
            ("dy", wintypes.LONG),
            ("mouseData", wintypes.DWORD),
            ("dwFlags", wintypes.DWORD),
            ("time", wintypes.DWORD),
            ("dwExtraInfo", ULONG_PTR),
        ]

    class _KEYBDINPUT(ctypes.Structure):
        _fields_ = [
            ("wVk", wintypes.WORD),
            ("wScan", wintypes.WORD),
            ("dwFlags", wintypes.DWORD),
            ("time", wintypes.DWORD),
            ("dwExtraInfo", ULONG_PTR),
        ]

    class _HARDWAREINPUT(ctypes.Structure):
        _fields_ = [
            ("uMsg", wintypes.DWORD),
            ("wParamL", wintypes.WORD),
            ("wParamH", wintypes.WORD),
        ]

    class _INPUT_UNION(ctypes.Union):
        _fields_ = [
            ("mi", _MOUSEINPUT),
            ("ki", _KEYBDINPUT),
            ("hi", _HARDWAREINPUT),
        ]

    class _INPUT(ctypes.Structure):
        _fields_ = [
            ("type", wintypes.DWORD),
            ("union", _INPUT_UNION),
        ]

    _user32 = ctypes.WinDLL("user32", use_last_error=True)
    _user32.SendInput.argtypes = (wintypes.UINT, ctypes.POINTER(_INPUT), ctypes.c_int)
    _user32.SendInput.restype = wintypes.UINT
    _user32.MapVirtualKeyW.argtypes = (wintypes.UINT, wintypes.UINT)
    _user32.MapVirtualKeyW.restype = wintypes.UINT
else:
    _user32 = None


def apply_radial_deadzone(x: float, y: float, deadzone: float) -> Tuple[float, float]:
    """Apply a circular deadzone and rescale output smoothly to [0, 1] magnitude."""
    mag = math.hypot(x, y)
    if mag <= deadzone or mag == 0.0:
        return 0.0, 0.0
    rescaled = min(1.0, (mag - deadzone) / max(1e-6, 1.0 - deadzone))
    scale = rescaled / mag
    return x * scale, y * scale


class KeyboardMouseBackend:
    """Translates normalized controller state into Windows keyboard & mouse events."""

    name = "keyboard_mouse"

    def __init__(
        self,
        config: ReceiverConfig,
        dry_run: bool = False,
        event_sink: Optional[Callable[[str, Any], None]] = None,
    ) -> None:
        self.config = config
        self.dry_run = dry_run or (sys.platform != "win32")
        self._event_sink = event_sink

        self._held_keys: Set[str] = set()
        self._held_mouse_buttons: Set[str] = set()
        self._frac_dx: float = 0.0
        self._frac_dy: float = 0.0
        self._active_stick_dx: float = 0.0
        self._active_stick_dy: float = 0.0

        self._warned_bindings: Set[str] = set()
        self.send_ok_count: int = 0
        self.send_fail_count: int = 0
        self.last_error_code: int = 0
        self._warned_errors: Set[int] = set()
        if dry_run and sys.platform == "win32":
            logger.info("KeyboardMouseBackend initialized in dry-run mode.")
        elif sys.platform != "win32":
            logger.warning("Non-Windows platform detected; KeyboardMouseBackend running in dry-run mode.")

    def _record_send_result(self, sent: int, kind: str, target: str) -> None:
        if sent == 1:
            self.send_ok_count += 1
            return
        err = ctypes.get_last_error()
        self.send_fail_count += 1
        self.last_error_code = err
        if err not in self._warned_errors:
            self._warned_errors.add(err)
            if err == 5:
                logger.warning(
                    "SendInput %s failed for '%s' (Win32 error 5: ACCESS_DENIED). "
                    "The active window may be running as Administrator (UIPI) or blocking synthetic input. "
                    "Click inside the game window, or restart the PC receiver as Administrator.",
                    kind,
                    target,
                )
            else:
                logger.warning(
                    "SendInput %s failed for '%s' (Win32 error %d).",
                    kind,
                    target,
                    err,
                )

    @staticmethod
    def is_available() -> Tuple[bool, str]:
        if sys.platform == "win32":
            return True, "Windows native SendInput (scan codes) ready."
        return False, "Native SendInput requires Windows 10/11 (running in dry-run)."

    def _emit_key(self, binding: str, down: bool) -> None:
        if self._event_sink:
            self._event_sink("key_down" if down else "key_up", binding)
        if self.dry_run or _user32 is None:
            return

        vk = VK_CODES.get(binding)
        if vk is None:
            if binding not in self._warned_bindings:
                logger.warning("Unknown keyboard binding '%s' ignored.", binding)
                self._warned_bindings.add(binding)
            return

        scan = _user32.MapVirtualKeyW(vk, MAPVK_VK_TO_VSC)
        flags = KEYEVENTF_SCANCODE if scan else 0
        if vk in EXTENDED_VKS:
            flags |= KEYEVENTF_EXTENDEDKEY
        if not down:
            flags |= KEYEVENTF_KEYUP

        inp = _INPUT()
        inp.type = INPUT_KEYBOARD
        inp.union.ki = _KEYBDINPUT(
            wVk=0 if scan else vk,
            wScan=scan,
            dwFlags=flags,
            time=0,
            dwExtraInfo=0,
        )
        ctypes.set_last_error(0)
        sent = _user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(_INPUT))
        self._record_send_result(sent, "key", binding)

    def _emit_mouse_button(self, binding: str, down: bool) -> None:
        if self._event_sink:
            self._event_sink("mouse_down" if down else "mouse_up", binding)
        if self.dry_run or _user32 is None:
            return

        pair = MOUSE_BUTTONS.get(binding)
        if not pair:
            return
        flag = pair[0] if down else pair[1]
        inp = _INPUT()
        inp.type = INPUT_MOUSE
        inp.union.mi = _MOUSEINPUT(dx=0, dy=0, mouseData=0, dwFlags=flag, time=0, dwExtraInfo=0)
        ctypes.set_last_error(0)
        sent = _user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(_INPUT))
        self._record_send_result(sent, "mouse_button", binding)

    def _emit_mouse_move(self, dx: int, dy: int) -> None:
        if dx == 0 and dy == 0:
            return
        if self._event_sink:
            self._event_sink("mouse_move", (dx, dy))
        if self.dry_run or _user32 is None:
            return

        inp = _INPUT()
        inp.type = INPUT_MOUSE
        inp.union.mi = _MOUSEINPUT(
            dx=dx,
            dy=dy,
            mouseData=0,
            dwFlags=MOUSEEVENTF_MOVE,
            time=0,
            dwExtraInfo=0,
        )
        ctypes.set_last_error(0)
        sent = _user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(_INPUT))
        self._record_send_result(sent, "mouse_move", f"({dx},{dy})")

    def _resolve_binding(self, binding: Optional[str]) -> Optional[str]:
        if not binding:
            return None
        b = binding.strip().lower()
        if b in VK_CODES or b in MOUSE_BUTTONS:
            return b
        if b not in self._warned_bindings:
            logger.warning("Unsupported binding '%s' in active profile.", binding)
            self._warned_bindings.add(b)
        return None

    def apply_state(self, state: ControllerState) -> None:
        """Apply buttons, triggers, D-pad, and left-stick movement immediately."""
        profile = self.config.get_active_profile()
        bindings: Dict[str, str] = profile.get("bindings", {})
        stick_keys: Dict[str, str] = profile.get("left_stick_keys", {})
        trigger_thr = float(profile.get("trigger_threshold", self.config.trigger_threshold))
        stick_thr = float(profile.get("stick_key_threshold", self.config.stick_key_threshold))

        desired_keys: Set[str] = set()
        desired_mouse: Set[str] = set()

        def _mark(target: Optional[str], pressed: bool) -> None:
            if not pressed:
                return
            resolved = self._resolve_binding(target)
            if not resolved:
                return
            if resolved in MOUSE_BUTTONS:
                desired_mouse.add(resolved)
            else:
                desired_keys.add(resolved)

        # Face, shoulder, stick-click, start/select buttons
        for btn in BUTTON_NAMES:
            if state.buttons.get(btn, False):
                _mark(bindings.get(btn), True)

        # Triggers (continuous 0..1 thresholded for keyboard/mouse fallback)
        for trig in ("LT", "RT"):
            if state.triggers.get(trig, 0.0) >= trigger_thr:
                _mark(bindings.get(trig), True)

        # D-pad
        for direction in DPAD_NAMES:
            if state.dpad.get(direction, False):
                _mark(bindings.get(f"DPAD_{direction.upper()}"), True)

        # Left analog stick -> WASD (with radial deadzone)
        lx, ly = apply_radial_deadzone(
            state.left_stick.x, state.left_stick.y, self.config.left_deadzone
        )
        # Note: screen/joystick convention: y < 0 is UP, y > 0 is DOWN (matching Android & web)
        _mark(stick_keys.get("left"), lx <= -stick_thr)
        _mark(stick_keys.get("right"), lx >= stick_thr)
        _mark(stick_keys.get("up"), ly <= -stick_thr)
        _mark(stick_keys.get("down"), ly >= stick_thr)

        # Diff and emit keyboard transitions
        for key in list(self._held_keys - desired_keys):
            self._emit_key(key, down=False)
            self._held_keys.discard(key)
        for key in desired_keys - self._held_keys:
            self._emit_key(key, down=True)
            self._held_keys.add(key)

        # Diff and emit mouse button transitions
        for btn in list(self._held_mouse_buttons - desired_mouse):
            self._emit_mouse_button(btn, down=False)
            self._held_mouse_buttons.discard(btn)
        for btn in desired_mouse - self._held_mouse_buttons:
            self._emit_mouse_button(btn, down=True)
            self._held_mouse_buttons.add(btn)

        # Update continuous right-stick velocity for tick_camera()
        rx, ry = apply_radial_deadzone(
            state.right_stick.x, state.right_stick.y, self.config.right_deadzone
        )
        self._active_stick_dx = rx
        self._active_stick_dy = -ry if self.config.invert_y else ry

    def tick_camera(self, dt_sec: float) -> None:
        """Advance smooth relative mouse look at the configured tick rate."""
        rx = self._active_stick_dx
        ry = self._active_stick_dy
        if rx == 0.0 and ry == 0.0:
            self._frac_dx = 0.0
            self._frac_dy = 0.0
            return

        exp = self.config.mouse_accel_exponent
        mag = min(1.0, math.hypot(rx, ry))
        curved_mag = mag ** exp
        scale = (curved_mag / mag) if mag > 0 else 0.0

        # Normalize against 60 Hz reference so sensitivity feels identical at any target_hz
        rate_scale = max(0.1, min(4.0, dt_sec * 60.0))
        step_x = rx * scale * self.config.mouse_sensitivity * rate_scale
        step_y = ry * scale * self.config.mouse_sensitivity * rate_scale

        self._frac_dx += step_x
        self._frac_dy += step_y

        int_dx = int(self._frac_dx)
        int_dy = int(self._frac_dy)
        self._frac_dx -= int_dx
        self._frac_dy -= int_dy

        if int_dx != 0 or int_dy != 0:
            self._emit_mouse_move(int_dx, int_dy)

    @property
    def held_inputs(self) -> Set[str]:
        return set(self._held_keys) | set(self._held_mouse_buttons)

    def reset(self) -> None:
        """Release every held key and mouse button and stop camera drift."""
        for key in list(self._held_keys):
            self._emit_key(key, down=False)
        self._held_keys.clear()

        for btn in list(self._held_mouse_buttons):
            self._emit_mouse_button(btn, down=False)
        self._held_mouse_buttons.clear()

        self._frac_dx = 0.0
        self._frac_dy = 0.0
        self._active_stick_dx = 0.0
        self._active_stick_dy = 0.0

    def close(self) -> None:
        self.reset()
