"""Entry point for Spider Controller PC Receiver (CLI and GUI modes)."""

from __future__ import annotations

import argparse
import asyncio
import logging
import signal
import sys
from pathlib import Path

from config import DEFAULT_CONFIG_PATH, ReceiverConfig
from controller import ControllerManager, probe_backends
from network_utils import get_primary_local_ip, list_local_ipv4_addresses
from pairing import PairingManager
from server import SpiderControllerServer


def setup_logging(verbose: bool = False) -> None:
    level = logging.DEBUG if verbose else logging.INFO
    log_file = Path(__file__).resolve().parent / "receiver.log"
    handlers: list[logging.Handler] = [
        logging.FileHandler(log_file, mode="w", encoding="utf-8")
    ]
    if sys.stdout is not None:
        handlers.append(logging.StreamHandler(sys.stdout))
    logging.basicConfig(
        level=level,
        format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
        datefmt="%H:%M:%S",
        handlers=handlers,
        force=True,
    )


def print_banner(config: ReceiverConfig, pin: str, active_backend: str, warning: str | None) -> None:
    primary_ip = get_primary_local_ip()
    all_ips = list_local_ipv4_addresses()
    prof_name = config.get_active_profile().get("name", config.active_profile)

    print("=" * 62)
    print("  SPIDER CONTROLLER  |  PC RECEIVER")
    print("=" * 62)
    print(f"  Primary Local IP : {primary_ip}")
    print(f"  Port             : {config.port}")
    print(f"  WebSocket URL    : ws://{primary_ip}:{config.port}")
    if len(all_ips) > 1:
        extra = ", ".join(ip for _, ip in all_ips if ip != primary_ip)
        if extra:
            print(f"  Other Local IPs  : {extra}")
    print("-" * 62)
    print(f"  PAIRING PIN      : {pin}")
    print(f"  Input Backend    : {active_backend}")
    print(f"  Game Profile     : {prof_name}")
    print(f"  Target Rate      : {config.target_hz} Hz")
    print(f"  Heartbeat Timeout: {config.heartbeat_timeout_sec:.1f}s")
    print("-" * 62)
    if warning:
        print(f"  NOTICE: {warning}")
        print("-" * 62)
    print("  Press Ctrl+C to stop safely and release all inputs.")
    print("=" * 62)


async def run_cli(config: ReceiverConfig, dry_run: bool) -> int:
    pairing = PairingManager(
        pin_length=config.pin_length,
        max_attempts=config.max_auth_attempts,
        lockout_sec=config.auth_lockout_sec,
    )
    controller = ControllerManager(config, dry_run=dry_run)
    server = SpiderControllerServer(
        config=config,
        controller=controller,
        pairing=pairing,
        on_event=lambda msg: print(f"  >> {msg}"),
    )

    print_banner(config, pairing.current_pin, controller.active_backend_name, controller.last_warning)

    loop = asyncio.get_running_loop()
    for sig in (signal.SIGINT, signal.SIGTERM):
        try:
            loop.add_signal_handler(sig, server.request_stop)
        except NotImplementedError:
            # Windows event loop fallback: KeyboardInterrupt handled below
            pass

    try:
        await server.run_forever()
    except KeyboardInterrupt:
        print("\nShutting down Spider Controller PC Receiver...")
        await server.stop()
    finally:
        controller.close()
    return 0


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        prog="spider-controller-receiver",
        description="Local Wi-Fi WebSocket game controller receiver for Windows.",
    )
    parser.add_argument("--config", type=Path, default=DEFAULT_CONFIG_PATH, help="Path to config.json")
    parser.add_argument("--port", type=int, default=None, help="Override WebSocket port (default: 8765)")
    parser.add_argument("--backend", choices=("keyboard_mouse", "xbox360", "ds4"), default=None, help="Override input backend")
    parser.add_argument("--profile", type=str, default=None, help="Override active game profile key (e.g. miles_morales)")
    parser.add_argument("--hz", type=int, default=None, help="Override target input rate (10-120 Hz)")
    parser.add_argument("--gui", action="store_true", help="Launch the dark-themed desktop GUI")
    parser.add_argument("--dry-run", action="store_true", help="Do not emit real OS keyboard/mouse events")
    parser.add_argument("--check-backends", action="store_true", help="Inspect available input backends and exit")
    parser.add_argument("--save-default-config", action="store_true", help="Write config.json with default settings and exit")
    parser.add_argument("--verbose", action="store_true", help="Enable debug logging")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    setup_logging(args.verbose)

    if args.check_backends:
        print("Input Backend Status:")
        for name, (available, detail) in probe_backends().items():
            status = "READY" if available else "UNAVAILABLE"
            print(f"  - {name}: [{status}] {detail}")
        return 0

    config = ReceiverConfig.load(args.config)
    if args.save_default_config:
        config.save(args.config)
        print(f"Saved configuration to {args.config}")
        return 0

    if args.port is not None:
        config.port = args.port
    if args.backend is not None:
        config.backend = args.backend
    if args.profile is not None:
        config.active_profile = args.profile
    if args.hz is not None:
        config.target_hz = args.hz
    config.validate()

    if args.gui:
        from gui import ReceiverAppGUI
        app = ReceiverAppGUI(config=config, dry_run=args.dry_run)
        app.run()
        return 0

    try:
        return asyncio.run(run_cli(config, dry_run=args.dry_run))
    except KeyboardInterrupt:
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
