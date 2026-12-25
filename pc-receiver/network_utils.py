"""Local network interface discovery utilities (zero external calls)."""

from __future__ import annotations

import ipaddress
import logging
import socket
from typing import List, Tuple

logger = logging.getLogger(__name__)


def _is_usable_local_ipv4(ip: str) -> bool:
    try:
        addr = ipaddress.IPv4Address(ip)
    except ValueError:
        return False
    if addr.is_loopback or addr.is_link_local or addr.is_multicast or addr.is_unspecified:
        return False
    return addr.is_private


def get_primary_local_ip() -> str:
    """Detect the PC's primary local IPv4 address without sending network traffic.

    Uses a UDP socket connect() against a documentation/private address so the OS
    routing table chooses the active LAN/Wi-Fi interface without transmitting packets
    or requiring internet access.
    """
    candidates: List[str] = []

    for target in ("192.168.1.1", "10.0.0.1", "192.168.43.1", "8.8.8.8"):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            sock.settimeout(0.1)
            sock.connect((target, 80))
            ip = sock.getsockname()[0]
            if _is_usable_local_ipv4(ip) and ip not in candidates:
                candidates.append(ip)
        except OSError:
            pass
        finally:
            sock.close()

    if candidates:
        return candidates[0]

    # Fallback: enumerate hostname addresses
    all_ips = list_local_ipv4_addresses()
    if all_ips:
        return all_ips[0][1]

    return "127.0.0.1"


def list_local_ipv4_addresses() -> List[Tuple[str, str]]:
    """Return a deduplicated list of (label, ipv4) tuples for local private interfaces."""
    results: List[Tuple[str, str]] = []
    seen = set()

    try:
        hostname = socket.gethostname()
        for info in socket.getaddrinfo(hostname, None, socket.AF_INET):
            ip = info[4][0]
            if _is_usable_local_ipv4(ip) and ip not in seen:
                seen.add(ip)
                results.append(("LAN/Wi-Fi", ip))
    except OSError as exc:
        logger.debug("Hostname IP enumeration failed: %s", exc)

    # Sort typical home Wi-Fi / hotspot subnets first (192.168.x.x, then 10.x.x.x, then 172.16-31.x.x)
    def _rank(item: Tuple[str, str]) -> int:
        ip = item[1]
        if ip.startswith("192.168."):
            return 0
        if ip.startswith("10."):
            return 1
        return 2

    results.sort(key=_rank)
    return results
