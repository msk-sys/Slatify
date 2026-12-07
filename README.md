# Slatify

A minimal, zero-bloat root utility for supported Samsung Galaxy devices that uses `batt_slate_mode` (Slate Mode cycling) and `batt_full_capacity` (Cap Mode bypass limit) to control battery charging at the kernel level.

## Screenshots

<p align="center">
  <img src="docs/screenshots/slatify_off.png" width="240" alt="Slatify OFF — Charging active" />
  &nbsp;&nbsp;&nbsp;&nbsp;
  <img src="docs/screenshots/slatify_on.png" width="240" alt="Slatify ON — Charging paused" />
</p>

## Features

- **Single Synchronized Toggle:** One master `ON` / `OFF` switch kept in sync across the main app, Quick Settings tile, and home screen widget via `SharedPreferences`.
- **Slate Mode (Min/Max Cycling):** Monitors `BatteryManager.BATTERY_PROPERTY_CAPACITY` every 15 seconds in a lightweight foreground service (`SlatifyService`), resuming charging at or below your minimum threshold and pausing at or above your maximum threshold using a dual-thumb `RangeSlider` (`20%–99%`, default `60%–80%`, minimum `20%` gap).
- **Cap Mode (Emulated Bypass Power Delivery):** Optional single-limit mode (`20%–99%`, default `80%`) using `batt_full_capacity`. Implemented to emulate Samsung's bypass power delivery (similar to One UI's *Pause USB Power Delivery*), charging normally up to the target limit before letting USB power sustain the device directly—helping reduce heat and battery wear during gaming or extended plugged-in use (automatically verified for writable kernel support via root).
- **Charger Plug-In Re-Enforcement:** Listens for `ACTION_POWER_CONNECTED` and re-applies the active Slate/Cap state after USB attach so kernel plug-in routines do not silently reset charging controls.
- **Live Battery Telemetry:** Displays real-time battery percentage, battery temperature (`°C`), active mode badge (`Min% – Max%` or `Cap Mode · Target X%`), and live `BatteryManager` status (`Full`, `Charging`, or `Not charging`).
- **Quick Settings Tile:** Android `TileService` reflecting `ON` / `OFF` state directly from the notification shade without opening the app.
- **1x1 Home Screen Widget:** Compact translucent glass `1x1` `AppWidget` toggle displaying **Slatify** and `ON` / `OFF` state right on your launcher.
- **Root Access Verification:** Checks `su -c id` (`uid=0`) on launch and provides an inline **Retry** banner if root has not yet been granted in your root manager.

## 📱 Device Compatibility

Slatify is built for rooted Samsung Galaxy devices equipped with Maxim power management hardware (such as the **MAX77705 / MAX77720 PMIC**) and Samsung's `sec_battery` kernel driver, which expose `batt_slate_mode` (`0`/`1`) and optionally `batt_full_capacity` (`20–100`) for kernel-level charging control.

- **Confirmed Working:** Samsung Galaxy S10e
- **Target Devices:** Rooted Samsung Galaxy devices—particularly One UI models that do not include native bypass charging support (as well as AOSP custom ROMs like crDroid, LineageOS, Evolution X, etc.)—equipped with Maxim PMIC charging subsystems (`MAX77705 / MAX77720`) that expose `/sys/class/power_supply/battery/batt_slate_mode`. *(Untested on other models—please verify the sysfs nodes below first.)*
  * **Galaxy S Series:** Galaxy S8, S9, S10, S20, S21 series (Exynos & Snapdragon)
  * **Galaxy Note Series:** Galaxy Note 8, Note 9, Note 10, Note 20 series
  * **Galaxy A & Tab Series:** Galaxy A-series and Galaxy Tab models using the same Maxim PMIC hardware that do not include native bypass charging support in Game Booster

### Verify Your Device
Run this in a root terminal (`su`) or ADB shell:
```bash
ls -l /sys/class/power_supply/battery/batt_slate_mode /sys/class/power_supply/battery/batt_full_capacity
```
- `batt_slate_mode` is required for **Slate Mode** (core Slatify support).
- `batt_full_capacity` is optional and enables **Cap Mode** when present and writable.

## How It Works

