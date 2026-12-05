package com.rgds.pokestatsgen3

import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Looper
import android.os.Process
import android.view.Surface
import android.view.SurfaceControl
import java.io.File
import java.lang.reflect.Method
import kotlin.system.exitProcess

object PokeStatsHudDaemon {
    private const val HUD_LAYER_Z = 2147483000
    private const val BOTTOM_LAYER_STACK = 0
    private const val ACTIVE_POLL_MS = 150L
    private const val IDLE_POLL_MS = 1500L
    private const val DISMISSED_POLL_MS = 250L
    private const val DISMISSED_PROBE_INTERVAL_TICKS = 6
    private const val ACTIVE_PROBE_INTERVAL_TICKS = 10
    private const val TOUCH_DEVICE_NAME = "gt9xx-0"
    const val REOPEN_SIGNAL_PATH = "/data/local/tmp/pokestatsgen3_show"
    const val DISMISSED_FLAG_PATH = "/data/local/tmp/pokestatsgen3_dismissed"

    private val lock = Any()
    private lateinit var binaryPath: String
    private lateinit var memoryReader: MemoryReader
    private lateinit var touchGrabber: TouchGrabber
    private val backlightController = BacklightController()

    private var surfaceControl: SurfaceControl? = null
    private var hudSurface: Surface? = null
    private var hudVisible = false
    private var restoreBrightnessPending = false

    private var sessionActive = false
    @Volatile
    private var dismissedByUser = false
    private var dismissedProbeTicks = 0
    private var activePollTicks = 0
    private var gameIdentifiedByRom = false
    private var detectedGame: Gen3GameConfig? = null
    private var lastRomPath = ""
    private var lastGameCode = ""

    private val sessionState = HudSessionState()
    private val preferences = HudPreferences()
    private var activeBrightnessMode = BrightnessMode.DIM
    private var brightnessMode = BrightnessMode.DIM

    private var lastMapTable: MapEncounterTable? = null
    private var lastSnapshot: MemorySnapshot? = null
    private var lastGameVersion: Gen3Version = Gen3Version.UNKNOWN
    private var cachedInitialSeed: Int? = null
    private var lastState: OverlayUiState? = null
    private var lastDrawnState: OverlayUiState? = null

    @Volatile
    private var running = true

    private val sysPropGetMethod: Method? by lazy {
        try {
            Class.forName("android.os.SystemProperties")
                .getMethod("get", String::class.java, String::class.java)
        } catch (_: Throwable) {
            null
        }
    }

    private val setLayerStackMethod: Method? by lazy {
        try {
            SurfaceControl.Transaction::class.java.getMethod(
                "setLayerStack",
                SurfaceControl::class.java,
                Int::class.javaPrimitiveType
            )
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.isEmpty()) {
            System.err.println("Usage: PokeStatsHudDaemon <pokestats_reader_path>")
            exitProcess(2)
        }
        runCatching { Looper.prepareMainLooper() }
        runCatching {
            Typeface::class.java.getMethod("loadPreinstalledSystemFontMap").invoke(null)
        }
        binaryPath = args[0]
        val prefs = preferences.load()
        activeBrightnessMode = prefs.brightnessMode
        brightnessMode = prefs.brightnessMode
        sessionState.applyPreferences(prefs.autoModeEnabled, prefs.repelMode)
        memoryReader = MemoryReader(
            binaryPath,
            useSu = false,
            shouldContinue = { running && !isSystemPaused() }
        )
        touchGrabber = TouchGrabber(
            binaryPath = binaryPath,
            deviceName = TOUCH_DEVICE_NAME,
            onTap = ::handleTap,
            isDaemonRunning = { running }
        )

        clearDismissedFlag()
        runCatching { File(REOPEN_SIGNAL_PATH).delete() }

        Runtime.getRuntime().addShutdownHook(Thread {
            running = false
            synchronized(lock) {
                clearDismissedFlag()
                hideHud(restoreBacklight = restoreBrightnessPending)
                releaseSurface()
                memoryReader.close()
            }
        })

        println("PokeStatsHudDaemon started (uid=${Process.myUid()}, reader=$binaryPath)")

        while (running) {
            val active = try {
                pollOnce()
            } catch (t: Throwable) {
                t.printStackTrace()
                false
            }
            val sleepMs = when {
                active -> ACTIVE_POLL_MS
                dismissedByUser -> DISMISSED_POLL_MS
                else -> IDLE_POLL_MS
            }
            try {
                Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
                break
            }
        }
    }

