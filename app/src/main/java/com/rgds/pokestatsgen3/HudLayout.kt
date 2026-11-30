package com.rgds.pokestatsgen3

data class OverlayUiState(
    val gameShortName: String,
    val selectedTab: Int,
    val party: List<DecodedPokemon?>,
    val enemy: DecodedPokemon?,
    val autoWildEnabled: Boolean,
    val brightnessMode: BrightnessMode,
    val activeBrightnessMode: BrightnessMode,
    val gameVersion: Gen3Version = Gen3Version.UNKNOWN,
    val enemyCount: Int = if (enemy != null) 1 else 0,
    val selectedEnemyIndex: Int = 0,
    val anyEnemyShiny: Boolean = enemy?.isShiny == true
)

sealed class HudAction {
    data class SelectTab(val index: Int) : HudAction()
    data object ToggleAutoWild : HudAction()
    data object CycleBrightness : HudAction()
    data object Sleep : HudAction()
    data object Wake : HudAction()
    data object Close : HudAction()
}

data class HudRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun containsWithSlop(x: Float, y: Float, slop: Float = 0f): Boolean {
        return x >= left - slop && x <= right + slop && y >= top - slop && y <= bottom + slop
    }
}

object HudLayout {
    const val WIDTH = 640
    const val HEIGHT = 480
    const val TOUCH_SLOP = 4f

    val tabRects: List<HudRect> = buildList(7) {
        var x = 10f
        for (i in 0 until 7) {
            val w = if (i == 0) 58f else 44f
            add(HudRect(x, 12f, x + w, 48f))
            x += w + 5f
        }
    }

    val gameBadgeRect = HudRect(476f, 12f, 584f, 48f)
    val closeRect = HudRect(592f, 12f, 630f, 48f)
    val headerRect = HudRect(10f, 56f, 630f, 126f)
    val shinyBadgeRect = HudRect(552f, 64f, 618f, 84f)
    val statsCardRect = HudRect(10f, 134f, 316f, 414f)
    val typeDefenseCardRect = HudRect(324f, 134f, 630f, 414f)
    val typeDefenseBodyRect = HudRect(334f, 172f, 620f, 370f)

    val autoWildRect = HudRect(10f, 424f, 211f, 470f)
    val brightnessRect = HudRect(219f, 424f, 421f, 470f)
    val sleepRect = HudRect(429f, 424f, 630f, 470f)

    fun hitTest(x: Float, y: Float, state: OverlayUiState): HudAction? {
        if (state.brightnessMode == BrightnessMode.SLEEP) {
            return HudAction.Wake
        }

        for (i in tabRects.indices) {
            if (tabRects[i].containsWithSlop(x, y, TOUCH_SLOP)) {
                val mon = if (i == 0) state.enemy else state.party.getOrNull(i - 1)
                return if (mon != null || i == state.selectedTab) {
                    HudAction.SelectTab(i)
                } else {
                    null
                }
            }
        }

        if (closeRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.Close
        if (autoWildRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.ToggleAutoWild
        if (brightnessRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.CycleBrightness
        if (sleepRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.Sleep
        return null
    }
}
