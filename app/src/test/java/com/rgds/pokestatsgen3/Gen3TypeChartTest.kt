package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Gen3TypeChartTest {

    @Test
    fun coversEveryValidSpeciesAndExcludesGap() {
        var validCount = 0
        for (id in 0..420) {
            val types = Gen3TypeChart.getTypes(id)
            if (SpeciesTable.isValidSpecies(id)) {
                assertNotNull("Missing types for species #$id (${SpeciesTable.getName(id)})", types)
                validCount++
            } else {
                assertNull("Gap/invalid species #$id should not have types", types)
            }
        }
        assertEquals(386, validCount)
    }

    @Test
    fun matchesGeodudeGen3Defenses() {
        val profile = Gen3TypeChart.getDefenseProfile(74)!!
        assertEquals(PokemonType.ROCK, profile.primaryType)
        assertEquals(PokemonType.GROUND, profile.secondaryType)
        assertNull(profile.appliedAbility)

        assertEquals(
            mapOf(
                32 to listOf(PokemonType.WATER, PokemonType.GRASS),
                16 to listOf(PokemonType.ICE, PokemonType.FIGHTING, PokemonType.GROUND, PokemonType.STEEL),
                4 to listOf(PokemonType.NORMAL, PokemonType.FIRE, PokemonType.FLYING, PokemonType.ROCK),
                2 to listOf(PokemonType.POISON),
                0 to listOf(PokemonType.ELECTRIC)
            ),
            profile.allBands.associate { it.eighthMultiplier to it.types }
        )
    }

    @Test
    fun magnetonResistsGhostAndDarkInGen3() {
        val profile = Gen3TypeChart.getDefenseProfile(82)!!
        assertEquals(PokemonType.ELECTRIC, profile.primaryType)
        assertEquals(PokemonType.STEEL, profile.secondaryType)

        val byMult = profile.allBands.associate { it.eighthMultiplier to it.types }
        assertEquals(listOf(PokemonType.GROUND), byMult[32])
        assertEquals(listOf(PokemonType.FIRE, PokemonType.FIGHTING), byMult[16])
        assertEquals(
            listOf(
                PokemonType.NORMAL,
                PokemonType.ELECTRIC,
                PokemonType.GRASS,
                PokemonType.ICE,
                PokemonType.PSYCHIC,
                PokemonType.BUG,
                PokemonType.ROCK,
                PokemonType.GHOST,
                PokemonType.DRAGON,
                PokemonType.DARK
            ),
            byMult[4]
        )
        assertEquals(listOf(PokemonType.FLYING, PokemonType.STEEL), byMult[2])
        assertEquals(listOf(PokemonType.POISON), byMult[0])
        assertEquals(16, profile.allBands.sumOf { it.types.size })
    }

    @Test
    fun sableyeHasZeroWeaknessesInGen3() {
        val profile = Gen3TypeChart.getDefenseProfile(322)!!
        assertEquals(PokemonType.DARK, profile.primaryType)
        assertEquals(PokemonType.GHOST, profile.secondaryType)
        assertTrue(profile.weaknessBands.isEmpty())

        val byMult = profile.resistanceBands.associate { it.eighthMultiplier to it.types }
        assertEquals(listOf(PokemonType.POISON), byMult[4])
        assertEquals(listOf(PokemonType.NORMAL, PokemonType.FIGHTING, PokemonType.PSYCHIC), byMult[0])
    }

    @Test
    fun usesPreFairyGen3SpeciesTypes() {
        assertEquals(PokemonType.NORMAL to null, Gen3TypeChart.getTypes(35)) // Clefairy
        assertEquals(PokemonType.NORMAL to null, Gen3TypeChart.getTypes(39)) // Jigglypuff
        assertEquals(PokemonType.PSYCHIC to null, Gen3TypeChart.getTypes(122)) // Mr. Mime
        assertEquals(PokemonType.NORMAL to PokemonType.FLYING, Gen3TypeChart.getTypes(176)) // Togetic
        assertEquals(PokemonType.WATER to null, Gen3TypeChart.getTypes(183)) // Marill
        assertEquals(PokemonType.NORMAL to null, Gen3TypeChart.getTypes(350)) // Azurill
        assertEquals(PokemonType.STEEL to null, Gen3TypeChart.getTypes(355)) // Mawile
        assertEquals(PokemonType.PSYCHIC to null, Gen3TypeChart.getTypes(392)) // Ralts
        assertEquals(PokemonType.PSYCHIC to null, Gen3TypeChart.getTypes(394)) // Gardevoir
    }

    @Test
    fun verifiesHoennInternalSpeciesIds() {
        // Swampert (#285): Water/Ground -> only Grass 4x
        val swampert = Gen3TypeChart.getDefenseProfile(285)!!
        assertEquals(listOf(32 to listOf(PokemonType.GRASS)), swampert.weaknessBands.map { it.eighthMultiplier to it.types })

        // Aggron (#384): Steel/Rock
        val aggron = Gen3TypeChart.getDefenseProfile(384)!!
        assertEquals(PokemonType.STEEL, aggron.primaryType)
        assertEquals(PokemonType.ROCK, aggron.secondaryType)
        assertEquals(listOf(PokemonType.FIGHTING, PokemonType.GROUND), aggron.weaknessBands[0].types)

        // Metagross (#400): Steel/Psychic
        assertEquals(PokemonType.STEEL to PokemonType.PSYCHIC, Gen3TypeChart.getTypes(400))

        // Celebi (#251): Psychic/Grass -> 7 weaknesses
        val celebi = Gen3TypeChart.getDefenseProfile(251)!!
        assertEquals(7, celebi.weaknessBands.sumOf { it.types.size })

        // Chimecho (#411): Psychic + Levitate
        val chimecho = Gen3TypeChart.getDefenseProfile(411)!!
        assertEquals(PokemonType.PSYCHIC, chimecho.primaryType)
        assertEquals(DefensiveAbility.LEVITATE, chimecho.appliedAbility)
    }

    @Test
    fun appliesGen3DefensiveAbilitiesBySlot() {
        // Levitate: Gengar (#94), Vibrava (#333), Duskull (#361), NOT Trapinch (#332) or Dusclops (#362)
        for (slot in 0..1) {
            val gengar = Gen3TypeChart.getDefenseProfile(94, slot)!!
            assertEquals(DefensiveAbility.LEVITATE, gengar.appliedAbility)
            val gengarZero = gengar.resistanceBands.first { it.eighthMultiplier == 0 }.types
            assertTrue(PokemonType.GROUND in gengarZero)
        }
        assertNull(Gen3TypeChart.getDefenseProfile(332, 0)!!.appliedAbility)
        assertEquals(DefensiveAbility.LEVITATE, Gen3TypeChart.getDefenseProfile(333, 1)!!.appliedAbility)
        assertEquals(DefensiveAbility.LEVITATE, Gen3TypeChart.getDefenseProfile(361, 0)!!.appliedAbility)
        assertNull(Gen3TypeChart.getDefenseProfile(362, 0)!!.appliedAbility)

        // Wonder Guard: Shedinja (#303) -> 2x only on Fire, Flying, Rock, Ghost, Dark; 0x on all other 12 types
        val shedinja = Gen3TypeChart.getDefenseProfile(303, 0)!!
        assertEquals(DefensiveAbility.WONDER_GUARD, shedinja.appliedAbility)
        assertEquals(
            listOf(PokemonType.FIRE, PokemonType.FLYING, PokemonType.ROCK, PokemonType.GHOST, PokemonType.DARK),
            shedinja.weaknessBands.single().types
        )
        assertEquals(12, shedinja.resistanceBands.single { it.eighthMultiplier == 0 }.types.size)

        // Snorlax (#143): slot 0 = Immunity (no mod), slot 1 = Thick Fat (Fire/Ice 0.5x)
        val snorlax0 = Gen3TypeChart.getDefenseProfile(143, 0)!!
        assertNull(snorlax0.appliedAbility)
        val snorlax1 = Gen3TypeChart.getDefenseProfile(143, 1)!!
        assertEquals(DefensiveAbility.THICK_FAT, snorlax1.appliedAbility)
        assertEquals(
            listOf(PokemonType.FIRE, PokemonType.ICE),
            snorlax1.resistanceBands.first { it.eighthMultiplier == 4 }.types
        )

        // Walrein (#343): Thick Fat halves Ice 0.25x -> 0.125x (1/8x) and Fire 1x -> 0.5x
        val walrein = Gen3TypeChart.getDefenseProfile(343, 0)!!
        assertEquals(DefensiveAbility.THICK_FAT, walrein.appliedAbility)
        val walreinByMult = walrein.allBands.associate { it.eighthMultiplier to it.types }
        assertTrue(PokemonType.FIRE in walreinByMult[4]!!)
        assertEquals(listOf(PokemonType.ICE), walreinByMult[1])

        // Growlithe (#58): slot 0 = Intimidate, slot 1 = Flash Fire
        val growlithe0 = Gen3TypeChart.getDefenseProfile(58, 0)!!
        assertNull(growlithe0.appliedAbility)
        assertTrue(PokemonType.FIRE in growlithe0.resistanceBands.first { it.eighthMultiplier == 4 }.types)
        val growlithe1 = Gen3TypeChart.getDefenseProfile(58, 1)!!
        assertEquals(DefensiveAbility.FLASH_FIRE, growlithe1.appliedAbility)
        assertEquals(listOf(PokemonType.FIRE), growlithe1.resistanceBands.first { it.eighthMultiplier == 0 }.types)

        // Lapras (#131): slot 0 = Water Absorb, slot 1 = Shell Armor
        val lapras0 = Gen3TypeChart.getDefenseProfile(131, 0)!!
        assertEquals(DefensiveAbility.WATER_ABSORB, lapras0.appliedAbility)
        assertEquals(listOf(PokemonType.WATER), lapras0.resistanceBands.first { it.eighthMultiplier == 0 }.types)
        val lapras1 = Gen3TypeChart.getDefenseProfile(131, 1)!!
        assertNull(lapras1.appliedAbility)
        assertTrue(PokemonType.WATER in lapras1.resistanceBands.first { it.eighthMultiplier == 4 }.types)

        // Wooper (#194, Water/Ground): slot 0 = Damp, slot 1 = Water Absorb (both Water and Electric are 0x)
        assertNull(Gen3TypeChart.getDefenseProfile(194, 0)!!.appliedAbility)
        val wooper1 = Gen3TypeChart.getDefenseProfile(194, 1)!!
        assertEquals(DefensiveAbility.WATER_ABSORB, wooper1.appliedAbility)
        assertEquals(
            listOf(PokemonType.WATER, PokemonType.ELECTRIC),
            wooper1.resistanceBands.first { it.eighthMultiplier == 0 }.types
        )

        // Chinchou (#170): slot 0 = Volt Absorb, slot 1 = Illuminate
        val chinchou0 = Gen3TypeChart.getDefenseProfile(170, 0)!!
        assertEquals(DefensiveAbility.VOLT_ABSORB, chinchou0.appliedAbility)
        assertEquals(listOf(PokemonType.ELECTRIC), chinchou0.resistanceBands.first { it.eighthMultiplier == 0 }.types)
        assertNull(Gen3TypeChart.getDefenseProfile(170, 1)!!.appliedAbility)
    }

    @Test
    fun hasUniqueThreeLetterShortCodesForAllTypes() {
        val codes = PokemonType.entries.map { it.shortCode }
        assertEquals(17, codes.size)
        assertEquals(17, codes.toSet().size)
        for (code in codes) {
            assertEquals(3, code.length)
            assertEquals(code.uppercase(), code)
        }
        assertEquals("NOR", PokemonType.NORMAL.shortCode)
        assertEquals("FIR", PokemonType.FIRE.shortCode)
        assertEquals("WAT", PokemonType.WATER.shortCode)
        assertEquals("FIG", PokemonType.FIGHTING.shortCode)
        assertEquals("GRO", PokemonType.GROUND.shortCode)
        assertEquals("GHO", PokemonType.GHOST.shortCode)
        assertEquals("STE", PokemonType.STEEL.shortCode)
    }
}
