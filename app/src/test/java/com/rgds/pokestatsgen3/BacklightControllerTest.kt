package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Test

class BacklightControllerTest {

    @Test
    fun syncComputesExpectedTargetsAndSkipsRedundantWrites() {
        var top = 100
        var bottom = 100
        val writes = mutableListOf<Int>()

        val controller = BacklightController(
            intReader = { path, fallback ->
                when (path) {
                    BacklightController.TOP_BRIGHTNESS_PATH -> top
                    BacklightController.BOTTOM_BRIGHTNESS_PATH -> bottom
                    else -> fallback
                }
            },
            brightnessWriter = { value ->
                writes.add(value)
                bottom = value
                true
            }
        )

        // DIM: 45% of 100 = 45
        controller.sync(BrightnessMode.DIM, overlayVisible = true)
        assertEquals(listOf(45), writes)

        // Redundant sync when bottom already equals target -> no write
        controller.sync(BrightnessMode.DIM, overlayVisible = true)
        assertEquals(listOf(45), writes)

        // DIM floor of 8 when top is low (10 * 45 / 100 = 4 -> coerced to 8)
        top = 10
        controller.sync(BrightnessMode.DIM, overlayVisible = true)
        assertEquals(listOf(45, 8), writes)

        // SYNC matches top directly
        top = 120
        controller.sync(BrightnessMode.SYNC, overlayVisible = true)
        assertEquals(listOf(45, 8, 120), writes)

        // SLEEP writes 0
        controller.sync(BrightnessMode.SLEEP, overlayVisible = true)
        assertEquals(listOf(45, 8, 120, 0), writes)

        // Hidden overlay writes 0 regardless of mode
        bottom = 120
        controller.sync(BrightnessMode.SYNC, overlayVisible = false)
        assertEquals(listOf(45, 8, 120, 0, 0), writes)

        // Top == 0 -> target 0
        bottom = 50
        top = 0
        controller.sync(BrightnessMode.DIM, overlayVisible = true)
        assertEquals(listOf(45, 8, 120, 0, 0, 0), writes)
    }

    @Test
    fun restoreToTopWritesOnlyWhenNeededAndIgnoresNonPositiveTop() {
        var top = 0
        var bottom = 45
        val writes = mutableListOf<Int>()

        val controller = BacklightController(
            intReader = { path, fallback ->
                when (path) {
                    BacklightController.TOP_BRIGHTNESS_PATH -> top
                    BacklightController.BOTTOM_BRIGHTNESS_PATH -> bottom
                    else -> fallback
                }
            },
            brightnessWriter = { value ->
                writes.add(value)
                bottom = value
                true
            }
        )

        // Top <= 0 -> no write
        controller.restoreToTop()
        assertEquals(emptyList<Int>(), writes)

        // Top > 0 and differs from bottom -> restores
        top = 160
        controller.restoreToTop()
        assertEquals(listOf(160), writes)

        // Already equal -> no write
        controller.restoreToTop()
        assertEquals(listOf(160), writes)
    }
}
