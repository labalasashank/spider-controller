"""Optional Virtual PlayStation DualShock 4 (DS4) controller backend.

Enables native PlayStation prompts (△ ○ ✕ □ / L1 R1 L2 R2 / Touchpad) inside
games that support DualShock 4 / DualSense directly, such as
Marvel's Spider-Man: Miles Morales on PC.

Requires:
- Python package `vgamepad`
- ViGEmBus kernel driver (discontinued/archived upstream; never silently installed)
"""

from __future__ import annotations

import logging
from typing import Tuple

from config import ReceiverConfig
from keyboard_mouse import apply_radial_deadzone
from protocol import ControllerState
from xbox_backend import VIGEMBUS_WARNING, check_vgamepad_availability

logger = logging.getLogger(__name__)


class DS4Backend:
    """Virtual PlayStation DualShock 4 controller via vgamepad / ViGEmBus."""

    name = "ds4"

    def __init__(self, config: ReceiverConfig) -> None:
        self.config = config
        self._gamepad = None
        self._vg = None

        ok, msg = check_vgamepad_availability()
        if not ok:
            raise RuntimeError(f"PlayStation DS4 backend unavailable: {msg}")

        import vgamepad as vg

        self._vg = vg
        logger.warning(VIGEMBUS_WARNING)
        try:
            self._gamepad = vg.VDS4Gamepad()
        except Exception as exc:
            raise RuntimeError(
                f"Failed to create virtual DualShock 4 controller via ViGEmBus: {exc}. "
                f"{VIGEMBUS_WARNING}"
            ) from exc

        b = vg.DS4_BUTTONS
        self._button_map = {
            "A": b.DS4_BUTTON_CROSS,          # ✕ Jump
            "B": b.DS4_BUTTON_CIRCLE,         # ○ Dodge
            "X": b.DS4_BUTTON_SQUARE,         # □ Attack
            "Y": b.DS4_BUTTON_TRIANGLE,       # △ Web-Strike
            "LB": b.DS4_BUTTON_SHOULDER_LEFT, # L1 Venom
            "RB": b.DS4_BUTTON_SHOULDER_RIGHT,# R1 Gadget
            "L3": b.DS4_BUTTON_THUMB_LEFT,    # L3 Dive / Crouch
            "R3": b.DS4_BUTTON_THUMB_RIGHT,   # R3 Scan
            "START": b.DS4_BUTTON_OPTIONS,    # Options / Pause
        }
        # Map SELECT ("MAP / FNSM") to the DS4 Touchpad click so Miles Morales opens the Map!
        self._touchpad_btn = vg.DS4_SPECIAL_BUTTONS.DS4_SPECIAL_BUTTON_TOUCHPAD

        d = vg.DS4_DPAD_DIRECTIONS
        self._dpad_table = {
            (False, False, False, False): d.DS4_BUTTON_DPAD_NONE,
            (True,  False, False, False): d.DS4_BUTTON_DPAD_NORTH,
            (True,  False, False, True ): d.DS4_BUTTON_DPAD_NORTHEAST,
            (False, False, False, True ): d.DS4_BUTTON_DPAD_EAST,
            (False, True,  False, True ): d.DS4_BUTTON_DPAD_SOUTHEAST,
            (False, True,  False, False): d.DS4_BUTTON_DPAD_SOUTH,
            (False, True,  True,  False): d.DS4_BUTTON_DPAD_SOUTHWEST,
            (False, False, True,  False): d.DS4_BUTTON_DPAD_WEST,
            (True,  False, True,  False): d.DS4_BUTTON_DPAD_NORTHWEST,
        }
        logger.info("Virtual PlayStation DualShock 4 controller created and registered with Windows.")

    @staticmethod
    def is_available() -> Tuple[bool, str]:
        return check_vgamepad_availability()

    def apply_state(self, state: ControllerState) -> None:
        if self._gamepad is None:
            return
        gp = self._gamepad

        for name, ds4_btn in self._button_map.items():
            if state.buttons.get(name, False):
                gp.press_button(button=ds4_btn)
            else:
                gp.release_button(button=ds4_btn)

        # Touchpad click for MAP / FNSM
        if state.buttons.get("SELECT", False):
            gp.press_special_button(special_button=self._touchpad_btn)
        else:
            gp.release_special_button(special_button=self._touchpad_btn)

        # D-pad (cancel opposing directions safely)
        up = bool(state.dpad.get("up", False))
        down = bool(state.dpad.get("down", False))
        left = bool(state.dpad.get("left", False))
        right = bool(state.dpad.get("right", False))
        if up and down:
            up = down = False
        if left and right:
            left = right = False
        dpad_dir = self._dpad_table.get((up, down, left, right), self._vg.DS4_DPAD_DIRECTIONS.DS4_BUTTON_DPAD_NONE)
        gp.directional_pad(direction=dpad_dir)

        # Continuous analog triggers (L2 / R2)
        lt = max(0.0, min(1.0, state.triggers.get("LT", 0.0)))
        rt = max(0.0, min(1.0, state.triggers.get("RT", 0.0)))
        gp.left_trigger_float(value_float=lt)
        gp.right_trigger_float(value_float=rt)

        # DS4 raw HID Y axis uses 0=UP (-1.0), 128=center (0.0), 255=DOWN (+1.0),
        # which directly matches Android's screen/joystick convention!
        lx, ly = apply_radial_deadzone(
            state.left_stick.x, state.left_stick.y, self.config.left_deadzone
        )
        rx, ry = apply_radial_deadzone(
            state.right_stick.x, state.right_stick.y, self.config.right_deadzone
        )
        ds4_ry = -ry if self.config.invert_y else ry

        gp.left_joystick_float(x_value_float=lx, y_value_float=ly)
        gp.right_joystick_float(x_value_float=rx, y_value_float=ds4_ry)
        gp.update()

    def tick_camera(self, dt_sec: float) -> None:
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
            logger.debug("Error resetting virtual DS4 controller: %s", exc)

    def close(self) -> None:
        self.reset()
        self._gamepad = None
