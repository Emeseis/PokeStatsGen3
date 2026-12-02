package com.rgds.pokestatsgen3

data class RngFrameInfo(
    val seed: Long,
    val initialSeed: Int?,
    val advances: Long?
)

object Gen3Rng {
    const val LCG_MULT: Int = 0x41C64E6D
    const val LCG_ADD: Int = 0x00006073
    const val RS_DEAD_BATTERY_SEED: Int = 0x05A0
    const val MAX_PLAUSIBLE_ADVANCES: Long = 50_000_000L

    fun nextSeed(seed: Long): Long {
        return ((seed.toInt() * LCG_MULT) + LCG_ADD).toLong() and 0xFFFFFFFFL
    }

    fun advance(seed: Long, steps: Long): Long {
        var remaining = steps and 0xFFFFFFFFL
        var cur = seed.toInt()
        var mult = LCG_MULT
        var add = LCG_ADD
        while (remaining != 0L) {
            if ((remaining and 1L) != 0L) {
                cur = cur * mult + add
            }
            add = add * (mult + 1)
            mult = mult * mult
            remaining = remaining ushr 1
        }
        return cur.toLong() and 0xFFFFFFFFL
    }

    fun computeAdvances(initialSeed: Long, currentSeed: Long): Long {
        var cur = initialSeed.toInt()
        val target = currentSeed.toInt()
        var mult = LCG_MULT
        var add = LCG_ADD
        var advances = 0L
        for (bit in 0 until 32) {
            val mask = 1 shl bit
            if (((cur xor target) and mask) != 0) {
                cur = cur * mult + add
                advances = advances or (1L shl bit)
            }
            add = add * (mult + 1)
            mult = mult * mult
        }
        return advances
    }

    fun resolveFrame(
        version: Gen3Version,
        currentSeed: Long,
        rawSeed0: Int,
        cachedSeed0: Int? = null
    ): RngFrameInfo {
        val seed = currentSeed and 0xFFFFFFFFL
        val seed0 = rawSeed0 and 0xFFFF
        val cached = cachedSeed0?.and(0xFFFF)

        val candidates: List<Int> = when (version) {
            Gen3Version.EMERALD -> listOf(0)
            Gen3Version.FIRERED, Gen3Version.LEAFGREEN -> listOfNotNull(seed0, cached).distinct()
            Gen3Version.RUBY, Gen3Version.SAPPHIRE -> listOfNotNull(
                seed0.takeIf { it != 0 },
                cached,
                RS_DEAD_BATTERY_SEED,
                0
            ).distinct()
            Gen3Version.UNKNOWN -> listOfNotNull(seed0, cached, 0).distinct()
        }

        for (cand in candidates) {
            val adv = computeAdvances(cand.toLong(), seed)
            if (adv < MAX_PLAUSIBLE_ADVANCES) {
                return RngFrameInfo(seed = seed, initialSeed = cand, advances = adv)
            }
        }

        return RngFrameInfo(seed = seed, initialSeed = null, advances = null)
    }
}
