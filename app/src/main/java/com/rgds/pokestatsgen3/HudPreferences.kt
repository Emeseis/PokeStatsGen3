package com.rgds.pokestatsgen3

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class HudPrefsData(
    val autoModeEnabled: Boolean = HudSessionState.DEFAULT_AUTO_MODE,
    val brightnessMode: BrightnessMode = BrightnessMode.DIM,
    val repelMode: RepelMode = RepelMode.AUTO
)

class HudPreferences(
    private val file: File = File(DEFAULT_PATH)
) {
    fun load(): HudPrefsData {
        if (!file.exists()) return HudPrefsData()
        return try {
            var auto = HudSessionState.DEFAULT_AUTO_MODE
            var brightness = BrightnessMode.DIM
            var repel = RepelMode.AUTO
            file.forEachLine(Charsets.UTF_8) { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val eq = line.indexOf('=')
                if (eq <= 0) return@forEachLine
                val key = line.substring(0, eq).trim()
                val value = line.substring(eq + 1).trim()
                when (key) {
                    "auto" -> value.toBooleanStrictOrNull()?.let { auto = it }
                    "brightness" -> {
                        val parsed = BrightnessMode.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                        if (parsed != null && parsed != BrightnessMode.SLEEP) {
                            brightness = parsed
                        }
                    }
                    "repel" -> {
                        RepelMode.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }?.let { repel = it }
                    }
                }
            }
            HudPrefsData(autoModeEnabled = auto, brightnessMode = brightness, repelMode = repel)
        } catch (_: Throwable) {
            HudPrefsData()
        }
    }

    fun save(prefs: HudPrefsData) {
        val safeBrightness = if (prefs.brightnessMode == BrightnessMode.SLEEP) BrightnessMode.DIM else prefs.brightnessMode
        try {
            val directory = requireNotNull(file.absoluteFile.parentFile)
            directory.mkdirs()
            val temp = Files.createTempFile(directory.toPath(), file.name, ".tmp")
            try {
                val data = buildString {
                    appendLine("auto=${prefs.autoModeEnabled}")
                    appendLine("brightness=${safeBrightness.name}")
                    appendLine("repel=${prefs.repelMode.name}")
                }
                FileOutputStream(temp.toFile()).use { stream ->
                    stream.write(data.toByteArray(Charsets.UTF_8))
                    stream.fd.sync()
                }
                Files.move(temp, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temp)
            }
        } catch (e: Exception) {
            System.err.println("Could not save HUD preferences: ${e.message}")
        }
    }

    companion object {
        const val DEFAULT_PATH = "/data/local/tmp/pokestatsgen3.conf"
    }
}
