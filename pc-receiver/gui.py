"""Dark-themed Tkinter desktop control panel for Spider Controller PC Receiver.

Uses only the Python standard library (zero extra GUI dependencies).
Displays local IPv4, port, pairing PIN, backend selector, live connection status,
input packet rate, active profile, and a scrollable event log.
"""

from __future__ import annotations

import asyncio
import logging
import queue
import threading
import tkinter as tk
from tkinter import ttk, messagebox
from typing import Optional

from config import BUILTIN_PROFILES, ReceiverConfig
from controller import ControllerManager, probe_backends
from network_utils import get_primary_local_ip, list_local_ipv4_addresses
from pairing import PairingManager
from server import ServerSnapshot, SpiderControllerServer
from xbox_backend import VIGEMBUS_WARNING

BG_DARK = "#101218"
BG_CARD = "#171B24"
BG_INPUT = "#0E1015"
FG_TEXT = "#F1F5F9"
FG_MUTED = "#94A3B8"
ACCENT_RED = "#E11D48"
ACCENT_BLUE = "#3B82F6"
STATUS_GREEN = "#22C55E"
STATUS_AMBER = "#F59E0B"


class ReceiverAppGUI:
    def __init__(self, config: ReceiverConfig, dry_run: bool = False) -> None:
        self.config = config
        self.dry_run = dry_run
        self.pairing = PairingManager(
            pin_length=config.pin_length,
            max_attempts=config.max_auth_attempts,
            lockout_sec=config.auth_lockout_sec,
        )
        self.controller = ControllerManager(config, dry_run=dry_run)
        self.server: Optional[SpiderControllerServer] = None
        self._server_thread: Optional[threading.Thread] = None
        self._ui_queue: "queue.Queue[tuple[str, object]]" = queue.Queue()

        self.root = tk.Tk()
        self.root.title("Spider Controller — PC Receiver")
        self.root.geometry("780x640")
        self.root.minsize(700, 560)
        self.root.configure(bg=BG_DARK)
        self.root.protocol("WM_DELETE_WINDOW", self._on_close)

        self._build_ui()
        self._install_log_handler()
        self._refresh_network_info()
        if self.controller.last_warning:
            self._append_log(f"WARNING: {self.controller.last_warning}")
        self._start_server()
        self.root.after(100, self._drain_queue)

    def _install_log_handler(self) -> None:
        ui_queue = self._ui_queue

        class _GuiWarningHandler(logging.Handler):
            def emit(self, record: logging.LogRecord) -> None:
                if record.levelno >= logging.WARNING:
                    ui_queue.put(("log", f"[{record.levelname}] {record.getMessage()}"))

        handler = _GuiWarningHandler()
        logging.getLogger("keyboard_mouse").addHandler(handler)
        logging.getLogger("xbox_backend").addHandler(handler)
        logging.getLogger("server").addHandler(handler)

    def _build_ui(self) -> None:
        style = ttk.Style()
        style.theme_use("clam")
        style.configure("TCombobox", fieldbackground=BG_INPUT, background=BG_CARD, foreground=FG_TEXT)

        # Header
        header = tk.Frame(self.root, bg=BG_DARK, padx=20, pady=14)
        header.pack(fill=tk.X)

        title = tk.Label(
            header,
            text="SPIDER CONTROLLER",
            font=("Segoe UI", 18, "bold"),
            fg=FG_TEXT,
            bg=BG_DARK,
        )
        title.pack(side=tk.LEFT)

        subtitle = tk.Label(
            header,
            text="  PC RECEIVER",
            font=("Segoe UI", 11, "bold"),
            fg=ACCENT_RED,
            bg=BG_DARK,
        )
        subtitle.pack(side=tk.LEFT, pady=(4, 0))

        self.status_badge = tk.Label(
            header,
            text="STARTING...",
            font=("Segoe UI", 10, "bold"),
            fg=BG_DARK,
            bg=STATUS_AMBER,
            padx=12,
            pady=4,
        )
        self.status_badge.pack(side=tk.RIGHT)

        # Connection Info Card
        conn_card = tk.Frame(self.root, bg=BG_CARD, padx=18, pady=14, highlightthickness=1, highlightbackground="#262C3A")
        conn_card.pack(fill=tk.X, padx=20, pady=(0, 12))

        left_col = tk.Frame(conn_card, bg=BG_CARD)
        left_col.pack(side=tk.LEFT, fill=tk.BOTH, expand=True)

        tk.Label(left_col, text="LOCAL WI-FI ADDRESS (ENTER IN ANDROID APP)", font=("Segoe UI", 8, "bold"), fg=FG_MUTED, bg=BG_CARD).pack(anchor="w")
        self.ip_label = tk.Label(left_col, text="Detecting...", font=("Consolas", 18, "bold"), fg=ACCENT_BLUE, bg=BG_CARD)
        self.ip_label.pack(anchor="w", pady=(2, 4))

        self.alt_ips_label = tk.Label(left_col, text="", font=("Consolas", 9), fg=FG_MUTED, bg=BG_CARD)
        self.alt_ips_label.pack(anchor="w")

        pin_col = tk.Frame(conn_card, bg=BG_INPUT, padx=20, pady=10, highlightthickness=1, highlightbackground=ACCENT_RED)
        pin_col.pack(side=tk.RIGHT, padx=(16, 0))

        tk.Label(pin_col, text="PAIRING PIN", font=("Segoe UI", 8, "bold"), fg=FG_MUTED, bg=BG_INPUT).pack()
        self.pin_label = tk.Label(
            pin_col,
            text=self.pairing.current_pin,
            font=("Consolas", 24, "bold"),
            fg=FG_TEXT,
            bg=BG_INPUT,
        )
        self.pin_label.pack(pady=(2, 6))
        tk.Button(
            pin_col,
            text="New PIN",
            command=self._rotate_pin,
            bg=BG_CARD,
            fg=FG_TEXT,
            activebackground=ACCENT_RED,
            activeforeground=FG_TEXT,
            relief=tk.FLAT,
            padx=10,
            pady=3,
            cursor="hand2",
        ).pack()

        # Controls Row
        ctrl_card = tk.Frame(self.root, bg=BG_CARD, padx=18, pady=12, highlightthickness=1, highlightbackground="#262C3A")
        ctrl_card.pack(fill=tk.X, padx=20, pady=(0, 12))

        tk.Label(ctrl_card, text="Input Backend:", font=("Segoe UI", 9, "bold"), fg=FG_MUTED, bg=BG_CARD).grid(row=0, column=0, sticky="w", padx=(0, 8))
        self.backend_var = tk.StringVar(value=self.controller.active_backend_name)
        backend_box = ttk.Combobox(
            ctrl_card,
            textvariable=self.backend_var,
            values=("ds4", "xbox360", "keyboard_mouse"),
            state="readonly",
            width=18,
        )
        backend_box.grid(row=0, column=1, sticky="w", padx=(0, 20))
        backend_box.bind("<<ComboboxSelected>>", self._on_backend_change)

        tk.Label(ctrl_card, text="Game Profile:", font=("Segoe UI", 9, "bold"), fg=FG_MUTED, bg=BG_CARD).grid(row=0, column=2, sticky="w", padx=(0, 8))
        self.profile_var = tk.StringVar(value=self.config.active_profile)
        profile_box = ttk.Combobox(
            ctrl_card,
            textvariable=self.profile_var,
            values=list(self.config.profiles.keys()),
            state="readonly",
            width=18,
        )
        profile_box.grid(row=0, column=3, sticky="w", padx=(0, 16))
        profile_box.bind("<<ComboboxSelected>>", self._on_profile_change)

        tk.Button(
            ctrl_card,
            text="Refresh IP",
            command=self._refresh_network_info,
            bg="#262C3A",
            fg=FG_TEXT,
            relief=tk.FLAT,
            padx=10,
            pady=4,
            cursor="hand2",
        ).grid(row=0, column=4, sticky="e")

        # Telemetry Row
        telem = tk.Frame(self.root, bg=BG_DARK, padx=20)
        telem.pack(fill=tk.X, pady=(0, 10))

        self.device_label = tk.Label(telem, text="Device: Waiting for connection", font=("Segoe UI", 9), fg=FG_MUTED, bg=BG_DARK)
        self.device_label.pack(side=tk.LEFT)

        self.rate_label = tk.Label(telem, text="Rate: 0.0 Hz  |  Packets: 0", font=("Consolas", 9), fg=FG_MUTED, bg=BG_DARK)
        self.rate_label.pack(side=tk.RIGHT)

        # Live Input Diagnostics Card
        diag_card = tk.Frame(self.root, bg=BG_CARD, padx=16, pady=10, highlightthickness=1, highlightbackground="#262C3A")
        diag_card.pack(fill=tk.X, padx=20, pady=(0, 12))

        diag_top = tk.Frame(diag_card, bg=BG_CARD)
        diag_top.pack(fill=tk.X)
        tk.Label(diag_top, text="LIVE INPUT MONITOR", font=("Segoe UI", 8, "bold"), fg=FG_MUTED, bg=BG_CARD).pack(side=tk.LEFT)
        self.send_status_label = tk.Label(
            diag_top,
            text="SendInput: OK 0 | FAIL 0",
            font=("Consolas", 9, "bold"),
            fg=FG_MUTED,
            bg=BG_CARD,
        )
        self.send_status_label.pack(side=tk.RIGHT)

        diag_mid = tk.Frame(diag_card, bg=BG_CARD)
        diag_mid.pack(fill=tk.X, pady=(6, 4))
        self.sticks_label = tk.Label(
            diag_mid,
            text="L-Stick: ( 0.00,  0.00)   R-Stick: ( 0.00,  0.00)   LT: 0.00   RT: 0.00",
            font=("Consolas", 9),
            fg=ACCENT_BLUE,
            bg=BG_CARD,
        )
        self.sticks_label.pack(side=tk.LEFT)

        tk.Button(
            diag_mid,
            text="Test Mouse",
            command=self._test_mouse_move,
            bg="#262C3A",
            fg=FG_TEXT,
            relief=tk.FLAT,
            padx=10,
            pady=2,
            cursor="hand2",
        ).pack(side=tk.RIGHT)

        self.held_label = tk.Label(
            diag_card,
            text="Held PC keys/buttons: (none)",
            font=("Consolas", 9),
            fg=FG_TEXT,
            bg=BG_CARD,
            anchor="w",
        )
        self.held_label.pack(fill=tk.X)

        # Log panel
        log_frame = tk.Frame(self.root, bg=BG_CARD, padx=10, pady=10, highlightthickness=1, highlightbackground="#262C3A")
        log_frame.pack(fill=tk.BOTH, expand=True, padx=20, pady=(0, 14))

        tk.Label(log_frame, text="EVENT LOG", font=("Segoe UI", 8, "bold"), fg=FG_MUTED, bg=BG_CARD).pack(anchor="w", pady=(0, 6))
        self.log_text = tk.Text(
            log_frame,
            bg=BG_INPUT,
            fg=FG_TEXT,
            font=("Consolas", 9),
            relief=tk.FLAT,
            wrap=tk.WORD,
            state=tk.DISABLED,
        )
        self.log_text.pack(fill=tk.BOTH, expand=True)

        # Footer note
        mode_note = "DRY-RUN MODE (no OS inputs sent)" if self.dry_run else "Live input mode — Press Esc or close window to release all keys."
        tk.Label(self.root, text=mode_note, font=("Segoe UI", 8), fg=FG_MUTED, bg=BG_DARK).pack(pady=(0, 10))

    def _refresh_network_info(self) -> None:
        primary = get_primary_local_ip()
        self.ip_label.config(text=f"{primary}:{self.config.port}")
        others = [ip for _, ip in list_local_ipv4_addresses() if ip != primary]
        if others:
            self.alt_ips_label.config(text="Other local IPs: " + ", ".join(others))
        else:
            self.alt_ips_label.config(text="Connect phone and PC to the same Wi-Fi or hotspot.")

    def _rotate_pin(self) -> None:
        new_pin = self.pairing.rotate_pin(revoke_sessions=False)
        self.pin_label.config(text=new_pin)
        self._append_log("Generated a new pairing PIN.")

    def _on_backend_change(self, _event: object) -> None:
        chosen = self.backend_var.get()
        if chosen in ("xbox360", "ds4"):
            availability = probe_backends()[chosen]
            if not availability[0]:
                messagebox.showwarning(f"{chosen.upper()} Backend Unavailable", f"{availability[1]}")
                self.backend_var.set("keyboard_mouse")
                return
            messagebox.showinfo("ViGEmBus Notice", VIGEMBUS_WARNING)

        active, warning = self.controller.switch_backend(chosen)
        self.backend_var.set(active)
        self.config.backend = active
        self.config.save()
        if warning:
            self._append_log(f"WARNING: {warning}")
        else:
            self._append_log(f"Switched input backend to: {active}")

    def _on_profile_change(self, _event: object) -> None:
        chosen = self.profile_var.get()
        self.config.active_profile = chosen
        self.config.save()
        prof_name = self.config.get_active_profile().get("name", chosen)
        self._append_log(f"Active profile set to: {prof_name}")

    def _append_log(self, msg: str) -> None:
        self.log_text.config(state=tk.NORMAL)
        self.log_text.insert(tk.END, f"{msg}\n")
        self.log_text.see(tk.END)
        self.log_text.config(state=tk.DISABLED)

    def _start_server(self) -> None:
        self.server = SpiderControllerServer(
            config=self.config,
            controller=self.controller,
            pairing=self.pairing,
            on_status=lambda snap: self._ui_queue.put(("status", snap)),
            on_event=lambda text: self._ui_queue.put(("log", text)),
        )

        def _runner() -> None:
            try:
                assert self.server is not None
                asyncio.run(self.server.run_forever())
            except Exception as exc:
                self._ui_queue.put(("log", f"FATAL server error: {exc}"))

        self._server_thread = threading.Thread(target=_runner, daemon=True)
        self._server_thread.start()

    def _test_mouse_move(self) -> None:
        from protocol import ControllerState
        import time

        def _nudge() -> None:
            try:
                st_right = ControllerState.neutral()
                st_right.right_stick.x = 0.85
                self.controller.apply_state(st_right)
                for _ in range(12):
                    self.controller.tick_camera(1.0 / 60.0)
                    time.sleep(0.016)
                st_left = ControllerState.neutral()
                st_left.right_stick.x = -0.85
                self.controller.apply_state(st_left)
                for _ in range(12):
                    self.controller.tick_camera(1.0 / 60.0)
                    time.sleep(0.016)
                self.controller.reset()
                diag = self.controller.diagnostics()
                if diag["send_fail"] > 0:
                    self._ui_queue.put(("log", f"TEST FAILED: SendInput returned error {diag['last_send_error']} (5 = ACCESS_DENIED; run receiver as Administrator)."))
                else:
                    self._ui_queue.put(("log", f"TEST OK: Sent mouse nudge (SendInput OK={diag['send_ok']})."))
            except Exception as exc:
                self._ui_queue.put(("log", f"TEST ERROR: {exc}"))

        threading.Thread(target=_nudge, daemon=True).start()

    def _drain_queue(self) -> None:
        try:
            while True:
                kind, payload = self._ui_queue.get_nowait()
                if kind == "log":
                    self._append_log(str(payload))
                elif kind == "status" and isinstance(payload, ServerSnapshot):
                    if payload.connected:
                        self.status_badge.config(text="CONNECTED", bg=STATUS_GREEN, fg=BG_DARK)
                        self.device_label.config(text=f"Device: {payload.device_name} ({payload.client_ip})")
                    elif payload.running:
                        self.status_badge.config(text="WAITING FOR PHONE", bg=ACCENT_BLUE, fg=FG_TEXT)
                        self.device_label.config(text="Device: Waiting for connection")
                    else:
                        self.status_badge.config(text="STOPPED", bg=ACCENT_RED, fg=FG_TEXT)
                    self.rate_label.config(
                        text=f"Rate: {payload.packets_per_sec:.1f} Hz  |  Packets: {payload.total_packets}  |  Invalid: {payload.invalid_packets}"
                    )
                    lx, ly = payload.left_stick
                    rx, ry = payload.right_stick
                    self.sticks_label.config(
                        text=f"L-Stick: ({lx:+.2f}, {ly:+.2f})   R-Stick: ({rx:+.2f}, {ry:+.2f})   LT: {payload.lt:.2f}   RT: {payload.rt:.2f}"
                    )
                    held_txt = ", ".join(payload.held_inputs) if payload.held_inputs else "(none)"
                    self.held_label.config(text=f"Held PC keys/buttons: {held_txt}")
                    if payload.send_fail > 0:
                        self.send_status_label.config(
                            text=f"SendInput: OK {payload.send_ok} | FAIL {payload.send_fail} (err={payload.last_send_error})",
                            fg=ACCENT_RED,
                        )
                    else:
                        self.send_status_label.config(
                            text=f"SendInput: OK {payload.send_ok} | FAIL 0",
                            fg=STATUS_GREEN if payload.send_ok > 0 else FG_MUTED,
                        )
        except queue.Empty:
            pass
        self.root.after(100, self._drain_queue)

    def _on_close(self) -> None:
        if self.server is not None:
            self.server.request_stop()
        self.controller.close()
        if self._server_thread is not None:
            self._server_thread.join(timeout=2.0)
        self.root.destroy()

    def run(self) -> None:
        self.root.mainloop()