    private fun pollOnce(): Boolean {
        if (consumeReopenSignal()) {
            synchronized(lock) {
                clearDismissedState()
                activePollTicks = 0
            }
            println("HUD reopen requested")
        }

        if (isSystemPaused()) {
            activePollTicks = 0
            onSystemPaused()
            return false
        }

        synchronized(lock) {
            if (!sessionActive) restoreBacklightIfPending()
        }

        if (dismissedByUser) {
            dismissedProbeTicks++
            if (dismissedProbeTicks < DISMISSED_PROBE_INTERVAL_TICKS) {
                return false
            }
            dismissedProbeTicks = 0
        }

        val cachedGame = detectedGame
        var game: Gen3GameConfig? = null
        var snapshot: MemorySnapshot? = null

        if (cachedGame != null && sessionActive && !dismissedByUser && activePollTicks < ACTIVE_PROBE_INTERVAL_TICKS) {
            val fastSnap = memoryReader.readSnapshot(cachedGame)
            if (fastSnap != null && fastSnap.isOk) {
                activePollTicks++
                if (fastSnap.romPath != lastRomPath || fastSnap.gameCode != lastGameCode) {
                    activePollTicks = 0
                    handleRomChanged(fastSnap.romPath, fastSnap.gameCode)
                } else {
                    game = cachedGame
                    snapshot = fastSnap
                }
            } else {
                activePollTicks = 0
                if (fastSnap?.status == "NO_PROCESS" || fastSnap?.status == "NO_CORE") {
                    resetGameDetection()
                    onGameEnded(clearDismissed = true)
                    return false
                }
            }
        }

        if (snapshot == null) {
            activePollTicks = 0
            val probe = memoryReader.probe()
            if (isSystemPaused()) {
                onSystemPaused()
                return false
            }
            if (probe == null || !probe.isReady) {
                resetGameDetection()
                onGameEnded(clearDismissed = true)
                return false
            }

            if (probe.romPath != lastRomPath || probe.gameCode != lastGameCode) {
                handleRomChanged(probe.romPath, probe.gameCode)
            }

            if (dismissedByUser) {
                return false
            }

            val resolved = resolveGameConfig(probe)
            if (resolved == null) {
                onGameEnded()
                return false
            }

            val probedSnap = memoryReader.readSnapshot(resolved)
            if (isSystemPaused()) {
                onSystemPaused()
                return false
            }
            if (probedSnap == null || !probedSnap.isOk) {
                onGameEnded()
                return false
            }
            game = resolved
            snapshot = probedSnap
        }

        if (isSystemPaused()) {
            onSystemPaused()
            return false
        }
        val activeGame = game ?: return false
        val activeSnapshot = snapshot
        val decodedParty = if (activeSnapshot.partyCount in 1..Gen3Decoder.PARTY_SIZE) {
            Gen3Decoder.decodeParty(activeSnapshot.partyBytes, activeSnapshot.partyCount, activeGame.isJapanese)
        } else {
            List(Gen3Decoder.PARTY_SIZE) { null }
        }
        val decodedEnemyState = Gen3BattleResolver.resolve(activeSnapshot, activeGame.isJapanese)
        val mapTable = if (activeSnapshot.mapValid) {
            Gen3EncounterDatabase.getMap(activeGame.version, activeSnapshot.mapGroup, activeSnapshot.mapNum)
        } else {
            null
        }
        val activity = OverworldActivity.fromSnapshot(activeSnapshot, activeGame.version)

        synchronized(lock) {
            if (dismissedByUser || !running) {
                return false
            }
            val stateSnapshot = sessionState.update(
                decodedParty = decodedParty,
                decodedEnemyState = decodedEnemyState,
                mapValid = activeSnapshot.mapValid,
                mapGroup = activeSnapshot.mapGroup,
                mapNum = activeSnapshot.mapNum,
                mapTable = mapTable,
                activity = activity
            )
            val hasParty = stateSnapshot.party.any { it != null }
            if (!hasParty && !gameIdentifiedByRom) {
                onGameEndedLocked()
                return false
            }

            sessionActive = true
            lastMapTable = mapTable
            lastSnapshot = activeSnapshot
            lastGameVersion = activeGame.version
            updateCachedInitialSeed(activeGame.version, activeSnapshot)
            val modifiers = EncounterModifiers.fromSession(
                version = activeGame.version,
                party = stateSnapshot.party,
                repelMode = stateSnapshot.repelMode,
                repelSteps = activeSnapshot.repelSteps,
                fluteByte = activeSnapshot.fluteByte,
                snapshot = activeSnapshot
            )
            val resolvedMap = Gen3EncounterResolver.resolve(mapTable, stateSnapshot.selectedEncounterMethod, modifiers)
            val enemy = stateSnapshot.enemy
            val enemyDexStatus = if (enemy != null && !enemy.isEgg && activeSnapshot.dexValid) {
                Gen3Pokedex.getStatus(enemy.speciesId, true, activeSnapshot.dexOwned, activeSnapshot.dexSeen)
            } else {
                DexStatus.UNKNOWN
            }
            val uiState = OverlayUiState(
                gameShortName = activeGame.shortName,
                selectedTab = stateSnapshot.selectedTab,
                party = stateSnapshot.party,
                enemy = enemy,
                autoModeEnabled = stateSnapshot.autoModeEnabled,
                brightnessMode = brightnessMode,
                activeBrightnessMode = activeBrightnessMode,
                gameVersion = activeGame.version,
                enemyCount = stateSnapshot.enemies.size,
                selectedEnemyIndex = stateSnapshot.selectedEnemyIndex,
                anyEnemyShiny = stateSnapshot.enemies.any { it.isShiny },
                inBattle = stateSnapshot.inBattle,
                mapValid = stateSnapshot.mapValid,
                mapState = resolvedMap,
                battleKind = stateSnapshot.battleKind,
                enemyDexStatus = enemyDexStatus,
                showTechnicalInfo = stateSnapshot.showTechnicalInfo,
                rngFrame = resolveUiRngFrame(
                    showTechnicalInfo = stateSnapshot.showTechnicalInfo,
                    selectedTab = stateSnapshot.selectedTab,
                    version = activeGame.version,
                    snapshot = activeSnapshot
                )
            )
            lastState = uiState
            showAndRenderHud(uiState)
            syncVisibleBacklight()
        }
        return true
    }

