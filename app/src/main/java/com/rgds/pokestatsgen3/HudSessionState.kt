package com.rgds.pokestatsgen3

data class SessionSnapshot(
    val selectedTab: Int,
    val party: List<DecodedPokemon?>,
    val enemy: DecodedPokemon?,
    val autoModeEnabled: Boolean,
    val enemies: List<DecodedPokemon> = listOfNotNull(enemy),
    val selectedEnemyIndex: Int = 0,
    val inBattle: Boolean = false,
    val mapValid: Boolean = false,
    val mapGroup: Int = -1,
    val mapNum: Int = -1,
    val selectedEncounterMethod: EncounterMethod? = null,
    val repelMode: RepelMode = RepelMode.AUTO,
    val battleKind: BattleKind = BattleKind.NONE,
    val showTechnicalInfo: Boolean = false,
    val enemyIsPreview: Boolean = false
)

/**
 * Tracks active HUD tab selection (WILD, P1..P6, MAP), unified Auto switching,
 * cached last battle opponent for post-battle inspection, and transient read-tear filtering.
 */
class HudSessionState(
    private val tearGracePolls: Int = DEFAULT_TEAR_GRACE_POLLS
) {
    var selectedTab: Int = DEFAULT_TAB
        private set
    var autoModeEnabled: Boolean = DEFAULT_AUTO_MODE
        private set
    var selectedEnemyIndex: Int = 0
        private set
    var inBattle: Boolean = false
        private set
    var currentMapValid: Boolean = false
        private set
    var currentMapGroup: Int = -1
        private set
    var currentMapNum: Int = -1
        private set
    var selectedEncounterMethod: EncounterMethod? = null
        private set
    var repelMode: RepelMode = RepelMode.AUTO
        private set
    var lastBattleKind: BattleKind = BattleKind.NONE
        private set
    var showTechnicalInfo: Boolean = false
        private set

    val currentEnemies: List<DecodedPokemon>
        get() = lastEnemies

    val currentEnemy: DecodedPokemon?
        get() = lastPreviews.getOrNull(selectedEnemyIndex) ?: lastEnemies.getOrNull(selectedEnemyIndex)

    val currentEnemyIsPreview: Boolean
        get() = lastPreviews.getOrNull(selectedEnemyIndex) != null

    private var lastPartyTab: Int = DEFAULT_TAB
    private var lastParty: List<DecodedPokemon?> = List(Gen3Decoder.PARTY_SIZE) { null }
    private val partyMissingTicks = IntArray(Gen3Decoder.PARTY_SIZE)
    private var lastEnemies: List<DecodedPokemon> = emptyList()
    private var lastPreviews: List<DecodedPokemon?> = emptyList()
    private val lastEnemySlots: Array<DecodedPokemon?> = arrayOfNulls(2)
    private val enemySlotMissingTicks = IntArray(2)
    private var battleEndMissingTicks = 0
    private var mapInvalidTicks = 0
    private var lastAliveEnemySignatures: Set<String> = emptySet()
    private var baselineCaptured = false
    private var lastActivityValid = false
    private var lastIsSurfing = false
    private var lastIsFishing = false
    private var fishingSticky = false
    private var fishingStickyX = 0
    private var fishingStickyY = 0

    fun applyPreferences(autoMode: Boolean, repel: RepelMode) {
        autoModeEnabled = autoMode
        repelMode = repel
    }

    fun resetForNewGame(preservePreferences: Boolean = false) {
        selectedTab = DEFAULT_TAB
        lastPartyTab = DEFAULT_TAB
        if (!preservePreferences) {
            autoModeEnabled = DEFAULT_AUTO_MODE
            repelMode = RepelMode.AUTO
        }
        selectedEnemyIndex = 0
        inBattle = false
        currentMapValid = false
        currentMapGroup = -1
        currentMapNum = -1
        selectedEncounterMethod = null
        lastBattleKind = BattleKind.NONE
        showTechnicalInfo = false
        lastParty = List(Gen3Decoder.PARTY_SIZE) { null }
        partyMissingTicks.fill(0)
        lastEnemies = emptyList()
        lastPreviews = emptyList()
        lastEnemySlots.fill(null)
        enemySlotMissingTicks.fill(0)
        battleEndMissingTicks = 0
        mapInvalidTicks = 0
        lastAliveEnemySignatures = emptySet()
        baselineCaptured = false
        lastActivityValid = false
        lastIsSurfing = false
        lastIsFishing = false
        fishingSticky = false
        fishingStickyX = 0
        fishingStickyY = 0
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

    fun selectEncounterMethod(method: EncounterMethod) {
        selectedEncounterMethod = method
        fishingSticky = false
    }

    fun cycleRepelMode() {
        repelMode = repelMode.next()
    }

    fun toggleAutoMode() {
        autoModeEnabled = !autoModeEnabled
    }

    fun toggleTechnicalInfo() {
        showTechnicalInfo = !showTechnicalInfo
    }

    fun update(
        decodedParty: List<DecodedPokemon?>,
        decodedEnemy: DecodedPokemon?
    ): SessionSnapshot = update(
        decodedParty = decodedParty,
        decodedEnemyState = ActiveEnemyState(
            leftEnemy = decodedEnemy,
            rightEnemy = null,
            isDoubleBattle = false,
            inBattle = decodedEnemy != null
        ),
        mapValid = false,
        mapGroup = -1,
        mapNum = -1,
        mapTable = null,
        activity = OverworldActivity()
    )

    fun update(
        decodedParty: List<DecodedPokemon?>,
        decodedEnemyState: ActiveEnemyState
    ): SessionSnapshot = update(
        decodedParty = decodedParty,
        decodedEnemyState = decodedEnemyState,
        mapValid = false,
        mapGroup = -1,
        mapNum = -1,
        mapTable = null,
        activity = OverworldActivity()
    )

    fun update(
        decodedParty: List<DecodedPokemon?>,
        decodedEnemyState: ActiveEnemyState,
        mapValid: Boolean,
        mapGroup: Int,
        mapNum: Int,
        mapTable: MapEncounterTable?,
        activity: OverworldActivity = OverworldActivity()
    ): SessionSnapshot {
        val party = stabilizeParty(decodedParty)
        val wasInBattle = inBattle
        val enemies = stabilizeBattleAndEnemies(decodedEnemyState)
        val hasParty = party.any { it != null }
        val isInitialPoll = !baselineCaptured
        val mapChanged = updateMapState(mapValid, mapGroup, mapNum, mapTable, activity, isInitialPoll)

        val currentAliveSignatures = if (inBattle) {
            enemies.filter { it.currentHp > 0 }.map(::enemySignature).toSet()
        } else {
            emptySet()
        }
        val newAliveIndices = if (inBattle) {
            enemies.indices.filter { idx ->
                val mon = enemies[idx]
                mon.currentHp > 0 && enemySignature(mon) !in lastAliveEnemySignatures
            }
        } else {
            emptyList()
        }

        if (isInitialPoll) {
            baselineCaptured = true
            lastPartyTab = DEFAULT_TAB
            selectedEnemyIndex = 0
            selectedTab = when {
                inBattle && enemies.isNotEmpty() && autoModeEnabled -> WILD_TAB
                currentMapValid && mapTable != null && autoModeEnabled -> MAP_TAB
                else -> DEFAULT_TAB
            }
        } else {
            val battleStarted = !wasInBattle && inBattle && enemies.isNotEmpty()
            val battleEnded = wasInBattle && !inBattle

            if (battleStarted || (inBattle && newAliveIndices.isNotEmpty())) {
                if (newAliveIndices.size == 1) {
                    val newIdx = newAliveIndices[0]
                    val currentViewed = enemies.getOrNull(selectedEnemyIndex)
                    if (selectedTab != WILD_TAB) {
                        if (autoModeEnabled) {
                            selectedEnemyIndex = newIdx
                        }
                    } else if (currentViewed == null ||
                        currentViewed.currentHp <= 0 ||
                        (enemies[newIdx].isShiny && !currentViewed.isShiny)
                    ) {
                        selectedEnemyIndex = newIdx
                    }
                } else if (newAliveIndices.size > 1 || battleStarted) {
                    selectedEnemyIndex = if (enemies.getOrNull(1)?.isShiny == true && !enemies[0].isShiny) 1 else 0
                }
                if (autoModeEnabled) {
                    selectedTab = WILD_TAB
                }
            } else if (battleEnded) {
                if (autoModeEnabled) {
                    selectedTab = if (currentMapValid) MAP_TAB else findBestPartyTab(party)
                }
            } else if (!inBattle && mapChanged && currentMapValid && mapTable?.hasEncounters == true) {
                if (autoModeEnabled) {
                    selectedTab = MAP_TAB
                }
            }
        }

        if (!inBattle && activity.valid) {
            lastActivityValid = true
            lastIsSurfing = activity.isSurfing
            lastIsFishing = activity.isFishing
        }

        selectedEnemyIndex = if (enemies.isEmpty()) 0 else selectedEnemyIndex.coerceIn(0, enemies.lastIndex)
        lastAliveEnemySignatures = currentAliveSignatures

        if (hasParty && selectedTab in 1..Gen3Decoder.PARTY_SIZE && party.getOrNull(selectedTab - 1) == null) {
            selectedTab = findBestPartyTab(party)
        }

        return SessionSnapshot(
            selectedTab = selectedTab,
            party = party,
            enemy = currentEnemy,
            autoModeEnabled = autoModeEnabled,
            enemies = enemies,
            selectedEnemyIndex = selectedEnemyIndex,
            inBattle = inBattle,
            mapValid = currentMapValid,
            mapGroup = currentMapGroup,
            mapNum = currentMapNum,
            selectedEncounterMethod = selectedEncounterMethod,
            repelMode = repelMode,
            battleKind = lastBattleKind,
            showTechnicalInfo = showTechnicalInfo,
            enemyIsPreview = currentEnemyIsPreview
        )
    }

    private fun preferredLocomotionMethod(
        available: List<EncounterMethod>,
        isSurfing: Boolean
    ): EncounterMethod? {
        if (available.isEmpty()) return null
        return if (isSurfing) {
            if (EncounterMethod.SURF in available) EncounterMethod.SURF else available.first()
        } else {
            if (EncounterMethod.WALK in available) EncounterMethod.WALK else available.first()
        }
    }

    private fun updateMapState(
        mapValid: Boolean,
        mapGroup: Int,
        mapNum: Int,
        mapTable: MapEncounterTable?,
        activity: OverworldActivity,
        isInitialPoll: Boolean
    ): Boolean {
        val mapChanged: Boolean
        if (mapValid && mapGroup >= 0 && mapNum >= 0) {
            mapInvalidTicks = 0
            mapChanged = !currentMapValid || currentMapGroup != mapGroup || currentMapNum != mapNum
            currentMapValid = true
            currentMapGroup = mapGroup
            currentMapNum = mapNum
        } else {
            if (currentMapValid && mapInvalidTicks + 1 < tearGracePolls) {
                mapInvalidTicks++
                mapChanged = false
            } else {
                mapInvalidTicks = 0
                mapChanged = false
                currentMapValid = false
                currentMapGroup = -1
                currentMapNum = -1
            }
        }

        val available = mapTable?.availableMethods.orEmpty()
        if (available.isEmpty()) {
            selectedEncounterMethod = null
            fishingSticky = false
            return mapChanged
        }

        if (isInitialPoll) {
            val rod = activity.fishingRod
            if (activity.valid && activity.isFishing && rod != null && rod in available) {
                selectedEncounterMethod = rod
                fishingSticky = true
                fishingStickyX = activity.playerX
                fishingStickyY = activity.playerY
            } else {
                fishingSticky = false
                selectedEncounterMethod = if (activity.valid) {
                    preferredLocomotionMethod(available, activity.isSurfing)
                } else {
                    available.first()
                }
            }
            return mapChanged
        }

        if (mapChanged && currentMapValid) {
            fishingSticky = false
            if (autoModeEnabled && activity.valid) {
                selectedEncounterMethod = preferredLocomotionMethod(available, activity.isSurfing)
            } else if (selectedEncounterMethod == null || selectedEncounterMethod !in available) {
                selectedEncounterMethod = available.first()
            }
            return mapChanged
        }

        if (selectedEncounterMethod == null || selectedEncounterMethod !in available) {
            selectedEncounterMethod = if (activity.valid) {
                preferredLocomotionMethod(available, activity.isSurfing)
            } else {
                available.first()
            }
        }

        if (!inBattle && autoModeEnabled && activity.valid) {
            val rod = activity.fishingRod
            when {
                activity.isFishing && rod != null && rod in available -> {
                    if (!lastIsFishing || selectedEncounterMethod != rod) {
                        selectedEncounterMethod = rod
                    }
                    fishingSticky = true
                    fishingStickyX = activity.playerX
                    fishingStickyY = activity.playerY
                }
                lastActivityValid && activity.isSurfing != lastIsSurfing -> {
                    fishingSticky = false
                    selectedEncounterMethod = preferredLocomotionMethod(available, activity.isSurfing)
                }
                fishingSticky && !activity.isFishing &&
                    (activity.playerX != fishingStickyX || activity.playerY != fishingStickyY) -> {
                    fishingSticky = false
                    selectedEncounterMethod = preferredLocomotionMethod(available, activity.isSurfing)
                }
            }
        }

        return mapChanged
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

    private fun stabilizeBattleAndEnemies(state: ActiveEnemyState): List<DecodedPokemon> {
        if (state.inBattle) {
            battleEndMissingTicks = 0
            inBattle = true
            if (state.battleKind != BattleKind.NONE) {
                lastBattleKind = state.battleKind
            }
            val selected = lastEnemies.getOrNull(selectedEnemyIndex)
            val slot0 = stabilizeEnemySlot(0, state.leftEnemy, state.leftMayBeTransient)
            val slot1 = stabilizeEnemySlot(1, state.rightEnemy, state.rightMayBeTransient)
            val duplicateTransientSlot = slot0 != null && slot0 == slot1 &&
                (state.leftEnemy == null || state.rightEnemy == null)
            val combined = if (duplicateTransientSlot) listOfNotNull(slot0) else listOfNotNull(slot0, slot1)
            selected?.let { previous ->
                combined.indexOfFirst { it.personality == previous.personality && it.otId == previous.otId }
                    .takeIf { it >= 0 }?.let { selectedEnemyIndex = it }
            }
            lastPreviews = combined.map {
                when (it) {
                    state.leftEnemy -> state.leftPreview
                    state.rightEnemy -> state.rightPreview
                    else -> null
                }
            }
            lastEnemies = combined
            return combined
        }

        if (inBattle && battleEndMissingTicks + 1 < tearGracePolls) {
            battleEndMissingTicks++
            return lastEnemies
        }

        lastPreviews = emptyList()
        battleEndMissingTicks = 0
        inBattle = false
        enemySlotMissingTicks.fill(0)
        // Preserve last opponent for post-battle manual inspection
        val postBattleEnemy = lastEnemies.getOrNull(selectedEnemyIndex) ?: lastEnemies.firstOrNull()
        lastBattleKind = when {
            postBattleEnemy == null -> BattleKind.NONE
            lastBattleKind != BattleKind.NONE -> lastBattleKind
            state.battleKind != BattleKind.NONE -> state.battleKind
            else -> BattleKind.WILD
        }
        val combined = listOfNotNull(postBattleEnemy)
        lastEnemySlots[0] = postBattleEnemy
        lastEnemySlots[1] = null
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
        const val MAP_TAB = 7
        const val DEFAULT_AUTO_MODE = true
        const val DEFAULT_TEAR_GRACE_POLLS = 3
    }
}
