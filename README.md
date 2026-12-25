# Spider Controller

Turn your Android smartphone into a low-latency wireless game controller for Windows PC games — built with **Kotlin + Jetpack Compose** on Android and **Python + WebSockets** on Windows.

Designed specifically with **Marvel's Spider-Man: Miles Morales (PC)** in mind, featuring a neon DualSense-style Android UI (**v2.0.0**), large responsive multi-touch analog sticks, continuous analog triggers, multi-profile haptic feedback, a quick **COMBOS** reference panel, **3 interchangeable PC input backends** (`ds4`, `xbox360`, `keyboard_mouse`), PIN-based pairing, and **100% local Wi-Fi / hotspot operation** (no internet, cloud servers, accounts, or paid APIs required after install).

---

## Screenshots

### PC Receiver GUI (`run-gui.bat`)
![Spider Controller PC Receiver GUI](docs/screenshots/pc-receiver-gui.png)

### PC Receiver CLI (`run-cli.bat`)
![Spider Controller PC Receiver CLI](docs/screenshots/pc-receiver-cli.png)

### Android App UI Reference (v2.0.0 Neon DualSense Layout)
> *Note: This image is the UI design reference used to build the interactive Jetpack Compose controller screen (no Android device was connected over ADB during capture).*

![Spider Controller Android UI Design Reference](docs/screenshots/android-controller-design.jpg)

---

## Download (Release v2.0.0)

Grab the ready-to-use files from the **[Releases page](https://github.com/labalasashank/spider-controller/releases/tag/v2.0.0)**:

| File | Platform | Description |
|---|---|---|
| **`Spider-Controller-v2.0.0.apk`** | Android 7.0+ | Installable Android controller app (neon DualSense UI + haptics) |
| **`Spider-Controller-PC-Receiver-v2.0.0.zip`** | Windows 10/11 | PC receiver + `run-gui.bat`, `run-cli.bat`, `run-gui-admin.bat`, and docs |

---

## How to Set Up & Connect (Step by Step)

### Step 1: Connect Both Devices to the Same Network
- Connect your **Windows PC** and **Android phone** to the **same Wi-Fi router**, **OR** turn on your **Android Mobile Hotspot** and connect your PC to it (no mobile data or internet needed after setup).
- On Windows, make sure your Wi-Fi / hotspot is set to **Private network**:
  - **Settings → Network & internet → Wi-Fi → (your network) → Network profile type → Private network**

### Step 2: Allow Port `8765` in Windows Firewall (One-Time)
Run PowerShell **as Administrator** (or click **Allow access** for **Private networks** when the popup appears):

```powershell
New-NetFirewallRule -DisplayName 'SpiderController-8765' -Direction Inbound -Protocol TCP -LocalPort 8765 -Profile Private -Action Allow
```

### Step 3: Start the PC Receiver
1. Make sure **Python 3.10+** is installed on Windows.
2. Extract **`Spider-Controller-PC-Receiver-v2.0.0.zip`** to any folder.
3. Double-click **`run-gui.bat`** (on first run it automatically creates `.venv` and installs `websockets`).
   - *(Tip: Use **`run-gui-admin.bat`** if you're using Keyboard & Mouse mode with a game that runs as Administrator.)*
   - *(Tip: Use **`run-cli.bat`** if you prefer a console window.)*
4. Note the **Local IP** (e.g. `192.168.1.50` or `10.x.x.x`), **Port** (`8765`), and **6-digit Pairing PIN** displayed on screen.

### Step 4: Install the Android App
1. Download **`Spider-Controller-v2.0.0.apk`** on your phone (or copy it over USB).
2. Tap the APK → allow **Install unknown apps** if prompted → tap **Install**.
3. Open **Spider Controller**.

### Step 5: Pair & Play!
1. Enter the **PC Local IP**, **Port** (`8765`), and **6-digit Pairing PIN** shown on the PC Receiver.
2. Tap **CONNECT**.
3. Both the Android app and PC Receiver show **`CONNECTED`** (green Wi-Fi pill with live RTT ms).
4. Launch your game and enjoy!
   - Tap the **COMBOS** button in the center anytime to view Miles Morales combos.
   - Tap the **gear icon** to tune stick sensitivity, deadzones, vibration strength, or button mappings.
   - Tap the green **`CONNECTED`** pill to safely disconnect and release all inputs on the PC.

---

## Choosing a PC Input Backend

Switch backends anytime in the PC Receiver **Input Backend** dropdown:

| Backend | In-Game Prompts | Driver Needed? | Notes |
|---|---|---|---|
| **`keyboard_mouse`** | Keyboard keys (`WASD`, `Space`, `F`, `C`) | **No** (built-in) | Works everywhere out of the box via Windows `SendInput` scan codes. Use `run-gui-admin.bat` if the game runs as Admin. |
| **`xbox360`** | Xbox (`A/B/X/Y`, `LB/RB`, `LT/RT`) | Optional (`vgamepad` + ViGEmBus) | Real virtual Xbox 360 gamepad (`XInput`) with continuous triggers. |
| **`ds4`** | PlayStation (`△ ○ ✕ □`, `L1/R1`, `L2/R2`, Touchpad) | Optional (`vgamepad` + ViGEmBus) | Real virtual DualShock 4 gamepad — matches the app's exact symbols inside *Miles Morales*! |

> **Important ViGEmBus Notice:** `vgamepad` depends on the **ViGEmBus** kernel driver, which is **discontinued/archived** upstream. Spider Controller **never** installs drivers silently. If `vgamepad` or ViGEmBus isn't available, the receiver automatically falls back to `keyboard_mouse`. See [PC_SETUP.md](docs/PC_SETUP.md) for manual details.

---

## Architecture

```
spider-controller/
├── android-app/                   # Kotlin + Jetpack Compose Android controller (v2.0.0)
│   ├── app/src/main/java/com/spidercontroller/app/
│   │   ├── MainActivity.kt        # Landscape immersive mode, wake lock, haptic fallback
│   │   ├── model/                 # Protocol schema & Miles Morales profile + combos
│   │   ├── net/                   # OkHttp WebSocket client (off-UI-thread, 60 Hz)
│   │   ├── state/                 # ViewModel, multi-touch aggregation, SharedPreferences
│   │   └── ui/                    # Neon emblem, analog sticks, triggers, D-pad, screens
│   └── build.gradle.kts
├── pc-receiver/                   # Python WebSocket receiver for Windows 10/11
│   ├── main.py                    # CLI & GUI entry point
│   ├── gui.py                     # Dark-themed Tkinter control panel + Live Input Monitor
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

---

## Security & Reliability

- **No hardcoded PINs**: generates a fresh random 6-digit PIN every startup.
- **Brute-force protection**: locks out an IP after 5 consecutive failed PIN attempts.
- **Local-only enforcement**: rejects non-private/public source IPs by default.
- **Heartbeat watchdog**: if Wi-Fi drops or the phone stops responding for 2.0s, every held key, mouse button, and joystick is automatically released.
- **No silent driver installs**: Keyboard & Mouse works out of the box using native Windows `SendInput` with hardware scan codes.

## Documentation

- [Installation Guide](docs/INSTALLATION.md)
- [PC Receiver Setup, Firewall & Miles Morales Bindings](docs/PC_SETUP.md)
- [Android APK Build Guide](docs/ANDROID_BUILD.md)
- [Troubleshooting](docs/TROUBLESHOOTING.md)
