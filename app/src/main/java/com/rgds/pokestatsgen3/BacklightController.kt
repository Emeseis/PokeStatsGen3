package com.rgds.pokestatsgen3

import java.io.File
import java.util.concurrent.TimeUnit

enum class BrightnessMode(val label: String) {
    SYNC("Sync"),
    DIM("Dim"),
    SLEEP("Sleep")
}

class BacklightController(
    private val intReader: (String, Int) -> Int = ::readIntFile,
    private val brightnessWriter: (Int) -> Boolean = ::writeBottomBrightnessSysfs
) {
    private var lastBottomWritten: Int = -1

    fun readTopBrightness(): Int = intReader(TOP_BRIGHTNESS_PATH, -1)

    fun readBottomBrightness(): Int = intReader(BOTTOM_BRIGHTNESS_PATH, -1)

    fun sync(mode: BrightnessMode, overlayVisible: Boolean) {
        val target = computeTargetBrightness(mode, overlayVisible)
        if (target < 0) return

        val currentBottom = readBottomBrightness()
        if (currentBottom == target) {
            lastBottomWritten = target
            return
        }

        if (brightnessWriter(target)) {
            lastBottomWritten = target
        }
    }

    fun restoreToTop() {
        val top = readTopBrightness()
        if (top <= 0) return
        val currentBottom = readBottomBrightness()
        if (currentBottom == top) {
            lastBottomWritten = top
            return
        }
        if (brightnessWriter(top)) {
            lastBottomWritten = top
        }
    }

    private fun computeTargetBrightness(mode: BrightnessMode, overlayVisible: Boolean): Int {
        if (!overlayVisible || mode == BrightnessMode.SLEEP) return 0
        val top = readTopBrightness()
        if (top < 0) return -1
        if (top == 0) return 0
        return when (mode) {
            BrightnessMode.SYNC -> top
            BrightnessMode.DIM -> (top * 45 / 100).coerceAtLeast(8)
            BrightnessMode.SLEEP -> 0
        }
    }

    companion object {
        const val TOP_BRIGHTNESS_PATH = "/sys/class/backlight/backlight1/brightness"
        const val BOTTOM_BRIGHTNESS_PATH = "/sys/class/backlight/backlight/brightness"

        private fun readIntFile(path: String, fallback: Int): Int {
            return try {
                File(path).readText().trim().toIntOrNull() ?: fallback
            } catch (_: Exception) {
                fallback
            }
        }

        private fun writeBottomBrightnessSysfs(value: Int): Boolean {
            val clamped = value.coerceIn(0, 255)
            return try {
                val file = File(BOTTOM_BRIGHTNESS_PATH)
                if (file.canWrite()) {
                    file.writeText("$clamped\n")
                    true
                } else {
                    val nullFile = File("/dev/null")
                    val proc = ProcessBuilder("su", "-c", "echo $clamped > $BOTTOM_BRIGHTNESS_PATH")
                        .redirectOutput(ProcessBuilder.Redirect.to(nullFile))
                        .redirectError(ProcessBuilder.Redirect.to(nullFile))
                        .start()
                    proc.waitFor(2, TimeUnit.SECONDS) && proc.exitValue() == 0
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
