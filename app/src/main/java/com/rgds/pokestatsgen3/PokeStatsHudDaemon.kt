package com.rgds.pokestatsgen3

import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Looper
import android.os.Process
import android.view.Surface
import android.view.SurfaceControl
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

object PokeStatsHudDaemon {
    private const val HUD_LAYER_Z = 2147483000
    private const val BOTTOM_LAYER_STACK = 0
    private const val ACTIVE_POLL_MS = 150L
    private const val IDLE_POLL_MS = 1500L
    private const val MAX_IDLE_PROBE_MS = 5000L
    private const val DISMISSED_POLL_MS = 250L
    private const val DISMISSED_PROBE_INTERVAL_TICKS = 6
    private const val ACTIVE_PROBE_INTERVAL_TICKS = 10
    private const val TOUCH_DEVICE_NAME = "gt9xx-0"
    const val REOPEN_SIGNAL_PATH = "/data/local/tmp/pokestatsgen3_show"
    const val DISMISSED_FLAG_PATH = "/data/local/tmp/pokestatsgen3_dismissed"

    private data class Tap(val x: Float, val y: Float, val isCurrent: () -> Boolean)

    private val taps = ArrayBlockingQueue<Tap>(16)
    private val cleanedUp = CountDownLatch(1)
    private val partyDecoder = PokemonSlotCache()
    private val enemyDecoder = PokemonSlotCache()
    private lateinit var binaryPath: String
    private lateinit var memoryReader: MemoryReader
    private lateinit var touchGrabber: TouchGrabber
    private val backlightController = BacklightController()

    private var surfaceControl: SurfaceControl? = null
    private var hudSurface: Surface? = null
    private var hudVisible = false
    private var restoreBrightnessPending = false

    private var sessionActive = false
    private var dismissedByUser = false
    private var dismissedProbeTicks = 0
    private var activePollTicks = 0
    private var gameIdentity: GameIdentity? = null
    private var detectedGame: Gen3GameConfig? = null
    private var unstablePolls = 0
    private var idleProbeAtNs = 0L
    private var idleProbeIntervalMs = IDLE_POLL_MS
    private var systemWasPaused = false

    private val sessionState = HudSessionState()
    private val preferences = HudPreferences()
    private var activeBrightnessMode = BrightnessMode.DIM
    private var brightnessMode = BrightnessMode.DIM

    private var lastMapTable: MapEncounterTable? = null
    private var lastSnapshot: MemorySnapshot? = null
    private data class MapInput(
        val table: MapEncounterTable,
        val method: EncounterMethod?,
        val modifiers: EncounterModifiers
    )

