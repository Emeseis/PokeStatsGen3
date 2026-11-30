package com.rgds.pokestatsgen3

import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap

enum class EncounterMethod(val label: String, val shortLabel: String) {
    WALK("Walking", "WALK"),
    SURF("Surfing", "SURF"),
    OLD_ROD("Old Rod", "OLD"),
    GOOD_ROD("Good Rod", "GOOD"),
    SUPER_ROD("Super Rod", "SUPER"),
    ROCK_SMASH("Rock Smash", "ROCK")
}

data class OverworldActivity(
    val valid: Boolean = false,
    val isSurfing: Boolean = false,
    val isFishing: Boolean = false,
    val fishingRod: EncounterMethod? = null,
    val playerX: Int = 0,
    val playerY: Int = 0
) {
    companion object {
        private const val AVATAR_FLAG_SURFING = 0x08
        private const val ITEM_OLD_ROD = 262
        private const val ITEM_GOOD_ROD = 263
        private const val ITEM_SUPER_ROD = 264

        fun fromSnapshot(snapshot: MemorySnapshot, version: Gen3Version): OverworldActivity {
            if (!snapshot.avatarValid) {
                return OverworldActivity(valid = false, playerX = snapshot.playerX, playerY = snapshot.playerY)
            }
            val isSurfing = (snapshot.avatarFlags and AVATAR_FLAG_SURFING) != 0
            val isFishing = when (version) {
                Gen3Version.FIRERED, Gen3Version.LEAFGREEN ->
                    snapshot.playerGfxId == 4 || snapshot.playerGfxId == 11
                Gen3Version.EMERALD, Gen3Version.RUBY, Gen3Version.SAPPHIRE ->
                    snapshot.playerGfxId == 137 || snapshot.playerGfxId == 138
                Gen3Version.UNKNOWN -> false
            }
            val rod = if (isFishing) {
                when (snapshot.specialItemId) {
                    ITEM_OLD_ROD -> EncounterMethod.OLD_ROD
                    ITEM_GOOD_ROD -> EncounterMethod.GOOD_ROD
                    ITEM_SUPER_ROD -> EncounterMethod.SUPER_ROD
                    else -> null
                }
            } else {
                null
            }
            return OverworldActivity(
                valid = true,
                isSurfing = isSurfing,
                isFishing = isFishing,
                fishingRod = rod,
                playerX = snapshot.playerX,
                playerY = snapshot.playerY
            )
        }
    }
}

data class RawEncounterSlot(
    val speciesId: Int,
    val minLevel: Int,
    val maxLevel: Int,
    val weight: Int
)

data class MapEncounterTable(
    val mapGroup: Int,
    val mapNum: Int,
    val mapName: String,
    val slotsByMethod: Map<EncounterMethod, List<RawEncounterSlot>>,
    val specialNote: String? = null
) {
    val availableMethods: List<EncounterMethod> =
        EncounterMethod.entries.filter { slotsByMethod[it]?.isNotEmpty() == true }

    val hasEncounters: Boolean
        get() = slotsByMethod.isNotEmpty()
}

/**
 * Loads and caches static vanilla Gen 3 wild encounter tables generated from pret decomps.
 * Reads directly from JVM classpath resources so both Android `app_process64` and unit tests work without Context.
 */
object Gen3EncounterDatabase {
    private val LAND_WEIGHTS = intArrayOf(20, 20, 10, 10, 10, 10, 5, 5, 4, 4, 1, 1)
    private val WATER_WEIGHTS = intArrayOf(60, 30, 5, 4, 1)
    private val ROCK_WEIGHTS = intArrayOf(60, 30, 5, 4, 1)
    private val OLD_ROD_WEIGHTS = intArrayOf(70, 30)
    private val GOOD_ROD_WEIGHTS = intArrayOf(60, 20, 20)
    private val SUPER_ROD_WEIGHTS = intArrayOf(40, 40, 15, 4, 1)

    private val cache = ConcurrentHashMap<Gen3Version, Map<Int, MapEncounterTable>>()

    fun mapKey(mapGroup: Int, mapNum: Int): Int = ((mapGroup and 0xFF) shl 8) or (mapNum and 0xFF)

    fun getMap(version: Gen3Version, mapGroup: Int, mapNum: Int): MapEncounterTable? {
        if (mapGroup < 0 || mapNum < 0) return null
        val table = getVersionMaps(version) ?: return null
        return table[mapKey(mapGroup, mapNum)]
    }

