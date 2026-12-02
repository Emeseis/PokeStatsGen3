package com.rgds.pokestatsgen3

import kotlin.math.abs

enum class DexStatus {
    UNKNOWN,
    UNSEEN,
    SEEN,
    CAUGHT
}

object Gen3Pokedex {
    fun getStatus(
        speciesId: Int,
        dexValid: Boolean,
        owned: ByteArray,
        seen: ByteArray
    ): DexStatus {
        if (!dexValid) return DexStatus.UNKNOWN
        val natDex = SpeciesTable.getNationalDexNumber(speciesId) ?: return DexStatus.UNKNOWN
        val bitIdx = natDex - 1
        if (bitIdx < 0) return DexStatus.UNKNOWN
        val byteIdx = bitIdx ushr 3
        val mask = 1 shl (bitIdx and 7)
        if (byteIdx < owned.size && (owned[byteIdx].toInt() and mask) != 0) {
            return DexStatus.CAUGHT
        }
        if (byteIdx < seen.size && (seen[byteIdx].toInt() and mask) != 0) {
            return DexStatus.SEEN
        }
        return DexStatus.UNSEEN
    }
}

data class RoamerAlert(
    val speciesId: Int,
    val speciesName: String,
    val level: Int,
    val mapGroup: Int = -1,
    val mapNum: Int = -1,
    val mapName: String? = null,
    val isOnCurrentMap: Boolean = true
)

data class SwarmInfo(
    val speciesId: Int,
    val level: Int,
    val probability: Int
)

data class EncounterModifiers(
    val version: Gen3Version = Gen3Version.UNKNOWN,
    val leadAbility: OverworldAbility? = null,
    val leadNature: String? = null,
    val leadLevel: Int? = null,
    val leadCleanseTag: Boolean = false,
    val repelMode: RepelMode = RepelMode.AUTO,
    val repelSteps: Int = 0,
    val repelLevel: Int? = null,
    val flute: FluteState = FluteState.NONE,
    val dexValid: Boolean = false,
    val dexOwned: ByteArray = ByteArray(0),
    val dexSeen: ByteArray = ByteArray(0),
    val roamerHere: RoamerAlert? = null,
    val swarmHere: SwarmInfo? = null,
    val feebasRadar: FeebasRadarState? = null,
    val activeRoamer: RoamerAlert? = roamerHere
) {
    val isRepelActive: Boolean
        get() = repelLevel != null && when (repelMode) {
            RepelMode.AUTO -> repelSteps > 0
            RepelMode.PREVIEW -> true
            RepelMode.OFF -> false
        }

    companion object {
        const val ITEM_CLEANSE_TAG = 190

        fun fromSession(
            version: Gen3Version,
            party: List<DecodedPokemon?>,
            repelMode: RepelMode,
            repelSteps: Int,
            fluteByte: Int,
            snapshot: MemorySnapshot? = null
        ): EncounterModifiers {
            val lead = party.firstOrNull()
            val validLead = if (lead != null && !lead.isEgg) lead else null
            val firstAlive = party.firstOrNull { it != null && !it.isEgg && it.currentHp > 0 }
            val ability = Gen3OverworldAbilities.getActiveAbility(validLead, version)

            val validSnapshot = if (snapshot?.mapValid == true) snapshot else null
            val mapGroup = validSnapshot?.mapGroup ?: -1
            val mapNum = validSnapshot?.mapNum ?: -1

            val activeRoamer = if (snapshot != null &&
                snapshot.roamerActive &&
                SpeciesTable.isValidSpecies(snapshot.roamerSpecies)
            ) {
                val roamerMapName = Gen3EncounterDatabase.getMap(
                    version,
                    snapshot.roamerMapGroup,
                    snapshot.roamerMapNum
                )?.mapName ?: "Map ${snapshot.roamerMapGroup}:${snapshot.roamerMapNum}"
                val onCurrentMap = validSnapshot != null &&
                    snapshot.roamerMapGroup == mapGroup &&
                    snapshot.roamerMapNum == mapNum
                RoamerAlert(
                    speciesId = snapshot.roamerSpecies,
                    speciesName = SpeciesTable.getName(snapshot.roamerSpecies),
                    level = snapshot.roamerLevel,
                    mapGroup = snapshot.roamerMapGroup,
                    mapNum = snapshot.roamerMapNum,
                    mapName = roamerMapName,
                    isOnCurrentMap = onCurrentMap
                )
            } else {
                null
            }
            val roamerHere = if (activeRoamer?.isOnCurrentMap == true) activeRoamer else null

            val swarmHere = if (validSnapshot != null &&
                validSnapshot.outbreakActive &&
                validSnapshot.outbreakMapGroup == mapGroup &&
                validSnapshot.outbreakMapNum == mapNum &&
                validSnapshot.outbreakProb > 0 &&
                SpeciesTable.isValidSpecies(validSnapshot.outbreakSpecies)
            ) {
                SwarmInfo(
                    speciesId = validSnapshot.outbreakSpecies,
                    level = validSnapshot.outbreakLevel,
                    probability = validSnapshot.outbreakProb
                )
            } else {
                null
            }

            val feebasRadar = if (validSnapshot != null) {
                Gen3FeebasLocator.locate(
                    version = version,
                    mapGroup = mapGroup,
                    mapNum = mapNum,
                    seedValid = validSnapshot.feebasSeedValid,
                    seed = validSnapshot.feebasSeed,
                    playerX = validSnapshot.playerX,
                    playerY = validSnapshot.playerY,
                    playerFacing = validSnapshot.playerFacing
                )
            } else {
                null
            }

            return EncounterModifiers(
                version = version,
                leadAbility = ability,
                leadNature = validLead?.nature?.name,
                leadLevel = validLead?.level,
                leadCleanseTag = validLead?.heldItem == ITEM_CLEANSE_TAG,
                repelMode = repelMode,
                repelSteps = repelSteps,
                repelLevel = firstAlive?.level,
                flute = FluteState.fromSnapshot(fluteByte, version),
                dexValid = snapshot?.dexValid == true,
                dexOwned = snapshot?.dexOwned ?: ByteArray(0),
                dexSeen = snapshot?.dexSeen ?: ByteArray(0),
                roamerHere = roamerHere,
                swarmHere = swarmHere,
                feebasRadar = feebasRadar,
                activeRoamer = activeRoamer
            )
        }
    }
}

