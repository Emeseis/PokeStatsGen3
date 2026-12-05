# PokéStats Gen 3

Second-screen addon for **GammaOS Core 1.4.4** on the **Anbernic RGDS**, designed to integrate with **Nano Launcher** and display a real-time HUD on the **bottom screen (`640×480`)** while playing vanilla Gen 3 Pokémon games (**Ruby, Sapphire, Emerald, FireRed, and LeafGreen** — supported regions and revisions) in the **`gpSP` RetroArch core included with GammaOS**.

## Screenshots

| Overworld `MAP` — Encounters, Pokédex & Active Modifiers | Wild Battle — Live IVs, Held Item, EV Yield & Type Defenses |
| :---: | :---: |
| ![Overworld MAP](docs/screenshots/map_encounters.png) | ![Wild Battle](docs/screenshots/wild_encounter.png) |

| Repel Trick | Party Inspector | Double Battles | Egg Tracker |
| :---: | :---: | :---: | :---: |
| ![Repel Trick](docs/screenshots/map_repel_trick.png) | ![Party Inspector](docs/screenshots/party_stats.png) | ![Double Battles](docs/screenshots/trainer_double_battle.png) | ![Egg Tracker](docs/screenshots/egg_tracker.png) |

## How It Integrates with GammaOS on RGDS

- **System-level addon:** starts automatically at boot via Magisk `service.d` (`/data/adb/service.d/pokestatsgen3.sh`), launching `PokeStatsHudDaemon` (`app_process64`) and handling Deep Sleep / clamshell lid cycles.
- **Integrated with Nano Launcher and RetroArch (`gpSP`):** stays idle in the background and automatically displays the HUD on the bottom screen when a supported Gen 3 Pokémon game is launched in `gpSP`, hiding again when you exit the game. If you manually close the HUD using the top-right **`×`** button, launching **PokéStats Gen 3** from Nano Launcher reopens it immediately.
- **Persistent preferences (`/data/local/tmp/pokestatsgen3.conf`):** automatically saves and restores `Auto` mode (`ON`/`OFF`), `Brightness` (`Dim`/`Sync`), and `Repel` mode (`AUTO`/`PREV`/`OFF`) across restarts and ROM changes.

## Features

- **100% passive and safe for RetroAchievements Hardcore:** `pokestats_reader` reads `gpSP` RAM externally via `/proc/<pid>/mem` (`O_RDONLY` + `pread`), with no `ptrace` and without modifying the emulator.
- **Native SurfaceFlinger HUD (`640×480`):** renders directly onto the bottom screen without stealing hardware button focus from the top screen, using isolated bottom-screen touch capture (`gt9xx-0`).
- **Smart Navigation & Controls:**
  - **Top bar:** **`MAP`** tab, battle target tab (`NONE` before first battle, `WILD` for wild encounters, `FOE` for Trainer/Leader battles, or `W 1/2` / `F 1/2` during Double Battles — tap again to toggle between opponents), party slots **`P1`–`P6`**, dynamically centered color-coded game title indicator, and **`×`** close button.
  - **Bottom bar:** **`Auto: ON/OFF`** (auto-switches to `WILD`/`FOE` in battle and `MAP` in the overworld), **`Brightness: Dim/Sync`** (defaults to `Dim`), and **`Turn Off Screen`** (turns off the bottom-screen backlight until tapped again to wake).
- **Real-time Pokémon & Egg Inspector (`WILD`/`FOE` and `P1`–`P6`):**
  - Species/Egg header with Types, Level, Nature (`+10%` / `-10%`), `★ SHINY` badge, **Ability**, **Held Item** (highlighting wild held items in gold `★ Item: ...` across all 386 species and 309 items), and **EV Yield**, plus Stats, IVs (highlighting `31`, `28+`, and `0`), EVs, and Totals.
  - **Tap-to-toggle Technical Info:** tapping the Pokémon header card toggles the second header row between gameplay info (`Ability · Item · EV Yield`) and technical/RNG info (`PID`, `TID`, `SID`, and live Gen 3 **RNG Frame** / initial seed).
  - **Wild Pokédex status icon** (`Caught` / `Seen` / `Unseen`) shown beside wild encounter species names.
  - **Gen 3 Type Defenses, Hidden Power & Friendship:** pre-Fairy 4×/2×/resistances/immunities grid factoring in defensive abilities (*Levitate*, *Wonder Guard*, *Thick Fat*, *Flash Fire*, *Water Absorb*, *Volt Absorb*), plus a card footer showing color-coded **Hidden Power** (type and base power) and party **Friendship** (`P1`–`P6`, highlighted in green at `220+`).
  - **Egg Hatch Progress:** when viewing a party Egg, displays remaining egg cycles and, where the live Day Care counter is available, estimated steps including the hatch check, automatically accounting for **Emerald's 2× hatch boost** when a *Flame Body* or *Magma Armor* Pokémon is in the party.