    private fun resetGameDetection() {
        detectedGame = null
        gameIdentifiedByRom = false
        lastRomPath = ""
        lastGameCode = ""
        activePollTicks = 0
    }

    private fun handleRomChanged(romPath: String, gameCode: String) {
        detectedGame = null
        gameIdentifiedByRom = false
        synchronized(lock) {
            cachedInitialSeed = null
            sessionState.resetForNewGame(preservePreferences = true)
            clearDismissedState()
        }
        lastRomPath = romPath
        lastGameCode = gameCode
    }

    private fun isSystemPaused(): Boolean {
        val screenState = getProp("sys.screen.state", "on")
        if (screenState != "on") return true
        if (getProp("sys.gammaos.nano.screen_off", "0") == "1") return true
        if (getProp("sys.gammaos.nano.show_overlay", "0") == "1") return true
        if (backlightController.readTopBrightness() == 0) return true
        return false
    }

    private fun getProp(key: String, defaultVal: String): String {
        return try {
            (sysPropGetMethod?.invoke(null, key, defaultVal) as? String) ?: defaultVal
        } catch (_: Throwable) {
            defaultVal
        }
    }

    private fun resolveGameConfig(probe: ProbeResult): Gen3GameConfig? {
        detectedGame?.let { return it }

        Gen3Games.findByGameCode(probe.gameCode)?.let {
            detectedGame = it
            gameIdentifiedByRom = true
            return it
        }
        Gen3Games.findByRomPath(probe.romPath)?.let {
            detectedGame = it
            gameIdentifiedByRom = true
            return it
        }

        for (layout in Gen3Games.uniqueLayouts) {
            val snap = memoryReader.readSnapshot(layout) ?: continue
            if (snap.isOk && snap.partyCount in 1..Gen3Decoder.PARTY_SIZE) {
                val firstMon = Gen3Decoder.decodePokemon(snap.partyBytes, 0, layout.isJapanese)
                if (firstMon != null) {
                    detectedGame = layout
                    gameIdentifiedByRom = false
                    return layout
                }
            }
        }
        return null
    }

