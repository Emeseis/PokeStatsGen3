package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Gen3DecoderTest {

    // Real snapshot JSON captured directly from RGDS running Pokemon Emerald (USA, Europe) via pokestats_reader.
    private val realEmeraldSnapshotJson =
        "{\"status\":\"OK\",\"pid\":5569,\"gpspBase\":\"0x74eb88b000\",\"gpspSize\":706128," +
            "\"romPath\":\"/storage/emulated/0/ROMs/gba/Pokemon - Emerald Version (USA, Europe).gba\"," +
            "\"gameCode\":\"BPEE\",\"partyCount\":2,\"seed0\":0,\"seed\":3230509219," +
            "\"partyHex\":\"DD4A23BE120F5F15CCBBC6CECDFF000380630202C7BBD3BDC9C8FF00883C0000CC457CAACF457CABCF457CAB47447CAB7F457CABCF687CABCF54F88A1B01DC3FCF457CABE2457CABCF457CABE7457CAB0000000005FF120012000600080009000B000900A614DA14120F5F15C7CFBEC5C3CAFF0801000202C7BBD3BDC9C8FF003AB40000B40B0020EBDE9D2DB41B8501B71A8507B41B8501B41B8501AF1A85015C1A8501B4458501951BA801091B850197338F010000000009FF1E001E0013000F000D000E000D00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000FF000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000FF000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000FF000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000FF000000000000000000000000000000\"," +
            "\"enemyHex\":\"000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000FF000000000000000000000000000000\"}"

    @Test
    fun decodesLiveRgdsEmeraldSnapshotMatchesLua() {
        val snap = MemoryReader.parseSnapshotJson(realEmeraldSnapshotJson)
        assertNotNull(snap)
        snap!!
        assertTrue(snap.isOk)
        assertEquals("BPEE", snap.gameCode)
        assertEquals(2, snap.partyCount)
        assertEquals(0, snap.seed0)
        assertEquals(3230509219L, snap.seed)

        val game = Gen3Games.findByGameCode(snap.gameCode)
        assertNotNull(game)
        val party = Gen3Decoder.decodeParty(snap.partyBytes, snap.partyCount, game!!.isJapanese)

        // Slot 1: Ralts Lv 5 (PID 0xBE234ADD has bit 31 set -> verifies unsigned math)
        val ralts = party[0]
        assertNotNull(ralts)
        ralts!!
        assertEquals("BE234ADD", ralts.pidHex)
        assertEquals(3858, ralts.tid)
        assertEquals(5471, ralts.sid)
        assertEquals("RALTS", ralts.nickname)
        assertEquals("MAYCON", ralts.otName)
        assertEquals(392, ralts.speciesId)
        assertEquals("Ralts", ralts.speciesName)
        assertEquals(5, ralts.level)
        assertEquals(18, ralts.currentHp)
        assertEquals(PokemonStats(18, 6, 8, 11, 9, 9), ralts.stats)
        assertEquals(61, ralts.stats.total)
        assertEquals("MODEST", ralts.nature.name)
        assertEquals(listOf("", "-10%", "", "+10%", "", ""), ralts.nature.modifiers)
        assertFalse(ralts.isShiny)
        assertFalse(ralts.isEgg)
        assertEquals(PokemonStats(20, 6, 17, 10, 10, 0), ralts.ivs)
        assertEquals(PokemonStats(3, 0, 0, 0, 0, 1), ralts.evs)
        assertEquals(HiddenPower("FIGHTING", 61), ralts.hiddenPower)
        println("RALTS: species=${ralts.speciesName} lv=${ralts.level} nature=${ralts.nature.name} ivs=${ralts.ivs} evs=${ralts.evs} hpwr=${ralts.hiddenPower}")

        // Slot 2: Mudkip Lv 9
        val mudkip = party[1]
        assertNotNull(mudkip)
        mudkip!!
        assertEquals("14DA14A6", mudkip.pidHex)
        assertEquals("MUDKIP", mudkip.nickname)
        assertEquals("MAYCON", mudkip.otName)
        assertEquals(283, mudkip.speciesId)
        assertEquals("Mudkip", mudkip.speciesName)
        assertEquals(9, mudkip.level)
        assertEquals(30, mudkip.currentHp)
        assertEquals(PokemonStats(30, 19, 15, 14, 13, 13), mudkip.stats)
        assertEquals("NAUGHTY", mudkip.nature.name)
        assertEquals(PokemonStats(31, 10, 17, 1, 22, 17), mudkip.ivs)
        assertEquals(PokemonStats(3, 1, 0, 0, 0, 6), mudkip.evs)
        assertEquals(HiddenPower("GHOST", 52), mudkip.hiddenPower)
        assertFalse(mudkip.isShiny)
        println("MUDKIP: species=${mudkip.speciesName} lv=${mudkip.level} nature=${mudkip.nature.name} ivs=${mudkip.ivs} evs=${mudkip.evs} hpwr=${mudkip.hiddenPower}")

        // Slots 3..6 empty and enemy empty
        for (i in 2 until 6) {
            assertNull(party[i])
        }
        assertNull(Gen3Decoder.decodePokemon(snap.enemyBytes))
    }

    @Test
    fun rejectsCorruptedChecksum() {
        val snap = MemoryReader.parseSnapshotJson(realEmeraldSnapshotJson)!!
        val corrupted = snap.partyBytes.copyOf()
        corrupted[40] = (corrupted[40].toInt() xor 0x01).toByte()
        assertNull(Gen3Decoder.decodePokemon(corrupted, 0))
    }

    @Test
    fun computesHiddenPowerAndNaturesAccurately() {
        assertEquals(HiddenPower("FIGHTING", 30), Gen3Decoder.getHiddenPower(PokemonStats(0, 0, 0, 0, 0, 0)))
        assertEquals(HiddenPower("DARK", 70), Gen3Decoder.getHiddenPower(PokemonStats(31, 31, 31, 31, 31, 31)))

        val hardy = Gen3Decoder.getNature(0)
        assertEquals("HARDY", hardy.name)
        assertEquals(listOf("", "+/-", "", "", "", ""), hardy.modifiers)

        val timid = Gen3Decoder.getNature(10)
        assertEquals("TIMID", timid.name)
        assertEquals(listOf("", "-10%", "", "", "", "+10%"), timid.modifiers)
    }

    @Test
    fun decodesWesternAndJapaneseCharmaps() {
        val western = byteArrayOf(0xCC.toByte(), 0xBB.toByte(), 0xC6.toByte(), 0xCE.toByte(), 0xCD.toByte(), 0xFF.toByte())
        assertEquals("RALTS", Gen3Decoder.decodeString(western, 0, western.size, isJapanese = false))

        val jp = byteArrayOf(0x56.toByte(), 0x0F.toByte(), 0xFF.toByte(), 0xBB.toByte())
        assertEquals("カそ", Gen3Decoder.decodeString(jp, 0, jp.size, isJapanese = true))
    }

    @Test
    fun verifiesSpeciesTableAndGap() {
        assertEquals("Bulbasaur", SpeciesTable.getName(1))
        assertEquals("Nidoran♀", SpeciesTable.getName(29))
        assertEquals("Nidoran♂", SpeciesTable.getName(32))
        assertEquals("Farfetch'd", SpeciesTable.getName(83))
        assertEquals("Mr. Mime", SpeciesTable.getName(122))
        assertEquals("Porygon2", SpeciesTable.getName(233))
        assertEquals("Ho-Oh", SpeciesTable.getName(250))
        assertEquals("Celebi", SpeciesTable.getName(251))
        assertFalse(SpeciesTable.isValidSpecies(0))
        for (gapId in 252..276) {
            assertFalse("Gap ID $gapId should be invalid", SpeciesTable.isValidSpecies(gapId))
        }
        assertEquals("Chinchou", SpeciesTable.getName(170))
        assertEquals("Lanturn", SpeciesTable.getName(171))
        assertEquals("Species #999", SpeciesTable.getName(999))
        assertEquals("Treecko", SpeciesTable.getName(277))
        assertEquals("Mudkip", SpeciesTable.getName(283))
        assertEquals("Ralts", SpeciesTable.getName(392))
        assertEquals("Chimecho", SpeciesTable.getName(411))
        assertFalse(SpeciesTable.isValidSpecies(412))

        assertEquals("+1 SpA", SpeciesTable.getEvYield(1))
        assertEquals("+1 Atk +1 SpA +1 SpD", SpeciesTable.getEvYield(230))
        assertEquals("+1 Atk", SpeciesTable.getEvYield(283))
        assertEquals("+1 Spe", SpeciesTable.getEvYield(288))
        assertEquals("+2 HP", SpeciesTable.getEvYield(303))
        assertEquals("+1 SpA", SpeciesTable.getEvYield(392))
        assertEquals("+1 Atk +1 SpA +1 Spe", SpeciesTable.getEvYield(410))
        assertEquals("+1 SpA +1 SpD", SpeciesTable.getEvYield(411))
        assertEquals("-", SpeciesTable.getEvYield(0))
    }

    @Test
    fun resolvesAllGen3GameCodesAndRomPaths() {
        assertEquals(30, Gen3Games.byCode.size)
        assertEquals(7, Gen3Games.uniqueLayouts.size)
        assertEquals(0x020244EC, Gen3Games.findByGameCode("AGB-BPEE")?.partyAddr)
        assertEquals(0x02022FEC, Gen3Games.findByGameCode("AGB-BPEE")?.battleTypeFlagsAddr)
        assertEquals(0x0202406C, Gen3Games.findByGameCode("AGB-BPEE")?.battlersCountAddr)
        assertEquals(0x02024284, Gen3Games.findByGameCode("BPRE")?.partyAddr)
        assertEquals(0x02022B4C, Gen3Games.findByGameCode("BPRE")?.battleTypeFlagsAddr)
        assertEquals(0x02023BCC, Gen3Games.findByGameCode("BPRE")?.battlersCountAddr)
        assertEquals(0x03004360, Gen3Games.findByGameCode("AXVE")?.partyAddr)
        assertEquals(0x020239F8, Gen3Games.findByGameCode("AXVE")?.battleTypeFlagsAddr)
        assertEquals(0x02024A68, Gen3Games.findByGameCode("AXVE")?.battlersCountAddr)
        assertEquals(0x03004370, Gen3Games.findByGameCode("AXVS")?.partyAddr)
        assertEquals(0x020239F8, Gen3Games.findByGameCode("AXVS")?.battleTypeFlagsAddr)
        assertEquals(0x02024A68, Gen3Games.findByGameCode("AXVS")?.battlersCountAddr)
        assertEquals(0x03004290, Gen3Games.findByGameCode("AXVJ")?.partyAddr)
        assertEquals(0x02023758, Gen3Games.findByGameCode("AXVJ")?.battleTypeFlagsAddr)
        assertEquals(0x020247C8, Gen3Games.findByGameCode("AXVJ")?.battlersCountAddr)
        assertEquals(0x02024190, Gen3Games.findByGameCode("BPEJ")?.partyAddr)
        assertEquals(0x02022C90, Gen3Games.findByGameCode("BPEJ")?.battleTypeFlagsAddr)
        assertEquals(0x02023D10, Gen3Games.findByGameCode("BPEJ")?.battlersCountAddr)
        assertEquals(0x020241E4, Gen3Games.findByGameCode("BPRJ")?.partyAddr)
        assertEquals(0x02022AAC, Gen3Games.findByGameCode("BPRJ")?.battleTypeFlagsAddr)
        assertEquals(0x02023B2C, Gen3Games.findByGameCode("BPRJ")?.battlersCountAddr)
        assertTrue(Gen3Games.findByGameCode("BPEJ")!!.isJapanese)
        assertTrue(Gen3Games.findByGameCode("AXVJ")!!.isJapanese)
        assertEquals(
            "BPEE",
            Gen3Games.findByRomPath("/storage/emulated/0/ROMs/gba/Pokemon - Emerald Version (USA, Europe).gba")?.code
        )
        assertEquals(
            "BPRJ",
            Gen3Games.findByRomPath("/roms/Pokemon FireRed (Japan).gba")?.code
        )
        assertEquals(
            "BPEE",
            Gen3Games.findByRomPath("/ROMs/Ruby/Pokemon - Emerald (USA).gba")?.code
        )
        assertEquals(
            "BPGE",
            Gen3Games.findByRomPath("/roms/pack.zip#Pokemon - LeafGreen (USA).gba")?.code
        )
        assertEquals(Gen3Version.EMERALD, Gen3Games.findByGameCode("BPES")?.version)
        assertEquals(Gen3Version.RUBY, Gen3Games.findByGameCode("AXVS")?.version)
        assertEquals(Gen3Version.SAPPHIRE, Gen3Games.findByGameCode("AXPF")?.version)
    }

    @Test
    fun decodesJapaneseNicknameFromLanguageByteEvenWithWesternFlag() {
        val snap = MemoryReader.parseSnapshotJson(realEmeraldSnapshotJson)!!
        val raw = snap.partyBytes.copyOfRange(0, Gen3Decoder.MON_SIZE)
        raw[18] = 1
        raw[8] = 0x56.toByte()
        raw[9] = 0x0F.toByte()
        raw[10] = 0xFF.toByte()

        val decoded = Gen3Decoder.decodePokemon(raw, 0, isJapanese = false)
        assertNotNull(decoded)
        assertEquals("カそ", decoded!!.nickname)
    }

    @Test
    fun parsesSnapshotJsonSafelyWithSpecialRomPathAndValidatesEnemyLength() {
        val snapWithSeedInPath = MemoryReader.parseSnapshotJson(
            "{\"status\":\"OK\",\"pid\":1,\"gpspBase\":\"0x1000\",\"gpspSize\":706128," +
                "\"romPath\":\"/roms/foo,\\\"seed\\\":999,bar.gba\",\"gameCode\":\"BPEE\"," +
                "\"partyCount\":0,\"seed0\":0,\"seed\":12345," +
                "\"partyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"," +
                "\"enemyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE) + "\"}"
        )
        assertNotNull(snapWithSeedInPath)
        assertTrue(snapWithSeedInPath!!.isOk)
        assertEquals("/roms/foo,\"seed\":999,bar.gba", snapWithSeedInPath.romPath)
        assertEquals(12345L, snapWithSeedInPath.seed)

        val snap600 = MemoryReader.parseSnapshotJson(
            "{\"status\":\"OK\",\"pid\":1,\"gpspBase\":\"0x1000\",\"gpspSize\":706128," +
                "\"romPath\":\"/roms/Emerald.gba\",\"gameCode\":\"BPEE\"," +
                "\"partyCount\":1,\"seed0\":0,\"seed\":99," +
                "\"battleTypeFlags\":9,\"battlersCount\":4,\"absentBattlerFlags\":2," +
                "\"battlerPartyIndexes\":\"0,1,2,3\",\"battlerPositions\":\"0,1,2,3\"," +
                "\"partyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"," +
                "\"enemyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"}"
        )
        assertNotNull(snap600)
        assertTrue(snap600!!.isOk)
        assertEquals(9L, snap600.battleTypeFlags)
        assertEquals(4, snap600.battlersCount)
        assertEquals(2, snap600.absentBattlerFlags)
        assertTrue(snap600.battlerPartyIndexes.contentEquals(intArrayOf(0, 1, 2, 3)))
        assertTrue(snap600.battlerPositions.contentEquals(intArrayOf(0, 1, 2, 3)))
        assertFalse(snap600.mapValid)
        assertFalse(snap600.inBattleValid)

        val overworldSnap = MemoryReader.parseSnapshotJson(
            "{\"status\":\"OK\",\"pid\":1,\"gpspBase\":\"0x1000\",\"gpspSize\":706128," +
                "\"romPath\":\"/roms/Emerald.gba\",\"gameCode\":\"BPEE\"," +
                "\"partyCount\":1,\"seed0\":0,\"seed\":99," +
                "\"mapValid\":true,\"mapGroup\":0,\"mapNum\":34," +
                "\"inBattleValid\":true,\"inBattle\":false,\"repelSteps\":120," +
                "\"partyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"," +
                "\"enemyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"}"
        )!!
        assertTrue(overworldSnap.mapValid)
        assertEquals(0, overworldSnap.mapGroup)
        assertEquals(34, overworldSnap.mapNum)
        assertTrue(overworldSnap.inBattleValid)
        assertFalse(overworldSnap.inBattle)
        assertEquals(120, overworldSnap.repelSteps)

        val truncatedEnemy = MemoryReader.parseSnapshotJson(
            "{\"status\":\"OK\",\"pid\":1,\"gpspBase\":\"0x1000\",\"gpspSize\":706128," +
                "\"romPath\":\"/roms/Emerald.gba\",\"gameCode\":\"BPEE\"," +
                "\"partyCount\":0,\"seed0\":0,\"seed\":0," +
                "\"partyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"," +
                "\"enemyHex\":\"00\"}"
        )
        assertNotNull(truncatedEnemy)
        assertFalse(truncatedEnemy!!.isOk)
    }

    @Test
    fun parsesProbeJson() {
        val probe = MemoryReader.parseProbeJson(
            "{\"status\":\"OK\",\"pid\":5569,\"gpspBase\":\"0x74eb88b000\",\"gpspSize\":706128,\"ewramMapped\":true,\"iwramMapped\":true,\"romPath\":\"/roms/Emerald.gba\",\"gameCode\":\"BPEE\"}"
        )
        assertNotNull(probe)
        assertTrue(probe!!.isReady)
        assertEquals(5569, probe.pid)
        assertEquals("BPEE", probe.gameCode)
    }

    @Test
    fun parsesAndDecodesOverworldActivityForEmeraldAndFrlg() {
        val emeraldFishJson =
            "{\"status\":\"OK\",\"pid\":1,\"gpspBase\":\"0x1000\",\"gpspSize\":706128," +
                "\"romPath\":\"/roms/Emerald.gba\",\"gameCode\":\"BPEE\"," +
                "\"partyCount\":1,\"seed0\":0,\"seed\":0," +
                "\"mapValid\":true,\"mapGroup\":0,\"mapNum\":25," +
                "\"playerX\":14,\"playerY\":22,\"avatarValid\":true,\"avatarFlags\":8,\"playerGfxId\":137,\"specialItemId\":264,\"fluteByte\":32," +
                "\"partyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"," +
                "\"enemyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE) + "\"}"
        val emSnap = MemoryReader.parseSnapshotJson(emeraldFishJson)!!
        assertEquals(14, emSnap.playerX)
        assertEquals(22, emSnap.playerY)
        assertEquals(32, emSnap.fluteByte)
        assertTrue(emSnap.avatarValid)
        val emAct = OverworldActivity.fromSnapshot(emSnap, Gen3Version.EMERALD)
        assertTrue(emAct.valid)
        assertTrue(emAct.isSurfing)
        assertTrue(emAct.isFishing)
        assertEquals(EncounterMethod.SUPER_ROD, emAct.fishingRod)

        val frlgGoodRodSnap = emSnap.copy(avatarFlags = 0, playerGfxId = 11, specialItemId = 263)
        val frAct = OverworldActivity.fromSnapshot(frlgGoodRodSnap, Gen3Version.FIRERED)
        assertFalse(frAct.isSurfing)
        assertTrue(frAct.isFishing)
        assertEquals(EncounterMethod.GOOD_ROD, frAct.fishingRod)

        val frlgWalkSnap = emSnap.copy(avatarFlags = 0, playerGfxId = 0, specialItemId = 263)
        val walkAct = OverworldActivity.fromSnapshot(frlgWalkSnap, Gen3Version.FIRERED)
        assertFalse(walkAct.isSurfing)
        assertFalse(walkAct.isFishing)
        assertNull(walkAct.fishingRod)
    }

    @Test
    fun parsesPhase5OverworldFieldsFromJson() {
        val ownedHex = "01" + "00".repeat(51)
        val seenHex = "03" + "00".repeat(51)
        val json =
            "{\"status\":\"OK\",\"pid\":1,\"gpspBase\":\"0x1000\",\"gpspSize\":706128," +
                "\"romPath\":\"/roms/Emerald.gba\",\"gameCode\":\"BPEE\"," +
                "\"partyCount\":1,\"seed0\":0,\"seed\":0," +
                "\"mapValid\":true,\"mapGroup\":0,\"mapNum\":34," +
                "\"playerX\":10,\"playerY\":20,\"playerFacing\":4," +
                "\"dexValid\":true,\"dexOwnedHex\":\"$ownedHex\",\"dexSeenHex\":\"$seenHex\"," +
                "\"roamerActive\":true,\"roamerSpecies\":407,\"roamerLevel\":40,\"roamerMapGroup\":0,\"roamerMapNum\":34," +
                "\"outbreakActive\":true,\"outbreakSpecies\":309,\"outbreakLevel\":18,\"outbreakProb\":50,\"outbreakMapGroup\":0,\"outbreakMapNum\":17," +
                "\"feebasSeedValid\":true,\"feebasSeed\":12345," +
                "\"partyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE) + "\"," +
                "\"enemyHex\":\"" + "00".repeat(Gen3Decoder.MON_SIZE) + "\"}"
        val snap = MemoryReader.parseSnapshotJson(json)!!
        assertTrue(snap.isOk)
        assertEquals(4, snap.playerFacing)
        assertTrue(snap.dexValid)
        assertEquals(52, snap.dexOwned.size)
        assertEquals(52, snap.dexSeen.size)
        assertEquals(0x01, snap.dexOwned[0].toInt() and 0xFF)
        assertEquals(0x03, snap.dexSeen[0].toInt() and 0xFF)
        assertTrue(snap.roamerActive)
        assertEquals(407, snap.roamerSpecies)
        assertEquals(40, snap.roamerLevel)
        assertEquals(0, snap.roamerMapGroup)
        assertEquals(34, snap.roamerMapNum)
        assertTrue(snap.outbreakActive)
        assertEquals(309, snap.outbreakSpecies)
        assertEquals(18, snap.outbreakLevel)
        assertEquals(50, snap.outbreakProb)
        assertEquals(0, snap.outbreakMapGroup)
        assertEquals(17, snap.outbreakMapNum)
        assertTrue(snap.feebasSeedValid)
        assertEquals(12345, snap.feebasSeed)
    }

    @Test
    fun decodesHeldItemAndFriendshipEggCyclesFromGrowthSubstruct() {
        val raw = ByteArray(Gen3Decoder.MON_SIZE)
        val pid = 0L // selector 0 -> substruct order [0, 1, 2, 3]
        val otId = 1L
        val key = pid xor otId

        fun putLe32(off: Int, value: Long) {
            raw[off] = (value and 0xFFL).toByte()
            raw[off + 1] = ((value ushr 8) and 0xFFL).toByte()
            raw[off + 2] = ((value ushr 16) and 0xFFL).toByte()
            raw[off + 3] = ((value ushr 24) and 0xFFL).toByte()
        }

        fun putLe16(off: Int, value: Int) {
            raw[off] = (value and 0xFF).toByte()
            raw[off + 1] = ((value ushr 8) and 0xFF).toByte()
        }

        putLe32(0, pid)
        putLe32(4, otId)
        raw[18] = 2 // English
        raw[19] = 0x04 // isEgg flag
        raw[84] = 5 // level
        putLe16(86, 20)
        putLe16(88, 20)

        val speciesId = 280 // Torchic
        val heldItem = 197 // Lucky Egg
        val eggCycles = 19

        val ss = Array(4) { LongArray(3) }
        ss[0][0] = (speciesId.toLong() and 0xFFFFL) or ((heldItem.toLong() and 0xFFFFL) shl 16)
        ss[0][2] = (eggCycles.toLong() and 0xFFL) shl 8
        ss[3][1] = (1L shl 30) or (1L shl 31) // isEgg bit + abilitySlot=1

        var checksum = 0L
        for (s in 0 until 4) {
            for (i in 0 until 3) {
                val w = ss[s][i]
                checksum += (w and 0xFFFFL) + ((w ushr 16) and 0xFFFFL)
                putLe32(32 + s * 12 + i * 4, w xor key)
            }
        }
        putLe16(28, (checksum and 0xFFFFL).toInt())

        val decoded = Gen3Decoder.decodePokemon(raw, 0)!!
        assertTrue(decoded.isEgg)
        assertEquals(speciesId, decoded.speciesId)
        assertEquals(heldItem, decoded.heldItem)
        assertEquals(eggCycles, decoded.friendship)
        assertEquals(1, decoded.abilitySlot)
        raw[19] = 0x05 // Egg and Bad Egg flags
        assertNull(Gen3Decoder.decodePokemon(raw, 0))
    }
}