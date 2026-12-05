package com.rgds.pokestatsgen3

enum class BattleKind {
    NONE,
    WILD,
    TRAINER
}

data class ActiveEnemyState(
    val leftEnemy: DecodedPokemon?,
    val rightEnemy: DecodedPokemon?,
    val isDoubleBattle: Boolean,
    val inBattle: Boolean = (leftEnemy != null || rightEnemy != null),
    val battleKind: BattleKind = if (inBattle) BattleKind.WILD else BattleKind.NONE,
    val battleKnown: Boolean = true,
    val leftMayBeTransient: Boolean = leftEnemy == null,
    val rightMayBeTransient: Boolean = isDoubleBattle && rightEnemy == null,
    val leftPreview: DecodedPokemon? = null,
    val rightPreview: DecodedPokemon? = null
)

object Gen3BattleResolver {
    private const val BATTLE_TYPE_DOUBLE = 0x1L
    private const val BATTLE_TYPE_TRAINER = 0x8L
    private const val OPPONENT_LEFT = 1
    private const val OPPONENT_RIGHT = 3

    fun resolve(snapshot: MemorySnapshot, isJapanese: Boolean): ActiveEnemyState =
        resolve(snapshot, isJapanese) { bytes, index, japanese ->
            Gen3Decoder.decodePokemon(bytes, index * Gen3Decoder.MON_SIZE, japanese)
        }

    internal fun resolve(
        snapshot: MemorySnapshot,
        isJapanese: Boolean,
        decodeSlot: (ByteArray, Int, Boolean) -> DecodedPokemon?
    ): ActiveEnemyState {
        if (!snapshot.inBattleValid || !snapshot.inBattle) {
            return ActiveEnemyState(null, null, false, battleKnown = snapshot.inBattleValid)
        }
        val kind = if (snapshot.battleTypeFlags and BATTLE_TYPE_TRAINER != 0L) {
            BattleKind.TRAINER
        } else {
            BattleKind.WILD
        }
        val isDouble = snapshot.battleTypeFlags and BATTLE_TYPE_DOUBLE != 0L
        val left = findOpposingSlot(snapshot, OPPONENT_LEFT)
        val right = if (isDouble) findOpposingSlot(snapshot, OPPONENT_RIGHT) else Slot.ABSENT
        val duplicate = left.partyIndex != null && left.partyIndex == right.partyIndex
        val resolvedRight = if (duplicate) Slot.UNKNOWN else right

        fun decode(index: Int?) = index?.let {
            decodeSlot(snapshot.enemyBytes, it, isJapanese)
        }

        val leftMon = decode(left.partyIndex)
        val rightMon = decode(resolvedRight.partyIndex)
        fun preview(slot: Slot, active: DecodedPokemon?): DecodedPokemon? {
            if (kind != BattleKind.TRAINER || active == null || active.currentHp > 0) return null
            val incoming = snapshot.monToSwitchIntoIds.getOrNull(slot.battler) ?: return null
            if (incoming !in 0 until Gen3Decoder.PARTY_SIZE || incoming == left.partyIndex ||
                incoming == resolvedRight.partyIndex) return null
            return decode(incoming)?.takeIf { it.currentHp > 0 }
        }

        val leftNext = preview(left, leftMon)
        val rightNext = preview(resolvedRight, rightMon).takeUnless { it == leftNext }
        return ActiveEnemyState(
            leftMon, rightMon, isDouble, inBattle = true, battleKind = kind,
            leftMayBeTransient = !left.absent && leftMon == null,
            rightMayBeTransient = !resolvedRight.absent && rightMon == null,
            leftPreview = leftNext,
            rightPreview = rightNext
        )
    }

    private data class Slot(val battler: Int, val partyIndex: Int?, val absent: Boolean = false) {
        companion object {
            val UNKNOWN = Slot(-1, null)
            val ABSENT = Slot(-1, null, absent = true)
        }
    }

    private fun findOpposingSlot(snapshot: MemorySnapshot, position: Int): Slot {
        if (snapshot.battlersCount !in 2..4) return Slot.UNKNOWN
        val battler = (0 until snapshot.battlersCount)
            .singleOrNull { snapshot.battlerPositions.getOrNull(it) == position } ?: return Slot.UNKNOWN
        if (snapshot.absentBattlerFlags and (1 shl battler) != 0) return Slot.ABSENT
        val index = snapshot.battlerPartyIndexes.getOrNull(battler)
            ?.takeIf { it in 0 until Gen3Decoder.PARTY_SIZE }
        return Slot(battler, index)
    }
}
