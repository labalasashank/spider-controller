# Installation Guide

## Prerequisites

- **Windows 10 / 11 PC** with Python 3.10+ (tested on Python 3.14.6).
- **Android smartphone** running Android 7.0 (API 24) or newer.
- Both devices on the **same local Wi-Fi network** or connected via your **Android phone's mobile hotspot** (no internet access required).

## 1. Set Up the PC Receiver

Open PowerShell in `pc-receiver\`:

```powershell
cd d:\SpiderMan-Controller\pc-receiver
py -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

Start the receiver:

```powershell
# Desktop dark-themed GUI:
.\.venv\Scripts\python.exe main.py --gui

# Or console CLI mode:
.\.venv\Scripts\python.exe main.py
```

Or simply double-click `pc-receiver\run-gui.bat` or `pc-receiver\run-cli.bat`.

## 2. Install the Android APK

Expected APK location after building:

```
android-app/app/build/outputs/apk/debug/app-debug.apk
```

### Option A: Install via ADB (USB)

1. Enable **Developer Options** and **USB Debugging** on your Android phone.
2. Connect the phone to your PC via USB and confirm the debugging prompt.
3. Run:

```powershell
adb install -r "d:\SpiderMan-Controller\android-app\app\build\outputs\apk\debug\app-debug.apk"
```

### Option B: Copy & Install Manually

1. Copy `app-debug.apk` to your phone (USB file transfer, LocalSend, etc.).
2. Open the APK on your phone and allow **Install unknown apps** for your file manager.
3. Launch **Spider Controller**.

## 3. Pair and Play

1. Launch **Spider Controller PC Receiver** on Windows.
2. Note the displayed **Local IP** (e.g. `192.168.55.104`), **Port** (`8765`), and **6-digit Pairing PIN**.
3. Open **Spider Controller** on your Android phone.
4. Enter the IP, port, and PIN, then tap **CONNECT**.
5. Both screens display **CONNECTED**. Launch your game and play!
