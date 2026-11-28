package com.rgds.pokestatsgen3

import java.io.File

enum class BrightnessMode(val label: String) {
    SYNC("Sync"),
    DIM("Dim"),
    SLEEP("Sleep")
}

class BacklightController {
    private var lastBottomWritten: Int = -1

    fun readTopBrightness(): Int = readIntFile(TOP_BRIGHTNESS_PATH, -1)

    fun readBottomBrightness(): Int = readIntFile(BOTTOM_BRIGHTNESS_PATH, -1)

    fun sync(mode: BrightnessMode, overlayVisible: Boolean) {
        val target = computeTargetBrightness(mode, overlayVisible)
        if (target < 0) return

        val currentBottom = readBottomBrightness()
        if (currentBottom == target && lastBottomWritten == target) return
        if (currentBottom == target && target == 0) {
            lastBottomWritten = 0
            return
        }

        if (writeBottomBrightness(target)) {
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
        if (writeBottomBrightness(top)) {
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

    private fun readIntFile(path: String, fallback: Int): Int {
        return try {
            File(path).readText().trim().toIntOrNull() ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun writeBottomBrightness(value: Int): Boolean {
        val clamped = value.coerceIn(0, 255)
        return try {
            val file = File(BOTTOM_BRIGHTNESS_PATH)
            if (file.canWrite()) {
                file.writeText("$clamped\n")
                true
            } else {
                val proc = ProcessBuilder("su", "-c", "echo $clamped > $BOTTOM_BRIGHTNESS_PATH")
                    .redirectErrorStream(true)
                    .start()
                proc.waitFor() == 0
            }
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val TOP_BRIGHTNESS_PATH = "/sys/class/backlight/backlight1/brightness"
        const val BOTTOM_BRIGHTNESS_PATH = "/sys/class/backlight/backlight/brightness"
    }
}