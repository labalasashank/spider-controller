# Spider Controller

Turn your Android smartphone into a low-latency wireless game controller for Windows PC games — built with **Kotlin + Jetpack Compose** on Android and **Python + WebSockets** on Windows.

Designed specifically with **Marvel's Spider-Man: Miles Morales (PC)** in mind, featuring a neon DualSense-style Android UI (**v2.0.0**), large responsive multi-touch analog sticks, continuous analog triggers, multi-profile haptic feedback, a quick **COMBOS** reference panel, **3 interchangeable PC input backends** (`ds4`, `xbox360`, `keyboard_mouse`), PIN-based pairing, and **100% local Wi-Fi / hotspot operation** (no internet, cloud servers, accounts, or paid APIs required after install).

## Architecture

```
SpiderMan-Controller/
├── android-app/                   # Kotlin + Jetpack Compose Android controller
│   ├── app/src/main/java/com/spidercontroller/app/
│   │   ├── MainActivity.kt        # Landscape immersive mode, wake lock, notifications
│   │   ├── model/                 # Protocol schema & Miles Morales profile
│   │   ├── net/                   # OkHttp WebSocket client (off-UI-thread, 60 Hz)
│   │   ├── state/                 # ViewModel, multi-touch aggregation, SharedPreferences
│   │   └── ui/                    # Original emblem, analog sticks, triggers, D-pad, screens
│   └── build.gradle.kts
├── pc-receiver/                   # Python WebSocket receiver for Windows 10/11
│   ├── main.py                    # CLI & GUI entry point
│   ├── gui.py                     # Dark-themed Tkinter desktop control panel
│   ├── server.py                  # Asyncio WebSocket server + heartbeat watchdog
│   ├── pairing.py                 # CSPRNG PIN, constant-time verify, session tokens
│   ├── protocol.py                # Strict JSON message parsing & bounds clamping
│   ├── controller.py              # Backend manager & interchangeable backend factory
│   ├── keyboard_mouse.py          # Backend A: Native Windows SendInput (scan codes)
│   ├── xbox_backend.py            # Backend B: Optional vgamepad / ViGEmBus Xbox 360
│   ├── ds4_backend.py             # Backend C: Optional vgamepad / ViGEmBus DualShock 4
│   ├── config.py                  # Persistent JSON config & Miles Morales bindings
│   ├── network_utils.py           # Local IPv4 detection (Wi-Fi / hotspot)
│   ├── run-cli.bat / run-gui.bat  # One-click Windows launchers
│   ├── run-gui-admin.bat          # Elevated launcher for RUNASADMIN games (KBM mode)
│   └── tests/test_receiver.py     # Automated pytest suite
└── docs/
    ├── INSTALLATION.md
    ├── PC_SETUP.md
    ├── ANDROID_BUILD.md
    └── TROUBLESHOOTING.md
```

## Quick Start

1. **Start the PC Receiver** (Windows):
   - Double-click `pc-receiver\run-gui.bat` (or run `pc-receiver\run-cli.bat`).
   - Note the **Local IP**, **Port** (`8765`), and **6-digit Pairing PIN**.
2. **Allow port 8765 on Windows Firewall** (Private network only): see [PC_SETUP.md](docs/PC_SETUP.md).
3. **Install the Android APK** on your phone (see [INSTALLATION.md](docs/INSTALLATION.md) and [ANDROID_BUILD.md](docs/ANDROID_BUILD.md)).
4. Connect both devices to the same **Wi-Fi network** or **Android mobile hotspot**.
5. Enter the IP, Port, and PIN in the Android app and tap **CONNECT**.

## Security & Reliability

- **No hardcoded PINs**: generates a fresh random 6-digit PIN every startup.
- **Brute-force protection**: locks out an IP after 5 consecutive failed PIN attempts.
- **Local-only enforcement**: rejects non-private/public source IPs by default.
- **Heartbeat watchdog**: if Wi-Fi drops or the phone stops responding for 2.0s, every held key, mouse button, and joystick is automatically released.
- **No silent driver installs**: Keyboard & Mouse works out of the box using native Windows `SendInput` with hardware scan codes. Virtual **DualShock 4 (`ds4`)** and **Xbox 360 (`xbox360`)** modes are optional and warn clearly that ViGEmBus is discontinued.

## Documentation

- [Installation Guide](docs/INSTALLATION.md)
- [PC Receiver Setup, Firewall & Miles Morales Bindings](docs/PC_SETUP.md)
- [Android APK Build Guide](docs/ANDROID_BUILD.md)
- [Troubleshooting](docs/TROUBLESHOOTING.md)