    private fun onSystemPaused() {
        synchronized(lock) {
            if (!sessionActive && !hudVisible) return
            sessionActive = false
            lastState = null
            hideHud(restoreBacklight = getProp("sys.screen.state", "on") == "on" &&
                getProp("sys.gammaos.nano.screen_off", "0") != "1")
        }
    }

    private fun onGameEnded(clearDismissed: Boolean = false) {
        synchronized(lock) {
            if (clearDismissed) {
                clearDismissedState()
            }
            onGameEndedLocked()
        }
    }

    private fun onGameEndedLocked() {
        val shouldRestore = restoreBrightnessPending
        sessionActive = false
        lastMapTable = null
        lastSnapshot = null
        lastGameVersion = Gen3Version.UNKNOWN
        cachedInitialSeed = null
        lastState = null
        activePollTicks = 0
        sessionState.resetForNewGame(preservePreferences = true)
        brightnessMode = activeBrightnessMode
        hideHud(restoreBacklight = shouldRestore)
    }

    private fun clearDismissedState() {
        if (!dismissedByUser) return
        dismissedByUser = false
        dismissedProbeTicks = 0
        clearDismissedFlag()
    }

    private fun ensureSurface(): Surface? {
        hudSurface?.let { if (it.isValid) return it }
        releaseSurface()

        return try {
            val sc = SurfaceControl.Builder()
                .setName("PokeStatsGen3Hud")
                .setBufferSize(HudCanvasRenderer.WIDTH, HudCanvasRenderer.HEIGHT)
                .setFormat(PixelFormat.RGBA_8888)
                .build()
            surfaceControl = sc
            val surface = Surface(sc)
            hudSurface = surface
            surface
        } catch (t: Throwable) {
            t.printStackTrace()
            releaseSurface()
            null
        }
    }

    private fun releaseSurface() {
        touchGrabber.stop()
        surfaceControl?.let { sc ->
            runCatching {
                SurfaceControl.Transaction().use { tx ->
                    tx.setVisibility(sc, false)
                    tx.reparent(sc, null)
                    tx.apply()
                }
            }
        }
        runCatching { hudSurface?.release() }
        runCatching { surfaceControl?.release() }
        hudSurface = null
        surfaceControl = null
        hudVisible = false
        lastDrawnState = null
    }

