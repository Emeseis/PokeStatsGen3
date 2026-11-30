package com.rgds.pokestatsgen3

import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

object HudFormatting {
    fun formatRateMultiplier(mult: Double): String {
        val rounded = round(mult * 100.0) / 100.0
        val whole = rounded.toInt()
        return if (abs(rounded - whole) < 0.02) {
            "${whole}\u00D7"
        } else {
            "%.2f".format(Locale.US, rounded).trimEnd('0').trimEnd('.') + "\u00D7"
        }
    }

    fun formatPercent(percent: Double): String {
        val rounded = round(percent * 10.0) / 10.0
        val whole = rounded.toInt()
        return if (abs(rounded - whole) < 0.05) {
            "${whole}%"
        } else {
            "%.1f%%".format(Locale.US, rounded)
        }
    }
}

data class OverlayUiState(
    val gameShortName: String,
    val selectedTab: Int,
    val party: List<DecodedPokemon?>,
    val enemy: DecodedPokemon?,
    val autoModeEnabled: Boolean,
    val brightnessMode: BrightnessMode,
    val activeBrightnessMode: BrightnessMode,
    val gameVersion: Gen3Version = Gen3Version.UNKNOWN,
    val enemyCount: Int = if (enemy != null) 1 else 0,
    val selectedEnemyIndex: Int = 0,
    val anyEnemyShiny: Boolean = enemy?.isShiny == true,
    val inBattle: Boolean = false,
    val mapValid: Boolean = false,
    val mapState: ResolvedMapMethod? = null,
    val battleKind: BattleKind = BattleKind.NONE,
    val enemyDexStatus: DexStatus = DexStatus.UNKNOWN
)

sealed class HudAction {
    data class SelectTab(val index: Int) : HudAction()
    data class SelectEncounterMethod(val method: EncounterMethod) : HudAction()
    data object CycleRepelMode : HudAction()
    data object ToggleAutoMode : HudAction()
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

    val tabRects: List<HudRect> = buildList(8) {
        var x = 10f
        for (i in 0 until 7) {
            val w = if (i == 0) 58f else 44f
            add(HudRect(x, 12f, x + w, 48f))
            x += w + 5f
        }
        // Index 7: MAP tab cleanly spaced between P6 (ends at 362) and gameBadgeRect (starts at 476)
        add(HudRect(374f, 12f, 438f, 48f))
    }

    val gameBadgeRect = HudRect(476f, 12f, 584f, 48f)
    val closeRect = HudRect(592f, 12f, 630f, 48f)
    val headerRect = HudRect(10f, 56f, 630f, 126f)
    val shinyBadgeRect = HudRect(552f, 64f, 618f, 84f)
    val statsCardRect = HudRect(10f, 134f, 316f, 414f)
    val typeDefenseCardRect = HudRect(324f, 134f, 630f, 414f)
    val typeDefenseBodyRect = HudRect(334f, 172f, 620f, 370f)
    val mapCardRect = HudRect(10f, 134f, 630f, 414f)
    val mapBodyRect = HudRect(18f, 172f, 622f, 372f)
    val repelPillRect = HudRect(500f, 92f, 620f, 118f)

    val autoModeRect = HudRect(10f, 424f, 211f, 470f)
    val brightnessRect = HudRect(219f, 424f, 421f, 470f)
    val sleepRect = HudRect(429f, 424f, 630f, 470f)

    fun methodPillRects(methods: List<EncounterMethod>): List<Pair<EncounterMethod, HudRect>> {
        if (methods.isEmpty()) return emptyList()
        val startX = 22f
        val top = 92f
        val bottom = 118f
        val pillWidth = 68f
        val gap = 8f
        return methods.mapIndexed { idx, method ->
            val left = startX + idx * (pillWidth + gap)
            method to HudRect(left, top, left + pillWidth, bottom)
        }
    }

    fun hitTest(x: Float, y: Float, state: OverlayUiState): HudAction? {
        if (state.brightnessMode == BrightnessMode.SLEEP) {
            return HudAction.Wake
        }

        for (i in tabRects.indices) {
            if (tabRects[i].containsWithSlop(x, y, TOUCH_SLOP)) {
                val available = when (i) {
                    HudSessionState.WILD_TAB -> state.enemy != null
                    HudSessionState.MAP_TAB -> state.mapValid
                    else -> state.party.getOrNull(i - 1) != null
                }
                return if (available || i == state.selectedTab) {
                    HudAction.SelectTab(i)
                } else {
                    null
                }
            }
        }

        if (state.selectedTab == HudSessionState.MAP_TAB && state.mapState != null) {
            for ((method, rect) in methodPillRects(state.mapState.availableMethods)) {
                if (rect.containsWithSlop(x, y, TOUCH_SLOP)) {
                    return HudAction.SelectEncounterMethod(method)
                }
            }
            if (state.mapState.availableMethods.isNotEmpty() &&
                state.mapState.repelApplicable &&
                repelPillRect.containsWithSlop(x, y, TOUCH_SLOP)
            ) {
                return HudAction.CycleRepelMode
            }
        }

        if (closeRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.Close
        if (autoModeRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.ToggleAutoMode
        if (brightnessRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.CycleBrightness
        if (sleepRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.Sleep
        return null
    }
}
