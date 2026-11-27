# Slatify

A minimal, zero-bloat root utility for supported Samsung Galaxy devices that uses `batt_slate_mode` to pause charging and cycle between custom Min/Max battery thresholds.

## Screenshots

<p align="center">
  <img src="docs/screenshots/slatify_off.png" width="240" alt="Slatify OFF — Charging active" />
  &nbsp;&nbsp;&nbsp;&nbsp;
  <img src="docs/screenshots/slatify_on.png" width="240" alt="Slatify ON — Charging paused" />
</p>

## Features

- **Single Synchronized Toggle:** One master `ON` / `OFF` switch kept in sync across the main app, Quick Settings tile, and home screen widget via `SharedPreferences`.
- **Automatic Min/Max Charge Cycling:** Monitors `BatteryManager.BATTERY_PROPERTY_CAPACITY` every 15 seconds in a lightweight foreground service (`SlatifyService`), resuming charging at or below your minimum threshold and pausing at or above your maximum threshold.
- **Threshold Guardrails:** Configurable **Min Limit** (`20%–80%`, default `60%`) and **Max Limit** (`50%–100%`, default `80%`) sliders that automatically maintain at least a `20%` gap to avoid rapid charge oscillation.
- **Live Battery Telemetry:** Displays real-time battery percentage, battery temperature (`°C`), active threshold range, and clear status (`Full` at `100%`, `Charging`, or `Not charging`).
- **Quick Settings Tile:** Android `TileService` reflecting `ON` / `OFF` state directly from the notification shade without opening the app.
- **1x1 Home Screen Widget:** Compact `1x1` `AppWidget` toggle displaying **Slatify** and `ON` / `OFF` state right on your launcher.
- **Root Access Verification:** Checks `su -c id` (`uid=0`) on launch and provides an inline **Retry** banner if root has not yet been granted in your root manager.

## 📱 Device Compatibility

Slatify is built for rooted Samsung Galaxy devices equipped with Maxim power management hardware (such as the **MAX77705 / MAX77720 PMIC**) and Samsung's `sec_battery` kernel driver, which rely on `batt_slate_mode` (`0`/`1`) to cut off battery charging at the kernel level.

- **Confirmed Working:** Samsung Galaxy S10e
- **Target Devices:** Rooted Samsung Galaxy devices—particularly One UI models that do not include native bypass charging support (as well as AOSP custom ROMs like crDroid, LineageOS, Evolution X, etc.)—equipped with Maxim PMIC charging subsystems (`MAX77705 / MAX77720`) that expose `/sys/class/power_supply/battery/batt_slate_mode`. *(Untested on other models—please verify the sysfs node below first.)*
  * **Galaxy S Series:** Galaxy S8, S9, S10, S20, S21 series (Exynos & Snapdragon)
  * **Galaxy Note Series:** Galaxy Note 8, Note 9, Note 10, Note 20 series
  * **Galaxy A & Tab Series:** Galaxy A-series and Galaxy Tab models using the same Maxim PMIC hardware that do not include native bypass charging support in Game Booster

### Verify Your Device
Run this in a root terminal (`su`) or ADB shell:
```bash
ls -l /sys/class/power_supply/battery/batt_slate_mode
```
If the file exists, your device is compatible with Slatify.

## How It Works

1. **Turning Slatify ON** immediately writes `1` to `/sys/class/power_supply/battery/batt_slate_mode` as root (`su`), cutting off charger input to the battery at the PMIC/kernel level, and starts `SlatifyService`.
2. **Every 15 seconds**, `SlatifyService` reads `BatteryManager.BATTERY_PROPERTY_CAPACITY`:
   - When battery level drops to or below `minLimit` (default `60%`), Slatify writes `0` to `batt_slate_mode` so the device resumes charging.
   - When battery level reaches or exceeds `maxLimit` (default `80%`), Slatify writes `1` back to `batt_slate_mode` to pause charging again.
3. **Turning Slatify OFF** immediately writes `0` to `batt_slate_mode` to restore normal charging and stops `SlatifyService`. Rebooting the device also safely resets kernel `batt_slate_mode` back to `0`.

## Setup & Usage

1. **Install the APK:** Install Slatify (`com.msksys.slatify`, Android 7.0 / API 24+).
2. **Grant Root Access:** Grant superuser access to **Slatify** in your root manager (KernelSU, Magisk, APatch, etc.).
3. **Set Battery Usage to Unrestricted:** Set **Slatify**'s battery usage to **Unrestricted** in Android settings so the 15-second foreground cycling service is not throttled by OEM battery optimization.
4. **Configure Thresholds (Optional):** Tap the tune/slider icon in the top-right corner of Slatify to adjust your **Minimum Limit** (`20%–80%`) and **Maximum Limit** (`50%–100%`).
5. **Add Quick Controls (Optional):**
   - Pull down the notification shade and edit your Quick Settings tiles to add **Slatify**.
   - Long-press your home screen → **Widgets** → drag the `1x1` **Slatify** toggle onto your home screen.

## Tech Stack & Permissions

- **Language & UI:** Kotlin, Jetpack Compose (Material 3), Coroutines & `StateFlow`
- **System & Persistence:** `Service` (`foregroundServiceType="specialUse"`), `TileService`, `AppWidgetProvider`, `SharedPreferences`, `ProcessBuilder("su", "-c", ...)` on `Dispatchers.IO`
- **SDK Targets:** `minSdk 24` · `targetSdk 36` · `applicationId "com.msksys.slatify"`
- **Permissions (`AndroidManifest.xml`):** Strictly minimal—only `android.permission.FOREGROUND_SERVICE` and `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` (no storage, network, location, or app-usage permissions).
- **Development Tooling:** Designed, directed, and tested by the author, with assistance from AI and **Google AI Studio** as productivity tools to accelerate development and implementation.

## Disclaimer

**Slatify** uses root (`su`) privileges to modify kernel-level power-supply settings (`/sys/class/power_supply/battery/batt_slate_mode`) and is provided **"as is"**, without warranty of any kind. You use this software entirely at your own risk—the author is not responsible for any hardware damage, battery wear, data loss, or warranty issues resulting from its use. Rooting your device may void your manufacturer warranty and permanently trip Samsung Knox.

## License

The source code for **Slatify** is made publicly available for transparency—allowing users to inspect its root commands and minimal permissions. This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**—see the [`LICENSE`](LICENSE) file for the full terms.
