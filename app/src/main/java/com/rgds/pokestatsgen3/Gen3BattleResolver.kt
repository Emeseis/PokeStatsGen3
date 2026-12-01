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
    val battleKind: BattleKind = if (leftEnemy != null || rightEnemy != null) BattleKind.WILD else BattleKind.NONE
)

/**
 * Resolves the currently active opposing Pokemon on the battlefield from Gen 3 RAM.
 *
 * Uses `gBattleTypeFlags`, `gBattlersCount`, `gBattlerPartyIndexes`, `gBattlerPositions`,
 * and `gAbsentBattlerFlags` together with all 6 slots of `gEnemyParty` so trainer switches,
 * double battles, multi/tag-team battles (where Trainer B occupies slots 3..5), and fainted
 * slots resolve to the exact Pokemon on the field.
 */
object Gen3BattleResolver {
    private const val BATTLE_TYPE_DOUBLE = 0x1L
    private const val BATTLE_TYPE_TRAINER = 0x8L
    private const val B_POSITION_OPPONENT_LEFT = 1
    private const val B_POSITION_OPPONENT_RIGHT = 3
    private const val MAX_BATTLERS = 4

    fun resolve(snapshot: MemorySnapshot, isJapanese: Boolean): ActiveEnemyState {
        val slotCount = (snapshot.enemyBytes.size / Gen3Decoder.MON_SIZE).coerceAtMost(Gen3Decoder.PARTY_SIZE)
        val enemyParty = List(Gen3Decoder.PARTY_SIZE) { i ->
            if (i < slotCount) {
                Gen3Decoder.decodePokemon(snapshot.enemyBytes, i * Gen3Decoder.MON_SIZE, isJapanese)
            } else {
                null
            }
        }

        if (enemyParty.all { it == null }) {
            return ActiveEnemyState(
                leftEnemy = null,
                rightEnemy = null,
                isDoubleBattle = false,
                inBattle = false,
                battleKind = BattleKind.NONE
            )
        }

        val resolvedKind = if ((snapshot.battleTypeFlags and BATTLE_TYPE_TRAINER) != 0L) {
            BattleKind.TRAINER
        } else {
            BattleKind.WILD
        }

        val battlersCount = snapshot.battlersCount.coerceIn(0, MAX_BATTLERS)
        val leftBattler = findBattlerByPosition(snapshot.battlerPositions, battlersCount, B_POSITION_OPPONENT_LEFT, defaultSlot = 1)
        val rightBattler = findBattlerByPosition(snapshot.battlerPositions, battlersCount, B_POSITION_OPPONENT_RIGHT, defaultSlot = 3)
        val rawLeftIdx = snapshot.battlerPartyIndexes.getOrNull(leftBattler) ?: 0
        val rawRightIdx = snapshot.battlerPartyIndexes.getOrNull(rightBattler) ?: 1

        if (snapshot.inBattleValid && !snapshot.inBattle) {
            val fallback = fallbackEnemy(enemyParty, rawLeftIdx)
            return ActiveEnemyState(
                leftEnemy = fallback,
                rightEnemy = null,
                isDoubleBattle = false,
                inBattle = false,
                battleKind = if (fallback != null) resolvedKind else BattleKind.NONE
            )
        }

        val isTrainerBattle = resolvedKind == BattleKind.TRAINER
        val isDouble = (snapshot.battleTypeFlags and BATTLE_TYPE_DOUBLE) != 0L && battlersCount >= MAX_BATTLERS
        val leftAbsent = isDouble && ((snapshot.absentBattlerFlags and (1 shl leftBattler)) != 0)
        val rightAbsent = isDouble && ((snapshot.absentBattlerFlags and (1 shl rightBattler)) != 0)

        if (isDouble) {
            val bothPresent = !leftAbsent && !rightAbsent && rawRightIdx != rawLeftIdx
            val leftResolvedIdx = if (!leftAbsent) {
                resolveActiveOrIncomingIndex(
                    enemyParty = enemyParty,
                    rawIdx = rawLeftIdx,
                    battler = leftBattler,
                    monToSwitchIntoIds = snapshot.monToSwitchIntoIds,
                    isTrainerBattle = isTrainerBattle,
                    excludedIdx = if (!rightAbsent) rawRightIdx else -1
                )
            } else {
                -1
            }
            val rightResolvedIdx = if (!rightAbsent && rawRightIdx != rawLeftIdx) {
                resolveActiveOrIncomingIndex(
                    enemyParty = enemyParty,
                    rawIdx = rawRightIdx,
                    battler = rightBattler,
                    monToSwitchIntoIds = snapshot.monToSwitchIntoIds,
                    isTrainerBattle = isTrainerBattle,
                    excludedIdx = leftResolvedIdx
                )
            } else {
                -1
            }
            val leftMon = enemyParty.getOrNull(leftResolvedIdx)
            val rightMon = if (rightResolvedIdx != leftResolvedIdx) enemyParty.getOrNull(rightResolvedIdx) else null
            return when {
                bothPresent && (leftMon != null || rightMon != null) ->
                    ActiveEnemyState(leftMon, rightMon, isDoubleBattle = true, inBattle = true, battleKind = resolvedKind)
                leftMon != null -> ActiveEnemyState(leftMon, null, isDoubleBattle = false, inBattle = true, battleKind = resolvedKind)
                rightMon != null -> ActiveEnemyState(rightMon, null, isDoubleBattle = false, inBattle = true, battleKind = resolvedKind)
                else -> {
                    val fallback = fallbackEnemy(enemyParty, rawLeftIdx)
                    ActiveEnemyState(
                        leftEnemy = fallback,
                        rightEnemy = null,
                        isDoubleBattle = false,
                        inBattle = fallback != null,
                        battleKind = if (fallback != null) resolvedKind else BattleKind.NONE
                    )
                }
            }
        }

        val singleIdx = resolveActiveOrIncomingIndex(
            enemyParty = enemyParty,
            rawIdx = rawLeftIdx,
            battler = leftBattler,
            monToSwitchIntoIds = snapshot.monToSwitchIntoIds,
            isTrainerBattle = isTrainerBattle
        )
        val single = enemyParty.getOrNull(singleIdx) ?: fallbackEnemy(enemyParty, rawLeftIdx)
        return ActiveEnemyState(
            leftEnemy = single,
            rightEnemy = null,
            isDoubleBattle = false,
            inBattle = single != null,
            battleKind = if (single != null) resolvedKind else BattleKind.NONE
        )
    }