    fun getVersionMaps(version: Gen3Version): Map<Int, MapEncounterTable>? {
        val resourceName = when (version) {
            Gen3Version.EMERALD -> "emerald.tsv"
            Gen3Version.RUBY -> "ruby.tsv"
            Gen3Version.SAPPHIRE -> "sapphire.tsv"
            Gen3Version.FIRERED -> "firered.tsv"
            Gen3Version.LEAFGREEN -> "leafgreen.tsv"
            Gen3Version.UNKNOWN -> return null
        }
        return cache.computeIfAbsent(version) {
            loadFromResource("/encounters/$resourceName")
        }
    }

    internal fun loadFromResource(resourcePath: String): Map<Int, MapEncounterTable> {
        val stream = Gen3EncounterDatabase::class.java.getResourceAsStream(resourcePath)
            ?: return emptyMap()
        val result = HashMap<Int, MapEncounterTable>(512)

        var curGroup = -1
        var curNum = -1
        var curName = ""
        var curNote: String? = null
        var curSlots = LinkedHashMap<EncounterMethod, List<RawEncounterSlot>>()

        fun flushCurrent() {
            if (curGroup >= 0 && curNum >= 0) {
                result[mapKey(curGroup, curNum)] = MapEncounterTable(
                    mapGroup = curGroup,
                    mapNum = curNum,
                    mapName = curName,
                    slotsByMethod = if (curSlots.isEmpty()) emptyMap() else curSlots,
                    specialNote = curNote
                )
            }
        }

        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.forEachLine { rawLine ->
                if (rawLine.isEmpty() || rawLine.startsWith("#")) return@forEachLine
                val parts = rawLine.split('\t')
                when (parts[0]) {
                    "M" -> {
                        if (parts.size >= 4) {
                            flushCurrent()
                            curGroup = parts[1].toIntOrNull() ?: -1
                            curNum = parts[2].toIntOrNull() ?: -1
                            curName = parts[3]
                            curNote = null
                            curSlots = LinkedHashMap()
                        }
                    }
                    "N" -> {
                        if (parts.size >= 2) curNote = parts[1]
                    }
                    "L" -> if (parts.size >= 2) {
                        parseSlots(parts[1], LAND_WEIGHTS)?.let { curSlots[EncounterMethod.WALK] = it }
                    }
                    "W" -> if (parts.size >= 2) {
                        parseSlots(parts[1], WATER_WEIGHTS)?.let { curSlots[EncounterMethod.SURF] = it }
                    }
                    "R" -> if (parts.size >= 2) {
                        parseSlots(parts[1], ROCK_WEIGHTS)?.let { curSlots[EncounterMethod.ROCK_SMASH] = it }
                    }
                    "F" -> if (parts.size >= 2) {
                        val tokens = parts[1].split(',')
                        if (tokens.size == 10) {
                            parseSlotsSlice(tokens, 0, OLD_ROD_WEIGHTS)?.let { curSlots[EncounterMethod.OLD_ROD] = it }
                            parseSlotsSlice(tokens, 2, GOOD_ROD_WEIGHTS)?.let { curSlots[EncounterMethod.GOOD_ROD] = it }
                            parseSlotsSlice(tokens, 5, SUPER_ROD_WEIGHTS)?.let { curSlots[EncounterMethod.SUPER_ROD] = it }
                        }
                    }
                }
            }
        }
        flushCurrent()
        return result
    }

    private fun parseSlots(encoded: String, weights: IntArray): List<RawEncounterSlot>? {
        val tokens = encoded.split(',')
        if (tokens.size != weights.size) return null
        return parseSlotsSlice(tokens, 0, weights)
    }

    private fun parseSlotsSlice(tokens: List<String>, startIdx: Int, weights: IntArray): List<RawEncounterSlot>? {
        val out = ArrayList<RawEncounterSlot>(weights.size)
        for (i in weights.indices) {
            val token = tokens.getOrNull(startIdx + i) ?: return null
            val colon = token.indexOf(':')
            val dash = token.indexOf('-', colon + 1)
            if (colon <= 0 || dash <= colon + 1) return null
            val speciesId = token.substring(0, colon).toIntOrNull() ?: return null
            val minLv = token.substring(colon + 1, dash).toIntOrNull() ?: return null
            val maxLv = token.substring(dash + 1).toIntOrNull() ?: return null
            out.add(RawEncounterSlot(speciesId, minLv, maxLv, weights[i]))
        }
        return out
    }
}
