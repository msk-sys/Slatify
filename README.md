# Slatify

A minimal, zero-bloat root utility for supported Samsung Galaxy devices to manage battery charging at the kernel level using threshold cycling (**Slate Mode**) or emulated bypass power delivery (**Cap Mode**).

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.msksys.slatify%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fmsk-sys%2FSlatify%22%2C%22author%22%3A%22msk-sys%22%2C%22name%22%3A%22Slatify%22%7D">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/c570dccb097e7d5593234c369a359b730a128d5a/assets/graphics/badge_obtainium.png" alt="Get Slatify on Obtainium" height="54">
</a>

## Screenshots

<p align="center">
  <img src="docs/screenshots/slatify_off.png" width="240" alt="Slatify OFF — Charging active" />
  &nbsp;&nbsp;&nbsp;&nbsp;
  <img src="docs/screenshots/slatify_on.png" width="240" alt="Slatify ON — Charging paused" />
</p>

## Features

- **Single Synchronized Toggle:** One master `ON` / `OFF` switch kept in sync across the app, Quick Settings tile, and home screen widget.
- **Slate Mode (Min/Max Cycling):** Automatically pauses and resumes charging between your configured minimum and maximum battery limits.
- **Cap Mode (Emulated Bypass Power Delivery):** Optional mode for supported kernels that emulates Samsung's *Pause USB Power Delivery*—charging normally up to your target limit before letting USB power sustain the device directly to reduce heat and battery wear while plugged in.
- **Plug-In Re-Enforcement:** Re-applies your active charging mode right after plugging in a charger so kernel USB-attach routines do not override it.
- **Live Battery Telemetry:** Displays real-time battery percentage, temperature (`°C`), active mode badge, and live status (`Full`, `Charging`, `Not charging`, or `Bypass Active` in Cap Mode).
- **Quick Settings Tile & 1x1 Home Widget:** Toggle Slatify directly from the notification shade or a translucent `1x1` launcher widget.

## Common Use Cases

- **Overnight & Desk Charging:** Leave your phone plugged in overnight or at your desk without keeping the battery pinned at full charge for hours—Slatify automatically pauses and cycles charging for you.
- **Cooler Gaming & Heavy Sessions:** Use Cap Mode during long gaming or emulation sessions to run off external USB power once your limit is reached, reducing thermal buildup and trickle-charging wear.
- **Always-Plugged Repurposed Devices:** Ideal for spare Galaxy phones running 24/7 as pocket servers, smart-home dashboards, or dedicated monitors that stay connected to power continuously.
- **Quick 100% Top-Up Before Heading Out:** Flip Slatify off with one tap whenever you need a full charge before leaving—no unplugging or replugging the USB cable required.

## 📱 Device Compatibility

Slatify targets rooted Samsung Galaxy devices equipped with Maxim power management hardware (**MAX77705 / MAX77720 PMIC**) and Samsung's `sec_battery` kernel driver—especially One UI models lacking native Game Booster bypass charging or AOSP custom ROMs (crDroid, LineageOS, Evolution X, etc.). *(Untested beyond the S10e—verify the kernel nodes below first.)*

- **Confirmed Working:** Samsung Galaxy S10e
- **Target Models:**
  * **Galaxy S Series:** Galaxy S8, S9, S10, S20, S21 series (Exynos & Snapdragon)
  * **Galaxy Note Series:** Galaxy Note 8, Note 9, Note 10, Note 20 series
  * **Galaxy A & Tab Series:** Galaxy A-series and Galaxy Tab models sharing Maxim PMIC hardware

### Verify Your Device
Run this in a root terminal (`su`) or ADB shell:
```bash
ls -l /sys/class/power_supply/battery/batt_slate_mode /sys/class/power_supply/battery/batt_full_capacity
```
- `batt_slate_mode` is required for **Slate Mode** (core support, default).
- `batt_full_capacity` is optional and enables **Cap Mode** when present and writable.

## How It Works

### Slate Mode (Default)
1. **Turning Slatify ON** resets any prior `batt_full_capacity` value to `100` (if writable), writes `1` to `batt_slate_mode` to pause charging, and starts the background monitor.
2. **Every 15 seconds**, Slatify checks battery capacity against your configured range (`20%–99%`, default `60%–80%`, minimum `20%` gap):
   - At or below the minimum limit, Slatify writes `0` to `batt_slate_mode` so charging resumes.
   - At or above the maximum limit, Slatify writes `1` back to `batt_slate_mode` to pause charging.
   - While paused, Slatify re-checks `batt_slate_mode` and restores `1` if the kernel resets it to `0`—including `1` second after charger plug-in.

