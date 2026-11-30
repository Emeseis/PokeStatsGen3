package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HudPreferencesTest {

    @Test
    fun loadsDefaultsWhenMissingAndPersistsRoundTripNeverRestoringSleep() {
        val tmpDir = kotlin.io.path.createTempDirectory("pokestats_prefs_test").toFile()
        try {
            val conf = File(tmpDir, "pokestatsgen3.conf")
            val prefs = HudPreferences(conf)

            // Missing file returns defaults
            val defaults = prefs.load()
            assertTrue(defaults.autoModeEnabled)
            assertEquals(BrightnessMode.DIM, defaults.brightnessMode)
            assertEquals(RepelMode.AUTO, defaults.repelMode)

            // Save and reload custom preferences
            prefs.save(HudPrefsData(autoModeEnabled = false, brightnessMode = BrightnessMode.SYNC, repelMode = RepelMode.PREVIEW))
            val loaded = prefs.load()
            assertFalse(loaded.autoModeEnabled)
            assertEquals(BrightnessMode.SYNC, loaded.brightnessMode)
            assertEquals(RepelMode.PREVIEW, loaded.repelMode)

            // SLEEP brightness is coerced back to DIM on save and load
            prefs.save(HudPrefsData(autoModeEnabled = true, brightnessMode = BrightnessMode.SLEEP, repelMode = RepelMode.OFF))
            val reloadedNoSleep = prefs.load()
            assertTrue(reloadedNoSleep.autoModeEnabled)
            assertEquals(BrightnessMode.DIM, reloadedNoSleep.brightnessMode)
            assertEquals(RepelMode.OFF, reloadedNoSleep.repelMode)

            conf.writeText("auto=false\nbrightness=SLEEP\nrepel=INVALID\n")
            val sanitized = prefs.load()
            assertFalse(sanitized.autoModeEnabled)
            assertEquals(BrightnessMode.DIM, sanitized.brightnessMode)
            assertEquals(RepelMode.OFF.let { RepelMode.AUTO }, sanitized.repelMode)
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
