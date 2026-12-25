# PC Receiver Setup & Game Configuration

## Starting & CLI Options

```powershell
cd d:\SpiderMan-Controller\pc-receiver
.\.venv\Scripts\python.exe main.py --help
```

Useful flags:
- `--gui` — Launch the dark-themed Tkinter desktop control panel.
- `--port 8765` — Override WebSocket port (default `8765`).
- `--backend keyboard_mouse|xbox360` — Choose input backend.
- `--profile miles_morales|standard_pc` — Choose active binding profile.
- `--hz 60` — Target camera tick / input rate (10–120 Hz).
- `--dry-run` — Test connections without emitting real OS keyboard/mouse events.
- `--check-backends` — Inspect backend readiness without starting the server.
- `--save-default-config` — Generate/reset `config.json`.

## Windows Firewall Setup (Required for Wi-Fi / Hotspot)

To allow your Android phone to reach the PC receiver on your **Private** home Wi-Fi network without opening anything to the public internet, run PowerShell **as Administrator**:

```powershell
New-NetFirewallRule `
  -DisplayName "Spider Controller PC Receiver (LAN TCP 8765)" `
  -Direction Inbound `
  -Protocol TCP `
  -LocalPort 8765 `
  -Profile Private `
  -Action Allow
```

If you changed the port in `config.json`, replace `8765` with your custom port.

To remove the rule later:

```powershell
Remove-NetFirewallRule -DisplayName "Spider Controller PC Receiver (LAN TCP 8765)"
```

## Input Backends

### Backend A: Keyboard & Mouse (Default — Recommended)
- Uses native Windows `SendInput` with **hardware scan codes** (`KEYEVENTF_SCANCODE`) so DirectX/DirectInput games like *Marvel's Spider-Man: Miles Morales* detect inputs reliably.
- Uses relative mouse motion (`MOUSEEVENTF_MOVE`) with a sub-pixel fractional accumulator for smooth camera look from the right analog stick.
- Requires **no third-party drivers**.

### Backend B: Virtual Xbox 360 Controller (Optional)
> **WARNING:** `vgamepad` depends on the **ViGEmBus** kernel driver, which has been **discontinued/archived** upstream. Spider Controller **never** downloads or installs drivers automatically.

If you want to use Backend B:
1. Verify whether ViGEmBus is installed and running:
   ```powershell
   .\.venv\Scripts\python.exe main.py --check-backends
   ```
   (On this system during setup, the `ViGEmBus` service was found installed but `STOPPED`, and `vgamepad` was not installed.)
2. Install `vgamepad` manually in the virtual environment:
   ```powershell
   .\.venv\Scripts\python.exe -m pip install vgamepad
   ```
3. Ensure ViGEmBus is started manually (or installed from a trusted source you review yourself), then run with `--backend xbox360` or switch in the GUI.
4. If either `vgamepad` or ViGEmBus is unavailable, the receiver automatically falls back to `keyboard_mouse`.

## Marvel's Spider-Man: Miles Morales Profile

Default bindings stored in `pc-receiver/config.json` (verify against your in-game **Settings → Controls → Mouse & Keyboard** and edit freely):

| Controller Input | Miles Morales Action | Default PC Binding |
|---|---|---|
| Left Stick | Character Movement | `W` / `A` / `S` / `D` |
| Right Stick | Camera Look | Relative Mouse |
| `A` | Jump / Web-Zip off perch | `space` |
| `B` | Dodge / Roll | `ctrl` |
| `X` | Melee Attack | `mouse_left` |
| `Y` | Interact / Web Strike | `e` |
| `LB` | Aim / Gadget Wheel | `q` |
| `RB` | Finisher / Gadget Trigger | `f` |
| `LT` (analog) | Aim / Web-Shoot | `mouse_right` (threshold `0.35`) |
| `RT` (analog) | Web-Swing / Sprint | `shift` (threshold `0.35`) |
| `L3` | Venom / Camouflage | `v` |
| `R3` | Scan / Objective | `tab` |
| `START` | Pause Menu | `esc` |
| `SELECT` | Map / Missions | `m` |
| D-Pad | Up / Down / Left / Right | Arrow keys |

You can edit any binding in `pc-receiver/config.json` and restart the receiver.
Supported binding names: `a`–`z`, `0`–`9`, `space`, `shift`/`lshift`/`rshift`, `ctrl`/`lctrl`/`rctrl`, `alt`/`lalt`/`ralt`, `tab`, `esc`, `enter`, `backspace`, `up`/`down`/`left`/`right`, `f1`–`f12`, `mouse_left`, `mouse_right`, `mouse_middle`.

## Running the Automated Tests

```powershell
cd d:\SpiderMan-Controller\pc-receiver
.\.venv\Scripts\python.exe -m pytest -v
```
