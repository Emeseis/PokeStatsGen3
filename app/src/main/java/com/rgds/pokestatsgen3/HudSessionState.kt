package com.rgds.pokestatsgen3

data class SessionSnapshot(
    val selectedTab: Int,
    val party: List<DecodedPokemon?>,
    val enemy: DecodedPokemon?,
    val autoWildEnabled: Boolean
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

    private var lastPartyTab: Int = DEFAULT_TAB
    private var lastParty: List<DecodedPokemon?> = List(Gen3Decoder.PARTY_SIZE) { null }
    private val partyMissingTicks = IntArray(Gen3Decoder.PARTY_SIZE)
    private var lastEnemy: DecodedPokemon? = null
    private var enemyMissingTicks = 0
    private var lastEnemySignature: String? = null
    private var wasEnemyAlive = false
    private var baselineCaptured = false

    fun resetForNewGame() {
        selectedTab = DEFAULT_TAB
        lastPartyTab = DEFAULT_TAB
        autoWildEnabled = DEFAULT_AUTO_WILD
        lastParty = List(Gen3Decoder.PARTY_SIZE) { null }
        partyMissingTicks.fill(0)
        lastEnemy = null
        enemyMissingTicks = 0
        lastEnemySignature = null
        wasEnemyAlive = false
        baselineCaptured = false
    }

    fun selectTab(index: Int) {
        selectedTab = index
        if (index in 1..Gen3Decoder.PARTY_SIZE) {
            lastPartyTab = index
        }
    }

    fun toggleAutoWild() {
        autoWildEnabled = !autoWildEnabled
    }

    fun update(
        decodedParty: List<DecodedPokemon?>,
        decodedEnemy: DecodedPokemon?
    ): SessionSnapshot {
        val party = stabilizeParty(decodedParty)
        val enemy = stabilizeEnemy(decodedEnemy)
        val hasParty = party.any { it != null }
        val enemySignature = enemy?.let { "${it.pidHex}:${it.tid}:${it.sid}:${it.speciesId}:${it.level}" }
        val enemyAlive = enemy != null && enemy.currentHp > 0

        if (!baselineCaptured) {
            baselineCaptured = true
            selectedTab = DEFAULT_TAB
            lastPartyTab = DEFAULT_TAB
        } else {
            val isNewEnemy = enemyAlive && (enemySignature != lastEnemySignature || !wasEnemyAlive)
            if (autoWildEnabled && isNewEnemy) {
                selectedTab = WILD_TAB
            } else if (enemy == null && lastEnemySignature != null && selectedTab == WILD_TAB) {
                selectedTab = findBestPartyTab(party)
            }
        }

        lastEnemySignature = enemySignature
        wasEnemyAlive = enemyAlive

        if (hasParty && selectedTab != WILD_TAB && party.getOrNull(selectedTab - 1) == null) {
            selectedTab = findBestPartyTab(party)
        }

        return SessionSnapshot(
            selectedTab = selectedTab,
            party = party,
            enemy = enemy,
            autoWildEnabled = autoWildEnabled
        )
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

    private fun stabilizeEnemy(decodedEnemy: DecodedPokemon?): DecodedPokemon? {
        if (decodedEnemy != null) {
            enemyMissingTicks = 0
            lastEnemy = decodedEnemy
            return decodedEnemy
        }
        val previous = lastEnemy
        if (previous != null && enemyMissingTicks + 1 < tearGracePolls) {
            enemyMissingTicks++
            return previous
        }
        enemyMissingTicks = 0
        lastEnemy = null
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
