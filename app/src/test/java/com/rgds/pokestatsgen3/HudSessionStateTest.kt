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

    private fun mapOf(
        group: Int,
        num: Int,
        name: String,
        vararg methods: EncounterMethod
    ): MapEncounterTable {
        val slots = methods.associateWith { listOf(RawEncounterSlot(288, 2, 3, 100)) }
        return MapEncounterTable(group, num, name, slots)
    }

    @Test
    fun startsWithAutoOnAndP1WhenNoMapOrMapWhenValid() {
        val stateNoMap = HudSessionState()
        assertTrue(stateNoMap.autoModeEnabled)
        assertEquals(HudSessionState.DEFAULT_TAB, stateNoMap.selectedTab)

        val p1 = fakeMon(0x11111111L)
        val snapNoMap = stateNoMap.update(partyOf(p1), null)
        assertTrue(snapNoMap.autoModeEnabled)
        assertEquals(1, snapNoMap.selectedTab)

        val stateWithMap = HudSessionState()
        val route101 = mapOf(0, 16, "Route 101", EncounterMethod.WALK)
        val snapWithMap = stateWithMap.update(
            decodedParty = partyOf(p1),
            decodedEnemyState = ActiveEnemyState(null, null, isDoubleBattle = false, inBattle = false),
            mapValid = true,
            mapGroup = 0,
            mapNum = 16,
            mapTable = route101
        )
        assertEquals(HudSessionState.MAP_TAB, snapWithMap.selectedTab)
        assertEquals(EncounterMethod.WALK, snapWithMap.selectedEncounterMethod)
    }

    @Test
    fun keepsP1OnInitialGameOpenEvenIfStaleEnemyExistsInRamWithInBattleFalse() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)
        val staleEnemy = fakeMon(0x22222222L, speciesId = 288, currentHp = 15)

        val first = state.update(
            partyOf(p1),
            ActiveEnemyState(staleEnemy, null, isDoubleBattle = false, inBattle = false),
            mapValid = false,
            mapGroup = -1,
            mapNum = -1,
            mapTable = null
        )
        assertEquals(1, first.selectedTab)
        assertTrue(first.autoModeEnabled)

        val newWild = fakeMon(0x33333333L, speciesId = 288, currentHp = 18)
        val battle = state.update(
            partyOf(p1),
            ActiveEnemyState(newWild, null, isDoubleBattle = false, inBattle = true),
            mapValid = false,
            mapGroup = -1,
            mapNum = -1,
            mapTable = null
        )
        assertEquals(HudSessionState.WILD_TAB, battle.selectedTab)
    }

    @Test
    fun autoWildSwitchesToWildAndDoesNotFlickerOnTransientReadTears() {
        val state = HudSessionState(tearGracePolls = 3)
        val p1 = fakeMon(0x11111111L)
        val wild = fakeMon(0x22222222L, speciesId = 288, currentHp = 14)

        assertEquals(1, state.update(partyOf(p1), null).selectedTab)
        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1), wild).selectedTab)

        // Party tear
        val partyTear = state.update(partyOf(), wild)
        assertEquals(HudSessionState.WILD_TAB, partyTear.selectedTab)
        assertNotNull(partyTear.party[0])

        // Enemy tear within grace window
        val enemyTear1 = state.update(partyOf(p1), null)
        assertEquals(HudSessionState.WILD_TAB, enemyTear1.selectedTab)
        assertNotNull(enemyTear1.enemy)
        assertTrue(enemyTear1.inBattle)

        val enemyTear2 = state.update(partyOf(p1), null)
        assertEquals(HudSessionState.WILD_TAB, enemyTear2.selectedTab)
        assertNotNull(enemyTear2.enemy)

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

        state.selectTab(1)
        assertEquals(1, state.update(partyOf(p1), wild).selectedTab)

        assertEquals(1, state.update(partyOf(p1), null).selectedTab)
        assertEquals(1, state.update(partyOf(p1), wild).selectedTab)
    }

    @Test
    fun returnsToMapWhenBattleEndsAndPreservesLastEnemyForManualWildInspection() {
        val state = HudSessionState(tearGracePolls = 3)
        val p1 = fakeMon(0x11111111L)
        val wild = fakeMon(0x22222222L, speciesId = 288, currentHp = 14)
        val route102 = mapOf(0, 17, "Route 102", EncounterMethod.WALK, EncounterMethod.SURF)

        // Start in overworld -> MAP
        val initial = state.update(
            partyOf(p1),
            ActiveEnemyState(null, null, false, inBattle = false),
            mapValid = true, mapGroup = 0, mapNum = 17, mapTable = route102
        )
        assertEquals(HudSessionState.MAP_TAB, initial.selectedTab)

        // Battle starts -> WILD
        val inBattleSnap = state.update(
            partyOf(p1),
            ActiveEnemyState(wild, null, false, inBattle = true),
            mapValid = true, mapGroup = 0, mapNum = 17, mapTable = route102
        )
        assertEquals(HudSessionState.WILD_TAB, inBattleSnap.selectedTab)
        assertTrue(inBattleSnap.inBattle)

        // 1st and 2nd non-battle polls stay in WILD (tear grace window)
        assertEquals(
            HudSessionState.WILD_TAB,
            state.update(partyOf(p1), ActiveEnemyState(wild, null, false, inBattle = false), true, 0, 17, route102).selectedTab
        )
        assertEquals(
            HudSessionState.WILD_TAB,
            state.update(partyOf(p1), ActiveEnemyState(wild, null, false, inBattle = false), true, 0, 17, route102).selectedTab
        )

        // 3rd poll ends battle -> returns to MAP while keeping last WILD inspectable
        val ended = state.update(
            partyOf(p1),
            ActiveEnemyState(null, null, false, inBattle = false),
            mapValid = true, mapGroup = 0, mapNum = 17, mapTable = route102
        )
        assertFalse(ended.inBattle)
        assertEquals(HudSessionState.MAP_TAB, ended.selectedTab)
        assertNotNull(ended.enemy)
        assertEquals(wild.pidHex, ended.enemy?.pidHex)

        // User can manually switch back to WILD and P1 on the same route without Auto overriding
        state.selectTab(HudSessionState.WILD_TAB)
        val manualWild = state.update(
            partyOf(p1),
            ActiveEnemyState(null, null, false, inBattle = false),
            mapValid = true, mapGroup = 0, mapNum = 17, mapTable = route102
        )
        assertEquals(HudSessionState.WILD_TAB, manualWild.selectedTab)

        state.selectTab(1)
        val manualP1 = state.update(
            partyOf(p1),
            ActiveEnemyState(null, null, false, inBattle = false),
            mapValid = true, mapGroup = 0, mapNum = 17, mapTable = route102
        )
        assertEquals(1, manualP1.selectedTab)
    }

    @Test
    fun optionASwitchesToMapOnlyWhenEnteringNewEncounterRouteAndPreservesMethod() {
        val state = HudSessionState(tearGracePolls = 1)
        val p1 = fakeMon(0x11111111L)
        val route105 = mapOf(0, 20, "Route 105", EncounterMethod.SURF, EncounterMethod.OLD_ROD)
        val route106 = mapOf(0, 21, "Route 106", EncounterMethod.SURF, EncounterMethod.SUPER_ROD)
        val town = mapOf(0, 11, "Dewford Town") // safe interior/town without encounters
        val route107 = mapOf(0, 22, "Route 107", EncounterMethod.WALK, EncounterMethod.GOOD_ROD)
        val noBattle = ActiveEnemyState(null, null, false, inBattle = false)

        // Start on Route 105, pick SURF (already first), then manually inspect P1
        state.update(partyOf(p1), noBattle, true, 0, 20, route105)
        state.selectEncounterMethod(EncounterMethod.SURF)
        state.selectTab(1)
        assertEquals(1, state.update(partyOf(p1), noBattle, true, 0, 20, route105).selectedTab)

        // Walk into Route 106 (new encounter route) -> switches to MAP and preserves SURF
        val on106 = state.update(partyOf(p1), noBattle, true, 0, 21, route106)
        assertEquals(HudSessionState.MAP_TAB, on106.selectedTab)
        assertEquals(EncounterMethod.SURF, on106.selectedEncounterMethod)

        // User inspects P1, then walks into safe town (no encounters) -> stays on P1
        state.selectTab(1)
        val inTown = state.update(partyOf(p1), noBattle, true, 0, 11, town)
        assertEquals(1, inTown.selectedTab)
        assertNull(inTown.selectedEncounterMethod)

        // Walk to Route 107 (has WALK, GOOD_ROD, no SURF) -> switches to MAP and picks WALK
        val on107 = state.update(partyOf(p1), noBattle, true, 0, 22, route107)
        assertEquals(HudSessionState.MAP_TAB, on107.selectedTab)
        assertEquals(EncounterMethod.WALK, on107.selectedEncounterMethod)
    }

    @Test
    fun respectsAutoModeOffAndResetsDefaultsForNewGame() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)
        val p2 = fakeMon(0x44444444L)
        val wild = fakeMon(0x22222222L, currentHp = 15)
        val route101 = mapOf(0, 16, "Route 101", EncounterMethod.WALK)

        state.update(partyOf(p1, p2), ActiveEnemyState(null, null, false, false), true, 0, 16, route101)
        state.toggleAutoMode()
        state.selectTab(2)
        assertFalse(state.autoModeEnabled)

        val snap = state.update(partyOf(p1, p2), ActiveEnemyState(wild, null, false, true), true, 0, 16, route101)
        assertEquals(2, snap.selectedTab)
        assertFalse(snap.autoModeEnabled)

        state.resetForNewGame()
        assertTrue(state.autoModeEnabled)
        assertEquals(1, state.selectedTab)
        assertEquals(0, state.selectedEnemyIndex)
        assertTrue(state.currentEnemies.isEmpty())
        assertFalse(state.inBattle)
        assertFalse(state.currentMapValid)
    }

    @Test
    fun trainerSwitchUpdatesEnemyAndTriggersAutoModeFromPartyTab() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)
        val foe1 = fakeMon(0x22222222L, speciesId = 288, level = 6, currentHp = 18)
        val foe2 = fakeMon(0x33333333L, speciesId = 283, level = 8, currentHp = 24)

        state.update(partyOf(p1), null)
        assertEquals(HudSessionState.WILD_TAB, state.update(partyOf(p1), foe1).selectedTab)

        state.selectTab(1)
        assertEquals(1, state.update(partyOf(p1), foe1).selectedTab)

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
        val doubleState = ActiveEnemyState(left, right, isDoubleBattle = true, inBattle = true)

        state.update(partyOf(p1), null)
        val snap0 = state.update(partyOf(p1), doubleState)
        assertEquals(HudSessionState.WILD_TAB, snap0.selectedTab)
        assertEquals(2, snap0.enemies.size)
        assertEquals(0, snap0.selectedEnemyIndex)
        assertEquals(left.pidHex, snap0.enemy?.pidHex)

        state.selectTab(HudSessionState.WILD_TAB)
        assertEquals(1, state.selectedEnemyIndex)
        assertEquals(right.pidHex, state.currentEnemy?.pidHex)

        state.selectTab(1)
        state.selectTab(HudSessionState.WILD_TAB)
        assertEquals(1, state.selectedEnemyIndex)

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
        val snapShiny = state.update(partyOf(p1), ActiveEnemyState(normalLeft, shinyRight, isDoubleBattle = true, inBattle = true))
        assertEquals(HudSessionState.WILD_TAB, snapShiny.selectedTab)
        assertEquals(1, snapShiny.selectedEnemyIndex)
        assertEquals(shinyRight.pidHex, snapShiny.enemy?.pidHex)

        val tear = state.update(partyOf(p1), ActiveEnemyState(normalLeft, null, isDoubleBattle = true, inBattle = true))
        assertEquals(2, tear.enemies.size)
        assertEquals(1, tear.selectedEnemyIndex)

        state.selectTab(1)
        val oneLeft = state.update(partyOf(p1), ActiveEnemyState(normalLeft, null, isDoubleBattle = false, inBattle = true))
        assertEquals(1, oneLeft.enemies.size)
        assertEquals(0, oneLeft.selectedEnemyIndex)
        assertEquals(1, oneLeft.selectedTab)
        assertEquals(normalLeft.pidHex, oneLeft.enemy?.pidHex)
    }

    @Test
    fun slateportSurfToRoute110WalkSwitchesToWalkWhileSurfingToWaterRouteStaysSurf() {
        val state = HudSessionState(tearGracePolls = 1)
        val p1 = fakeMon(0x11111111L)
        val noBattle = ActiveEnemyState(null, null, isDoubleBattle = false, inBattle = false)
        val slateport = mapOf(0, 1, "Slateport City", EncounterMethod.SURF, EncounterMethod.OLD_ROD, EncounterMethod.SUPER_ROD)
        val route110 = mapOf(0, 25, "Route 110", EncounterMethod.WALK, EncounterMethod.SURF, EncounterMethod.SUPER_ROD)
        val route106 = mapOf(0, 21, "Route 106", EncounterMethod.SURF, EncounterMethod.SUPER_ROD)

        // Player is walking in Slateport (no WALK available) -> falls back to SURF
        val walkAct = OverworldActivity(valid = true, isSurfing = false, isFishing = false, playerX = 10, playerY = 10)
        val inSlateport = state.update(partyOf(p1), noBattle, true, 0, 1, slateport, walkAct)
        assertEquals(EncounterMethod.SURF, inSlateport.selectedEncounterMethod)

        // Player walks north into Route 110 -> WALK is available and player is on foot -> switches to WALK!
        val onRoute110 = state.update(partyOf(p1), noBattle, true, 0, 25, route110, walkAct)
        assertEquals(HudSessionState.MAP_TAB, onRoute110.selectedTab)
        assertEquals(EncounterMethod.WALK, onRoute110.selectedEncounterMethod)

        // Player starts surfing into Route 106 -> stays on SURF
        val surfAct = OverworldActivity(valid = true, isSurfing = true, isFishing = false, playerX = 12, playerY = 20)
        state.update(partyOf(p1), noBattle, true, 0, 25, route110, surfAct)
        val onRoute106 = state.update(partyOf(p1), noBattle, true, 0, 21, route106, surfAct)
        assertEquals(EncounterMethod.SURF, onRoute106.selectedEncounterMethod)
    }

    @Test
    fun sameRouteSurfFishingStickyAndManualOverrideBehaveSmoothly() {
        val state = HudSessionState(tearGracePolls = 1)
        val p1 = fakeMon(0x11111111L)
        val wildFish = fakeMon(0x99999999L, speciesId = 129, level = 25, currentHp = 40)
        val noBattle = ActiveEnemyState(null, null, isDoubleBattle = false, inBattle = false)
        val route110 = mapOf(
            0, 25, "Route 110",
            EncounterMethod.WALK, EncounterMethod.SURF, EncounterMethod.OLD_ROD, EncounterMethod.GOOD_ROD, EncounterMethod.SUPER_ROD
        )

        // Start walking on Route 110 -> WALK
        val walk0 = OverworldActivity(valid = true, isSurfing = false, isFishing = false, playerX = 5, playerY = 5)
        assertEquals(EncounterMethod.WALK, state.update(partyOf(p1), noBattle, true, 0, 25, route110, walk0).selectedEncounterMethod)

        // Manually tap GOOD_ROD while walking -> respected across subsequent walking polls
        state.selectEncounterMethod(EncounterMethod.GOOD_ROD)
        val walk1 = walk0.copy(playerX = 6)
        assertEquals(EncounterMethod.GOOD_ROD, state.update(partyOf(p1), noBattle, true, 0, 25, route110, walk1).selectedEncounterMethod)

        // Start Surfing -> edge transition switches to SURF
        val surf0 = OverworldActivity(valid = true, isSurfing = true, isFishing = false, playerX = 7, playerY = 5)
        assertEquals(EncounterMethod.SURF, state.update(partyOf(p1), noBattle, true, 0, 25, route110, surf0).selectedEncounterMethod)

        // Cast Super Rod while Surfing -> switches to SUPER_ROD
        val fishCast = OverworldActivity(valid = true, isSurfing = true, isFishing = true, fishingRod = EncounterMethod.SUPER_ROD, playerX = 7, playerY = 5)
        assertEquals(EncounterMethod.SUPER_ROD, state.update(partyOf(p1), noBattle, true, 0, 25, route110, fishCast).selectedEncounterMethod)

        // Hooked a Magikarp -> WILD tab during battle
        val inFishBattle = state.update(partyOf(p1), ActiveEnemyState(wildFish, null, false, inBattle = true), true, 0, 25, route110, fishCast)
        assertEquals(HudSessionState.WILD_TAB, inFishBattle.selectedTab)

        // Battle ends at same tile (7,5), fishing animation finished -> stays sticky on SUPER_ROD (no flicker!)
        val postFishSameTile = state.update(partyOf(p1), noBattle, true, 0, 25, route110, surf0)
        assertEquals(HudSessionState.MAP_TAB, postFishSameTile.selectedTab)
        assertEquals(EncounterMethod.SUPER_ROD, postFishSameTile.selectedEncounterMethod)

        // Player swims 1 tile away (8,5) -> returns smoothly to SURF
        val surfMoved = surf0.copy(playerX = 8)
        assertEquals(EncounterMethod.SURF, state.update(partyOf(p1), noBattle, true, 0, 25, route110, surfMoved).selectedEncounterMethod)

        // Player steps back onto land -> switches to WALK
        val landAgain = OverworldActivity(valid = true, isSurfing = false, isFishing = false, playerX = 8, playerY = 4)
        assertEquals(EncounterMethod.WALK, state.update(partyOf(p1), noBattle, true, 0, 25, route110, landAgain).selectedEncounterMethod)

        // With Auto OFF, surfing or casting rod does not override manual method
        state.toggleAutoMode()
        state.selectEncounterMethod(EncounterMethod.OLD_ROD)
        val surfAutoOff = landAgain.copy(isSurfing = true, playerX = 8, playerY = 5)
        assertEquals(EncounterMethod.OLD_ROD, state.update(partyOf(p1), noBattle, true, 0, 25, route110, surfAutoOff).selectedEncounterMethod)
    }

    @Test
    fun tracksAndPersistsBattleKindAcrossBattlesAndReset() {
        val state = HudSessionState(tearGracePolls = 1)
        val p1 = fakeMon(0x11111111L)
        val foeLeft = fakeMon(0x22222222L, speciesId = 277, currentHp = 20)
        val foeRight = fakeMon(0x33333333L, speciesId = 280, currentHp = 20)
        val wildMon = fakeMon(0x44444444L, speciesId = 286, currentHp = 15)
        val noBattle = ActiveEnemyState(null, null, isDoubleBattle = false, inBattle = false, battleKind = BattleKind.NONE)

        // Fresh session has no prior encounter -> BattleKind.NONE ("BATL")
        val initial = state.update(partyOf(p1), noBattle)
        assertEquals(BattleKind.NONE, initial.battleKind)

        // Trainer double battle -> BattleKind.TRAINER
        val trainerState = ActiveEnemyState(foeLeft, foeRight, isDoubleBattle = true, inBattle = true, battleKind = BattleKind.TRAINER)
        val inTrainer = state.update(partyOf(p1), trainerState)
        assertEquals(BattleKind.TRAINER, inTrainer.battleKind)

        // Post-battle keeps enemy and preserves BattleKind.TRAINER
        val postTrainer = state.update(partyOf(p1), noBattle)
        assertFalse(postTrainer.inBattle)
        assertNotNull(postTrainer.enemy)
        assertEquals(BattleKind.TRAINER, postTrainer.battleKind)

        // Wild battle switches to BattleKind.WILD and preserves it post-battle
        val wildState = ActiveEnemyState(wildMon, null, isDoubleBattle = false, inBattle = true, battleKind = BattleKind.WILD)
        assertEquals(BattleKind.WILD, state.update(partyOf(p1), wildState).battleKind)
        val postWild = state.update(partyOf(p1), noBattle)
        assertFalse(postWild.inBattle)
        assertEquals(BattleKind.WILD, postWild.battleKind)

        // Reset clears back to NONE
        state.resetForNewGame()
        assertEquals(BattleKind.NONE, state.lastBattleKind)

        // applyPreferences + resetForNewGame(preservePreferences = true) preserves user toggles
        state.applyPreferences(autoMode = false, repel = RepelMode.PREVIEW)
        state.resetForNewGame(preservePreferences = true)
        assertFalse(state.autoModeEnabled)
        assertEquals(RepelMode.PREVIEW, state.repelMode)
    }

    @Test
    fun togglesTechnicalInfoAndResetsOnNewGame() {
        val state = HudSessionState()
        val p1 = fakeMon(0x11111111L)

        assertFalse(state.showTechnicalInfo)
        assertFalse(state.update(partyOf(p1), null).showTechnicalInfo)

        state.toggleTechnicalInfo()
        assertTrue(state.showTechnicalInfo)
        assertTrue(state.update(partyOf(p1), null).showTechnicalInfo)

        state.toggleTechnicalInfo()
        assertFalse(state.showTechnicalInfo)

        state.toggleTechnicalInfo()
        state.resetForNewGame(preservePreferences = true)
        assertFalse(state.showTechnicalInfo)
    }
}