### Cap Mode (Emulated Bypass Power Delivery)
1. **When Cap Mode is enabled**, Slatify keeps `batt_slate_mode` at `0` and writes your target limit (`20%–99%`, default `80%`) to `batt_full_capacity`.
2. The kernel charges normally up to that ceiling, then cuts off battery charge current so external USB power feeds the device directly, and re-applies the cap `1` second after charger plug-in.

### Turning Slatify OFF
Turning Slatify **OFF** immediately writes `0` to `batt_slate_mode`, resets `batt_full_capacity` back to `100` (if writable), and stops background monitoring. Rebooting also safely resets kernel charging nodes to their defaults.

## Setup & Usage

1. **Install the APK:** Install Slatify (minimum Android 7.0 / API 24+).
2. **Grant Root Access:** Allow superuser access for **Slatify** in your root manager (KernelSU, Magisk, APatch, etc.).
3. **Set Battery Usage to Unrestricted:** Disable Android battery optimization for **Slatify** so background monitoring is not throttled.

**Configure Mode & Limits:** You can tap the settings icon in the top-right corner anytime to adjust your charging thresholds or switch between Slate Mode and Cap Mode.

**Optional — Quick Controls:** Pull down the notification shade and edit Quick Settings tiles to add **Slatify**, or long-press your home screen → **Widgets** → drag the `1x1` **Slatify** widget onto your launcher.

## Important Information

- **Avoid Conflicts:** Do **not** use Slatify alongside other root battery-control modules or apps (tested and verified with **[Samsung Direct Power](https://github.com/qsardor/samsung-direct-power)**). In tests, even when SDP is toggled off, active root daemons can overwrite charging controls and cause charging to flicker on and off—disable or remove conflicting modules and reboot first.
- **Verify Charging Behavior:** To confirm kernel cutoffs work properly with your device and charger, check live current (`mA` / watts) using a battery monitor such as **AccuBattery** (tested and verified). When charging is paused in Slate Mode or held at your Cap Mode limit, battery charge current should drop near `0 mA` instead of continuously charging the cell.
- **Cap Mode Status & Occasional 1%–3% Drop:** While climbing toward your set cap, Slatify shows **Charging**; once the limit is reached while plugged in, it switches to **Bypass Active**. Occasionally, after cutoff—especially under heavier load or voltage settling—the battery percentage may drop `1%–3%` below your cap and hold steady there. This does not happen every time, is normal behavior due to Samsung's built-in recharge margin, and Slatify does not force micro-charging cycles back up.
- **System "Charging" Indicator During Bypass:** Even while Cap Mode is actively bypass charging (similar to Samsung's *Pause USB Power Delivery*), Android's status bar or lockscreen may still display a charging icon or **Charging** label because external USB power remains connected to run the device directly.

## Tech Stack & Permissions

- **Language & UI:** Kotlin, Jetpack Compose (Material 3), Coroutines & `StateFlow`
- **System & Persistence:** `Service` (`foregroundServiceType="specialUse"`), `BatteryManager`, `BroadcastReceiver` (`ACTION_BATTERY_CHANGED`, `ACTION_POWER_CONNECTED`), `TileService`, `AppWidgetProvider`, `SharedPreferences`, `ProcessBuilder("su", "-c", ...)` on `Dispatchers.IO`
- **SDK Targets:** `minSdk 24` · `targetSdk 36` · `applicationId "com.msksys.slatify"`
- **Permissions (`AndroidManifest.xml`):** Strictly minimal—only `android.permission.FOREGROUND_SERVICE` and `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` (no storage, network, location, or app-usage permissions).
- **Development Tooling:** Designed, directed, and tested by the author, with assistance from AI and **Google AI Studio** as productivity tools to accelerate development and implementation.

## Disclaimer

**Slatify** uses root (`su`) privileges to modify kernel-level battery charging controls and is provided **"as is"**, without warranty of any kind. You use this software entirely at your own risk—I am not responsible for any hardware damage, battery wear, data loss, or warranty issues resulting from its use. Rooting your device may void your manufacturer warranty and permanently trip Samsung Knox.

## License

The source code for **Slatify** is made publicly available for transparency. This project is licensed under the [**GNU General Public License v3.0 (GPL-3.0)**](LICENSE).
