package com.rgds.pokestatsgen3

import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class TouchGrabber(
    private val binaryPath: String,
    private val deviceName: String,
    private val onTap: (Float, Float) -> Unit,
    private val isDaemonRunning: () -> Boolean
) {
    private val touchLock = Any()
    private var touchProcess: Process? = null
    private var touchThread: Thread? = null
    private var lastStartAttemptNs: Long = 0L

    fun start() {
        synchronized(touchLock) {
            if (touchProcess?.isAlive == true) return
            stopLocked()
            launchLocked()
        }
    }

    fun ensureRunning() {
        synchronized(touchLock) {
            if (touchProcess?.isAlive == true) return
            val nowNs = System.nanoTime()
            if (nowNs - lastStartAttemptNs < RESTART_BACKOFF_NS) return
            stopLocked()
            launchLocked()
        }
    }

    fun stop() {
        synchronized(touchLock) {
            stopLocked()
        }
    }

    private fun launchLocked() {
        lastStartAttemptNs = System.nanoTime()
        try {
            val proc = ProcessBuilder(binaryPath, "--touch", deviceName)
                .redirectErrorStream(true)
                .start()
            touchProcess = proc
            touchThread = Thread {
                try {
                    BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { reader ->
                        while (isDaemonRunning()) {
                            val line = reader.readLine() ?: break
                            if (!line.startsWith("TAP ")) {
                                println("touch: $line")
                                continue
                            }
                            val parts = line.split(' ')
                            if (parts.size >= 3) {
                                val x = parts[1].toFloatOrNull() ?: continue
                                val y = parts[2].toFloatOrNull() ?: continue
                                onTap(x, y)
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

    private fun stopLocked() {
        val proc = touchProcess
        touchProcess = null
        touchThread = null
        if (proc != null) {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(200, TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                }
            }
        }
    }

    companion object {
        private const val RESTART_BACKOFF_NS = 2_000_000_000L
    }
}
