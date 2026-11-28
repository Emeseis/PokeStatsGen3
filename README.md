# PokéStats DS

HUD em tempo real de status de Pokémon Gen 3 (Ruby, Sapphire, Emerald, FireRed e LeafGreen — todas as regiões) para a **tela inferior (`640×480`)** do **Anbernic RGDS** rodando **GammaOS Core 1.4.4** (Android 14 / Nano Launcher) com **RetroArch (`gpSP`)** na tela superior.

## Recursos

- **100% passivo e seguro para RetroAchievements Hardcore:** lê a RAM do core `gpSP` externamente via `/proc/<pid>/mem` (`O_RDONLY` + `pread`), sem `ptrace` e sem modificar o emulador.
- **HUD nativo no SurfaceFlinger:** aparece automaticamente na tela de baixo ao abrir um Pokémon Gen 3 compatível e desaparece ao fechar o jogo, **sem nunca tirar o foco dos controles físicos** na tela de cima.
- **Touch isolado na tela inferior:** alterna entre `WILD` e `P1`–`P6`, alterna `Auto-Wild` (inicia `OFF` com `P1` selecionado para facilitar soft-reset de iniciais), controle de brilho (`Sync` / `Dim`) e `Turn Off Screen`.
- **Dados em tempo real:** Nickname/Espécie, Nível, Natureza (+10% / -10%), indicador `★ SHINY`, PID, Hidden Power (tipo e poder), TID/SID, Stats, IVs (com destaque visual para `31`, `28+` e `0`), EVs e totais.
- **Auto-start no boot e suporte a Deep Sleep / tampa:** gerenciado via script watchdog em `/data/adb/service.d/pokestatsds.sh`.

## Pré-requisitos para Build & Deploy

- **Windows** com PowerShell
- **Android SDK + NDK** (testado com NDK `29.0.13846066`) e **JDK 17+** / **Gradle**
- **ADB** no `PATH` com o RGDS conectado via USB (root via Magisk)

## Como Compilar e Instalar

Com o RGDS conectado via USB, execute na raiz do projeto:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\install.ps1
```

O script executa automaticamente:
1. Compilação do helper nativo ARM64 (`native/pokestats_reader.c` → `pokestats_reader`).
2. Testes unitários Kotlin (`testDebugUnitTest`) e build do APK (`assembleDebug`).
3. Instalação do APK no RGDS, configuração do `busybox` do Magisk (se necessário), deploy do watchdog em `/data/adb/service.d/pokestatsds.sh` e reinício do daemon.

## Estrutura do Projeto

- `native/` — Helper nativo em C (`pokestats_reader.c`) para leitura passiva de RAM do `gpSP` e leitura de toque (`gt9xx-0`), além do script `build.ps1`.
- `app/src/main/java/com/rgds/pokestatsds/` — Decodificador Gen 3 (`Gen3Decoder.kt`, `Gen3Games.kt`, `SpeciesTable.kt`), ponte de memória (`MemoryReader.kt`), renderizador `Canvas` (`HudCanvasRenderer.kt`), controle de backlight (`BacklightController.kt`) e daemon SurfaceFlinger (`PokeStatsHudDaemon.kt`).
- `app/src/test/` — Testes unitários validados contra dump real de memória do Pokémon Emerald no RGDS.
- `scripts/` — Script de boot/watchdog (`pokestatsds.sh`) e instalador completo (`install.ps1`).