### Slate Mode (`batt_slate_mode`, Default)
1. **Turning Slatify ON** clears any prior `batt_full_capacity` cap (`100`), writes `1` to `/sys/class/power_supply/battery/batt_slate_mode` as root (`su`), and starts `SlatifyService`.
2. **Every 15 seconds**, `SlatifyService` reads `BatteryManager.BATTERY_PROPERTY_CAPACITY`:
   - When battery level drops to or below `minLimit` (default `60%`), Slatify writes `0` to `batt_slate_mode` so the device resumes charging.
   - When battery level reaches or exceeds `maxLimit` (default `80%`), Slatify writes `1` back to `batt_slate_mode` to pause charging again.
   - While charging is supposed to be paused, Slatify verifies `batt_slate_mode` and re-applies `1` if the kernel resets it to `0` (including 1 second after charger plug-in via `ACTION_POWER_CONNECTED`).

### Cap Mode (`batt_full_capacity`, Emulated Bypass Power Delivery)
1. **When Cap Mode is enabled**, Slatify ensures `batt_slate_mode` is `0` and writes your target limit (`20%–99%`, default `80%`) to `/sys/class/power_supply/battery/batt_full_capacity`.
2. This emulates Samsung's bypass power delivery (*Pause USB Power Delivery*): the device charges normally up to your target percentage, then cuts off battery charge current so external USB power sustains the phone directly (reducing heat and battery wear while plugged in), and re-applies the limit 1 second after charger plug-in.

### Turning Slatify OFF
Turning Slatify **OFF** immediately writes `0` to `batt_slate_mode`, resets `batt_full_capacity` back to `100` (if writable), and stops `SlatifyService`. Rebooting the device also safely resets kernel charging nodes to their defaults.

## Setup & Usage

1. **Install the APK:** Install Slatify (minimum Android 7.0 / API 24+).
2. **Grant Root Access:** Grant superuser access to **Slatify** in your root manager (KernelSU, Magisk, APatch, etc.).
3. **Set Battery Usage to Unrestricted:** Set **Slatify**'s battery usage to **Unrestricted** in Android settings so the 15-second foreground cycling service is not throttled by OEM battery optimization.

**Optional — Configure Mode & Limits:** You can tap the tune/slider settings icon in the top-right corner of Slatify anytime to customize your **Slate Mode** thresholds (`20%–99%`, minimum `20%` gap) or enable **Cap Mode** (`20%–99%` Target Limit) if supported by your kernel.

**Optional — Quick Controls:** Pull down the notification shade and edit your Quick Settings tiles to add **Slatify**, or long-press your home screen → **Widgets** → drag the `1x1` **Slatify** toggle onto your launcher.

## Important Information

- **Avoid Module Conflicts:** Do **not** use Slatify alongside other root battery-control modules or apps (tested and verified with **[Samsung Direct Power](https://github.com/qsardor/samsung-direct-power)**). In tests, even when SDP is toggled off, active root daemons can overwrite charging controls and cause charging to flicker on and off—disable or remove conflicting modules and reboot first.
- **Verify Bypass & Charging Behavior (AccuBattery):** To verify that kernel cutoffs are working as expected on your device and charger, check live charge current (`mA` / watts) with a battery monitor such as **AccuBattery**. When Slate Mode pauses charging or Cap Mode holds at your target limit, battery charge current should drop near `0 mA` (idle battery draw while powered over USB) instead of continuously charging the cell.

## Tech Stack & Permissions

- **Language & UI:** Kotlin, Jetpack Compose (Material 3), Coroutines & `StateFlow`
- **System & Persistence:** `Service` (`foregroundServiceType="specialUse"`), `BroadcastReceiver` (`ACTION_BATTERY_CHANGED`, `ACTION_POWER_CONNECTED`), `TileService`, `AppWidgetProvider`, `SharedPreferences`, `ProcessBuilder("su", "-c", ...)` on `Dispatchers.IO`
- **SDK Targets:** `minSdk 24` · `targetSdk 36` · `applicationId "com.msksys.slatify"`
- **Permissions (`AndroidManifest.xml`):** Strictly minimal—only `android.permission.FOREGROUND_SERVICE` and `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` (no storage, network, location, or app-usage permissions).
- **Development Tooling:** Designed, directed, and tested by the author, with assistance from AI and **Google AI Studio** as productivity tools to accelerate development and implementation.

## Disclaimer

**Slatify** uses root (`su`) privileges to modify kernel-level power-supply settings (`/sys/class/power_supply/battery/batt_slate_mode` and `/sys/class/power_supply/battery/batt_full_capacity`) and is provided **"as is"**, without warranty of any kind. You use this software entirely at your own risk—I am not responsible for any hardware damage, battery wear, data loss, or warranty issues resulting from its use. Rooting your device may void your manufacturer warranty and permanently trip Samsung Knox.

## License

The source code for **Slatify** is made publicly available for transparency—allowing users to inspect its root commands and minimal permissions. This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**—see the [`LICENSE`](LICENSE) file for the full terms.