data class ResolvedEncounterEntry(
    val speciesId: Int,
    val speciesName: String,
    val primaryType: PokemonType?,
    val secondaryType: PokemonType?,
    val minLevel: Int,
    val maxLevel: Int,
    val evYield: String,
    val basePercent: Double,
    val effectivePercent: Double,
    val deltaSign: Int = 0,
    val dexStatus: DexStatus = DexStatus.UNKNOWN,
    val blockedByRepel: Boolean = false
)

data class ResolvedMapMethod(
    val mapGroup: Int,
    val mapNum: Int,
    val mapName: String,
    val availableMethods: List<EncounterMethod>,
    val selectedMethod: EncounterMethod?,
    val entries: List<ResolvedEncounterEntry>,
    val specialNote: String? = null,
    val effectivePassRatePercent: Double = 100.0,
    val blockedSpeciesCount: Int = 0,
    val allBlockedByRepel: Boolean = false,
    val activeBadges: List<String> = emptyList(),
    val modifierSummary: String? = null,
    val encounterRateMultiplier: Double = 1.0,
    val repelApplicable: Boolean = false,
    val repelApplied: Boolean = false,
    val repelLevel: Int? = null,
    val repelMode: RepelMode = RepelMode.AUTO,
    val repelSteps: Int = 0,
    val dexValid: Boolean = false,
    val caughtCount: Int = 0,
    val dexTotalCount: Int = entries.size,
    val roamerAlert: RoamerAlert? = null,
    val activeRoamer: RoamerAlert? = roamerAlert,
    val feebasRadar: FeebasRadarState? = null,
    val swarmActive: Boolean = false,
    val blockedEntries: List<ResolvedEncounterEntry> = emptyList(),
    val maxUnlockLevel: Int? = null
)

