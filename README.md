# NovaRestrain

Turn your Android phone into a low-latency **Xbox 360** or **PS5 DualSense** controller for PC games over **Wi-Fi** or **USB**, with zero IP address or port setup.

## Features

- **Two Switchable Layouts**: Asymmetric Xbox 360 (`A/B/X/Y`, `LT/RT`, `LB/RB`) and symmetric DualSense (`Cross/Circle/Square/Triangle`, `L2/R2`, `L1/R1`) with live layout switching and tactile haptic feedback.
- **Simultaneous Multi-Touch**: Independent pointer-ID tracking for both analog thumbsticks, 8-way directional/diagonal D-Pad, face buttons, shoulders, triggers, and stick clicks (`L3`/`R3`).
- **Zero-Config Connection**: Automatic PC discovery over your local Wi-Fi network or USB Tethering—just tap your PC's name to connect.
- **60Hz Binary UDP Stream**: Compact 16-byte little-endian packets for minimal input lag.
- **Windows Desktop App & Linux Support**: Native Windows tray app (`NovaRestrain-PC.exe`) using ViGEmBus with a live input visualizer, plus Linux `uinput` support via `evdev`.

---

## Project Layout

```text
novarestrain/
├── android-app/           # Kotlin + Jetpack Compose Android controller (API 29+)
├── pc-server/             # Python UDP receiver, ViGEmBus/uinput backends, Windows GUI
├── releases/              # Ready-to-run binaries (NovaRestrain-PC.exe & NovaRestrain-v1.apk)
├── .gitignore
├── LICENSE
└── README.md
```

---

## Quick Install (Using Prebuilt `.exe` and `.apk`)

Download the latest `NovaRestrain-PC.exe` and `NovaRestrain-v1.apk` from [GitHub Releases](https://github.com/Sansuuu/novarestrain/releases) (or use the `releases/` folder locally):

### 1. Install on Your Windows PC
1. Install the **ViGEmBus** virtual controller driver (one-time setup):
   - Download `ViGEmBus_Setup_x64.msi` from the [ViGEmBus releases page](https://github.com/nefarius/ViGEmBus/releases) and run the installer.
2. Double-click **`releases\NovaRestrain-PC.exe`**.
   - On first launch, Windows Defender Firewall may show a security prompt—click **Allow access** (check both **Private** and **Public** networks so Wi-Fi and USB Tethering both work).
   - The **ViGEmBus Ready** badge turns green when the driver is detected. You can close or minimize the window to keep it running in the system tray while playing.

### 2. Install on Your Android Phone (Android 10+)
- **Direct APK install**:
  1. Copy **`releases\NovaRestrain-v1.apk`** to your phone.
  2. Tap the `.apk` file in your phone's **Files** app and allow installing from unknown sources if prompted.
- **Or via USB (ADB)**:
  ```powershell
  adb install -r releases\NovaRestrain-v1.apk
  ```

---

## Connecting & Playing

### Option A: Wi-Fi Mode
1. Connect your phone and PC to the **same Wi-Fi network** (5 GHz recommended).
2. Make sure **`NovaRestrain-PC.exe`** is running on your PC.
3. Open **NovaRestrain** on your phone, select **Wi-Fi**, choose **Xbox 360** or **PS5 DualSense**, and tap your PC's name when it appears.

### Option B: USB Cable Mode (Lowest Jitter, No Wi-Fi Needed)
1. Plug your phone into your PC using a USB cable.
2. Open **NovaRestrain** on your phone and select **USB Cable**.
3. Tap **USB Tethering Settings** and toggle **USB tethering** on.
4. Tap **Scan Again** and select your PC's name.

### Verifying Inputs
- **Windows**: Press `Win + R`, run `joy.cpl`, select **Controller (Xbox 360 For Windows)** or **Wireless Controller**, and open **Properties → Test**.
- **Browser (Windows / Linux)**: Visit `https://hardwaretester.com/gamepad` and move any stick or press a button.

---

## Building from Source

### PC Server & Windows App (`/pc-server`)

#### Windows
```powershell
cd pc-server
pip install -r requirements.txt
python windows_app.py        # Launch desktop GUI
# or: python server.py       # Launch CLI server
```
To rebuild the standalone `.exe`:
```powershell
cd pc-server
.\build-windows-exe.bat
```

#### Linux
```bash
cd pc-server
pip install -r requirements.txt

# Allow non-root access to /dev/uinput
sudo modprobe uinput
echo 'KERNEL=="uinput", MODE="0660", GROUP="input", OPTIONS+="static_node=uinput"' | sudo tee /etc/udev/rules.d/99-novarestrain-uinput.rules
sudo usermod -aG input "$USER"
sudo udevadm control --reload-rules && sudo udevadm trigger

python3 server.py
```

#### Local Smoke Test (Without Phone)
```bash
python server.py --dry-run
python test_client.py --mode 0
```

### Android App (`/android-app`)
Open `android-app/` in Android Studio or build via Gradle:
```powershell
cd android-app
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```
For a Play Store `.aab` bundle:
```powershell
cd android-app
.\gradlew.bat :app:bundleRelease
```

---

## Binary Packet Format (16 Bytes, Little-Endian)

| Offset | Size | Type | Field | Range / Notes |
| :--- | :--- | :--- | :--- | :--- |
| `0` | 1 | `uint8` | `mode` | `0` = Xbox 360, `1` = PlayStation |
| `1` | 4 | `uint32` | `buttons` | Bitmask (`A/Cross`..`D-Pad Right`, bits `0..14`) |
| `5` | 2 | `int16` | `lx` | Left Stick X (`-32768..32767`) |
| `7` | 2 | `int16` | `ly` | Left Stick Y (`-32768..32767`, `+` = Up) |
| `9` | 2 | `int16` | `rx` | Right Stick X (`-32768..32767`) |
| `11` | 2 | `int16` | `ry` | Right Stick Y (`-32768..32767`, `+` = Up) |
| `13` | 1 | `uint8` | `lt` | Left Trigger / L2 (`0..255`) |
| `14` | 1 | `uint8` | `rt` | Right Trigger / R2 (`0..255`) |
| `15` | 1 | `uint8` | `seq` | Wrapping packet sequence (`0..255`) |

---

## License

Released under the [MIT License](LICENSE).
