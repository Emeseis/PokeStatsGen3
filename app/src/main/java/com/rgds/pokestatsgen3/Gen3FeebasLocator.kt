package com.rgds.pokestatsgen3

import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class FeebasTile(
    val spotId: Int,
    val x: Int,
    val y: Int
)

data class FeebasRadarState(
    val tiles: List<FeebasTile>,
    val isFacingFeebasTile: Boolean,
    val nearestTile: FeebasTile?,
    val deltaX: Int,
    val deltaY: Int,
    val distance: Int,
    val playerX: Int,
    val playerY: Int
) {
    fun formatSummary(): String {
        if (isFacingFeebasTile) {
            return "Feebas tile in front! (50% Lv20-25)"
        }
        val nearest = nearestTile ?: return "Feebas: 6 random water tiles"
        val dirs = buildString {
            if (deltaY < 0) append("${-deltaY}\u2191")
            else if (deltaY > 0) append("${deltaY}\u2193")
            if (deltaX != 0 && isNotEmpty()) append(' ')
            if (deltaX < 0) append("${-deltaX}\u2190")
            else if (deltaX > 0) append("${deltaX}\u2192")
            if (isEmpty()) append("Here")
        }
        return "Feebas (${nearest.x},${nearest.y}) \u00B7 $dirs \u00B7 You($playerX,$playerY)"
    }
}

/**
 * Computes exact Gen 3 Route 119 Feebas tiles from `gSaveBlock1Ptr->dewfordTrends[0].rand`
 * and checks whether the tile 1 step in front of the player is a Feebas spot.
 */
object Gen3FeebasLocator {
    private const val ROUTE119_MAP_GROUP = 0
    private const val ROUTE119_MAP_NUM = 34
    private const val NUM_FISHING_SPOTS = 447
    private const val NUM_FEEBAS_SPOTS = 6

    private val tileCache = ConcurrentHashMap<String, Map<Int, FeebasTile>>()

    fun getTilesForVersion(version: Gen3Version): Map<Int, FeebasTile> {
        val resource = when (version) {
            Gen3Version.EMERALD -> "/encounters/feebas_route119_emerald.tsv"
            Gen3Version.RUBY, Gen3Version.SAPPHIRE -> "/encounters/feebas_route119_rs.tsv"
            else -> return emptyMap()
        }
        return tileCache.computeIfAbsent(resource) { loadTiles(resource) }
    }

    internal fun loadTiles(resourcePath: String): Map<Int, FeebasTile> {
        val stream = Gen3FeebasLocator::class.java.getResourceAsStream(resourcePath) ?: return emptyMap()
        val out = HashMap<Int, FeebasTile>(512)
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.forEachLine { line ->
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val parts = line.split('\t')
                if (parts.size >= 3) {
                    val id = parts[0].toIntOrNull() ?: return@forEachLine
                    val x = parts[1].toIntOrNull() ?: return@forEachLine
                    val y = parts[2].toIntOrNull() ?: return@forEachLine
                    out[id] = FeebasTile(id, x, y)
                }
            }
        }
        return out
    }

    fun computeFeebasSpotIds(seed: Int): List<Int> {
        var rng = seed.toLong() and 0xFFFFL
        val spots = ArrayList<Int>(NUM_FEEBAS_SPOTS)
        var guard = 0
        while (spots.size < NUM_FEEBAS_SPOTS && guard < 1000) {
            guard++
            rng = (1103515245L * rng + 12345L) and 0xFFFFFFFFL
            val r = ((rng ushr 16) and 0xFFFFL).toInt()
            var spot = r % NUM_FISHING_SPOTS
            if (spot == 0) spot = NUM_FISHING_SPOTS
            if (spot >= 4) {
                spots.add(spot)
            }
        }
        return spots
    }

    fun locate(
        version: Gen3Version,
        mapGroup: Int,
        mapNum: Int,
        seedValid: Boolean,
        seed: Int,
        playerX: Int,
        playerY: Int,
        playerFacing: Int
    ): FeebasRadarState? {
        if (!seedValid) return null
        if (mapGroup != ROUTE119_MAP_GROUP || mapNum != ROUTE119_MAP_NUM) return null
        val allTiles = getTilesForVersion(version)
        if (allTiles.isEmpty()) return null

        val spots = computeFeebasSpotIds(seed).mapNotNull { allTiles[it] }.distinctBy { it.spotId }
        if (spots.isEmpty()) return null

        val (frontX, frontY) = when (playerFacing) {
            1 -> playerX to (playerY + 1) // DIR_SOUTH
            2 -> playerX to (playerY - 1) // DIR_NORTH
            3 -> (playerX - 1) to playerY // DIR_WEST
            4 -> (playerX + 1) to playerY // DIR_EAST
            else -> playerX to playerY
        }
        val isFacing = playerFacing in 1..4 && spots.any { it.x == frontX && it.y == frontY }

        val nearest = spots.minByOrNull { abs(it.x - playerX) + abs(it.y - playerY) }
        val dx = if (nearest != null) nearest.x - playerX else 0
        val dy = if (nearest != null) nearest.y - playerY else 0
        val dist = abs(dx) + abs(dy)

        return FeebasRadarState(
            tiles = spots,
            isFacingFeebasTile = isFacing,
            nearestTile = nearest,
            deltaX = dx,
            deltaY = dy,
            distance = dist,
            playerX = playerX,
            playerY = playerY
        )
    }
}