/**
 * Resolves a [MapEncounterTable] and selected [EncounterMethod] into aggregated per-species
 * encounter rows, applying exact Gen 3 Repel Trick, Overworld Abilities, Cleanse Tag, Flutes,
 * Pokédex status, Roamer alerts, Swarms, and Route 119 Feebas radar.
 */
object Gen3EncounterResolver {
    private const val SPECIES_FEEBAS = 328

    fun resolve(
        table: MapEncounterTable?,
        preferredMethod: EncounterMethod? = null,
        modifiers: EncounterModifiers = EncounterModifiers()
    ): ResolvedMapMethod? {
        if (table == null) return null
        val available = table.availableMethods
        val method = when {
            available.isEmpty() -> null
            preferredMethod != null && preferredMethod in available -> preferredMethod
            else -> available.first()
        }
        val repelApplicable = method == EncounterMethod.WALK ||
            method == EncounterMethod.SURF ||
            method == EncounterMethod.ROCK_SMASH
        val isFishing = method == EncounterMethod.OLD_ROD ||
            method == EncounterMethod.GOOD_ROD ||
            method == EncounterMethod.SUPER_ROD

        val rawSlots = if (method != null) table.slotsByMethod[method].orEmpty() else emptyList()
        val effectiveNote = modifiers.feebasRadar?.formatSummary() ?: table.specialNote

        if (rawSlots.isEmpty()) {
            val badges = if (modifiers.roamerHere != null) {
                listOf("\u2605 ${modifiers.roamerHere.speciesName.uppercase()} HERE!")
            } else {
                emptyList()
            }
            return ResolvedMapMethod(
                mapGroup = table.mapGroup,
                mapNum = table.mapNum,
                mapName = table.mapName,
                availableMethods = available,
                selectedMethod = method,
                entries = emptyList(),
                specialNote = effectiveNote,
                activeBadges = badges,
                repelApplicable = repelApplicable,
                repelLevel = modifiers.repelLevel,
                repelMode = modifiers.repelMode,
                repelSteps = modifiers.repelSteps,
                dexValid = modifiers.dexValid,
                roamerAlert = modifiers.roamerHere,
                activeRoamer = modifiers.activeRoamer,
                feebasRadar = modifiers.feebasRadar
            )
        }

        val totalWeight = rawSlots.sumOf { it.weight }.coerceAtLeast(1)
        val baseWeightBySpecies = LinkedHashMap<Int, Int>()
        for (slot in rawSlots) {
            baseWeightBySpecies[slot.speciesId] = (baseWeightBySpecies[slot.speciesId] ?: 0) + slot.weight
        }
        val basePercentBySpecies = baseWeightBySpecies.mapValues { (_, w) ->
            (w.toDouble() / totalWeight.toDouble()) * 100.0
        }

        val swarmInfo = if (method == EncounterMethod.WALK) modifiers.swarmHere else null
        val feebasTileHit = isFishing && modifiers.feebasRadar?.isFacingFeebasTile == true

        // Build effective slots + probabilities
        val workingSlots = ArrayList<RawEncounterSlot>(rawSlots.size + 1)
        val baseSlotProbs = computeSlotProbabilities(rawSlots, totalWeight, method, modifiers.leadAbility)
        val workingProbs = ArrayList<Double>(rawSlots.size + 1)

        var scaleExisting = 1.0
        if (swarmInfo != null) {
            val pSwarm = (swarmInfo.probability.coerceIn(1, 100)) / 100.0
            scaleExisting *= (1.0 - pSwarm)
        }
        if (feebasTileHit) {
            scaleExisting *= 0.5
        }

        for (i in rawSlots.indices) {
            workingSlots.add(rawSlots[i])
            workingProbs.add(baseSlotProbs[i] * scaleExisting)
        }

        if (swarmInfo != null) {
            val pSwarm = (swarmInfo.probability.coerceIn(1, 100)) / 100.0
            val swarmScale = if (feebasTileHit) 0.5 else 1.0
            workingSlots.add(RawEncounterSlot(swarmInfo.speciesId, swarmInfo.level, swarmInfo.level, 0))
            workingProbs.add(pSwarm * swarmScale)
        }
        if (feebasTileHit) {
            workingSlots.add(RawEncounterSlot(SPECIES_FEEBAS, 20, 25, 0))
            workingProbs.add(0.5)
        }

        val forceMaxLevel = modifiers.leadAbility == OverworldAbility.HUSTLE ||
            modifiers.leadAbility == OverworldAbility.PRESSURE ||
            modifiers.leadAbility == OverworldAbility.VITAL_SPIRIT

        val repelApplied = repelApplicable && modifiers.isRepelActive
        val repelLv = modifiers.repelLevel
        val intimidateActive = repelApplicable &&
            (modifiers.leadAbility == OverworldAbility.INTIMIDATE || modifiers.leadAbility == OverworldAbility.KEEN_EYE) &&
            (modifiers.leadLevel != null && modifiers.leadLevel > 5)
        val leadLv = modifiers.leadLevel ?: 0

        val accBySpecies = LinkedHashMap<Int, SpeciesAccumulator>()
        val unrepelledBySpecies = LinkedHashMap<Int, SpeciesUnrepelledStats>()
        var totalSurvivingMass = 0.0

        for (i in workingSlots.indices) {
            val slot = workingSlots[i]
            val slotProb = workingProbs[i]
            val minLv = minOf(slot.minLevel, slot.maxLevel)
            val maxLv = maxOf(slot.minLevel, slot.maxLevel)
            val range = (maxLv - minLv + 1).coerceAtLeast(1)

            val unrep = unrepelledBySpecies.getOrPut(slot.speciesId) {
                SpeciesUnrepelledStats(minLv, maxLv)
            }
            if (minLv < unrep.minLevel) unrep.minLevel = minLv
            if (maxLv > unrep.maxLevel) unrep.maxLevel = maxLv
            unrep.prob += slotProb

            for (lv in minLv..maxLv) {
                val lvProb = levelProbability(lv, minLv, maxLv, range, forceMaxLevel)
                if (lvProb <= 0.0) continue

                val surviveProb = when {
                    repelApplied && repelLv != null && lv < repelLv -> 0.0
                    intimidateActive && lv <= leadLv - 5 -> 0.5
                    else -> 1.0
                }
                if (surviveProb <= 0.0) continue

                val mass = slotProb * lvProb * surviveProb
                totalSurvivingMass += mass
                val acc = accBySpecies.getOrPut(slot.speciesId) { SpeciesAccumulator(lv, lv) }
                acc.mass += mass
                if (lv < acc.minLevel) acc.minLevel = lv
                if (lv > acc.maxLevel) acc.maxLevel = lv
            }
        }

        val roamer = modifiers.roamerHere
        val roamerCanSpawn = roamer != null && (method == EncounterMethod.WALK || method == EncounterMethod.SURF)
        val roamerSurvivesRepel = roamerCanSpawn && (!repelApplied || repelLv == null || roamer.level >= repelLv)
        val roamerOnlyViaRepel = repelApplied && totalSurvivingMass <= 1e-9 && roamerSurvivesRepel

        val effectivePassRate = if (roamerOnlyViaRepel) 25.0 else (totalSurvivingMass * 100.0).coerceIn(0.0, 100.0)
        val allBlocked = repelApplied && totalSurvivingMass <= 1e-9 && !roamerSurvivesRepel
        val baseSpeciesIds = LinkedHashSet<Int>(basePercentBySpecies.keys).apply {
            if (swarmInfo != null) add(swarmInfo.speciesId)
        }
        val dexTotalCount = baseSpeciesIds.size
        val blockedCount = (dexTotalCount - accBySpecies.size).coerceAtLeast(0)

        val entries = when {
            roamerOnlyViaRepel -> {
                val types = Gen3TypeChart.getTypes(roamer.speciesId)
                val dexStatus = Gen3Pokedex.getStatus(roamer.speciesId, modifiers.dexValid, modifiers.dexOwned, modifiers.dexSeen)
                listOf(
                    ResolvedEncounterEntry(
                        speciesId = roamer.speciesId,
                        speciesName = roamer.speciesName,
                        primaryType = types?.first,
                        secondaryType = types?.second,
                        minLevel = roamer.level,
                        maxLevel = roamer.level,
                        evYield = SpeciesTable.getEvYield(roamer.speciesId),
                        basePercent = 25.0,
                        effectivePercent = 100.0,
                        deltaSign = 1,
                        dexStatus = dexStatus
                    )
                )
            }
            totalSurvivingMass > 1e-9 -> {
                accBySpecies.entries.mapNotNull { (speciesId, acc) ->
                    if (acc.mass <= 1e-9) return@mapNotNull null
                    val effPct = (acc.mass / totalSurvivingMass) * 100.0
                    val basePct = basePercentBySpecies[speciesId] ?: 0.0
                    val delta = when {
                        effPct > basePct + 0.05 -> 1
                        effPct < basePct - 0.05 -> -1
                        else -> 0
                    }
                    val types = Gen3TypeChart.getTypes(speciesId)
                    val dexStatus = Gen3Pokedex.getStatus(speciesId, modifiers.dexValid, modifiers.dexOwned, modifiers.dexSeen)
                    ResolvedEncounterEntry(
                        speciesId = speciesId,
                        speciesName = SpeciesTable.getName(speciesId),
                        primaryType = types?.first,
                        secondaryType = types?.second,
                        minLevel = acc.minLevel,
                        maxLevel = acc.maxLevel,
                        evYield = SpeciesTable.getEvYield(speciesId),
                        basePercent = basePct,
                        effectivePercent = effPct,
                        deltaSign = delta,
                        dexStatus = dexStatus
                    )
                }.sortedWith(
                    compareByDescending<ResolvedEncounterEntry> { it.effectivePercent }
                        .thenBy { it.speciesId }
                )
            }
            else -> emptyList()
        }

        val blockedEntries = if (repelApplied) {
            val blockedList = ArrayList<ResolvedEncounterEntry>()
            for ((speciesId, stats) in unrepelledBySpecies) {
                if ((accBySpecies[speciesId]?.mass ?: 0.0) <= 1e-9) {
                    val types = Gen3TypeChart.getTypes(speciesId)
                    val dexStatus = Gen3Pokedex.getStatus(speciesId, modifiers.dexValid, modifiers.dexOwned, modifiers.dexSeen)
                    blockedList.add(
                        ResolvedEncounterEntry(
                            speciesId = speciesId,
                            speciesName = SpeciesTable.getName(speciesId),
                            primaryType = types?.first,
                            secondaryType = types?.second,
                            minLevel = stats.minLevel,
                            maxLevel = stats.maxLevel,
                            evYield = SpeciesTable.getEvYield(speciesId),
                            basePercent = basePercentBySpecies[speciesId] ?: (stats.prob * 100.0),
                            effectivePercent = 0.0,
                            deltaSign = -1,
                            dexStatus = dexStatus,
                            blockedByRepel = true
                        )
                    )
                }
            }
            if (roamerCanSpawn && !roamerSurvivesRepel && roamer != null &&
                blockedList.none { it.speciesId == roamer.speciesId }
            ) {
                val types = Gen3TypeChart.getTypes(roamer.speciesId)
                val dexStatus = Gen3Pokedex.getStatus(roamer.speciesId, modifiers.dexValid, modifiers.dexOwned, modifiers.dexSeen)
                blockedList.add(
                    ResolvedEncounterEntry(
                        speciesId = roamer.speciesId,
                        speciesName = roamer.speciesName,
                        primaryType = types?.first,
                        secondaryType = types?.second,
                        minLevel = roamer.level,
                        maxLevel = roamer.level,
                        evYield = SpeciesTable.getEvYield(roamer.speciesId),
                        basePercent = 25.0,
                        effectivePercent = 0.0,
                        deltaSign = -1,
                        dexStatus = dexStatus,
                        blockedByRepel = true
                    )
                )
            }
            blockedList.sortedWith(
                compareByDescending<ResolvedEncounterEntry> { it.maxLevel }
                    .thenByDescending { it.basePercent }
                    .thenBy { it.speciesId }
            )
        } else {
            emptyList()
        }
        val maxUnlockLevel = blockedEntries.maxOfOrNull { it.maxLevel }

        val caughtCount = if (modifiers.dexValid) {
            baseSpeciesIds.count { speciesId ->
                Gen3Pokedex.getStatus(speciesId, true, modifiers.dexOwned, modifiers.dexSeen) == DexStatus.CAUGHT
            }
        } else {
            0
        }
        val sandstormMap = isSandstormMap(modifiers.version, table.mapGroup, table.mapNum)
        val encRateMult = computeEncounterRateMultiplier(repelApplicable, modifiers, sandstormMap)
        val badges = buildBadges(method, repelApplicable, rawSlots, modifiers, swarmInfo != null, feebasTileHit, sandstormMap)
        val summary = buildModifierSummary(
            method, repelApplicable, repelApplied, repelLv, modifiers, encRateMult, swarmInfo != null, feebasTileHit, sandstormMap, roamerOnlyViaRepel
        )

        return ResolvedMapMethod(
            mapGroup = table.mapGroup,
            mapNum = table.mapNum,
            mapName = table.mapName,
            availableMethods = available,
            selectedMethod = method,
            entries = entries,
            specialNote = effectiveNote,
            effectivePassRatePercent = effectivePassRate,
            blockedSpeciesCount = blockedCount,
            allBlockedByRepel = allBlocked,
            activeBadges = badges,
            modifierSummary = summary,
            encounterRateMultiplier = encRateMult,
            repelApplicable = repelApplicable,
            repelApplied = repelApplied,
            repelLevel = repelLv,
            repelMode = modifiers.repelMode,
            repelSteps = modifiers.repelSteps,
            dexValid = modifiers.dexValid,
            caughtCount = caughtCount,
            dexTotalCount = dexTotalCount,
            roamerAlert = modifiers.roamerHere,
            activeRoamer = modifiers.activeRoamer,
            feebasRadar = modifiers.feebasRadar,
            swarmActive = swarmInfo != null,
            blockedEntries = blockedEntries,
            maxUnlockLevel = maxUnlockLevel
        )
    }

