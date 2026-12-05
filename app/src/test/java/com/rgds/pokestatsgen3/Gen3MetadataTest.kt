package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Gen3MetadataTest {

    private fun fakeMon(
        speciesId: Int,
        abilitySlot: Int = 0,
        currentHp: Int = 20,
        isEgg: Boolean = false
    ): DecodedPokemon {
        val stats = PokemonStats(20, 10, 10, 10, 10, 10)
        return DecodedPokemon(
            personality = abilitySlot.toLong(),
            otId = 0x12345678L,
            tid = 1,
            sid = 2,
            nickname = "MON",
            otName = "PLAYER",
            speciesId = speciesId,
            speciesName = SpeciesTable.getName(speciesId),
            level = 20,
            currentHp = currentHp,
            stats = stats,
            ivs = stats,
            evs = PokemonStats(0, 0, 0, 0, 0, 0),
            nature = Gen3Decoder.getNature(0),
            hiddenPower = HiddenPower("DARK", 50),
            shinyValue = 100,
            isShiny = false,
            experience = 100L,
            moves = listOf(1, 0, 0, 0),
            pp = listOf(35, 0, 0, 0),
            isEgg = isEgg,
            checksumValid = true,
            abilitySlot = abilitySlot
        )
    }

    @Test
    fun abilityTableLoadsAll386SpeciesAndResolvesSlots() {
        assertEquals(386, Gen3AbilityTable.count())
        assertEquals("Overgrow", Gen3AbilityTable.getAbilityName(1, 0))
        assertEquals("Overgrow", Gen3AbilityTable.getAbilityName(1, 1))
        assertEquals("Static", Gen3AbilityTable.getAbilityName(25, 0))
        assertEquals("Synchronize", Gen3AbilityTable.getAbilityName(392, 0))
        assertEquals("Trace", Gen3AbilityTable.getAbilityName(392, 1))
        assertEquals("Wonder Guard", Gen3AbilityTable.getAbilityName(303, 0))
        assertEquals("Levitate", Gen3AbilityTable.getAbilityName(408, 0))
        assertEquals("Flame Body", Gen3AbilityTable.getAbilityName(219, 1))
        assertEquals("Magma Armor", Gen3AbilityTable.getAbilityName(340, 0))
        assertEquals("Magma Armor", Gen3AbilityTable.getAbilityName(218, 0))
        assertNull(Gen3AbilityTable.getAbilityName(255, 0))
    }

    @Test
    fun itemTableLoadsGen3ItemsAndSpotChecksKeyIds() {
        assertTrue("Expected >= 300 items, got ${Gen3ItemTable.count()}", Gen3ItemTable.count() >= 300)
        assertNull(Gen3ItemTable.getName(0))
        assertNull(Gen3ItemTable.getName(-1))
        assertEquals("Nugget", Gen3ItemTable.getName(110))
        assertEquals("Heart Scale", Gen3ItemTable.getName(111))
        assertEquals("Oran Berry", Gen3ItemTable.getName(139))
        assertEquals("Sitrus Berry", Gen3ItemTable.getName(142))
        assertEquals("Cleanse Tag", Gen3ItemTable.getName(190))
        assertEquals("Lucky Egg", Gen3ItemTable.getName(197))
        assertEquals("Metal Coat", Gen3ItemTable.getName(199))
        assertEquals("Leftovers", Gen3ItemTable.getName(200))
        assertEquals("Dragon Scale", Gen3ItemTable.getName(201))
        assertEquals("Light Ball", Gen3ItemTable.getName(202))
        assertEquals("Shell Bell", Gen3ItemTable.getName(219))
        assertEquals("TM01", Gen3ItemTable.getName(289))
        assertEquals("Item #999", Gen3ItemTable.getName(999))
    }

    @Test
    fun eggHatchBoosterWorksOnlyInEmeraldIncludingFaintedAndIgnoresEggs() {
        val slugma = fakeMon(speciesId = 218, abilitySlot = 1, currentHp = 0) // Flame Body, fainted
        val camerupt = fakeMon(speciesId = 340, abilitySlot = 0, currentHp = 40) // Magma Armor
        val magcargoEgg = fakeMon(speciesId = 219, abilitySlot = 0, currentHp = 0, isEgg = true) // Egg should NOT boost

        assertEquals(
            "Flame Body",
            Gen3AbilityTable.findEggHatchBooster(listOf(null, slugma), Gen3Version.EMERALD)
        )
        assertEquals(
            "Magma Armor",
            Gen3AbilityTable.findEggHatchBooster(listOf(camerupt), Gen3Version.EMERALD)
        )
        assertNull(
            Gen3AbilityTable.findEggHatchBooster(listOf(magcargoEgg), Gen3Version.EMERALD)
        )
        assertNull(
            Gen3AbilityTable.findEggHatchBooster(listOf(slugma, camerupt), Gen3Version.FIRERED)
        )
        assertNull(
            Gen3AbilityTable.findEggHatchBooster(listOf(slugma), Gen3Version.RUBY)
        )
    }
    @Test
    fun hatchEstimateIncludesCounterWrapAndPartyOrder() {
        val egg = fakeMon(speciesId = 280, isEgg = true)
        val booster = fakeMon(speciesId = 218, abilitySlot = 1)
        assertEquals(1, Gen3AbilityTable.estimateHatchSteps(listOf(egg), 0, Gen3Version.RUBY, 254))
        assertEquals(256, Gen3AbilityTable.estimateHatchSteps(listOf(egg), 0, Gen3Version.FIRERED, 255))
        assertEquals(513, Gen3AbilityTable.estimateHatchSteps(
            listOf(egg.copy(friendship = 3), booster), 0, Gen3Version.EMERALD, 254
        ))
        assertEquals(513, Gen3AbilityTable.estimateHatchSteps(
            listOf(egg, egg.copy(friendship = 1)), 1, Gen3Version.EMERALD, 254
        ))
        assertNull(Gen3AbilityTable.estimateHatchSteps(listOf(egg), 0, Gen3Version.EMERALD, null))
    }
}
