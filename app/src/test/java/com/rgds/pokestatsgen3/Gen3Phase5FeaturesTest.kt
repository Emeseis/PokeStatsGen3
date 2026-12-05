package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Gen3Phase5FeaturesTest {

    private fun fakeMon(speciesId: Int, level: Int, currentHp: Int = 30): DecodedPokemon {
        val stats = PokemonStats(30, 15, 15, 15, 15, 15)
        return DecodedPokemon(
            personality = 0L,
            otId = 0x12345678L,
            tid = 1,
            sid = 2,
            nickname = "MON",
            otName = "PLAYER",
            speciesId = speciesId,
            speciesName = SpeciesTable.getName(speciesId),
            level = level,
            currentHp = currentHp,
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
            checksumValid = true,
            abilitySlot = 0,
            heldItem = 0
        )
    }

    private fun baseSnapshot(
        mapGroup: Int = 0,
        mapNum: Int = 16,
        dexValid: Boolean = false,
        dexOwned: ByteArray = ByteArray(52),
        dexSeen: ByteArray = ByteArray(52),
        roamerActive: Boolean = false,
        roamerSpecies: Int = 0,
        roamerLevel: Int = 0,
        roamerMapGroup: Int = 0,
        roamerMapNum: Int = 0,
        outbreakActive: Boolean = false,
        outbreakSpecies: Int = 0,
        outbreakLevel: Int = 0,
        outbreakProb: Int = 0,
        outbreakMapGroup: Int = 0,
        outbreakMapNum: Int = 0,
        feebasSeedValid: Boolean = false,
        feebasSeed: Int = 0,
        playerX: Int = 0,
        playerY: Int = 0,
        playerFacing: Int = 1
    ): MemorySnapshot = MemorySnapshot(
        status = "OK",
        pid = 1,
        gpspBase = "0x1000",
        gpspSize = 706128L,
        romPath = "/roms/Emerald.gba",
        gameCode = "BPEE",
        partyCount = 1,
        seed0 = 0,
        seed = 0L,
        partyBytes = ByteArray(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE),
        enemyBytes = ByteArray(Gen3Decoder.MON_SIZE),
        mapValid = true,
        mapGroup = mapGroup,
        mapNum = mapNum,
        inBattleValid = true,
        inBattle = false,
        repelSteps = 0,
        playerX = playerX,
        playerY = playerY,
        playerFacing = playerFacing,
        avatarValid = true,
        avatarFlags = 0,
        playerGfxId = 0,
        specialItemId = 0,
        fluteByte = 0,
        dexValid = dexValid,
        dexOwned = dexOwned,
        dexSeen = dexSeen,
        roamerActive = roamerActive,
        roamerSpecies = roamerSpecies,
        roamerLevel = roamerLevel,
        roamerMapGroup = roamerMapGroup,
        roamerMapNum = roamerMapNum,
        outbreakActive = outbreakActive,
        outbreakSpecies = outbreakSpecies,
        outbreakLevel = outbreakLevel,
        outbreakProb = outbreakProb,
        outbreakMapGroup = outbreakMapGroup,
        outbreakMapNum = outbreakMapNum,
        feebasSeedValid = feebasSeedValid,
        feebasSeed = feebasSeed
    )

    private fun setDexBit(array: ByteArray, natDex: Int) {
        val bitIdx = natDex - 1
        val byteIdx = bitIdx ushr 3
        val mask = 1 shl (bitIdx and 7)
        array[byteIdx] = (array[byteIdx].toInt() or mask).toByte()
    }

    @Test
    fun repelPreviewUsesPrevLabel() {
        assertEquals("PREV", RepelMode.PREVIEW.label)
    }

    @Test
    fun mapsGen3InternalSpeciesToNationalDexAndDecodesBitsets() {
        assertEquals(1, SpeciesTable.getNationalDexNumber(1))
        assertEquals(25, SpeciesTable.getNationalDexNumber(25))
        assertEquals(251, SpeciesTable.getNationalDexNumber(251))
        assertNull(SpeciesTable.getNationalDexNumber(252))
        assertNull(SpeciesTable.getNationalDexNumber(276))
        assertEquals(252, SpeciesTable.getNationalDexNumber(277)) // Treecko
        assertEquals(349, SpeciesTable.getNationalDexNumber(328)) // Feebas
        assertEquals(280, SpeciesTable.getNationalDexNumber(392)) // Ralts
        assertEquals(380, SpeciesTable.getNationalDexNumber(407)) // Latias
        assertEquals(381, SpeciesTable.getNationalDexNumber(408)) // Latios
        assertEquals(358, SpeciesTable.getNationalDexNumber(411)) // Chimecho

        val owned = ByteArray(52)
        val seen = ByteArray(52)
        // Wurmple (#265 in NatDex -> internal 290) caught; Poochyena (#261 -> internal 286) seen only
        setDexBit(owned, 265)
        setDexBit(seen, 261)

        assertEquals(DexStatus.CAUGHT, Gen3Pokedex.getStatus(290, true, owned, seen))
        assertEquals(DexStatus.SEEN, Gen3Pokedex.getStatus(286, true, owned, seen))
        assertEquals(DexStatus.UNSEEN, Gen3Pokedex.getStatus(288, true, owned, seen)) // Zigzagoon
        assertEquals(DexStatus.UNKNOWN, Gen3Pokedex.getStatus(290, false, owned, seen))

        val snap = baseSnapshot(mapGroup = 0, mapNum = 16, dexValid = true, dexOwned = owned, dexSeen = seen)
        val mods = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = listOf(fakeMon(277, 10)),
            repelMode = RepelMode.AUTO,
            repelSteps = 0,
            fluteByte = 0,
            snapshot = snap
        )
        val table101 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 16)!!
        val resolved = Gen3EncounterResolver.resolve(table101, EncounterMethod.WALK, mods)!!
        assertTrue(resolved.dexValid)
        assertEquals(1, resolved.caughtCount)
        val byName = resolved.entries.associateBy { it.speciesName }
        assertEquals(DexStatus.CAUGHT, byName["Wurmple"]!!.dexStatus)
        assertEquals(DexStatus.SEEN, byName["Poochyena"]!!.dexStatus)
        assertEquals(DexStatus.UNSEEN, byName["Zigzagoon"]!!.dexStatus)
    }

    @Test
    fun emitsRoamerAlertBadgeWhenActiveRoamerIsOnCurrentMap() {
        val snap = baseSnapshot(
            mapGroup = 0,
            mapNum = 16,
            roamerActive = true,
            roamerSpecies = 408, // Latios
            roamerLevel = 40,
            roamerMapGroup = 0,
            roamerMapNum = 16
        )
        val mods = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = listOf(fakeMon(277, 15)),
            repelMode = RepelMode.AUTO,
            repelSteps = 0,
            fluteByte = 0,
            snapshot = snap
        )
        val table101 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 16)!!
        val resolved = Gen3EncounterResolver.resolve(table101, EncounterMethod.WALK, mods)!!
        assertNotNull(resolved.roamerAlert)
        assertEquals("Latios", resolved.roamerAlert!!.speciesName)
        assertTrue("\u2605 LATIOS HERE!" in resolved.activeBadges)

        // Different map -> no current-map alert badge, but activeRoamer carries route info!
        val otherSnap = snap.copy(roamerMapNum = 17)
        val otherMods = EncounterModifiers.fromSession(Gen3Version.EMERALD, listOf(fakeMon(277, 15)), RepelMode.AUTO, 0, 0, otherSnap)
        val otherResolved = Gen3EncounterResolver.resolve(table101, EncounterMethod.WALK, otherMods)!!
        assertNull(otherResolved.roamerAlert)
        assertNotNull(otherResolved.activeRoamer)
        assertFalse(otherResolved.activeRoamer!!.isOnCurrentMap)
        assertEquals("Route 102", otherResolved.activeRoamer!!.mapName)
        assertFalse(otherResolved.activeBadges.any { it.contains("HERE!") })
    }

    @Test
    fun injectsSwarmAndAppliesRepelTrickProperly() {
        // Route 102 (mapGroup 0, mapNum 17) with Seedot (306) Lv 3 outbreak at 50%
        val table102 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 17)!!
        val snap = baseSnapshot(
            mapGroup = 0,
            mapNum = 17,
            outbreakActive = true,
            outbreakSpecies = 298, // Seedot (1% base -> 50% swarm)
            outbreakLevel = 3,
            outbreakProb = 50,
            outbreakMapGroup = 0,
            outbreakMapNum = 17
        )
        val mods = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = listOf(fakeMon(277, 10)),
            repelMode = RepelMode.OFF,
            repelSteps = 0,
            fluteByte = 0,
            snapshot = snap
        )
        val resolved = Gen3EncounterResolver.resolve(table102, EncounterMethod.WALK, mods)!!
        assertTrue(resolved.swarmActive)
        assertTrue("SWARM!" in resolved.activeBadges)
        val seedot = resolved.entries.firstOrNull { it.speciesName == "Seedot" }
        assertNotNull(seedot)
        assertTrue("Expected boosted Seedot rate >= 50%, got ${seedot!!.effectivePercent}", seedot.effectivePercent >= 50.0)
        assertEquals(100.0, resolved.entries.sumOf { it.effectivePercent }, 1e-3)

        // Preview Lv 4 Repel blocks the Lv 3 Seedot swarm (since max level of swarm slot is 3)
        val repelMods = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = listOf(fakeMon(277, 4)),
            repelMode = RepelMode.PREVIEW,
            repelSteps = 0,
            fluteByte = 0,
            snapshot = snap
        )
        val repelResolved = Gen3EncounterResolver.resolve(table102, EncounterMethod.WALK, repelMods)!!
        val seedotAfterRepel = repelResolved.entries.firstOrNull { it.speciesName == "Seedot" }
        assertNull("Lv 3 Seedot should be filtered by Lv 4 Repel", seedotAfterRepel)
        val blockedSeedot = repelResolved.blockedEntries.firstOrNull { it.speciesName == "Seedot" }
        assertNotNull("Lv 3 Seedot should appear in blockedEntries", blockedSeedot)
        assertTrue(blockedSeedot!!.blockedByRepel)
        assertEquals(3, blockedSeedot.maxLevel)
    }

    @Test
    fun loadsFeebasTilesComputesDeterministicSpotsAndInjectsFiftyPercentOnFacingTile() {
        val emeraldTiles = Gen3FeebasLocator.getTilesForVersion(Gen3Version.EMERALD)
        val rsTiles = Gen3FeebasLocator.getTilesForVersion(Gen3Version.RUBY)
        assertEquals(447, emeraldTiles.size)
        assertEquals(447, rsTiles.size)

        val seed = 0x1234
        val spotIds = Gen3FeebasLocator.computeFeebasSpotIds(seed)
        assertEquals(6, spotIds.size)
        assertTrue(spotIds.all { it in 4..447 })

        val targetTile = emeraldTiles[spotIds.first()]!!
        // Stand 1 tile north of targetTile and face South (playerFacing = 1) -> facing targetTile!
        val facingSnap = baseSnapshot(
            mapGroup = 0,
            mapNum = 34, // Route 119
            feebasSeedValid = true,
            feebasSeed = seed,
            playerX = targetTile.x,
            playerY = targetTile.y - 1,
            playerFacing = 1
        )
        val mods = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = listOf(fakeMon(277, 25)),
            repelMode = RepelMode.AUTO,
            repelSteps = 0,
            fluteByte = 0,
            snapshot = facingSnap.copy(playerPositionValid = true)
        )
        val route119 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 34)!!
        val resolvedOldRod = Gen3EncounterResolver.resolve(route119, EncounterMethod.OLD_ROD, mods)!!
        assertNotNull(resolvedOldRod.feebasRadar)
        assertTrue(resolvedOldRod.feebasRadar!!.isFacingFeebasTile)
        assertTrue("\u2605 FEEBAS TILE!" in resolvedOldRod.activeBadges)
        assertEquals("Feebas tile in front! (50% Lv20-25)", resolvedOldRod.specialNote)

        val feebas = resolvedOldRod.entries.firstOrNull { it.speciesName == "Feebas" }
        assertNotNull(feebas)
        assertEquals(50.0, feebas!!.effectivePercent, 1e-6)
        assertEquals(20, feebas.minLevel)
        assertEquals(25, feebas.maxLevel)
        assertEquals(100.0, resolvedOldRod.entries.sumOf { it.effectivePercent }, 1e-4)

        // Move 3 tiles west & face West (away from tile) -> radar shows relative offset and no Feebas injection
        val awayRadar = Gen3FeebasLocator.locate(
            version = Gen3Version.EMERALD,
            mapGroup = 0,
            mapNum = 34,
            seedValid = true,
            seed = seed,
            playerX = targetTile.x - 3,
            playerY = targetTile.y,
            playerFacing = 3
        )!!
        assertFalse(awayRadar.isFacingFeebasTile)
        assertTrue(awayRadar.formatSummary().contains("Feebas ("))
        assertNull(Gen3FeebasLocator.locate(Gen3Version.EMERALD, 0, 16, true, seed, 5, 5, 1))
        assertNull(Gen3FeebasLocator.locate(Gen3Version.EMERALD, 0, 34, false, seed, 5, 5, 1))
    }

    @Test
    fun roamerSurvivesRepelTrickWhenRegularSlotsAreBlockedAndDexTotalStaysStable() {
        val owned = ByteArray(52)
        val seen = ByteArray(52)
        // Route 101 has Wurmple (290 -> NatDex 265), Poochyena (286 -> 261), Zigzagoon (288 -> 263)
        // Mark Wurmple + Poochyena caught (2/3)
        setDexBit(owned, 265)
        setDexBit(owned, 261)

        val snap = baseSnapshot(
            mapGroup = 0,
            mapNum = 16,
            dexValid = true,
            dexOwned = owned,
            dexSeen = seen,
            roamerActive = true,
            roamerSpecies = 408, // Latios Lv 40
            roamerLevel = 40,
            roamerMapGroup = 0,
            roamerMapNum = 16
        )
        val table101 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 16)!!

        // Lv 40 lead with Repel PREV blocks Lv 2-3 Route 101 Pokemon, leaving only Latios Lv 40
        val modsLv40 = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = listOf(fakeMon(277, 40)),
            repelMode = RepelMode.PREVIEW,
            repelSteps = 0,
            fluteByte = 0,
            snapshot = snap
        )
        val resLv40 = Gen3EncounterResolver.resolve(table101, EncounterMethod.WALK, modsLv40)!!
        assertFalse(resLv40.allBlockedByRepel)
        assertEquals(25.0, resLv40.effectivePassRatePercent, 1e-6)
        assertEquals(1, resLv40.entries.size)
        assertEquals("Latios", resLv40.entries[0].speciesName)
        assertEquals(100.0, resLv40.entries[0].effectivePercent, 1e-6)
        assertEquals(40, resLv40.entries[0].minLevel)
        assertEquals(40, resLv40.entries[0].maxLevel)
        assertTrue(resLv40.modifierSummary?.contains("Roamer Lv40") == true)
        assertEquals(3, resLv40.dexTotalCount)
        assertEquals(2, resLv40.caughtCount)
        assertEquals(3, resLv40.blockedEntries.size)
        assertEquals(3, resLv40.maxUnlockLevel)

        // Lv 41 lead blocks Latios Lv 40 too -> allBlockedByRepel = true, dexTotalCount/caughtCount still 2/3
        val modsLv41 = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = listOf(fakeMon(277, 41)),
            repelMode = RepelMode.PREVIEW,
            repelSteps = 0,
            fluteByte = 0,
            snapshot = snap
        )
        val resLv41 = Gen3EncounterResolver.resolve(table101, EncounterMethod.WALK, modsLv41)!!
        assertTrue(resLv41.allBlockedByRepel)
        assertTrue(resLv41.entries.isEmpty())
        assertEquals(0.0, resLv41.effectivePassRatePercent, 1e-6)
        assertEquals(3, resLv41.dexTotalCount)
        assertEquals(2, resLv41.caughtCount)
        assertEquals(4, resLv41.blockedEntries.size)
        assertEquals("Latios", resLv41.blockedEntries.first().speciesName)
        assertEquals(40, resLv41.maxUnlockLevel)
    }
    @Test
    fun appliesRoamerRepelAndSwarmFallbackBeforeNormalizingThePool() {
        val table = MapEncounterTable(0, 17, "Route 102", mapOf(
            EncounterMethod.WALK to listOf(RawEncounterSlot(288, 20, 20, 100))
        ))
        val mods = EncounterModifiers(
            version = Gen3Version.EMERALD, repelMode = RepelMode.PREVIEW, repelLevel = 10
        )
        val failedSwarm = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, mods.copy(
            swarmHere = SwarmInfo(298, 5, 50)
        ))!!
        assertEquals(100.0, failedSwarm.effectivePassRatePercent, 1e-6)
        assertEquals(288, failedSwarm.entries.single().speciesId)
        val roamer = RoamerAlert(408, "Latios", 5)
        val failedRoamer = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, mods.copy(roamerHere = roamer))!!
        assertEquals(75.0, failedRoamer.effectivePassRatePercent, 1e-6)
        val allowedRoamer = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, mods.copy(
            roamerHere = roamer.copy(level = 40)
        ))!!
        assertEquals(25.0, allowedRoamer.entries.single { it.speciesId == 408 }.effectivePercent, 1e-6)
    }
    @Test
    fun invalidFacingNeverTreatsThePlayersTileAsTheTarget() {
        for (version in listOf(Gen3Version.RUBY, Gen3Version.EMERALD)) {
            val seed = 0x1234
            val id = Gen3FeebasLocator.computeFeebasSpotIds(seed).first()
            val tile = Gen3FeebasLocator.getTilesForVersion(version).getValue(id)
            val radar = Gen3FeebasLocator.locate(version, 0, 34, true, seed, tile.x, tile.y, 0)!!
            assertFalse(radar.isFacingFeebasTile)
        }
    }
}
