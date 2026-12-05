package com.rgds.pokestatsgen3

import java.io.BufferedReader
import java.io.InputStreamReader

object Gen3ItemTable {
    private val ITEMS: Map<Int, String> by lazy { loadItems() }

    private fun loadItems(): Map<Int, String> {
        val stream = Gen3ItemTable::class.java.getResourceAsStream("/data/gen3_items.tsv") ?: return emptyMap()
        val out = HashMap<Int, String>(400)
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.forEachLine { line ->
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val tab = line.indexOf('\t')
                if (tab <= 0) return@forEachLine
                val id = line.substring(0, tab).toIntOrNull() ?: return@forEachLine
                val name = line.substring(tab + 1).trim()
                if (name.isNotEmpty()) {
                    out[id] = name
                }
            }
        }
        return out
    }

    fun getName(itemId: Int): String? {
        if (itemId <= 0) return null
        return ITEMS[itemId] ?: "Item #$itemId"
    }

    fun count(): Int = ITEMS.size
}

object Gen3AbilityTable {
    private val ABILITIES: Map<Int, Pair<String, String>> by lazy { loadAbilities() }

    private fun loadAbilities(): Map<Int, Pair<String, String>> {
        val stream = Gen3AbilityTable::class.java.getResourceAsStream("/data/gen3_abilities.tsv") ?: return emptyMap()
        val out = HashMap<Int, Pair<String, String>>(420)
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.forEachLine { line ->
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val parts = line.split('\t')
                if (parts.size < 3) return@forEachLine
                val id = parts[0].toIntOrNull() ?: return@forEachLine
                val ab0 = parts[1].trim()
                val ab1 = parts[2].trim().ifEmpty { ab0 }
                if (ab0.isNotEmpty()) {
                    out[id] = ab0 to ab1
                }
            }
        }
        return out
    }

    fun getAbilityName(speciesId: Int, abilitySlot: Int): String? {
        val pair = ABILITIES[speciesId] ?: return null
        return if ((abilitySlot and 1) == 1 && pair.second.isNotEmpty()) pair.second else pair.first
    }

    fun findEggHatchBooster(party: List<DecodedPokemon?>, version: Gen3Version): String? {
        if (version != Gen3Version.EMERALD) return null
        for (mon in party) {
            if (mon == null || mon.isEgg) continue
            val ab = getAbilityName(mon.speciesId, mon.abilitySlot)
            if (ab == "Flame Body" || ab == "Magma Armor") {
                return ab
            }
        }
        return null
    }

    fun estimateHatchSteps(
        party: List<DecodedPokemon?>,
        eggSlot: Int,
        version: Gen3Version,
        daycareStep: Int?
    ): Int? {
        if (daycareStep == null || daycareStep !in 0..255 || party.getOrNull(eggSlot)?.isEgg != true) return null
        val reduction = if (findEggHatchBooster(party, version) != null) 2 else 1
        val cycles = IntArray(party.size) { index ->
            party[index]?.takeIf { it.isEgg }?.friendship?.coerceIn(0, 255) ?: -1
        }
        var steps = if (daycareStep == 255) 256 else 255 - daycareStep
        // Each check stops at the first hatching egg. Later slots skip that check.
        while (true) {
            for (index in cycles.indices) {
                if (cycles[index] == 0) {
                    if (index == eggSlot) return steps
                    cycles[index] = -1
                    break
                }
                if (cycles[index] > 0) cycles[index] = (cycles[index] - reduction).coerceAtLeast(0)
            }
            steps += 256
        }
    }

    fun count(): Int = ABILITIES.size
}