    private fun computeSlotProbabilities(
        rawSlots: List<RawEncounterSlot>,
        totalWeight: Int,
        method: EncounterMethod?,
        ability: OverworldAbility?
    ): DoubleArray {
        val base = DoubleArray(rawSlots.size) { idx ->
            rawSlots[idx].weight.toDouble() / totalWeight.toDouble()
        }
        val targetType = when {
            ability == OverworldAbility.MAGNET_PULL && method == EncounterMethod.WALK -> PokemonType.STEEL
            ability == OverworldAbility.STATIC && (method == EncounterMethod.WALK || method == EncounterMethod.SURF) -> PokemonType.ELECTRIC
            else -> null
        } ?: return base

        val matching = rawSlots.indices.filter { idx ->
            val types = Gen3TypeChart.getTypes(rawSlots[idx].speciesId)
            types?.first == targetType || types?.second == targetType
        }
        if (matching.isEmpty() || matching.size == rawSlots.size) return base

        val matchSet = matching.toHashSet()
        val boostedUniform = 0.5 / matching.size.toDouble()
        return DoubleArray(rawSlots.size) { idx ->
            if (idx in matchSet) boostedUniform + 0.5 * base[idx] else 0.5 * base[idx]
        }
    }

    private fun levelProbability(
        lv: Int,
        minLv: Int,
        maxLv: Int,
        range: Int,
        forceMaxLevel: Boolean
    ): Double {
        if (range <= 1) return if (lv == maxLv) 1.0 else 0.0
        if (!forceMaxLevel) return 1.0 / range.toDouble()
        return when (lv) {
            maxLv -> 0.5
            minLv -> 0.5 * (2.0 / range.toDouble())
            else -> 0.5 * (1.0 / range.toDouble())
        }
    }

