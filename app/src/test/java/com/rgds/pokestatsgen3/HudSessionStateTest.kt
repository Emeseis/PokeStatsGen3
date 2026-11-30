package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HudSessionStateTest {

    private fun fakeMon(
        pid: Long,
        speciesId: Int = 283,
        level: Int = 5,
        currentHp: Int = 20
    ): DecodedPokemon {
        val stats = PokemonStats(20, 10, 10, 10, 10, 10)
        return DecodedPokemon(
            personality = pid,
            otId = 0x12345678L,
            tid = 0x5678,
            sid = 0x1234,
            nickname = "TEST",
            otName = "PLAYER",
            speciesId = speciesId,
            speciesName = SpeciesTable.getName(speciesId),
            level = level,
            currentHp = currentHp,
            stats = stats,
            ivs = PokemonStats(15, 15, 15, 15, 15, 15),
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

    private fun partyOf(vararg mons: DecodedPokemon?): List<DecodedPokemon?> {
        return List(Gen3Decoder.PARTY_SIZE) { i -> mons.getOrNull(i) }
    }

    @Test
    fun startsWithAutoWildOnAndP1Selected() {
        val state = HudSessionState()
        assertTrue(state.autoWildEnabled)
        assertEquals(HudSessionState.DEFAULT_TAB, state.selectedTab)

        val p1 = fakeMon(0x11111111L)
        val snap = state.update(partyOf(p1), null)
        assertTrue(snap.autoWildEnabled)
        assertEquals(1, snap.selectedTab)
    }

    @Test
    fun keepsP1OnInitialGameOpenEvenIfStaleEnemyExistsInRam() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)
        val staleEnemy = fakeMon(0x22222222L, speciesId = 288, currentHp = 15)

        val first = state.update(partyOf(p1), staleEnemy)
        assertEquals(1, first.selectedTab)
        assertTrue(first.autoWildEnabled)

        val second = state.update(partyOf(p1), staleEnemy)
        assertEquals(1, second.selectedTab)

        val newWild = fakeMon(0x33333333L, speciesId = 288, currentHp = 18)
        val third = state.update(partyOf(p1), newWild)
        assertEquals(HudSessionState.WILD_TAB, third.selectedTab)
    }

    @Test
    fun autoWildSwitchesToWildAndDoesNotFlickerToP1OnTransientReadTears() {
        val state = HudSessionState(tearGracePolls = 3)
        val p1 = fakeMon(0x11111111L)
        val wild = fakeMon(0x22222222L, speciesId = 288, currentHp = 14)

        // Initial overworld state
        assertEquals(1, state.update(partyOf(p1), null).selectedTab)

        // Wild battle begins -> switches to WILD
        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1), wild).selectedTab)

        // Simulated CalculatePlayerPartyCount / GetMonData tear on party (party reads empty for 1-2 polls)
        val partyTear = state.update(partyOf(), wild)
        assertEquals(HudSessionState.WILD_TAB, partyTear.selectedTab)
        assertNotNull(partyTear.party[0])

        // Simulated GetMonData tear on enemy (enemy reads null for 1-2 polls)
        val enemyTear1 = state.update(partyOf(p1), null)
        assertEquals(HudSessionState.WILD_TAB, enemyTear1.selectedTab)
        assertNotNull(enemyTear1.enemy)

        val enemyTear2 = state.update(partyOf(p1), null)
        assertEquals(HudSessionState.WILD_TAB, enemyTear2.selectedTab)
        assertNotNull(enemyTear2.enemy)

        // Enemy decodes cleanly again -> stays on WILD without ever flickering to P1
        val recovered = state.update(partyOf(p1), wild.copy(currentHp = 8))
        assertEquals(HudSessionState.WILD_TAB, recovered.selectedTab)
        assertEquals(8, recovered.enemy?.currentHp)
    }

    @Test
    fun manualP1DuringBattleSurvivesTransientEnemyTearWithoutYankingBackToWild() {
        val state = HudSessionState(tearGracePolls = 3)
        val p1 = fakeMon(0x11111111L)
        val wild = fakeMon(0x22222222L, speciesId = 288, currentHp = 14)

        state.update(partyOf(p1), null)
        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1), wild).selectedTab)

        // Player manually taps P1 during battle
        state.selectTab(1)
        assertEquals(1, state.update(partyOf(p1), wild).selectedTab)

        // Transient 1-poll enemy tear -> must not reset enemy signature and re-trigger Auto-Wild
        assertEquals(1, state.update(partyOf(p1), null).selectedTab)
        assertEquals(1, state.update(partyOf(p1), wild).selectedTab)
    }

    @Test
    fun returnsToLastPartyTabWhenEnemyClearsPersistently() {
        val state = HudSessionState(tearGracePolls = 3)
        val p1 = fakeMon(0x11111111L)
        val p2 = fakeMon(0x44444444L, speciesId = 392)
        val wild = fakeMon(0x22222222L, speciesId = 288, currentHp = 14)

        state.update(partyOf(p1, p2), null)
        state.selectTab(2)
        assertEquals(2, state.update(partyOf(p1, p2), null).selectedTab)

        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1, p2), wild).selectedTab)

        // 1st and 2nd null polls are within tear grace window
        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1, p2), null).selectedTab)
        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1, p2), null).selectedTab)

        // 3rd consecutive null poll (e.g. soft reset) clears enemy and returns to P2
        val cleared = state.update(partyOf(p1, p2), null)
        assertNull(cleared.enemy)
        assertEquals(2, cleared.selectedTab)
    }

    @Test
    fun doesNotPrioritizeP1OverWildWhenFirstPokemonAppears() {
        val state = HudSessionState()
        val starter = fakeMon(0x11111111L, speciesId = 277)
        val wild = fakeMon(0x22222222L, speciesId = 288, currentHp = 12)

        // Game opened before getting first Pokemon (title screen / new game)
        assertEquals(1, state.update(partyOf(), null).selectedTab)

        // Starter received simultaneously with first wild encounter -> Auto-Wild wins normally
        val battleStart = state.update(partyOf(starter), wild)
        assertEquals(HudSessionState.WILD_TAB, battleStart.selectedTab)
    }

    @Test
    fun respectsAutoWildOffAndResetsDefaultsForNewGame() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)
        val p2 = fakeMon(0x44444444L)
        val wild = fakeMon(0x22222222L, currentHp = 15)

        state.update(partyOf(p1, p2), null)
        state.toggleAutoWild()
        state.selectTab(2)
        assertFalse(state.autoWildEnabled)

        // New enemy does not switch tab when Auto-Wild is OFF
        val snap = state.update(partyOf(p1, p2), wild)
        assertEquals(2, snap.selectedTab)
        assertFalse(snap.autoWildEnabled)

        // Game closes and a new game opens -> back to Auto-Wild ON and P1 selected
        state.resetForNewGame()
        assertTrue(state.autoWildEnabled)
        assertEquals(1, state.selectedTab)
        assertEquals(0, state.selectedEnemyIndex)
        assertTrue(state.currentEnemies.isEmpty())
    }

    @Test
    fun trainerSwitchUpdatesEnemyAndTriggersAutoWildFromPartyTab() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)
        val foe1 = fakeMon(0x22222222L, speciesId = 288, level = 6, currentHp = 18)
        val foe2 = fakeMon(0x33333333L, speciesId = 283, level = 8, currentHp = 24)

        state.update(partyOf(p1), null)
        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1), foe1).selectedTab)

        // Player inspects P1 while fighting foe1
        state.selectTab(1)
        assertEquals(1, state.update(partyOf(p1), foe1).selectedTab)

        // Trainer sends out foe2 -> Auto-Wild switches back to WILD showing foe2
        val switched = state.update(partyOf(p1), foe2)
        assertEquals(HudSessionState.WILD_TAB, switched.selectedTab)
        assertEquals(foe2.pidHex, switched.enemy?.pidHex)
    }

    @Test
    fun doubleBattleTogglesActiveEnemyOnlyWhenReTappingWildTab() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)
        val left = fakeMon(0x22222222L, speciesId = 288, level = 7, currentHp = 20)
        val right = fakeMon(0x33333333L, speciesId = 283, level = 9, currentHp = 25)
        val doubleState = ActiveEnemyState(left, right, isDoubleBattle = true)

        state.update(partyOf(p1), null)
        val snap0 = state.update(partyOf(p1), doubleState)
        assertEquals(HudSessionState.WILD_TAB, snap0.selectedTab)
        assertEquals(2, snap0.enemies.size)
        assertEquals(0, snap0.selectedEnemyIndex)
        assertEquals(left.pidHex, snap0.enemy?.pidHex)

        // Re-tapping WILD while already on WILD toggles 0 -> 1 -> 0
        state.selectTab(HudSessionState.WILD_TAB)
        assertEquals(1, state.selectedEnemyIndex)
        assertEquals(right.pidHex, state.currentEnemy?.pidHex)

        val snap1 = state.update(partyOf(p1), doubleState)
        assertEquals(1, snap1.selectedEnemyIndex)
        assertEquals(right.pidHex, snap1.enemy?.pidHex)

        // Switching to P1 and back to WILD preserves selectedEnemyIndex without toggling
        state.selectTab(1)
        assertEquals(1, state.selectedEnemyIndex)
        state.selectTab(HudSessionState.WILD_TAB)
        assertEquals(1, state.selectedEnemyIndex)

        // Re-tapping WILD wraps back to 0
        state.selectTab(HudSessionState.WILD_TAB)
        assertEquals(0, state.selectedEnemyIndex)
        assertEquals(left.pidHex, state.currentEnemy?.pidHex)
    }

    @Test
    fun doubleBattleAutoFocusesShinyAndClampsWhenOneFoeFaints() {
        val state = HudSessionState(tearGracePolls = 3)
        val p1 = fakeMon(0x11111111L)
        val normalLeft = fakeMon(0x22222222L, speciesId = 288, currentHp = 20)
        val shinyRight = fakeMon(0x33333333L, speciesId = 283, currentHp = 25).copy(isShiny = true)

        state.update(partyOf(p1), null)
        val snapShiny = state.update(partyOf(p1), ActiveEnemyState(normalLeft, shinyRight, isDoubleBattle = true))
        assertEquals(HudSessionState.WILD_TAB, snapShiny.selectedTab)
        assertEquals(1, snapShiny.selectedEnemyIndex)
        assertEquals(shinyRight.pidHex, snapShiny.enemy?.pidHex)

        // Transient tear on right slot while isDoubleBattle=true preserves both slots
        val tear = state.update(partyOf(p1), ActiveEnemyState(normalLeft, null, isDoubleBattle = true))
        assertEquals(2, tear.enemies.size)
        assertEquals(1, tear.selectedEnemyIndex)

        // User inspects P1, then right enemy faints and becomes absent (1 foe left, isDoubleBattle=false)
        state.selectTab(1)
        val oneLeft = state.update(partyOf(p1), ActiveEnemyState(normalLeft, null, isDoubleBattle = false))
        assertEquals(1, oneLeft.enemies.size)
        assertEquals(0, oneLeft.selectedEnemyIndex)
        assertEquals(1, oneLeft.selectedTab)
        assertEquals(normalLeft.pidHex, oneLeft.enemy?.pidHex)
    }
}
