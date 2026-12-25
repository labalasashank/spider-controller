"""PIN-based pairing, session tokens, and brute-force protection.

No credentials or PINs are hardcoded. A fresh cryptographically random PIN
is generated each time the receiver starts (or when rotated by the user).
"""

from __future__ import annotations

import hmac
import secrets
import time
from dataclasses import dataclass
from typing import Dict, Optional, Tuple


@dataclass
class PairingSession:
    token: str
    device_name: str
    client_ip: str
    created_at: float
    last_seen: float


class PairingManager:
    """Manages one-time pairing PINs, constant-time verification, and active sessions."""

    def __init__(
        self,
        pin_length: int = 6,
        max_attempts: int = 5,
        lockout_sec: float = 30.0,
    ) -> None:
        self.pin_length = max(4, min(8, int(pin_length)))
        self.max_attempts = max(1, int(max_attempts))
        self.lockout_sec = max(5.0, float(lockout_sec))

        self._pin: str = self._generate_pin()
        self._sessions: Dict[str, PairingSession] = {}
        self._failed_attempts: Dict[str, Tuple[int, float]] = {}  # ip -> (count, lockout_until)

    def _generate_pin(self) -> str:
        upper = 10 ** self.pin_length
        value = secrets.randbelow(upper)
        return str(value).zfill(self.pin_length)

    @property
    def current_pin(self) -> str:
        return self._pin

    def rotate_pin(self, revoke_sessions: bool = False) -> str:
        self._pin = self._generate_pin()
        if revoke_sessions:
            self._sessions.clear()
        return self._pin

    def _is_locked_out(self, client_ip: str) -> Tuple[bool, float]:
        entry = self._failed_attempts.get(client_ip)
        if not entry:
            return False, 0.0
        count, lockout_until = entry
        now = time.monotonic()
        if lockout_until > now:
            return True, lockout_until - now
        if lockout_until > 0 and lockout_until <= now:
            self._failed_attempts.pop(client_ip, None)
        return False, 0.0

    def _record_failure(self, client_ip: str) -> Tuple[int, float]:
        count, _ = self._failed_attempts.get(client_ip, (0, 0.0))
        count += 1
        lockout_until = 0.0
        if count >= self.max_attempts:
            lockout_until = time.monotonic() + self.lockout_sec
        self._failed_attempts[client_ip] = (count, lockout_until)
        remaining = max(0.0, lockout_until - time.monotonic()) if lockout_until else 0.0
        return count, remaining

    def verify_pin_and_create_session(
        self,
        submitted_pin: str,
        client_ip: str,
        device_name: str = "Android Device",
    ) -> Tuple[bool, Optional[PairingSession], str]:
        """Validate a pairing PIN and issue a random session token on success."""
        locked, wait_sec = self._is_locked_out(client_ip)
        if locked:
            return False, None, f"Too many failed attempts. Try again in {int(wait_sec) + 1}s."

        clean_pin = (submitted_pin or "").strip()
        if not clean_pin.isdigit() or len(clean_pin) != self.pin_length:
            count, remaining = self._record_failure(client_ip)
            if remaining > 0:
                return False, None, f"Invalid PIN format. Locked for {int(remaining) + 1}s."
            left = max(0, self.max_attempts - count)
            return False, None, f"Invalid PIN. {left} attempts remaining."

        if not hmac.compare_digest(clean_pin, self._pin):
            count, remaining = self._record_failure(client_ip)
            if remaining > 0:
                return False, None, f"Incorrect PIN. Locked for {int(remaining) + 1}s."
            left = max(0, self.max_attempts - count)
            return False, None, f"Incorrect PIN. {left} attempts remaining."

        # Success: clear failure counter and create session token
        self._failed_attempts.pop(client_ip, None)
        now = time.monotonic()
        token = secrets.token_urlsafe(32)
        safe_device = (device_name or "Android Device").strip()[:64]
        session = PairingSession(
            token=token,
            device_name=safe_device,
            client_ip=client_ip,
            created_at=now,
            last_seen=now,
        )
        self._sessions[token] = session
        return True, session, "Paired successfully."

    def validate_token(self, token: str) -> Optional[PairingSession]:
        if not token:
            return None
        for stored_token, session in self._sessions.items():
            if hmac.compare_digest(token, stored_token):
                session.last_seen = time.monotonic()
                return session
        return None

    def revoke_token(self, token: str) -> None:
        self._sessions.pop(token, None)
