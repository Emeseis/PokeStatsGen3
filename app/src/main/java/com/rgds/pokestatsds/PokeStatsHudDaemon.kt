package com.rgds.pokestatsds

import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Looper
import android.os.Process
import android.view.Surface
import android.view.SurfaceControl
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.lang.reflect.Method
import kotlin.system.exitProcess

object PokeStatsHudDaemon {
    private const val HUD_LAYER_Z = 2147483000
    private const val BOTTOM_LAYER_STACK = 0
    private const val ACTIVE_POLL_MS = 150L
    private const val IDLE_POLL_MS = 1500L
    private const val DISMISSED_POLL_MS = 250L
    private const val TOUCH_DEVICE_NAME = "gt9xx-0"
    const val REOPEN_SIGNAL_PATH = "/data/local/tmp/pokestatsds_show"
    const val DISMISSED_FLAG_PATH = "/data/local/tmp/pokestatsds_dismissed"

    private val lock = Any()
    private lateinit var binaryPath: String
    private lateinit var memoryReader: MemoryReader
    private val backlightController = BacklightController()

    private var surfaceControl: SurfaceControl? = null
    private var hudSurface: Surface? = null
    private var hudVisible = false

    private var touchProcess: java.lang.Process? = null
    private var touchThread: Thread? = null

    private var sessionActive = false
    private var dismissedByUser = false
    private var dismissedProbeTicks = 0
    private var gameIdentifiedByRom = false
    private var hadValidParty = false
    private var detectedGame: Gen3GameConfig? = null
    private var lastRomPath = ""
    private var lastGameCode = ""

    private var selectedTab = 1
    private var lastPartyTab = 1
    private var autoWildEnabled = false
    private var lastEnemySignature: String? = null
    private var wasEnemyAlive = false
    private var activeBrightnessMode = BrightnessMode.SYNC
    private var brightnessMode = BrightnessMode.SYNC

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
    @Suppress("DEPRECATION")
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
        memoryReader = MemoryReader(binaryPath, useSu = false)

        clearDismissedFlag()
        runCatching { File(REOPEN_SIGNAL_PATH).delete() }