    private fun isSandstormMap(version: Gen3Version, mapGroup: Int, mapNum: Int): Boolean {
        return (version == Gen3Version.EMERALD || version == Gen3Version.RUBY || version == Gen3Version.SAPPHIRE) &&
            mapGroup == 0 && mapNum == 26
    }

    private fun computeEncounterRateMultiplier(
        repelApplicable: Boolean,
        modifiers: EncounterModifiers,
        isSandstormMap: Boolean
    ): Double {
        if (!repelApplicable) return 1.0
        var mult = modifiers.flute.rateMultiplier
        when (modifiers.leadAbility) {
            OverworldAbility.ILLUMINATE, OverworldAbility.ARENA_TRAP -> mult *= 2.0
            OverworldAbility.STENCH, OverworldAbility.WHITE_SMOKE -> mult *= 0.5
            OverworldAbility.SAND_VEIL -> if (isSandstormMap) mult *= 0.5
            else -> Unit
        }
        if (modifiers.leadCleanseTag) {
            mult *= (2.0 / 3.0)
        }
        return mult
    }

    private fun isAbilityRelevantToMethod(
        ability: OverworldAbility,
        method: EncounterMethod?,
        repelApplicable: Boolean,
        rawSlots: List<RawEncounterSlot>,
        isSandstormMap: Boolean
    ): Boolean {
        val isFishing = method == EncounterMethod.OLD_ROD ||
            method == EncounterMethod.GOOD_ROD ||
            method == EncounterMethod.SUPER_ROD
        return when (ability) {
            OverworldAbility.MAGNET_PULL -> method == EncounterMethod.WALK && rawSlots.any {
                val t = Gen3TypeChart.getTypes(it.speciesId)
                t?.first == PokemonType.STEEL || t?.second == PokemonType.STEEL
            }
            OverworldAbility.STATIC -> (method == EncounterMethod.WALK || method == EncounterMethod.SURF) && rawSlots.any {
                val t = Gen3TypeChart.getTypes(it.speciesId)
                t?.first == PokemonType.ELECTRIC || t?.second == PokemonType.ELECTRIC
            }
            OverworldAbility.STICKY_HOLD, OverworldAbility.SUCTION_CUPS -> isFishing
            OverworldAbility.INTIMIDATE, OverworldAbility.KEEN_EYE,
            OverworldAbility.ILLUMINATE, OverworldAbility.ARENA_TRAP,
            OverworldAbility.STENCH, OverworldAbility.WHITE_SMOKE -> repelApplicable
            OverworldAbility.SAND_VEIL -> repelApplicable && isSandstormMap
            OverworldAbility.SWARM -> method == EncounterMethod.WALK
            OverworldAbility.HUSTLE, OverworldAbility.PRESSURE, OverworldAbility.VITAL_SPIRIT,
            OverworldAbility.SYNCHRONIZE, OverworldAbility.CUTE_CHARM,
            OverworldAbility.COMPOUND_EYES -> true
        }
    }