    private var lastMapInput: MapInput? = null
    private var lastResolvedMap: ResolvedMapMethod? = null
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
            onTap = { x, y, isCurrent -> taps.offer(Tap(x, y, isCurrent)) },
            isDaemonRunning = { running }
        )

        clearDismissedFlag()
        runCatching { File(REOPEN_SIGNAL_PATH).delete() }

        val owner = Thread.currentThread()
        Runtime.getRuntime().addShutdownHook(Thread {
            running = false
            owner.interrupt()
            cleanedUp.await(2, TimeUnit.SECONDS)
        })

        println("PokeStatsHudDaemon started (uid=${Process.myUid()}, reader=$binaryPath)")
        try {
            while (running) {
                val active = try {
                    pollOnce()
                } catch (t: Throwable) {
                    t.printStackTrace()
                    onGameEnded()
                    false
                }
                val sleepMs = when {
                    active -> ACTIVE_POLL_MS
                    dismissedByUser -> DISMISSED_POLL_MS
                    idleProbeAtNs > 0 -> minOf(
                        IDLE_POLL_MS,
                        TimeUnit.NANOSECONDS.toMillis(idleProbeAtNs - System.nanoTime()).coerceAtLeast(0L) + 1L
                    )
                    else -> IDLE_POLL_MS
                }
                val nextPoll = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(sleepMs)
                while (running) {
                    val remaining = nextPoll - System.nanoTime()
                    if (remaining <= 0L) break
                    val tap = taps.poll(remaining, TimeUnit.NANOSECONDS) ?: break
                    try {
                        handleTap(tap)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        } catch (_: InterruptedException) {
            // The shutdown hook wakes the state owner so it can release its resources.
        } finally {
            running = false
            Thread.interrupted()
            try {
                clearDismissedFlag()
                hideHud(restoreBacklight = restoreBrightnessPending)
                memoryReader.close()
            } finally {
                cleanedUp.countDown()
            }
        }
    }

    private fun pollOnce(): Boolean {
        if (consumeReopenSignal()) {
            clearDismissedState()
            activePollTicks = 0
            resetIdleBackoff()
            println("HUD reopen requested")
        }

        if (isSystemPaused()) {
            systemWasPaused = true
            activePollTicks = 0
            onSystemPaused()
            return false
        }
        if (systemWasPaused) {
            systemWasPaused = false
            resetIdleBackoff()
        }

        if (!sessionActive) restoreBacklightIfPending()
        if (!sessionActive && !dismissedByUser && System.nanoTime() < idleProbeAtNs) return false

        if (dismissedByUser) {
            dismissedProbeTicks++
            if (dismissedProbeTicks < DISMISSED_PROBE_INTERVAL_TICKS) {
                return false
            }
            dismissedProbeTicks = 0
        }

        if (detectedGame == null || !sessionActive || dismissedByUser || activePollTicks >= ACTIVE_PROBE_INTERVAL_TICKS) {
            activePollTicks = 0
            val probe = memoryReader.probe()
            if (isSystemPaused()) {
                onSystemPaused()
                return false
            }
            if (probe?.status == "NO_PROCESS") {
                idleProbeAtNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(idleProbeIntervalMs)
                idleProbeIntervalMs = (idleProbeIntervalMs + IDLE_POLL_MS).coerceAtMost(MAX_IDLE_PROBE_MS)
                resetGameDetection()
                onGameEnded(clearDismissed = true)
                return false
            }
            resetIdleBackoff()
            val identity = probe?.identity
            val layout = identity?.let(Gen3Games::findConfirmedLayout)
            if (probe?.isReady != true || identity == null || layout == null) {
                resetGameDetection()
                onGameEnded(clearDismissed = true)
                return false
            }
            if (identity != gameIdentity) {
                onGameEnded(clearDismissed = true)
                gameIdentity = identity
                detectedGame = layout
            }
            if (dismissedByUser) return false
        }

        val activeGame = detectedGame ?: return false
        val snapshot = memoryReader.readSnapshot(activeGame)
        if (isSystemPaused()) {
            onSystemPaused()
            return false
        }
        if (snapshot?.status == "UNSTABLE" && sessionActive && unstablePolls++ < 2) return true
        unstablePolls = 0
        if (snapshot == null || !snapshot.isOk || snapshot.identity != gameIdentity) {
            resetGameDetection()
            onGameEnded(clearDismissed = true)
            return false
        }
        activePollTicks++
        val activeSnapshot = snapshot
        val partyCount = activeSnapshot.partyCount.takeIf { it in 1..Gen3Decoder.PARTY_SIZE } ?: 0
        val decodedParty = partyDecoder.decodeParty(activeSnapshot.partyBytes, partyCount, activeGame.isJapanese)
        val decodedEnemyState = Gen3BattleResolver.resolve(activeSnapshot, activeGame.isJapanese, enemyDecoder::decode)
        val mapTable = if (activeSnapshot.mapValid) {
            Gen3EncounterDatabase.getMap(activeGame.version, activeSnapshot.mapGroup, activeSnapshot.mapNum)
        } else {
            null
        }
        val activity = OverworldActivity.fromSnapshot(activeSnapshot, activeGame.version)

        if (!running) return false
        val stateSnapshot = sessionState.update(
            decodedParty = decodedParty,
            decodedEnemyState = decodedEnemyState,
            mapValid = activeSnapshot.mapValid,
            mapGroup = activeSnapshot.mapGroup,
            mapNum = activeSnapshot.mapNum,
            mapTable = mapTable,
            activity = activity
        )
        sessionActive = true
        lastMapTable = mapTable
        val previous = lastSnapshot
        lastSnapshot = if (previous != null &&
            activeSnapshot.dexOwned.contentEquals(previous.dexOwned) &&
            activeSnapshot.dexSeen.contentEquals(previous.dexSeen)
        ) {
            activeSnapshot.copy(dexOwned = previous.dexOwned, dexSeen = previous.dexSeen)
        } else {
            activeSnapshot
        }
        updateCachedInitialSeed(activeGame.version, activeSnapshot)
        renderCurrentState(stateSnapshot.party)
        syncVisibleBacklight()
        return true
    }

    private fun resetIdleBackoff() {
        idleProbeAtNs = 0L
        idleProbeIntervalMs = IDLE_POLL_MS
    }

    private fun renderCurrentState(party: List<DecodedPokemon?>) {
        val game = detectedGame ?: return
        val snap = lastSnapshot ?: return
        val enemy = sessionState.currentEnemy
        val selectedTab = sessionState.selectedTab
        val enemyDexStatus = if (selectedTab == HudSessionState.WILD_TAB && enemy != null &&
            !enemy.isEgg && snap.dexValid
        ) {
            Gen3Pokedex.getStatus(enemy.speciesId, true, snap.dexOwned, snap.dexSeen)
        } else {
            DexStatus.UNKNOWN
        }
        val uiState = OverlayUiState(
            gameShortName = game.shortName,
            selectedTab = selectedTab,
            party = party,
            enemy = enemy,
            autoModeEnabled = sessionState.autoModeEnabled,
            brightnessMode = brightnessMode,
            activeBrightnessMode = activeBrightnessMode,
            gameVersion = game.version,
            enemyCount = sessionState.currentEnemies.size,
            selectedEnemyIndex = sessionState.selectedEnemyIndex,
            anyEnemyShiny = sessionState.currentEnemies.any { it.isShiny },
            inBattle = sessionState.inBattle,
            mapValid = sessionState.currentMapValid,
            mapState = if (selectedTab == HudSessionState.MAP_TAB && brightnessMode != BrightnessMode.SLEEP) {
                resolveVisibleMap(game.version, party, snap)
            } else null,
            battleKind = sessionState.lastBattleKind,
            enemyDexStatus = enemyDexStatus,
            showTechnicalInfo = sessionState.showTechnicalInfo,
            enemyIsPreview = sessionState.currentEnemyIsPreview,
            daycareStep = snap.daycareStep,
            rngFrame = resolveUiRngFrame(sessionState.showTechnicalInfo, selectedTab, game.version, snap)
        )
        lastState = uiState
        showAndRenderHud(uiState)
    }

    private fun resolveVisibleMap(
        version: Gen3Version,
        party: List<DecodedPokemon?>,
        snap: MemorySnapshot
    ): ResolvedMapMethod? {
        val table = lastMapTable ?: return null
        val modifiers = EncounterModifiers.fromSession(
            version, party, sessionState.repelMode,
            snap.repelSteps.takeIf { snap.repelValid } ?: 0,
            snap.fluteByte.takeIf { snap.fluteValid } ?: 0,
            snap
        )
        val input = MapInput(table, sessionState.selectedEncounterMethod, modifiers)
        if (input != lastMapInput) {
            lastResolvedMap = Gen3EncounterResolver.resolve(input.table, input.method, input.modifiers)
            lastMapInput = input
        }
        return lastResolvedMap
    }

    private fun resetGameDetection() {
        detectedGame = null
        gameIdentity = null
        unstablePolls = 0
        activePollTicks = 0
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

    private fun onSystemPaused() {
        systemWasPaused = true
        if (!sessionActive && !hudVisible) return
        sessionActive = false
        lastState = null
        hideHud(restoreBacklight = getProp("sys.screen.state", "on") == "on" &&
            getProp("sys.gammaos.nano.screen_off", "0") != "1")
    }

    private fun onGameEnded(clearDismissed: Boolean = false) {
        val hadDismissedSession = dismissedByUser
        if (clearDismissed) clearDismissedState()
        if (!hadDismissedSession && !sessionActive && lastSnapshot == null && !hudVisible && !restoreBrightnessPending) return
        sessionActive = false
        lastMapTable = null
        lastSnapshot = null
        lastMapInput = null
        lastResolvedMap = null
        partyDecoder.clear()
        enemyDecoder.clear()
        cachedInitialSeed = null
        lastState = null
        activePollTicks = 0
        sessionState.resetForNewGame(preservePreferences = true)
        brightnessMode = activeBrightnessMode
        hideHud(restoreBacklight = restoreBrightnessPending)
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

        if (!hudVisible || !state.hasSameVisibleContent(lastDrawnState)) {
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

    private fun handleTap(tap: Tap) {
        if (!hudVisible || !tap.isCurrent()) return
        if (isSystemPaused()) {
            onSystemPaused()
            return
        }
        val (x, y) = tap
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
                lastMapInput = null
                lastResolvedMap = null
                cachedInitialSeed = null
                lastState = null
                brightnessMode = activeBrightnessMode
                hideHud(restoreBacklight = true)
                println("HUD dismissed by user")
                return
            }
        }
        renderCurrentState(state.party)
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
