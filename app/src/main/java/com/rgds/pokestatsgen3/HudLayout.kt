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

    fun formatRngFrameLabel(rngFrame: RngFrameInfo?): String {
        if (rngFrame == null) return ""
        return when {
            rngFrame.advances != null && rngFrame.initialSeed != null && rngFrame.initialSeed != 0 ->
                "S0: %04X  Advances: %,d".format(Locale.US, rngFrame.initialSeed, rngFrame.advances)
            rngFrame.advances != null ->
                "Advances: %,d".format(Locale.US, rngFrame.advances)
            else ->
                "Seed: %08X".format(Locale.US, rngFrame.seed)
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
    val enemyDexStatus: DexStatus = DexStatus.UNKNOWN,
    val showTechnicalInfo: Boolean = false,
    val rngFrame: RngFrameInfo? = null,
    val enemyIsPreview: Boolean = false,
    val daycareStep: Int? = null
) {
    internal fun hasSameVisibleContent(other: OverlayUiState?): Boolean {
        if (other == null || brightnessMode != other.brightnessMode) return false
        if (brightnessMode == BrightnessMode.SLEEP) return true
        if (gameShortName != other.gameShortName || gameVersion != other.gameVersion ||
            selectedTab != other.selectedTab || autoModeEnabled != other.autoModeEnabled ||
            activeBrightnessMode != other.activeBrightnessMode || inBattle != other.inBattle ||
            mapValid != other.mapValid || battleKind != other.battleKind ||
            (enemy == null) != (other.enemy == null) || enemyCount != other.enemyCount ||
            selectedEnemyIndex != other.selectedEnemyIndex ||
            (anyEnemyShiny || enemy?.isShiny == true) != (other.anyEnemyShiny || other.enemy?.isShiny == true)
        ) return false
        if (party.indices.any { (party[it] == null) != (other.party.getOrNull(it) == null) } ||
            party.size != other.party.size
        ) return false

        if (selectedTab == HudSessionState.MAP_TAB) return mapState == other.mapState
        val viewingEnemy = selectedTab == HudSessionState.WILD_TAB
        val mon = if (viewingEnemy) enemy else party.getOrNull(selectedTab - 1)
        val previous = if (viewingEnemy) other.enemy else other.party.getOrNull(selectedTab - 1)
        return mon == previous && showTechnicalInfo == other.showTechnicalInfo &&
            (!showTechnicalInfo || rngFrame == other.rngFrame) &&
            (!viewingEnemy || (enemyDexStatus == other.enemyDexStatus && enemyIsPreview == other.enemyIsPreview)) &&
            (mon?.isEgg != true || (party == other.party && daycareStep == other.daycareStep))
    }
}

sealed class HudAction {
    data class SelectTab(val index: Int) : HudAction()
    data class SelectEncounterMethod(val method: EncounterMethod) : HudAction()
    data object CycleRepelMode : HudAction()
    data object ToggleTechnicalInfo : HudAction()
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
    const val TAB_GAP = 6f

    val visualTabOrder: IntArray = intArrayOf(
        HudSessionState.MAP_TAB,
        HudSessionState.WILD_TAB,
        1, 2, 3, 4, 5, 6
    )

    val tabRects: List<HudRect> = run {
        val rects = arrayOfNulls<HudRect>(8)
        var x = 10f
        for (tabIndex in visualTabOrder) {
            val w = when (tabIndex) {
                HudSessionState.MAP_TAB, HudSessionState.WILD_TAB -> 58f
                else -> 44f
            }
            rects[tabIndex] = HudRect(x, 12f, x + w, 48f)
            x += w + TAB_GAP
        }
        rects.map { it!! }
    }

    val closeRect = HudRect(592f, 12f, 630f, 48f)
    val gameBadgeRect = HudRect(tabRects.maxOf { it.right }, 12f, closeRect.left, 48f)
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

        val hitTab = visualTabOrder.firstOrNull { i -> tabRects[i].containsWithSlop(x, y, 0f) }
            ?: visualTabOrder
                .filter { i -> tabRects[i].containsWithSlop(x, y, TOUCH_SLOP) }
                .minByOrNull { i ->
                    val rect = tabRects[i]
                    when {
                        x < rect.left -> rect.left - x
                        x > rect.right -> x - rect.right
                        else -> 0f
                    }
                }
        if (hitTab != null) {
            val available = when (hitTab) {
                HudSessionState.WILD_TAB -> state.enemy != null
                HudSessionState.MAP_TAB -> state.mapValid
                else -> state.party.getOrNull(hitTab - 1) != null
            }
            return if (available || hitTab == state.selectedTab) {
                HudAction.SelectTab(hitTab)
            } else {
                null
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
        } else if (state.selectedTab != HudSessionState.MAP_TAB) {
            val activeMon = if (state.selectedTab == HudSessionState.WILD_TAB) {
                state.enemy
            } else {
                state.party.getOrNull(state.selectedTab - 1)
            }
            if (activeMon != null && headerRect.containsWithSlop(x, y, 0f)) {
                return HudAction.ToggleTechnicalInfo
            }
        }

        if (closeRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.Close
        if (autoModeRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.ToggleAutoMode
        if (brightnessRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.CycleBrightness
        if (sleepRect.containsWithSlop(x, y, TOUCH_SLOP)) return HudAction.Sleep
        return null
    }
}
