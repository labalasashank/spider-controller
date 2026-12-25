"""Optional Virtual Xbox 360 Controller backend using vgamepad / ViGEmBus.

IMPORTANT WARNING:
- This backend is OPTIONAL. The PC receiver works without it via keyboard_mouse.
- vgamepad depends on the Windows ViGEmBus kernel driver, which has been
  DISCONTINUED / archived upstream.
- This module NEVER downloads or installs drivers automatically.
- Do not assume a virtual gamepad is active unless Windows actually exposes it.
"""

from __future__ import annotations

import logging
import subprocess
import sys
from typing import Optional, Tuple

from config import ReceiverConfig
from keyboard_mouse import apply_radial_deadzone
from protocol import ControllerState

logger = logging.getLogger(__name__)

VIGEMBUS_WARNING = (
    "WARNING: ViGEmBus (required by vgamepad) is discontinued/archived. "
    "Install it manually only if you understand the risks, or continue using "
    "the built-in Keyboard & Mouse backend (no driver required)."
)


def check_vigembus_driver() -> Tuple[bool, str]:
    """Check Windows for an installed/running ViGEmBus kernel driver."""
    if sys.platform != "win32":
        return False, "ViGEmBus is only available on Windows."
    try:
        result = subprocess.run(
            ["sc", "query", "ViGEmBus"],
            capture_output=True,
            text=True,
            timeout=5,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        output = (result.stdout or "") + (result.stderr or "")
        if result.returncode == 0 and "RUNNING" in output.upper():
            return True, "ViGEmBus kernel driver detected and RUNNING."
        if result.returncode == 0:
            return False, "ViGEmBus service exists but is not RUNNING."
        return False, "ViGEmBus driver is not installed on this PC."
    except Exception as exc:
        return False, f"Could not query ViGEmBus driver status: {exc}"


def check_vgamepad_availability() -> Tuple[bool, str]:
    """Check both the ViGEmBus driver and the Python package `vgamepad`.

    Checks the driver BEFORE importing vgamepad because vgamepad connects
    to ViGEmBus at module import time and raises RuntimeError if stopped.
    """
    import importlib.util

    driver_ok, driver_msg = check_vigembus_driver()
    if importlib.util.find_spec("vgamepad") is None:
        return (
            False,
            f"Python package 'vgamepad' is not installed. ({driver_msg}) {VIGEMBUS_WARNING}",
        )

    if not driver_ok:
        return False, f"{driver_msg} Start ViGEmBus manually (e.g. 'sc start ViGEmBus' as Admin). {VIGEMBUS_WARNING}"

    try:
        import vgamepad  # noqa: F401
    except Exception as exc:
        return False, f"vgamepad failed to connect to ViGEmBus: {exc}. {VIGEMBUS_WARNING}"

    return True, "vgamepad and ViGEmBus driver are available."


class Xbox360Backend:
    """Virtual Xbox 360 gamepad backend (optional, requires vgamepad + ViGEmBus)."""

    name = "xbox360"

    def __init__(self, config: ReceiverConfig) -> None:
        self.config = config
        self._gamepad = None
        self._vg = None
        self._button_map = {}

        ok, msg = check_vgamepad_availability()
        if not ok:
            raise RuntimeError(f"Xbox 360 backend unavailable: {msg}")

        import vgamepad as vg

        self._vg = vg
        logger.warning(VIGEMBUS_WARNING)
        try:
            self._gamepad = vg.VX360Gamepad()
        except Exception as exc:
            raise RuntimeError(
                f"Failed to create virtual Xbox 360 controller via ViGEmBus: {exc}. "
                f"{VIGEMBUS_WARNING}"
            ) from exc

        self._button_map = {
            "A": vg.XUSB_BUTTON.XUSB_GAMEPAD_A,
            "B": vg.XUSB_BUTTON.XUSB_GAMEPAD_B,
            "X": vg.XUSB_BUTTON.XUSB_GAMEPAD_X,
            "Y": vg.XUSB_BUTTON.XUSB_GAMEPAD_Y,
            "LB": vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_SHOULDER,
            "RB": vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_SHOULDER,
            "L3": vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_THUMB,
            "R3": vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_THUMB,
            "START": vg.XUSB_BUTTON.XUSB_GAMEPAD_START,
            "SELECT": vg.XUSB_BUTTON.XUSB_GAMEPAD_BACK,
        }
        self._dpad_map = {
            "up": vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_UP,
            "down": vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_DOWN,
            "left": vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_LEFT,
            "right": vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_RIGHT,
        }
        logger.info("Virtual Xbox 360 controller created and registered with Windows.")

    @staticmethod
    def is_available() -> Tuple[bool, str]:
        return check_vgamepad_availability()

    def apply_state(self, state: ControllerState) -> None:
        if self._gamepad is None:
            return
        gp = self._gamepad

        for name, xbtn in self._button_map.items():
            if state.buttons.get(name, False):
                gp.press_button(button=xbtn)
            else:
                gp.release_button(button=xbtn)

        for direction, xbtn in self._dpad_map.items():
            if state.dpad.get(direction, False):
                gp.press_button(button=xbtn)
            else:
                gp.release_button(button=xbtn)

        gp.left_trigger_float(value_float=max(0.0, min(1.0, state.triggers.get("LT", 0.0))))
        gp.right_trigger_float(value_float=max(0.0, min(1.0, state.triggers.get("RT", 0.0))))

        lx, ly = apply_radial_deadzone(
            state.left_stick.x, state.left_stick.y, self.config.left_deadzone
        )
        rx, ry = apply_radial_deadzone(
            state.right_stick.x, state.right_stick.y, self.config.right_deadzone
        )

        # Android/screen Y is negative-up; Xbox XInput Y is positive-up.
        xbox_ly = -ly
        xbox_ry = ry if self.config.invert_y else -ry

        gp.left_joystick_float(x_value_float=lx, y_value_float=xbox_ly)
        gp.right_joystick_float(x_value_float=rx, y_value_float=xbox_ry)
        gp.update()

    def tick_camera(self, dt_sec: float) -> None:
        # Xbox analog stick is already held continuously in the virtual device report.
        return

    @property
    def held_inputs(self):
        return set()

    def reset(self) -> None:
        if self._gamepad is None:
            return
        try:
            self._gamepad.reset()
            self._gamepad.update()
        except Exception as exc:
            logger.debug("Error resetting virtual Xbox 360 controller: %s", exc)

    def close(self) -> None:
        self.reset()
        self._gamepad = None