    private fun showAndRenderHud(state: OverlayUiState) {
        val surface = ensureSurface() ?: return
        val sc = surfaceControl ?: return

        if (!hudVisible || state != lastDrawnState) {
            try {
                val canvas = surface.lockCanvas(null)
                try {
                    HudCanvasRenderer.draw(canvas, state)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                lastDrawnState = state
            } catch (t: Throwable) {
                t.printStackTrace()
                lastState = null
                releaseSurface()
                restoreBacklightIfPending()
                return
            }
        }

        if (!hudVisible) {
            try {
                SurfaceControl.Transaction().use { tx ->
                    tx.setLayer(sc, HUD_LAYER_Z)
                    tx.setPosition(sc, 0f, 0f)
                    tx.setAlpha(sc, 1.0f)
                    val setLayerStack = checkNotNull(setLayerStackMethod)
                    setLayerStack.invoke(tx, sc, BOTTOM_LAYER_STACK)
                    tx.setVisibility(sc, true)
                    tx.apply()
                }
            } catch (t: Exception) {
                t.printStackTrace()
                lastState = null
                releaseSurface()
                restoreBacklightIfPending()
                return
            }
            hudVisible = true
            touchGrabber.start()
            println("HUD shown on layerStack=$BOTTOM_LAYER_STACK (z=$HUD_LAYER_Z)")
        } else {
            touchGrabber.ensureRunning()
        }
    }

    private fun hideHud(restoreBacklight: Boolean) {
        val wasVisible = hudVisible
        releaseSurface()
        if (wasVisible) println("HUD hidden")
        if (restoreBacklight) restoreBacklightIfPending()
    }

    private fun restoreBacklightIfPending() {
        if (restoreBrightnessPending && backlightController.restoreToTop()) {
            restoreBrightnessPending = false
        }
    }

    private fun syncVisibleBacklight() {
        if (!hudVisible) return
        backlightController.sync(brightnessMode, overlayVisible = true)
        restoreBrightnessPending = brightnessMode != BrightnessMode.SYNC
    }

    private fun handleTap(x: Float, y: Float, isCurrent: () -> Boolean) {
        synchronized(lock) {
            if (!hudVisible || !isCurrent()) return
            val state = lastState ?: return
            val action = HudCanvasRenderer.hitTest(x, y, state) ?: return
            println("TAP $x $y -> $action")
            when (action) {
                is HudAction.SelectTab -> sessionState.selectTab(action.index)
                is HudAction.SelectEncounterMethod -> sessionState.selectEncounterMethod(action.method)
                HudAction.CycleRepelMode -> {
                    sessionState.cycleRepelMode()
                    preferences.save(HudPrefsData(sessionState.autoModeEnabled, activeBrightnessMode, sessionState.repelMode))
                }
                HudAction.ToggleTechnicalInfo -> sessionState.toggleTechnicalInfo()
                HudAction.ToggleAutoMode -> {
                    sessionState.toggleAutoMode()
                    preferences.save(HudPrefsData(sessionState.autoModeEnabled, activeBrightnessMode, sessionState.repelMode))
                }
                HudAction.CycleBrightness -> {
                    activeBrightnessMode = if (activeBrightnessMode == BrightnessMode.SYNC) {
                        BrightnessMode.DIM
                    } else {
                        BrightnessMode.SYNC
                    }
                    brightnessMode = activeBrightnessMode
                    syncVisibleBacklight()
                    preferences.save(HudPrefsData(sessionState.autoModeEnabled, activeBrightnessMode, sessionState.repelMode))
                }
                HudAction.Sleep -> {
                    brightnessMode = BrightnessMode.SLEEP
                    syncVisibleBacklight()
                }
                HudAction.Wake -> {
                    brightnessMode = activeBrightnessMode
                    syncVisibleBacklight()
                }
                HudAction.Close -> {
                    dismissedByUser = true
                    dismissedProbeTicks = 0
                    activePollTicks = 0
                    writeDismissedFlag()
                    sessionActive = false
                    lastMapTable = null
                    lastSnapshot = null
                    lastGameVersion = Gen3Version.UNKNOWN
                    cachedInitialSeed = null
                    lastState = null
                    brightnessMode = activeBrightnessMode
                    hideHud(restoreBacklight = true)
                    println("HUD dismissed by user")
                    return
                }
            }
            val snap = lastSnapshot
            val modifiers = EncounterModifiers.fromSession(
                version = lastGameVersion,
                party = state.party,
                repelMode = sessionState.repelMode,
                repelSteps = snap?.repelSteps ?: 0,
                fluteByte = snap?.fluteByte ?: 0,
                snapshot = snap
            )
            val updatedMapState = Gen3EncounterResolver.resolve(lastMapTable, sessionState.selectedEncounterMethod, modifiers)
            val enemy = sessionState.currentEnemy
            val enemyDexStatus = if (enemy != null && !enemy.isEgg && snap?.dexValid == true) {
                Gen3Pokedex.getStatus(enemy.speciesId, true, snap.dexOwned, snap.dexSeen)
            } else {
                DexStatus.UNKNOWN
            }
            val updated = state.copy(
                selectedTab = sessionState.selectedTab,
                enemy = enemy,
                autoModeEnabled = sessionState.autoModeEnabled,
                brightnessMode = brightnessMode,
                activeBrightnessMode = activeBrightnessMode,
                enemyCount = sessionState.currentEnemies.size,
                selectedEnemyIndex = sessionState.selectedEnemyIndex,
                anyEnemyShiny = sessionState.currentEnemies.any { it.isShiny },
                inBattle = sessionState.inBattle,
                mapValid = sessionState.currentMapValid,
                mapState = updatedMapState,
                battleKind = sessionState.lastBattleKind,
                enemyDexStatus = enemyDexStatus,
                showTechnicalInfo = sessionState.showTechnicalInfo,
                rngFrame = resolveUiRngFrame(
                    showTechnicalInfo = sessionState.showTechnicalInfo,
                    selectedTab = sessionState.selectedTab,
                    version = lastGameVersion,
                    snapshot = snap
                )
            )
            lastState = updated
            showAndRenderHud(updated)
        }
    }

    private fun updateCachedInitialSeed(version: Gen3Version, snapshot: MemorySnapshot) {
        if (version == Gen3Version.EMERALD) return
        val raw = snapshot.seed0 and 0xFFFF
        if (raw == 0) return
        val cached = cachedInitialSeed
        val needsRefresh = cached == null ||
            Gen3Rng.computeAdvances(cached.toLong(), snapshot.seed) >= Gen3Rng.MAX_PLAUSIBLE_ADVANCES
        if (needsRefresh && Gen3Rng.computeAdvances(raw.toLong(), snapshot.seed) < Gen3Rng.MAX_PLAUSIBLE_ADVANCES) {
            cachedInitialSeed = raw
        }
    }

    private fun resolveUiRngFrame(
        showTechnicalInfo: Boolean,
        selectedTab: Int,
        version: Gen3Version,
        snapshot: MemorySnapshot?
    ): RngFrameInfo? {
        if (!showTechnicalInfo || selectedTab == HudSessionState.MAP_TAB || snapshot == null) {
            return null
        }
        return Gen3Rng.resolveFrame(
            version = version,
            currentSeed = snapshot.seed,
            rawSeed0 = snapshot.seed0,
            cachedSeed0 = cachedInitialSeed
        )
    }

    private fun consumeReopenSignal(): Boolean {
        val f = File(REOPEN_SIGNAL_PATH)
        if (!f.exists()) return false
        runCatching { f.delete() }
        return true
    }

    private fun writeDismissedFlag() {
        runCatching {
            val f = File(DISMISSED_FLAG_PATH)
            f.writeText("1")
            f.setReadable(true, false)
        }
    }

    private fun clearDismissedFlag() {
        runCatching { File(DISMISSED_FLAG_PATH).delete() }
    }
}
