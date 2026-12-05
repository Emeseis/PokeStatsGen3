package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Gen3BattleResolverTest {

    private fun writeU16LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeU32LE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = (value and 0xFFL).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFFL).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFFL).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFFL).toByte()
    }

    /**
     * Builds a valid 100-byte Gen 3 Pokemon struct using pid = 24 * n so substruct order is [0,1,2,3].
     */
    private fun buildValidMon(
        pidMultiplier: Long,
        speciesId: Int,
        level: Int = 10,
        currentHp: Int = 30,
        maxHp: Int = maxOf(30, currentHp)
    ): ByteArray {
        val pid = pidMultiplier * 24L
        val otId = 0x12345678L
        val key = otId xor pid
        val mon = ByteArray(Gen3Decoder.MON_SIZE)

        writeU32LE(mon, 0, pid)
        writeU32LE(mon, 4, otId)
        mon[8] = 0xFF.toByte()
        mon[18] = 2 // English
        mon[20] = 0xFF.toByte()

        val checksum = speciesId and 0xFFFF
        writeU16LE(mon, 28, checksum)

        for (i in 0 until 12) {
            val plain = if (i == 0) speciesId.toLong() else 0L
            writeU32LE(mon, 32 + i * 4, plain xor key)
        }

        mon[84] = level.toByte()
        writeU16LE(mon, 86, currentHp)
        writeU16LE(mon, 88, maxHp)
        for (statOff in intArrayOf(90, 92, 94, 96, 98)) {
            writeU16LE(mon, statOff, 12)
        }
        return mon
    }

    private fun buildEnemyParty(vararg slotMons: Pair<Int, ByteArray>): ByteArray {
        val bytes = ByteArray(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE)
        for ((slot, mon) in slotMons) {
            mon.copyInto(bytes, destinationOffset = slot * Gen3Decoder.MON_SIZE)
        }
        return bytes
    }

    private fun snapshotWithEnemies(
        enemyBytes: ByteArray,
        battleTypeFlags: Long = 0L,
        battlersCount: Int = 2,
        absentBattlerFlags: Int = 0,
        battlerPartyIndexes: IntArray = intArrayOf(0, 0, 0, 0),
        battlerPositions: IntArray = intArrayOf(0, 1, 2, 3),
        monToSwitchIntoIds: IntArray = intArrayOf(6, 6, 6, 6),
        inBattleValid: Boolean = true,
        inBattle: Boolean = true
    ): MemorySnapshot {
        return MemorySnapshot(
            status = "OK",
            pid = 1234,
            gpspBase = "0x1000",
            gpspSize = 706128L,
            romPath = "/roms/Emerald.gba",
            gameCode = "BPEE",
            partyCount = 1,
            seed0 = 0,
            seed = 0L,
            partyBytes = ByteArray(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE),
            enemyBytes = enemyBytes,
            battleTypeFlags = battleTypeFlags,
            battlersCount = battlersCount,
            absentBattlerFlags = absentBattlerFlags,
            battlerPartyIndexes = battlerPartyIndexes,
            battlerPositions = battlerPositions,
            monToSwitchIntoIds = monToSwitchIntoIds,
            inBattleValid = inBattleValid,
            inBattle = inBattle
        )
    }

    @Test
    fun resolvesSingleBattleFirstSlot() {
        val slot0 = buildValidMon(1L, speciesId = 288, level = 5, currentHp = 18) // Zigzagoon
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to slot0),
            battleTypeFlags = 0x0L,
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 0, 0, 0)
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertFalse(resolved.isDoubleBattle)
        assertNotNull(resolved.leftEnemy)
        assertEquals(288, resolved.leftEnemy!!.speciesId)
        assertNull(resolved.rightEnemy)
    }

    @Test
    fun resolvesTrainerSecondSlotAfterFirstFaints() {
        val faintedSlot0 = buildValidMon(1L, speciesId = 288, level = 5, currentHp = 0)
        val activeSlot1 = buildValidMon(2L, speciesId = 283, level = 8, currentHp = 24) // Mudkip
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to faintedSlot0, 1 to activeSlot1),
            battleTypeFlags = 0x8L, // BATTLE_TYPE_TRAINER
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 1, 0, 0)
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertFalse(resolved.isDoubleBattle)
        assertEquals(283, resolved.leftEnemy?.speciesId)
        assertNull(resolved.rightEnemy)
    }

    @Test
    fun resolvesTrainerAiSwitchEvenWhileFirstSlotStillHasHp() {
        val switchedOutSlot0 = buildValidMon(1L, speciesId = 288, level = 5, currentHp = 14)
        val activeSlot1 = buildValidMon(2L, speciesId = 277, level = 9, currentHp = 26) // Treecko
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to switchedOutSlot0, 1 to activeSlot1),
            battleTypeFlags = 0x8L,
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 1, 0, 0)
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertFalse(resolved.isDoubleBattle)
        assertEquals(277, resolved.leftEnemy?.speciesId)
    }

    @Test
    fun resolvesDoubleBattleAndTagTeamTrainerBInSlot3() {
        val foeLeft = buildValidMon(1L, speciesId = 288, level = 12, currentHp = 30)
        val foeRight = buildValidMon(2L, speciesId = 392, level = 13, currentHp = 28) // Ralts in slot 3
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to foeLeft, 3 to foeRight),
            battleTypeFlags = 0x9L, // BATTLE_TYPE_DOUBLE | BATTLE_TYPE_TRAINER
            battlersCount = 4,
            battlerPartyIndexes = intArrayOf(0, 0, 1, 3),
            battlerPositions = intArrayOf(0, 1, 2, 3)
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertTrue(resolved.isDoubleBattle)
        assertEquals(288, resolved.leftEnemy?.speciesId)
        assertEquals(392, resolved.rightEnemy?.speciesId)
    }

    @Test
    fun resolvesRemainingFoeWhenOneDoubleBattleOpponentIsAbsent() {
        val faintedLeft = buildValidMon(1L, speciesId = 288, level = 12, currentHp = 0)
        val activeRight = buildValidMon(2L, speciesId = 283, level = 13, currentHp = 22)
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to faintedLeft, 1 to activeRight),
            battleTypeFlags = 0x9L,
            battlersCount = 4,
            absentBattlerFlags = 1 shl 1, // battler 1 (OPPONENT_LEFT) absent
            battlerPartyIndexes = intArrayOf(0, 1, 1, 1)
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertTrue(resolved.isDoubleBattle)
        assertNull(resolved.leftEnemy)
        assertFalse(resolved.leftMayBeTransient)
        assertEquals(283, resolved.rightEnemy?.speciesId)
    }

    @Test
    fun treatsMissingActiveSlotAsTransientRatherThanShowingTheReserve() {
        val wildSlot0 = buildValidMon(1L, speciesId = 277, level = 4, currentHp = 16)
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to wildSlot0),
            battleTypeFlags = 0x0L,
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 3, 0, 0) // stale index 3 from previous battle
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertFalse(resolved.isDoubleBattle)
        assertNull(resolved.leftEnemy)
        assertTrue(resolved.leftMayBeTransient)
    }

    @Test
    fun respectsNonDefaultBattlerPositionsOrdering() {
        val foeLeft = buildValidMon(1L, speciesId = 277, level = 15, currentHp = 35)
        val foeRight = buildValidMon(2L, speciesId = 283, level = 15, currentHp = 35)
        // Swap battler 1 and battler 3 positions
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to foeLeft, 1 to foeRight),
            battleTypeFlags = 0x9L,
            battlersCount = 4,
            battlerPartyIndexes = intArrayOf(0, 1, 1, 0),
            battlerPositions = intArrayOf(0, 3, 2, 1)
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertTrue(resolved.isDoubleBattle)
        assertEquals(277, resolved.leftEnemy?.speciesId)
        assertEquals(283, resolved.rightEnemy?.speciesId)
    }

    @Test
    fun ignoresResidualEnemyPartyOutsideBattleOrWithUnknownBattleState() {
        val lastWild = buildValidMon(1L, speciesId = 392, level = 4, currentHp = 14)
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to lastWild),
            battleTypeFlags = 0x9L,
            battlersCount = 4,
            inBattleValid = true,
            inBattle = false
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertFalse(resolved.inBattle)
        assertFalse(resolved.isDoubleBattle)
        assertNull(resolved.leftEnemy)
        assertNull(resolved.rightEnemy)
        assertFalse(Gen3BattleResolver.resolve(snap.copy(inBattleValid = false), false).battleKnown)
    }

    @Test
    fun resolvesWildAndTrainerBattleKindsAcrossEmptySingleAndDoubleBattles() {
        val emptySnap = snapshotWithEnemies(enemyBytes = buildEnemyParty(), inBattleValid = true, inBattle = false)
        assertEquals(BattleKind.NONE, Gen3BattleResolver.resolve(emptySnap, isJapanese = false).battleKind)

        val wildMon = buildValidMon(1L, speciesId = 290, level = 3, currentHp = 12)
        val wildSnap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to wildMon),
            battleTypeFlags = 0x0L,
            battlersCount = 2,
            inBattleValid = true,
            inBattle = true
        )
        assertEquals(BattleKind.WILD, Gen3BattleResolver.resolve(wildSnap, isJapanese = false).battleKind)

        val trainerSingle = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to wildMon),
            battleTypeFlags = 0x8L, // BATTLE_TYPE_TRAINER
            battlersCount = 2,
            inBattleValid = true,
            inBattle = true
        )
        assertEquals(BattleKind.TRAINER, Gen3BattleResolver.resolve(trainerSingle, isJapanese = false).battleKind)

        val foeRight = buildValidMon(2L, speciesId = 286, level = 5, currentHp = 18)
        val trainerDouble = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to wildMon, 1 to foeRight),
            battleTypeFlags = 0x9L, // BATTLE_TYPE_DOUBLE | BATTLE_TYPE_TRAINER
            battlersCount = 4,
            battlerPartyIndexes = intArrayOf(0, 0, 1, 1),
            inBattleValid = true,
            inBattle = true
        )
        val resolvedDouble = Gen3BattleResolver.resolve(trainerDouble, isJapanese = false)
        assertTrue(resolvedDouble.isDoubleBattle)
        assertEquals(BattleKind.TRAINER, resolvedDouble.battleKind)
    }

    @Test
    fun previewsIncomingTrainerMonDuringShiftPromptWhenActiveFaints() {
        val faintedSlot0 = buildValidMon(1L, speciesId = 288, level = 12, currentHp = 0) // Zigzagoon
        val faintedSlot1 = buildValidMon(2L, speciesId = 286, level = 14, currentHp = 0) // Poochyena
        val incomingSlot2 = buildValidMon(3L, speciesId = 392, level = 16, currentHp = 38) // Ralts
        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to faintedSlot0, 1 to faintedSlot1, 2 to incomingSlot2),
            battleTypeFlags = 0x8L, // BATTLE_TYPE_TRAINER
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 0, 0, 0), // still pointing at fainted slot 0
            monToSwitchIntoIds = intArrayOf(6, 2, 6, 6), // AI chose slot 2 for battler 1
            inBattleValid = true,
            inBattle = true
        )

        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertEquals(BattleKind.TRAINER, resolved.battleKind)
        assertEquals(288, resolved.leftEnemy?.speciesId)
        assertEquals(392, resolved.leftPreview?.speciesId)
        assertEquals(38, resolved.leftPreview?.currentHp)
    }

    @Test
    fun doesNotPreviewIncomingMonWhenActiveIsAliveOrNoValidReplacement() {
        val aliveSlot0 = buildValidMon(1L, speciesId = 288, level = 12, currentHp = 10)
        val incomingSlot1 = buildValidMon(2L, speciesId = 392, level = 16, currentHp = 38)

        val stillAliveSnap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to aliveSlot0, 1 to incomingSlot1),
            battleTypeFlags = 0x8L,
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 0, 0, 0),
            monToSwitchIntoIds = intArrayOf(6, 1, 6, 6),
            inBattleValid = true,
            inBattle = true
        )
        assertEquals(288, Gen3BattleResolver.resolve(stillAliveSnap, isJapanese = false).leftEnemy?.speciesId)

        val faintedSlot0 = buildValidMon(1L, speciesId = 288, level = 12, currentHp = 0)
        val noSwitchSnap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to faintedSlot0, 1 to incomingSlot1),
            battleTypeFlags = 0x8L,
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 0, 0, 0),
            monToSwitchIntoIds = intArrayOf(6, 6, 6, 6),
            inBattleValid = true,
            inBattle = true
        )
        assertEquals(288, Gen3BattleResolver.resolve(noSwitchSnap, isJapanese = false).leftEnemy?.speciesId)

        val wildSnap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to faintedSlot0, 1 to incomingSlot1),
            battleTypeFlags = 0x0L, // Wild battle
            battlersCount = 2,
            battlerPartyIndexes = intArrayOf(0, 0, 0, 0),
            monToSwitchIntoIds = intArrayOf(6, 1, 6, 6),
            inBattleValid = true,
            inBattle = true
        )
        assertEquals(288, Gen3BattleResolver.resolve(wildSnap, isJapanese = false).leftEnemy?.speciesId)
    }

    @Test
    fun previewsIncomingTrainerMonInDoubleBattleWithoutDuplicatingPartner() {
        val faintedLeft = buildValidMon(1L, speciesId = 288, level = 12, currentHp = 0)
        val aliveRight = buildValidMon(2L, speciesId = 283, level = 14, currentHp = 30)
        val incomingSlot2 = buildValidMon(3L, speciesId = 277, level = 15, currentHp = 36)

        val snap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to faintedLeft, 1 to aliveRight, 2 to incomingSlot2),
            battleTypeFlags = 0x9L, // DOUBLE | TRAINER
            battlersCount = 4,
            battlerPartyIndexes = intArrayOf(0, 0, 1, 1),
            monToSwitchIntoIds = intArrayOf(6, 2, 6, 6),
            inBattleValid = true,
            inBattle = true
        )
        val resolved = Gen3BattleResolver.resolve(snap, isJapanese = false)
        assertTrue(resolved.isDoubleBattle)
        assertEquals(288, resolved.leftEnemy?.speciesId)
        assertEquals(277, resolved.leftPreview?.speciesId)
        assertEquals(283, resolved.rightEnemy?.speciesId)

        // Guard: if switch-in index ever collided with partner's active slot (1), ignore it
        val dupSnap = snapshotWithEnemies(
            enemyBytes = buildEnemyParty(0 to faintedLeft, 1 to aliveRight, 2 to incomingSlot2),
            battleTypeFlags = 0x9L,
            battlersCount = 4,
            battlerPartyIndexes = intArrayOf(0, 0, 1, 1),
            monToSwitchIntoIds = intArrayOf(6, 1, 6, 6),
            inBattleValid = true,
            inBattle = true
        )
        val dupResolved = Gen3BattleResolver.resolve(dupSnap, isJapanese = false)
        assertEquals(288, dupResolved.leftEnemy?.speciesId)
        assertEquals(283, dupResolved.rightEnemy?.speciesId)
    }

    @Test
    fun parsesMonToSwitchIntoIdsFromSnapshotJson() {
        val partyHex = "00".repeat(Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE)
        val json = """{"status":"OK","pid":123,"gpspBase":"0x1000","gpspSize":706128,"romPath":"/r.gba","gameCode":"BPEE","partyCount":1,"seed0":0,"seed":0,"battleTypeFlags":8,"battlersCount":2,"absentBattlerFlags":0,"battlerPartyIndexes":"0,0,0,0","battlerPositions":"0,1,2,3","monToSwitchIntoIds":"6,2,6,6","partyHex":"$partyHex","enemyHex":"$partyHex"}"""
        val snap = MemoryReader.parseSnapshotJson(json)
        assertNotNull(snap)
        assertEquals(6, snap!!.monToSwitchIntoIds[0])
        assertEquals(2, snap.monToSwitchIntoIds[1])
        assertEquals(6, snap.monToSwitchIntoIds[2])
        assertEquals(6, snap.monToSwitchIntoIds[3])
    }
}
