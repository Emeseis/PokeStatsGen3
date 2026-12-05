package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Gen3RngTest {

    @Test
    fun advanceMatchesRepeatedNextSeed() {
        var seed = 0x05A0L
        for (step in 0L..250L) {
            assertEquals(seed, Gen3Rng.advance(0x05A0L, step))
            seed = Gen3Rng.nextSeed(seed)
        }
    }

    @Test
    fun computeAdvancesRoundTripsSmallLargeAndArbitrarySeeds() {
        val initialSeeds = listOf(0x0000L, 0x05A0L, 0xABCDL, 0x12345678L)
        val stepsList = listOf(0L, 1L, 2L, 100L, 12345L, 1_000_000L, 49_999_999L, 0xFFFFFFFFL)

        for (initial in initialSeeds) {
            for (steps in stepsList) {
                val target = Gen3Rng.advance(initial, steps)
                assertEquals(
                    "Mismatch for initial=0x${initial.toString(16)} steps=$steps",
                    steps,
                    Gen3Rng.computeAdvances(initial, target)
                )
            }
        }
    }

    @Test
    fun resolveFrameForEmeraldIgnoresRawSeed0AndFallsBackWhenOutOfRange() {
        val emeraldSeed = Gen3Rng.advance(0L, 4321L)
        val resolved = Gen3Rng.resolveFrame(
            version = Gen3Version.EMERALD,
            currentSeed = emeraldSeed,
            rawSeed0 = 0xBEEF,
            cachedSeed0 = 0x1234
        )
        assertEquals(0, resolved.initialSeed)
        assertEquals(4321L, resolved.advances)
        assertEquals(emeraldSeed, resolved.seed)

        // Painting seed / out-of-range advance falls back cleanly to raw seed display
        val paintingSeed = Gen3Rng.advance(0L, 60_000_000L)
        val fallback = Gen3Rng.resolveFrame(
            version = Gen3Version.EMERALD,
            currentSeed = paintingSeed,
            rawSeed0 = 0
        )
        assertNull(fallback.initialSeed)
        assertNull(fallback.advances)
        assertEquals(paintingSeed, fallback.seed)
    }

    @Test
    fun resolveFrameForFrlgUsesRawSeed0CachedFallbackAndSoftReset() {
        val initial = 0x3A12
        val current = Gen3Rng.advance(initial.toLong(), 9876L)

        val direct = Gen3Rng.resolveFrame(Gen3Version.FIRERED, current, rawSeed0 = initial)
        assertEquals(initial, direct.initialSeed)
        assertEquals(9876L, direct.advances)

        // If 0x02020000 was temporarily overwritten, cachedSeed0 rescues the exact frame
        val rescued = Gen3Rng.resolveFrame(Gen3Version.LEAFGREEN, current, rawSeed0 = 0xFFFF, cachedSeed0 = initial)
        assertEquals(initial, rescued.initialSeed)
        assertEquals(9876L, rescued.advances)

        // Soft reset produces a new rawSeed0 + new seed -> rawSeed0 takes precedence over stale cache
        val newInitial = 0x7777
        val newCurrent = Gen3Rng.advance(newInitial.toLong(), 55L)
        val afterReset = Gen3Rng.resolveFrame(Gen3Version.FIRERED, newCurrent, rawSeed0 = newInitial, cachedSeed0 = initial)
        assertEquals(newInitial, afterReset.initialSeed)
        assertEquals(55L, afterReset.advances)
    }

    @Test
    fun resolveFrameForRubySapphireSupportsRawAndDeadBatterySeed() {
        val deadBatteryCurrent = Gen3Rng.advance(Gen3Rng.RS_DEAD_BATTERY_SEED.toLong(), 2468L)
        val deadBattery = Gen3Rng.resolveFrame(Gen3Version.RUBY, deadBatteryCurrent, rawSeed0 = 0)
        assertEquals(Gen3Rng.RS_DEAD_BATTERY_SEED, deadBattery.initialSeed)
        assertEquals(2468L, deadBattery.advances)

        val liveSeed0 = 0x2468
        val liveCurrent = Gen3Rng.advance(liveSeed0.toLong(), 777L)
        val live = Gen3Rng.resolveFrame(Gen3Version.SAPPHIRE, liveCurrent, rawSeed0 = liveSeed0)
        assertEquals(liveSeed0, live.initialSeed)
        assertEquals(777L, live.advances)
    }

    @Test
    fun frlgSeedAddressesMatchUsAndGermanLayouts() {
        assertEquals(0x03005000, Gen3Games.findByGameCode("BPRE")?.seedAddr)
        assertEquals(0x03005000, Gen3Games.findByGameCode("BPGE")?.seedAddr)
        assertEquals(0x03004F50, Gen3Games.findByGameCode("BPRD")?.seedAddr)
        assertEquals(0x03004F50, Gen3Games.findByGameCode("BPGD")?.seedAddr)
    }

    @Test
    fun formatRngFrameLabelFormatsEmeraldFrlgAndFallback() {
        assertEquals("", HudFormatting.formatRngFrameLabel(null))
        assertEquals(
            "Advances: 1,234",
            HudFormatting.formatRngFrameLabel(RngFrameInfo(seed = 0x12345678L, initialSeed = 0, advances = 1234L))
        )
        assertEquals(
            "S0: 05A0  Advances: 1,234",
            HudFormatting.formatRngFrameLabel(RngFrameInfo(seed = 0x12345678L, initialSeed = 0x05A0, advances = 1234L))
        )
        assertEquals(
            "Seed: DEADBEEF",
            HudFormatting.formatRngFrameLabel(RngFrameInfo(seed = 0xDEADBEEFL, initialSeed = null, advances = null))
        )
    }
}