- **`MAP` Tab & Overworld Encounter Intelligence:**
  - **Area & Method tables:** displays real-time wild encounter pools, level ranges, EV yields, and effective rates for **Walk**, **Surf**, **Old Rod**, **Good Rod**, **Super Rod**, and **Rock Smash**, auto-switching to Surfing or the equipped Rod while in use.
  - **Route Pokédex Tracker:** shows `Caught` / `Seen` / `Unseen` Pokéball icons next to each species and `Dex X/Y` area completion in the footer.
  - **Repel Trick Simulator (`AUTO` / `PREV` / `OFF`):** in `AUTO`, reflects active Repel step counts and recalculates encounter probabilities using the lead Pokémon's level; `PREV` previews Repel Trick odds without an active Repel; `OFF` shows base rates (fishing displays `Repel: N/A`).
  - **Overworld Modifiers, Swarms, Roamers & Feebas:**
    - Accounts for **Emerald overworld lead abilities** (*Static*, *Magnet Pull*, *Hustle*, *Pressure*, *Vital Spirit*, *Intimidate*, *Keen Eye*, *Synchronize*, *Cute Charm*, *Compound Eyes*, *Sticky Hold*, *Suction Cups*, *Swarm*, *Sand Veil* on Route 111 Desert) and cross-game encounter rate abilities (*Illuminate* and *Stench*, plus *Arena Trap* and *White Smoke* in Emerald), **White/Black Flutes**, and **Cleanse Tag**.
    - Highlights **active Swarm** alerts and **Roaming Pokémon** (including a `★` badge when on the roamer's route and a global `★ <Species> Lv<Lv> @ <MapName>` footer tracker anywhere in the world, plus Repel + Roamer filtering).
    - **Route 119 Feebas Tile Radar (Ruby/Sapphire/Emerald):** computes the 6 exact Feebas water tiles from the save's RNG seed and indicates when you are facing a Feebas tile.

## Build & Deploy Prerequisites

- **Windows** with PowerShell
- **Android SDK + NDK** (tested with NDK `29.0.13846066`) and **JDK 17+** / **Gradle**
- **ADB** in `PATH` with the RGDS (GammaOS Core + Magisk) connected over USB
- **Python 3** (optional, only needed to regenerate static TSV databases in `tools/`)

## Building and Installing

With the RGDS connected over USB, run from `PokeStatsGen3`:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\install.ps1
```

The script automatically:
1. Compiles the ARM64 native helper (`native/pokestats_reader.c` → `native/build/pokestats_reader` and `app/src/main/jniLibs/arm64-v8a/libpokestats_reader.so`).
2. Runs JVM unit tests (`gradle testDebugUnitTest --no-daemon`) and builds the debug APK (`assembleDebug`).
3. Installs or updates the APK on the RGDS.
4. Grants silent MagiskSU root policy to the app UID and checks/installs Magisk `busybox` if needed.
5. Pushes `/data/local/pokestatsgen3/pokestats_reader` and `/data/adb/service.d/pokestatsgen3.sh` and restarts the daemon.
6. Verifies running `pokestatsgen3_hud` / `pokestats_reader` processes and recent logs.

## Project Structure

- `tools/gen3_layouts.json` — Shared RAM layouts. Regenerate with `python tools/generate_layouts.py` and verify with `--check`. Runtime activation requires a verified core and a recognized revision of the loaded ROM.
- `native/` — Native C helper (`pokestats_reader.c`) for passive `gpSP` RAM polling (`--probe`, `--daemon` `SNAP`) and touch input (`--touch` on `gt9xx-0`), plus `build.ps1`.
- `app/src/main/java/com/rgds/pokestatsgen3/`
  - **Core Gen 3 logic & tables:** `Gen3Games.kt`, `Gen3Decoder.kt`, `Gen3Rng.kt`, `Gen3TypeChart.kt`, `SpeciesTable.kt`, `Gen3Metadata.kt`, `Gen3BattleResolver.kt`
  - **Overworld & encounter engine:** `Gen3EncounterData.kt`, `Gen3EncounterResolver.kt`, `Gen3OverworldAbilities.kt`, `Gen3FeebasLocator.kt`
  - **HUD state, layout & rendering:** `HudSessionState.kt`, `HudLayout.kt`, `HudCanvasRenderer.kt`, `HudPreferences.kt`
  - **System & daemon integration:** `MemoryReader.kt`, `TouchGrabber.kt`, `BacklightController.kt`, `PokeStatsHudDaemon.kt`, `BootReceiver.kt`, `MainActivity.kt`
- `app/src/main/resources/` — Bundled static databases generated from `pret` decomps (`encounters/*.tsv`, `encounters/feebas_route119_*.tsv`, `data/gen3_abilities.tsv`, `data/gen3_items.tsv`).
- `app/src/test/java/com/rgds/pokestatsgen3/` — JVM unit test suites covering Gen 3 struct decoding, battle/double-battle resolution, type defenses, encounter modifiers/Repel/Feebas/Roamer/Swarm, Egg hatch & metadata lookups, layout/hit-testing, preferences, backlight, and HUD state transitions.
- `scripts/` — Magisk `service.d` watchdog (`pokestatsgen3.sh`) and full build/install script (`install.ps1`).
- `tools/` — Python scripts (`generate_encounters.py`, `generate_feebas_tiles.py`, `generate_metadata.py`) to regenerate encounter, Feebas tile, ability, and item TSV tables from `pret/pokeemerald`, `pret/pokeruby`, and `pret/pokefirered`.