        Runtime.getRuntime().addShutdownHook(Thread {
            running = false
            synchronized(lock) {
                clearDismissedFlag()
                hideHud(restoreBacklight = sessionActive && brightnessMode != BrightnessMode.SYNC)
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
                dismissedByUser = false
                dismissedProbeTicks = 0
                clearDismissedFlag()
            }
            println("HUD reopen requested")
        }

        if (isSystemPaused()) {
            onPausedOrInactive(restoreOnWake = false)
            return false
        }

        if (dismissedByUser) {
            dismissedProbeTicks++
            if (dismissedProbeTicks < 6) {
                return false
            }
            dismissedProbeTicks = 0
        }

        val probe = memoryReader.probe()
        if (probe == null || !probe.isReady) {
            detectedGame = null
            lastRomPath = ""
            lastGameCode = ""
            if (dismissedByUser) {
                dismissedByUser = false
                dismissedProbeTicks = 0
                clearDismissedFlag()
            }
            onPausedOrInactive(restoreOnWake = true)
            return false
        }

        if (probe.romPath != lastRomPath || probe.gameCode != lastGameCode) {
            detectedGame = null
            gameIdentifiedByRom = false
            hadValidParty = false
            lastEnemySignature = null
            wasEnemyAlive = false
            if (dismissedByUser) {
                dismissedByUser = false
                dismissedProbeTicks = 0
                clearDismissedFlag()
            }
            lastRomPath = probe.romPath
            lastGameCode = probe.gameCode
        }

        if (dismissedByUser) {
            return false
        }

        val game = resolveGameConfig(probe)
        if (game == null) {
            onPausedOrInactive(restoreOnWake = true)
            return false
        }

        val snapshot = memoryReader.readSnapshot(game)
        if (snapshot == null || !snapshot.isOk) {
            onPausedOrInactive(restoreOnWake = true)
            return false
        }

        val party = if (snapshot.partyCount in 1..Gen3Decoder.PARTY_SIZE) {
            Gen3Decoder.decodeParty(snapshot.partyBytes, snapshot.partyCount, game.isJapanese)
        } else {
            List(Gen3Decoder.PARTY_SIZE) { null }
        }
        val hasParty = party.any { it != null }

        if (!hasParty && !gameIdentifiedByRom) {
            onPausedOrInactive(restoreOnWake = true)
            return false
        }

        val enemy = Gen3Decoder.decodePokemon(snapshot.enemyBytes, 0, game.isJapanese)
        val enemySignature = enemy?.let { "${it.pidHex}:${it.tid}:${it.sid}:${it.speciesId}:${it.level}" }
        val enemyAlive = enemy != null && enemy.currentHp > 0

        synchronized(lock) {
            sessionActive = true
            val justGotFirstPokemon = !hadValidParty && hasParty
            val isNewEnemy = enemyAlive && (enemySignature != lastEnemySignature || !wasEnemyAlive)

            if (!hasParty || justGotFirstPokemon) {
                selectedTab = 1
                lastPartyTab = 1
            } else if (autoWildEnabled && isNewEnemy) {
                selectedTab = 0
            } else if (enemy == null && lastEnemySignature != null && selectedTab == 0) {
                selectedTab = findBestPartyTab(party)
            }

            hadValidParty = hasParty
            lastEnemySignature = enemySignature
            wasEnemyAlive = enemyAlive

            if (hasParty && selectedTab != 0 && party.getOrNull(selectedTab - 1) == null) {
                selectedTab = findBestPartyTab(party)
            }

            val uiState = OverlayUiState(
                gameShortName = game.shortName,
                selectedTab = selectedTab,
                party = party,
                enemy = enemy,
                autoWildEnabled = autoWildEnabled,
                brightnessMode = brightnessMode,
                activeBrightnessMode = activeBrightnessMode
            )
            lastState = uiState
            showAndRenderHud(uiState)
            backlightController.sync(brightnessMode, overlayVisible = true)
        }
        return true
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

    private fun findBestPartyTab(party: List<DecodedPokemon?>): Int {
        if (lastPartyTab in 1..Gen3Decoder.PARTY_SIZE && party.getOrNull(lastPartyTab - 1) != null) {
            return lastPartyTab
        }
        val idx = party.indexOfFirst { it != null }
        return if (idx >= 0) idx + 1 else 1
    }

    private fun onPausedOrInactive(restoreOnWake: Boolean) {
        synchronized(lock) {
            if (!sessionActive && !hudVisible) return
            val shouldRestore = restoreOnWake && sessionActive && brightnessMode != BrightnessMode.SYNC
            sessionActive = false
            lastState = null
            if (restoreOnWake) {
                hadValidParty = false
                lastEnemySignature = null
                wasEnemyAlive = false
                brightnessMode = activeBrightnessMode
            }
            hideHud(restoreBacklight = shouldRestore)
        }
    }

    private fun ensureSurface(): Surface? {
        hudSurface?.let { if (it.isValid) return it }
        releaseSurface()

        return try {
            val sc = SurfaceControl.Builder()
                .setName("PokeStatsDSHud")
                .setBufferSize(HudCanvasRenderer.WIDTH, HudCanvasRenderer.HEIGHT)
                .setFormat(PixelFormat.RGBA_8888)
                .build()
            val surface = Surface(sc)
            surfaceControl = sc
            hudSurface = surface
            surface
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    private fun releaseSurface() {
        runCatching { hudSurface?.release() }
        runCatching { surfaceControl?.release() }
        hudSurface = null
        surfaceControl = null
        hudVisible = false
        lastDrawnState = null
    }

    private fun showAndRenderHud(state: OverlayUiState) {
        val sc: SurfaceControl
        val surface = ensureSurface() ?: return
        sc = surfaceControl ?: return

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
                releaseSurface()
                return
            }
        }

        if (!hudVisible) {
            val tx = SurfaceControl.Transaction()
            tx.setLayer(sc, HUD_LAYER_Z)
            tx.setPosition(sc, 0f, 0f)
            tx.setAlpha(sc, 1.0f)
            runCatching { setLayerStackMethod?.invoke(tx, sc, BOTTOM_LAYER_STACK) }
            tx.setVisibility(sc, true)
            tx.apply()
            hudVisible = true
            startTouchGrab()
            println("HUD shown on layerStack=$BOTTOM_LAYER_STACK (z=$HUD_LAYER_Z)")
        }
    }

    private fun hideHud(restoreBacklight: Boolean) {
        stopTouchGrab()
        val sc = surfaceControl
        if (hudVisible && sc != null) {
            runCatching {
                val tx = SurfaceControl.Transaction()
                tx.setVisibility(sc, false)
                tx.apply()
            }
            println("HUD hidden")
        }
        hudVisible = false
        lastDrawnState = null
        if (restoreBacklight) {
            backlightController.restoreToTop()
        }
    }

    private fun startTouchGrab() {
        if (touchProcess?.isAlive == true) return
        stopTouchGrab()

        try {
            val proc = ProcessBuilder(binaryPath, "--touch", TOUCH_DEVICE_NAME)
                .redirectErrorStream(true)
                .start()
            touchProcess = proc
            touchThread = Thread {
                try {
                    BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { reader ->
                        while (running) {
                            val line = reader.readLine() ?: break
                            if (!line.startsWith("TAP ")) { println("touch: $line"); continue }
                            if (line.startsWith("TAP ")) {
                                val parts = line.split(' ')
                                if (parts.size >= 3) {
                                    val x = parts[1].toFloatOrNull() ?: continue
                                    val y = parts[2].toFloatOrNull() ?: continue
                                    handleTap(x, y)
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }.apply {
                isDaemon = true
                name = "PokeStatsTouch"
                start()
            }
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }

    private fun stopTouchGrab() {
        val proc = touchProcess
        touchProcess = null
        touchThread = null
        if (proc != null) {
            runCatching { proc.destroy() }
            runCatching {
                if (proc.isAlive) proc.destroyForcibly()
            }
        }
    }

    private fun handleTap(x: Float, y: Float) {
        synchronized(lock) {
            val state = lastState ?: return
            val action = HudCanvasRenderer.hitTest(x, y, state) ?: return
            println("TAP $x $y -> $action")
            when (action) {
                is HudAction.SelectTab -> {
                    selectedTab = action.index
                    if (action.index in 1..Gen3Decoder.PARTY_SIZE) {
                        lastPartyTab = action.index
                    }
                }
                HudAction.ToggleAutoWild -> {
                    autoWildEnabled = !autoWildEnabled
                }
                HudAction.CycleBrightness -> {
                    activeBrightnessMode = if (activeBrightnessMode == BrightnessMode.SYNC) {
                        BrightnessMode.DIM
                    } else {
                        BrightnessMode.SYNC
                    }
                    brightnessMode = activeBrightnessMode
                    backlightController.sync(brightnessMode, overlayVisible = true)
                }
                HudAction.Sleep -> {
                    brightnessMode = BrightnessMode.SLEEP
                    backlightController.sync(brightnessMode, overlayVisible = true)
                }
                HudAction.Wake -> {
                    brightnessMode = activeBrightnessMode
                    backlightController.sync(brightnessMode, overlayVisible = true)
                }
                HudAction.Close -> {
                    dismissedByUser = true
                    dismissedProbeTicks = 0
                    writeDismissedFlag()
                    sessionActive = false
                    lastState = null
                    brightnessMode = activeBrightnessMode
                    hideHud(restoreBacklight = true)
                    println("HUD dismissed by user")
                    return
                }
            }
            val updated = state.copy(
                selectedTab = selectedTab,
                autoWildEnabled = autoWildEnabled,
                brightnessMode = brightnessMode,
                activeBrightnessMode = activeBrightnessMode
            )
            lastState = updated
            showAndRenderHud(updated)
        }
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