# Troubleshooting

## Phone Cannot Connect to PC Receiver

1. **Check Wi-Fi network**: Phone and PC must be on the **same subnet** (same router Wi-Fi, or PC connected directly to the phone's Android mobile hotspot). Guest Wi-Fi networks often block device-to-device traffic ("AP Isolation").
2. **Verify IP address**: If you switch from home Wi-Fi to a mobile hotspot, your PC's IP changes! Click **Refresh IP** in the PC GUI or restart `main.py` and enter the new IPv4 address.
3. **Windows Firewall**: Confirm port `8765` (TCP) is allowed on your **Private** network profile (see `docs/PC_SETUP.md`). Also confirm Windows classifies your Wi-Fi/hotspot network as **Private**, not Public.
4. **Test locally first**: Verify the PC receiver starts cleanly with `--dry-run`.

## "Pairing Rejected" / "Incorrect PIN"

- Check the current 6-digit PIN displayed in the PC receiver (it regenerates on every restart).
- After **5 failed attempts** from the same IP, pairing locks out for **30 seconds** as brute-force protection. Wait 30s or click **New PIN** after the cooldown.

## Controls Not Responding Inside Miles Morales

- Make sure the **game window is focused** (click inside the game once).
- If the game runs **as Administrator**, Windows blocks lower-privilege `SendInput` events. Run the PC receiver terminal/GUI with matching elevation.
- Double-check your in-game **Mouse & Keyboard** bindings match `pc-receiver/config.json`.
- For **Xbox 360 mode**, verify `--check-backends` reports `[READY]` for `xbox360`.

## Camera Movement Too Fast / Slow / Jittery

- Adjust **Right Stick (Camera) Sensitivity** in the Android app Settings, or edit `mouse_sensitivity` and `mouse_accel_exponent` in `pc-receiver/config.json`.
- Increase `right_deadzone` slightly (e.g. `0.12`) if the camera drifts slightly when your thumb is resting near center.

## Stuck Key After Disconnect

- Spider Controller automatically releases every held key and mouse button when the socket closes, when you tap **Disconnect**, or after **2.0s** without heartbeats.
- If Windows still appears to hold a key due to an OS crash, tap the physical key once (e.g. `Shift`, `Ctrl`, or `W`).

## Using an Android Mobile Hotspot (No Router / No Internet)

1. Turn on **Mobile Hotspot** on your Android phone (mobile data can be OFF).
2. Connect your Windows PC to the phone's hotspot Wi-Fi.
3. Start the PC receiver — it will detect the hotspot LAN IP (usually `192.168.43.x` or `192.168.137.x` or `10.x.x.x`).
4. Enter that IP, port `8765`, and the PIN in the Android app.
5. Note: Some Android phones disable the hotspot automatically if no internet is present — keep the hotspot open in Settings if needed.
