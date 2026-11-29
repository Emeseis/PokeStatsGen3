# PokéStats Gen 3

Second-screen addon for **GammaOS Core 1.4.4** on the **Anbernic RGDS**, designed to integrate with **Nano Launcher** and display a real-time HUD on the **bottom screen (`640×480`)** while playing Gen 3 Pokémon games (**Ruby, Sapphire, Emerald, FireRed, and LeafGreen** — all regions) in the **`gpSP` RetroArch core included with GammaOS**.

## How It Integrates with GammaOS on RGDS

- **System-level addon:** starts automatically at boot via Magisk `service.d` (`/data/adb/service.d/pokestatsgen3.sh`) and handles Deep Sleep / clamshell lid cycles.
- **Integrated with Nano Launcher and RetroArch (`gpSP`):** stays idle in the background and automatically displays the HUD on the bottom screen when a compatible Gen 3 Pokémon game is launched in the default GammaOS `gpSP` core, hiding again when you exit the game. If you manually close the HUD using the top-right **`X`** button, launching **PokéStats Gen 3** from Nano Launcher (the app list) reopens it immediately.

## Features

- **100% passive and safe for RetroAchievements Hardcore:** reads `gpSP` RAM externally via `/proc/<pid>/mem` (`O_RDONLY` + `pread`), with no `ptrace` and without modifying the emulator.
- **Native SurfaceFlinger HUD:** renders directly onto the bottom screen (`640×480`), **without ever stealing hardware button focus** from the top screen.
- **Isolated bottom-screen touch:** switch between `WILD` and `P1`–`P6`, toggle `Auto-Wild` (defaults to `ON` with `P1` selected on game launch), brightness control (defaults to `Dim`; toggles between `Dim` / `Sync`), `Turn Off Screen` (turns off the bottom screen backlight until you tap the screen again to wake it), and a top-right **`X`** button to close the HUD.
- **Real-time stats:** Nickname/Species, Level, Nature (+10% / -10%), `★ SHINY` indicator, EV Yield, PID, Hidden Power (type and base power), TID/SID, Stats, IVs (highlighting `31`, `28+`, and `0`), EVs, and totals.
- **Gen 3 Type Defenses table:** displays 4×/2× weaknesses, resistances, and immunities for the active Pokémon (with pre-Fairy Gen 3 type chart and defensive abilities such as Levitate, Wonder Guard, Thick Fat, Flash Fire, Water Absorb, and Volt Absorb).

## Build & Deploy Prerequisites

- **Windows** with PowerShell
- **Android SDK + NDK** (tested with NDK `29.0.13846066`) and **JDK 17+** / **Gradle**
- **ADB** in `PATH` with the RGDS (GammaOS Core + Magisk) connected over USB

## Building and Installing

With the RGDS connected over USB, run from the project root:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\install.ps1
```

The script automatically:
1. Compiles the ARM64 native helper (`native/pokestats_reader.c` → `pokestats_reader`).
2. Runs Kotlin unit tests (`testDebugUnitTest`) and builds the debug APK (`assembleDebug`).
3. Installs or updates the APK on the RGDS, sets up Magisk `busybox` (if needed), deploys the watchdog script to `/data/adb/service.d/pokestatsgen3.sh`, and restarts the daemon.

## Project Structure

- `native/` — Native C helper (`pokestats_reader.c`) for passive `gpSP` RAM reading and touch input (`gt9xx-0`), plus `build.ps1`.
- `app/src/main/java/com/rgds/pokestatsgen3/` — Gen 3 decoder (`Gen3Decoder.kt`, `Gen3Games.kt`, `Gen3TypeChart.kt`, `SpeciesTable.kt`), memory bridge (`MemoryReader.kt`), HUD state & layout (`HudSessionState.kt`, `HudLayout.kt`), `Canvas` renderer (`HudCanvasRenderer.kt`), backlight & touch (`BacklightController.kt`, `TouchGrabber.kt`), and SurfaceFlinger daemon (`PokeStatsHudDaemon.kt`).
- `app/src/test/` — Unit tests validated against a real Pokémon Emerald memory dump from the RGDS, plus HUD state machine tests.
- `scripts/` — Boot/watchdog script (`pokestatsgen3.sh`) and full installer (`install.ps1`).
