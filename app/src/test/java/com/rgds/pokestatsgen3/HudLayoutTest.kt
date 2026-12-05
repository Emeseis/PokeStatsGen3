package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        brightnessMode: BrightnessMode = BrightnessMode.DIM,
        mapValid: Boolean = false,
        mapState: ResolvedMapMethod? = null,
        inBattle: Boolean = hasEnemy
    ): OverlayUiState {
        val party = List(Gen3Decoder.PARTY_SIZE) { i ->
            if (i < partySlots) fakeMon(0x1000L + i) else null
        }
        return OverlayUiState(
            gameShortName = "Emerald US",
            selectedTab = selectedTab,
            party = party,
            enemy = if (hasEnemy) fakeMon(0x9999L) else null,
            autoModeEnabled = true,
            brightnessMode = brightnessMode,
            activeBrightnessMode = BrightnessMode.DIM,
            gameVersion = Gen3Version.EMERALD,
            inBattle = inBattle,
            mapValid = mapValid,
            mapState = mapState
        )
    }

    @Test
    fun partyTabIgnoresMapAndOtherSlotsUntilVisibleContentChanges() {
        val state = makeState(mapValid = true)
        val otherParty = state.party.toMutableList().apply { this[1] = fakeMon(111) }
        val map = ResolvedMapMethod(0, 34, "Route 119", emptyList(), null, emptyList())
        val updated = state.copy(party = otherParty, mapState = map, daycareStep = 80)
        assertTrue(updated.hasSameVisibleContent(state))

        val changedParty = otherParty.toMutableList().apply { this[0] = fakeMon(222) }
        assertFalse(updated.copy(party = changedParty).hasSameVisibleContent(updated))
        assertFalse(updated.copy(party = otherParty.mapIndexed { index, mon ->
            if (index == 1) null else mon
        }).hasSameVisibleContent(updated))

        val mapTab = updated.copy(selectedTab = HudSessionState.MAP_TAB)
        assertFalse(mapTab.copy(mapState = map.copy(repelSteps = 8)).hasSameVisibleContent(mapTab))
        val eggTab = updated.copy(party = otherParty.mapIndexed { index, mon ->
            if (index == 0) mon?.copy(isEgg = true) else mon
        })
        assertFalse(eggTab.copy(daycareStep = 81).hasSameVisibleContent(eggTab))
    }

    @Test
    fun sleepModeWakesOnAnyTap() {
        val state = makeState(brightnessMode = BrightnessMode.SLEEP)
        assertEquals(HudAction.Wake, HudLayout.hitTest(5f, 5f, state))
        assertEquals(HudAction.Wake, HudLayout.hitTest(610f, 30f, state))
        assertEquals(HudAction.Wake, HudLayout.hitTest(320f, 240f, state))
    }

    @Test
    fun hitTestsTabsIncludingMapAndPostBattleWild() {
        val state = makeState(selectedTab = 5, hasEnemy = false, partySlots = 1, mapValid = false)
        val tabCenterY = (HudLayout.tabRects[0].top + HudLayout.tabRects[0].bottom) / 2f

        val wildCenterX = (HudLayout.tabRects[0].left + HudLayout.tabRects[0].right) / 2f
        assertNull(HudLayout.hitTest(wildCenterX, tabCenterY, state))

        val p1CenterX = (HudLayout.tabRects[1].left + HudLayout.tabRects[1].right) / 2f
        assertEquals(HudAction.SelectTab(1), HudLayout.hitTest(p1CenterX, tabCenterY, state))

        val p2CenterX = (HudLayout.tabRects[2].left + HudLayout.tabRects[2].right) / 2f
        assertNull(HudLayout.hitTest(p2CenterX, tabCenterY, state))

        val p5CenterX = (HudLayout.tabRects[5].left + HudLayout.tabRects[5].right) / 2f
        assertEquals(HudAction.SelectTab(5), HudLayout.hitTest(p5CenterX, tabCenterY, state))

        val mapCenterX = (HudLayout.tabRects[HudSessionState.MAP_TAB].left + HudLayout.tabRects[HudSessionState.MAP_TAB].right) / 2f
        assertNull(HudLayout.hitTest(mapCenterX, tabCenterY, state))

        // Out-of-battle with valid map and cached last WILD: both MAP and WILD are clickable
        val postBattleState = makeState(
            selectedTab = HudSessionState.MAP_TAB,
            hasEnemy = true,
            partySlots = 1,
            mapValid = true,
            inBattle = false
        )
        assertEquals(HudAction.SelectTab(HudSessionState.MAP_TAB), HudLayout.hitTest(mapCenterX, tabCenterY, postBattleState))
        assertEquals(HudAction.SelectTab(HudSessionState.WILD_TAB), HudLayout.hitTest(wildCenterX, tabCenterY, postBattleState))
    }

    @Test
    fun hitTestsEncounterMethodPillsOnlyWhenMapTabSelected() {
        val methods = listOf(EncounterMethod.WALK, EncounterMethod.SURF, EncounterMethod.SUPER_ROD)
        val mapState = ResolvedMapMethod(
            mapGroup = 0,
            mapNum = 34,
            mapName = "Route 119",
            availableMethods = methods,
            selectedMethod = EncounterMethod.WALK,
            entries = emptyList(),
            repelApplicable = true
        )
        val pillRects = HudLayout.methodPillRects(methods)
        val surfRect = pillRects.first { it.first == EncounterMethod.SURF }.second
        val surfX = (surfRect.left + surfRect.right) / 2f
        val surfY = (surfRect.top + surfRect.bottom) / 2f

        val mapTabState = makeState(
            selectedTab = HudSessionState.MAP_TAB,
            mapValid = true,
            mapState = mapState
        )
        assertEquals(HudAction.SelectEncounterMethod(EncounterMethod.SURF), HudLayout.hitTest(surfX, surfY, mapTabState))

        // On P1 tab, clicking the same coordinates inside headerRect toggles technical info, never method/repel
        val partyTabState = mapTabState.copy(selectedTab = 1)
        assertEquals(HudAction.ToggleTechnicalInfo, HudLayout.hitTest(surfX, surfY, partyTabState))

        // Repel pill hit-test on MAP tab -> CycleRepelMode, null on fishing (repelApplicable=false); ToggleTechnicalInfo on P1 tab
        val repelX = (HudLayout.repelPillRect.left + HudLayout.repelPillRect.right) / 2f
        val repelY = (HudLayout.repelPillRect.top + HudLayout.repelPillRect.bottom) / 2f
        assertEquals(HudAction.CycleRepelMode, HudLayout.hitTest(repelX, repelY, mapTabState))
        val fishingState = mapTabState.copy(
            mapState = mapState.copy(selectedMethod = EncounterMethod.SUPER_ROD, repelApplicable = false)
        )
        assertNull(HudLayout.hitTest(repelX, repelY, fishingState))
        assertEquals(HudAction.ToggleTechnicalInfo, HudLayout.hitTest(repelX, repelY, partyTabState))
    }

    @Test
    fun hitTestsHeaderCardToToggleTechnicalInfoOnlyWhenActivePokemonPresent() {
        val headerX = (HudLayout.headerRect.left + HudLayout.headerRect.right) / 2f
        val headerY = (HudLayout.headerRect.top + HudLayout.headerRect.bottom) / 2f

        // Active party mon -> ToggleTechnicalInfo
        val p1State = makeState(selectedTab = 1, hasEnemy = false, partySlots = 1)
        assertEquals(HudAction.ToggleTechnicalInfo, HudLayout.hitTest(headerX, headerY, p1State))

        // Active enemy on WILD tab -> ToggleTechnicalInfo
        val wildState = makeState(selectedTab = HudSessionState.WILD_TAB, hasEnemy = true, partySlots = 1)
        assertEquals(HudAction.ToggleTechnicalInfo, HudLayout.hitTest(headerX, headerY, wildState))

        // No enemy on WILD tab -> null
        val emptyWildState = makeState(selectedTab = HudSessionState.WILD_TAB, hasEnemy = false, partySlots = 1)
        assertNull(HudLayout.hitTest(headerX, headerY, emptyWildState))

        // Empty party slot -> null
        val emptySlotState = makeState(selectedTab = 4, hasEnemy = false, partySlots = 1)
        assertNull(HudLayout.hitTest(headerX, headerY, emptySlotState))

        // MAP tab outside method/repel pills -> null
        val mapState = makeState(selectedTab = HudSessionState.MAP_TAB, mapValid = true, mapState = null)
        assertNull(HudLayout.hitTest(headerX, headerY, mapState))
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
            HudAction.ToggleAutoMode,
            HudLayout.hitTest(
                (HudLayout.autoModeRect.left + HudLayout.autoModeRect.right) / 2f,
                (HudLayout.autoModeRect.top + HudLayout.autoModeRect.bottom) / 2f,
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

        assertEquals(
            HudAction.Close,
            HudLayout.hitTest(HudLayout.closeRect.left - 4f, HudLayout.closeRect.top, state)
        )
        assertNull(
            HudLayout.hitTest(HudLayout.closeRect.left - 4.1f, HudLayout.closeRect.top, state)
        )
    }

    @Test
    fun placesMapFirstWithEqualTabSpacingAndCentersGameBadgeInRemainingSpace() {
        val mapRect = HudLayout.tabRects[HudSessionState.MAP_TAB]
        val wildRect = HudLayout.tabRects[HudSessionState.WILD_TAB]
        val p1Rect = HudLayout.tabRects[1]

        assertEquals(10f, mapRect.left, 1e-4f)
        assertEquals(HudLayout.TAB_GAP, wildRect.left - mapRect.right, 1e-4f)
        assertEquals(HudLayout.TAB_GAP, p1Rect.left - wildRect.right, 1e-4f)

        val order = HudLayout.visualTabOrder
        for (idx in 0 until order.lastIndex) {
            val current = HudLayout.tabRects[order[idx]]
            val next = HudLayout.tabRects[order[idx + 1]]
            assertEquals(HudLayout.TAB_GAP, next.left - current.right, 1e-4f)
        }

        val tabsRightEdge = HudLayout.tabRects.maxOf { it.right }
        assertEquals(tabsRightEdge, HudLayout.gameBadgeRect.left, 1e-4f)
        assertEquals(HudLayout.closeRect.left, HudLayout.gameBadgeRect.right, 1e-4f)

        // Gap hit-test between MAP and WILD picks whichever tab edge is closer
        val state = makeState(selectedTab = 1, hasEnemy = true, mapValid = true)
        val tabY = (mapRect.top + mapRect.bottom) / 2f
        assertEquals(HudAction.SelectTab(HudSessionState.MAP_TAB), HudLayout.hitTest(mapRect.right + 2f, tabY, state))
        assertEquals(HudAction.SelectTab(HudSessionState.WILD_TAB), HudLayout.hitTest(wildRect.left - 2f, tabY, state))
    }
}