    private fun buildBadges(
        method: EncounterMethod?,
        repelApplicable: Boolean,
        rawSlots: List<RawEncounterSlot>,
        modifiers: EncounterModifiers,
        swarmActive: Boolean,
        feebasTileHit: Boolean,
        isSandstormMap: Boolean
    ): List<String> {
        val out = ArrayList<String>(2)
        if (modifiers.roamerHere != null) {
            out.add("\u2605 ${modifiers.roamerHere.speciesName.uppercase()} HERE!")
        }
        if (feebasTileHit && out.size < 2) {
            out.add("\u2605 FEEBAS TILE!")
        }
        if (swarmActive && out.size < 2) {
            out.add("SWARM!")
        }
        val ability = modifiers.leadAbility
        if (ability != null && out.size < 2 && isAbilityRelevantToMethod(ability, method, repelApplicable, rawSlots, isSandstormMap)) {
            val badge = if (ability == OverworldAbility.SYNCHRONIZE && !modifiers.leadNature.isNullOrBlank()) {
                "SYNC: ${modifiers.leadNature}"
            } else {
                ability.shortBadge
            }
            out.add(badge)
        }
        if (repelApplicable && modifiers.flute != FluteState.NONE && out.size < 2) {
            out.add(modifiers.flute.badge)
        }
        if (repelApplicable && modifiers.leadCleanseTag && out.size < 2) {
            out.add("CLEANSE TAG")
        }
        return out
    }

