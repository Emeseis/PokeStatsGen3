package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HudLayoutTest {

    private fun fakeMon(pid: Long): DecodedPokemon {
        val stats = PokemonStats(20, 10, 10, 10, 10, 10)
        return DecodedPokemon(
            personality = pid,
            otId = 0x12345678L,
            tid = 0x5678,
            sid = 0x1234,
            nickname = "TEST",
            otName = "PLAYER",
            speciesId = 283,
            speciesName = "Mudkip",
            level = 5,
            currentHp = 20,
            stats = stats,
            ivs = stats,
            evs = PokemonStats(0, 0, 0, 0, 0, 0),
            nature = Gen3Decoder.getNature(0),
            hiddenPower = HiddenPower("DARK", 50),
            shinyValue = 100,
            isShiny = false,
            experience = 100L,
            moves = listOf(1, 0, 0, 0),
            pp = listOf(35, 0, 0, 0),
            isEgg = false,
            checksumValid = true
        )
    }

    private fun makeState(
        selectedTab: Int = 1,
        hasEnemy: Boolean = true,
        partySlots: Int = 2,
        brightnessMode: BrightnessMode = BrightnessMode.DIM
    ): OverlayUiState {
        val party = List(Gen3Decoder.PARTY_SIZE) { i ->
            if (i < partySlots) fakeMon(0x1000L + i) else null
        }
        return OverlayUiState(
            gameShortName = "Emerald US",
            selectedTab = selectedTab,
            party = party,
            enemy = if (hasEnemy) fakeMon(0x9999L) else null,
            autoWildEnabled = true,
            brightnessMode = brightnessMode,
            activeBrightnessMode = BrightnessMode.DIM,
            gameVersion = Gen3Version.EMERALD
        )
    }

    @Test
    fun sleepModeWakesOnAnyTap() {
        val state = makeState(brightnessMode = BrightnessMode.SLEEP)
        assertEquals(HudAction.Wake, HudLayout.hitTest(5f, 5f, state))
        assertEquals(HudAction.Wake, HudLayout.hitTest(610f, 30f, state))
        assertEquals(HudAction.Wake, HudLayout.hitTest(320f, 240f, state))
    }

    @Test
    fun hitTestsTabsWithAvailabilityAndSelectedFallback() {
        val state = makeState(selectedTab = 5, hasEnemy = false, partySlots = 1)

        // WILD has no enemy and is not selected -> null
        val wildCenterX = (HudLayout.tabRects[0].left + HudLayout.tabRects[0].right) / 2f
        val tabCenterY = (HudLayout.tabRects[0].top + HudLayout.tabRects[0].bottom) / 2f
        assertNull(HudLayout.hitTest(wildCenterX, tabCenterY, state))

        // P1 is populated -> SelectTab(1)
        val p1CenterX = (HudLayout.tabRects[1].left + HudLayout.tabRects[1].right) / 2f
        assertEquals(HudAction.SelectTab(1), HudLayout.hitTest(p1CenterX, tabCenterY, state))

        // P2 is empty and not selected -> null
        val p2CenterX = (HudLayout.tabRects[2].left + HudLayout.tabRects[2].right) / 2f
        assertNull(HudLayout.hitTest(p2CenterX, tabCenterY, state))

        // P5 is empty but currently selected -> SelectTab(5)
        val p5CenterX = (HudLayout.tabRects[5].left + HudLayout.tabRects[5].right) / 2f
        assertEquals(HudAction.SelectTab(5), HudLayout.hitTest(p5CenterX, tabCenterY, state))

        // WILD with active enemy -> SelectTab(0)
        val battleState = makeState(selectedTab = 1, hasEnemy = true, partySlots = 1)
        assertEquals(HudAction.SelectTab(0), HudLayout.hitTest(wildCenterX, tabCenterY, battleState))

        // WILD already selected in a double battle -> still returns SelectTab(0) so daemon can toggle enemy
        val doubleBattleState = battleState.copy(selectedTab = 0, enemyCount = 2, selectedEnemyIndex = 0)
        assertEquals(HudAction.SelectTab(0), HudLayout.hitTest(wildCenterX, tabCenterY, doubleBattleState))
    }

    @Test
    fun hitTestsHeaderAndFooterButtonsAndRespectsTouchSlop() {
        val state = makeState()

        assertEquals(
            HudAction.Close,
            HudLayout.hitTest(
                (HudLayout.closeRect.left + HudLayout.closeRect.right) / 2f,
                (HudLayout.closeRect.top + HudLayout.closeRect.bottom) / 2f,
                state
            )
        )
        assertEquals(
            HudAction.ToggleAutoWild,
            HudLayout.hitTest(
                (HudLayout.autoWildRect.left + HudLayout.autoWildRect.right) / 2f,
                (HudLayout.autoWildRect.top + HudLayout.autoWildRect.bottom) / 2f,
                state
            )
        )
        assertEquals(
            HudAction.CycleBrightness,
            HudLayout.hitTest(
                (HudLayout.brightnessRect.left + HudLayout.brightnessRect.right) / 2f,
                (HudLayout.brightnessRect.top + HudLayout.brightnessRect.bottom) / 2f,
                state
            )
        )
        assertEquals(
            HudAction.Sleep,
            HudLayout.hitTest(
                (HudLayout.sleepRect.left + HudLayout.sleepRect.right) / 2f,
                (HudLayout.sleepRect.top + HudLayout.sleepRect.bottom) / 2f,
                state
            )
        )

        // Exactly inside 4px slop on closeRect left edge
        assertEquals(
            HudAction.Close,
            HudLayout.hitTest(HudLayout.closeRect.left - 4f, HudLayout.closeRect.top, state)
        )
        // Just outside 4px slop on closeRect left edge
        assertNull(
            HudLayout.hitTest(HudLayout.closeRect.left - 4.1f, HudLayout.closeRect.top, state)
        )
    }
}
