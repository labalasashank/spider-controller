"""Configuration, profiles, and persistent settings for Spider Controller PC Receiver."""

from __future__ import annotations

import copy
import json
import logging
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Any, Dict

logger = logging.getLogger(__name__)

CONFIG_DIR = Path(__file__).resolve().parent
DEFAULT_CONFIG_PATH = CONFIG_DIR / "config.json"

VALID_BACKENDS = ("keyboard_mouse", "xbox360", "ds4")

# Default keyboard & mouse bindings for Marvel's Spider-Man: Miles Morales (PC).
# Users can customize any mapping in config.json or via the Android settings / PC UI.
# Key names use lowercase identifiers supported by keyboard_mouse.py:
#   letters: "a"-"z", digits: "0"-"9", "space", "shift", "lshift", "rshift",
#   "ctrl", "lctrl", "rctrl", "alt", "lalt", "tab", "esc", "enter", "backspace",
#   "up", "down", "left", "right", "f1"-"f12", "q", "e", "r", "f", "c", "v", "x", "z",
#   mouse buttons: "mouse_left", "mouse_right", "mouse_middle"
MILES_MORALES_PROFILE: Dict[str, Any] = {
    "name": "Marvel's Spider-Man: Miles Morales",
    "description": (
        "Default PC keyboard/mouse bindings inspired by Miles Morales. "
        "Verify against your in-game Controls menu and customize as needed."
    ),
    "bindings": {
        "A": "space",         # Jump / Web Zip off perch
        "B": "ctrl",          # Dodge / Roll
        "X": "mouse_left",    # Melee Attack / Strike
        "Y": "e",             # Interact / Web Strike / Pull
        "LB": "q",            # Aim / Gadget Wheel / Venom modifier
        "RB": "f",            # Finisher / Heal / Gadget trigger (user-customizable)
        "LT": "mouse_right",  # Aim / Web-Shoot (continuous trigger threshold)
        "RT": "shift",        # Web-Swing / Sprint (continuous trigger threshold)
        "L3": "v",            # Venom / Camouflage / Scan (customize per binding)
        "R3": "tab",          # Spider-Sense / Objective Scan
        "START": "esc",       # Pause Menu
        "SELECT": "m",        # Map / Missions
        "DPAD_UP": "up",      # Heal / D-pad Up
        "DPAD_DOWN": "down",  # D-pad Down
        "DPAD_LEFT": "left",  # D-pad Left
        "DPAD_RIGHT": "right",# D-pad Right
    },
    "left_stick_keys": {
        "up": "w",
        "down": "s",
        "left": "a",
        "right": "d",
    },
    "right_stick_mode": "mouse",  # "mouse" for camera look
    "trigger_threshold": 0.35,
    "stick_key_threshold": 0.28,
}

STANDARD_PC_PROFILE: Dict[str, Any] = {
    "name": "Standard PC WASD",
    "description": "Generic WASD + mouse look profile for third-person PC games.",
    "bindings": {
        "A": "space",
        "B": "c",
        "X": "mouse_left",
        "Y": "e",
        "LB": "q",
        "RB": "r",
        "LT": "mouse_right",
        "RT": "shift",
        "L3": "ctrl",
        "R3": "f",
        "START": "esc",
        "SELECT": "tab",
        "DPAD_UP": "1",
        "DPAD_DOWN": "2",
        "DPAD_LEFT": "3",
        "DPAD_RIGHT": "4",
    },
    "left_stick_keys": {
        "up": "w",
        "down": "s",
        "left": "a",
        "right": "d",
    },
    "right_stick_mode": "mouse",
    "trigger_threshold": 0.35,
    "stick_key_threshold": 0.28,
}

BUILTIN_PROFILES: Dict[str, Dict[str, Any]] = {
    "miles_morales": MILES_MORALES_PROFILE,
    "standard_pc": STANDARD_PC_PROFILE,
}


@dataclass
class ReceiverConfig:
    """Runtime settings for the Spider Controller PC Receiver."""

    host: str = "0.0.0.0"
    port: int = 8765
    target_hz: int = 60
    heartbeat_timeout_sec: float = 2.0
    max_auth_attempts: int = 5
    auth_lockout_sec: float = 30.0
    pin_length: int = 6

    backend: str = "keyboard_mouse"  # "keyboard_mouse" or "xbox360"
    active_profile: str = "miles_morales"

    left_deadzone: float = 0.12
    right_deadzone: float = 0.10
    mouse_sensitivity: float = 18.0   # pixels per tick at full stick deflection (60 Hz)
    mouse_accel_exponent: float = 1.6 # non-linear response curve for fine camera aim
    invert_y: bool = False
    trigger_threshold: float = 0.35
    stick_key_threshold: float = 0.28

    profiles: Dict[str, Dict[str, Any]] = field(
        default_factory=lambda: copy.deepcopy(BUILTIN_PROFILES)
    )

    def validate(self) -> None:
        if not (1024 <= int(self.port) <= 65535):
            raise ValueError(f"Port must be between 1024 and 65535, got {self.port}")
        self.port = int(self.port)

        if not (10 <= int(self.target_hz) <= 120):
            raise ValueError(f"target_hz must be between 10 and 120, got {self.target_hz}")
        self.target_hz = int(self.target_hz)

        if self.heartbeat_timeout_sec < 0.5:
            self.heartbeat_timeout_sec = 0.5

        if self.pin_length < 4 or self.pin_length > 8:
            self.pin_length = 6

        if self.backend not in VALID_BACKENDS:
            raise ValueError(f"Invalid backend '{self.backend}'. Choose from {VALID_BACKENDS}")

        self.left_deadzone = max(0.0, min(0.5, float(self.left_deadzone)))
        self.right_deadzone = max(0.0, min(0.5, float(self.right_deadzone)))
        self.mouse_sensitivity = max(1.0, min(100.0, float(self.mouse_sensitivity)))
        self.mouse_accel_exponent = max(1.0, min(3.0, float(self.mouse_accel_exponent)))
        self.trigger_threshold = max(0.05, min(0.95, float(self.trigger_threshold)))
        self.stick_key_threshold = max(0.05, min(0.9, float(self.stick_key_threshold)))

        if not self.profiles:
            self.profiles = copy.deepcopy(BUILTIN_PROFILES)
        else:
            for key, default_prof in BUILTIN_PROFILES.items():
                if key not in self.profiles:
                    self.profiles[key] = copy.deepcopy(default_prof)

        if self.active_profile not in self.profiles:
            self.active_profile = "miles_morales"

    def get_active_profile(self) -> Dict[str, Any]:
        return self.profiles.get(self.active_profile, self.profiles["miles_morales"])

    def save(self, path: Path = DEFAULT_CONFIG_PATH) -> None:
        self.validate()
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open("w", encoding="utf-8") as fh:
            json.dump(asdict(self), fh, indent=2)
        logger.info("Saved configuration to %s", path)

    @classmethod
    def load(cls, path: Path = DEFAULT_CONFIG_PATH) -> "ReceiverConfig":
        if not path.exists():
            cfg = cls()
            cfg.validate()
            return cfg
        try:
            with path.open("r", encoding="utf-8") as fh:
                raw = json.load(fh)
            if not isinstance(raw, dict):
                raise ValueError("Config file root must be a JSON object")
            known_fields = {f for f in cls.__dataclass_fields__}
            filtered = {k: v for k, v in raw.items() if k in known_fields}
            cfg = cls(**filtered)
            cfg.validate()
            return cfg
        except Exception as exc:
            logger.warning("Failed to load config from %s (%s); using defaults.", path, exc)
            cfg = cls()
            cfg.validate()
            return cfg
