package com.rgds.pokestatsgen3

data class SessionSnapshot(
    val selectedTab: Int,
    val party: List<DecodedPokemon?>,
    val enemy: DecodedPokemon?,
    val autoWildEnabled: Boolean,
    val enemies: List<DecodedPokemon> = listOfNotNull(enemy),
    val selectedEnemyIndex: Int = 0
)

/**
 * Tracks active HUD tab selection, Auto-Wild switching, and transient read-tear filtering.
 *
 * Gen 3 games periodically decrypt Pokemon structs in-place in EWRAM (GetMonData/SetMonData)
 * and temporarily zero gPlayerPartyCount (CalculatePlayerPartyCount). Holding the last valid
 * decoded mon across a short grace window prevents momentary tab flickers during passive reads.
 */
class HudSessionState(
    private val tearGracePolls: Int = DEFAULT_TEAR_GRACE_POLLS
) {
    var selectedTab: Int = DEFAULT_TAB
        private set
    var autoWildEnabled: Boolean = DEFAULT_AUTO_WILD
        private set
    var selectedEnemyIndex: Int = 0
        private set

    val currentEnemies: List<DecodedPokemon>
        get() = lastEnemies

    val currentEnemy: DecodedPokemon?
        get() = lastEnemies.getOrNull(selectedEnemyIndex)

    private var lastPartyTab: Int = DEFAULT_TAB
    private var lastParty: List<DecodedPokemon?> = List(Gen3Decoder.PARTY_SIZE) { null }
    private val partyMissingTicks = IntArray(Gen3Decoder.PARTY_SIZE)
    private var lastEnemies: List<DecodedPokemon> = emptyList()
    private val lastEnemySlots: Array<DecodedPokemon?> = arrayOfNulls(2)
    private val enemySlotMissingTicks = IntArray(2)
    private var lastKnownEnemySignatures: Set<String> = emptySet()
    private var lastAliveEnemySignatures: Set<String> = emptySet()
    private var baselineCaptured = false

    fun resetForNewGame() {
        selectedTab = DEFAULT_TAB
        lastPartyTab = DEFAULT_TAB
        autoWildEnabled = DEFAULT_AUTO_WILD
        selectedEnemyIndex = 0
        lastParty = List(Gen3Decoder.PARTY_SIZE) { null }
        partyMissingTicks.fill(0)
        lastEnemies = emptyList()
        lastEnemySlots.fill(null)
        enemySlotMissingTicks.fill(0)
        lastKnownEnemySignatures = emptySet()
        lastAliveEnemySignatures = emptySet()
        baselineCaptured = false
    }

    fun selectTab(index: Int) {
        if (index == WILD_TAB && selectedTab == WILD_TAB && lastEnemies.size > 1) {
            selectedEnemyIndex = (selectedEnemyIndex + 1) % lastEnemies.size
            return
        }
        selectedTab = index
        if (index in 1..Gen3Decoder.PARTY_SIZE) {
            lastPartyTab = index
        } else if (index == WILD_TAB && lastEnemies.isNotEmpty()) {
            selectedEnemyIndex = selectedEnemyIndex.coerceIn(0, lastEnemies.lastIndex)
        }
    }

    fun toggleAutoWild() {
        autoWildEnabled = !autoWildEnabled
    }

    fun update(
        decodedParty: List<DecodedPokemon?>,
        decodedEnemy: DecodedPokemon?
    ): SessionSnapshot = update(
        decodedParty = decodedParty,
        decodedEnemyState = ActiveEnemyState(
            leftEnemy = decodedEnemy,
            rightEnemy = null,
            isDoubleBattle = false
        )
    )

    fun update(
        decodedParty: List<DecodedPokemon?>,
        decodedEnemyState: ActiveEnemyState
    ): SessionSnapshot {
        val party = stabilizeParty(decodedParty)
        val enemies = stabilizeEnemies(decodedEnemyState)
        val hasParty = party.any { it != null }
        val currentSignatures = enemies.map(::enemySignature).toSet()
        val currentAliveSignatures = enemies.filter { it.currentHp > 0 }.map(::enemySignature).toSet()
        val newAliveIndices = enemies.indices.filter { idx ->
            val mon = enemies[idx]
            mon.currentHp > 0 && enemySignature(mon) !in lastAliveEnemySignatures
        }

        if (!baselineCaptured) {
            baselineCaptured = true
            selectedTab = DEFAULT_TAB
            lastPartyTab = DEFAULT_TAB
            selectedEnemyIndex = 0
        } else {
            if (newAliveIndices.isNotEmpty()) {
                if (newAliveIndices.size == 1) {
                    val newIdx = newAliveIndices[0]
                    val currentViewed = enemies.getOrNull(selectedEnemyIndex)
                    if (selectedTab != WILD_TAB) {
                        if (autoWildEnabled) {
                            selectedEnemyIndex = newIdx
                        }
                    } else if (currentViewed == null ||
                        currentViewed.currentHp <= 0 ||
                        (enemies[newIdx].isShiny && !currentViewed.isShiny)
                    ) {
                        selectedEnemyIndex = newIdx
                    }
                } else {
                    selectedEnemyIndex = if (enemies.getOrNull(1)?.isShiny == true && !enemies[0].isShiny) 1 else 0
                }
                if (autoWildEnabled) {
                    selectedTab = WILD_TAB
                }
            } else if (enemies.isEmpty() && lastKnownEnemySignatures.isNotEmpty() && selectedTab == WILD_TAB) {
                selectedTab = findBestPartyTab(party)
            }
        }

        selectedEnemyIndex = if (enemies.isEmpty()) 0 else selectedEnemyIndex.coerceIn(0, enemies.lastIndex)
        lastKnownEnemySignatures = currentSignatures
        lastAliveEnemySignatures = currentAliveSignatures

        if (hasParty && selectedTab != WILD_TAB && party.getOrNull(selectedTab - 1) == null) {
            selectedTab = findBestPartyTab(party)
        }

        return SessionSnapshot(
            selectedTab = selectedTab,
            party = party,
            enemy = enemies.getOrNull(selectedEnemyIndex),
            autoWildEnabled = autoWildEnabled,
            enemies = enemies,
            selectedEnemyIndex = selectedEnemyIndex
        )
    }

    private fun enemySignature(mon: DecodedPokemon): String {
        return "${mon.pidHex}:${mon.tid}:${mon.sid}:${mon.speciesId}:${mon.level}"
    }

    private fun stabilizeParty(decodedParty: List<DecodedPokemon?>): List<DecodedPokemon?> {
        val next = List(Gen3Decoder.PARTY_SIZE) { i ->
            val current = decodedParty.getOrNull(i)
            if (current != null) {
                partyMissingTicks[i] = 0
                current
            } else {
                val previous = lastParty[i]
                if (previous != null && partyMissingTicks[i] + 1 < tearGracePolls) {
                    partyMissingTicks[i]++
                    previous
                } else {
                    partyMissingTicks[i] = 0
                    null
                }
            }
        }
        lastParty = next
        return next
    }

    private fun stabilizeEnemies(state: ActiveEnemyState): List<DecodedPokemon> {
        val slot0 = stabilizeEnemySlot(0, state.leftEnemy, allowGrace = true)
        val slot1 = stabilizeEnemySlot(1, state.rightEnemy, allowGrace = state.isDoubleBattle)
        val combined = listOfNotNull(slot0, slot1)
        lastEnemies = combined
        return combined
    }

    private fun stabilizeEnemySlot(
        slot: Int,
        current: DecodedPokemon?,
        allowGrace: Boolean
    ): DecodedPokemon? {
        if (current != null) {
            enemySlotMissingTicks[slot] = 0
            lastEnemySlots[slot] = current
            return current
        }
        val previous = lastEnemySlots[slot]
        if (allowGrace && previous != null && enemySlotMissingTicks[slot] + 1 < tearGracePolls) {
            enemySlotMissingTicks[slot]++
            return previous
        }
        enemySlotMissingTicks[slot] = 0
        lastEnemySlots[slot] = null
        return null
    }

    private fun findBestPartyTab(party: List<DecodedPokemon?>): Int {
        if (lastPartyTab in 1..Gen3Decoder.PARTY_SIZE && party.getOrNull(lastPartyTab - 1) != null) {
            return lastPartyTab
        }
        val idx = party.indexOfFirst { it != null }
        return if (idx >= 0) idx + 1 else DEFAULT_TAB
    }

    companion object {
        const val WILD_TAB = 0
        const val DEFAULT_TAB = 1
        const val DEFAULT_AUTO_WILD = true
        const val DEFAULT_TEAR_GRACE_POLLS = 3
    }
}