    private fun buildModifierSummary(
        method: EncounterMethod?,
        repelApplicable: Boolean,
        repelApplied: Boolean,
        repelLv: Int?,
        modifiers: EncounterModifiers,
        encRateMult: Double,
        swarmActive: Boolean,
        feebasTileHit: Boolean,
        isSandstormMap: Boolean,
        roamerOnlyViaRepel: Boolean
    ): String? {
        val parts = ArrayList<String>(4)
        if (roamerOnlyViaRepel && modifiers.roamerHere != null) {
            parts.add("Roamer Lv${modifiers.roamerHere.level}")
        }
        if (swarmActive && modifiers.swarmHere != null) {
            parts.add("Swarm: ${SpeciesTable.getName(modifiers.swarmHere.speciesId)}")
        }
        if (feebasTileHit) {
            parts.add("Feebas Tile")
        }
        val ability = modifiers.leadAbility
        if (ability != null && when (ability) {
                OverworldAbility.MAGNET_PULL -> method == EncounterMethod.WALK
                OverworldAbility.STATIC -> method == EncounterMethod.WALK || method == EncounterMethod.SURF
                OverworldAbility.STICKY_HOLD, OverworldAbility.SUCTION_CUPS ->
                    method == EncounterMethod.OLD_ROD || method == EncounterMethod.GOOD_ROD || method == EncounterMethod.SUPER_ROD
                OverworldAbility.INTIMIDATE, OverworldAbility.KEEN_EYE -> repelApplicable
                OverworldAbility.SAND_VEIL -> repelApplicable && isSandstormMap
                OverworldAbility.HUSTLE, OverworldAbility.PRESSURE, OverworldAbility.VITAL_SPIRIT,
                OverworldAbility.SYNCHRONIZE, OverworldAbility.CUTE_CHARM, OverworldAbility.COMPOUND_EYES -> true
                else -> false
            }
        ) {
            parts.add(
                if (ability == OverworldAbility.SYNCHRONIZE && !modifiers.leadNature.isNullOrBlank()) {
                    "Sync: ${modifiers.leadNature}"
                } else {
                    ability.displayName
                }
            )
        }
        if (repelApplied && repelLv != null) {
            parts.add("Repel Lv$repelLv")
        }
        if (repelApplicable && modifiers.flute != FluteState.NONE) {
            parts.add(if (modifiers.flute == FluteState.WHITE_FLUTE) "White Flute" else "Black Flute")
        }
        if (repelApplicable && abs(encRateMult - 1.0) > 0.01 && modifiers.flute == FluteState.NONE && parts.isEmpty()) {
            parts.add(if (modifiers.leadCleanseTag) "Cleanse Tag" else (ability?.displayName ?: ""))
        }
        val cleaned = parts.filter { it.isNotEmpty() }
        return if (cleaned.isEmpty()) null else cleaned.joinToString(" + ")
    }

    private class SpeciesAccumulator(
        var minLevel: Int,
        var maxLevel: Int,
        var mass: Double = 0.0
    )

    private class SpeciesUnrepelledStats(
        var minLevel: Int,
        var maxLevel: Int,
        var prob: Double = 0.0
    )
}