    private fun resolveActiveOrIncomingIndex(
        enemyParty: List<DecodedPokemon?>,
        rawIdx: Int,
        battler: Int,
        monToSwitchIntoIds: IntArray,
        isTrainerBattle: Boolean,
        excludedIdx: Int = -1
    ): Int {
        val current = enemyParty.getOrNull(rawIdx)
        if (isTrainerBattle && current != null && current.currentHp <= 0) {
            val nextIdx = monToSwitchIntoIds.getOrNull(battler) ?: Gen3Decoder.PARTY_SIZE
            if (nextIdx in 0 until Gen3Decoder.PARTY_SIZE && nextIdx != rawIdx && nextIdx != excludedIdx) {
                val incoming = enemyParty.getOrNull(nextIdx)
                if (incoming != null && incoming.currentHp > 0) {
                    return nextIdx
                }
            }
        }
        return rawIdx
    }

    private fun findBattlerByPosition(
        positions: IntArray,
        battlersCount: Int,
        targetPosition: Int,
        defaultSlot: Int
    ): Int {
        for (b in 0 until battlersCount) {
            if (positions.getOrNull(b) == targetPosition) {
                return b
            }
        }
        return defaultSlot
    }

    private fun fallbackEnemy(enemyParty: List<DecodedPokemon?>, preferredIdx: Int): DecodedPokemon? {
        return enemyParty.getOrNull(preferredIdx)
            ?: enemyParty.firstOrNull { it != null && it.currentHp > 0 }
            ?: enemyParty.firstOrNull { it != null }
    }
}
