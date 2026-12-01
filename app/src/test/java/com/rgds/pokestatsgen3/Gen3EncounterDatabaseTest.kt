package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Gen3EncounterDatabaseTest {

    @Test
    fun allFiveVanillaVersionsLoadWithValidSpeciesAndHundredPercentWeights() {
        val versions = listOf(
            Gen3Version.EMERALD,
            Gen3Version.RUBY,
            Gen3Version.SAPPHIRE,
            Gen3Version.FIRERED,
            Gen3Version.LEAFGREEN
        )
        for (version in versions) {
            val maps = Gen3EncounterDatabase.getVersionMaps(version)
            assertNotNull("Missing encounter map for $version", maps)
            assertTrue("Expected >350 maps for $version, got ${maps!!.size}", maps.size > 350)

            var encounterMapCount = 0
            for (table in maps.values) {
                assertTrue("Empty mapName in $version", table.mapName.isNotBlank())
                if (table.hasEncounters) encounterMapCount++

                for (method in table.availableMethods) {
                    val slots = table.slotsByMethod[method].orEmpty()
                    assertTrue("Empty slots for ${table.mapName} $method", slots.isNotEmpty())
                    val totalWeight = slots.sumOf { it.weight }
                    assertEquals("Weight sum must be 100 for $version ${table.mapName} $method", 100, totalWeight)

                    for (slot in slots) {
                        assertTrue(
                            "Invalid species ${slot.speciesId} in $version ${table.mapName}",
                            SpeciesTable.isValidSpecies(slot.speciesId)
                        )
                        assertNotNull(
                            "Missing types for ${slot.speciesId}",
                            Gen3TypeChart.getTypes(slot.speciesId)
                        )
                        assertTrue(slot.minLevel in 1..100)
                        assertTrue(slot.maxLevel in slot.minLevel..100)
                    }

                    val resolved = Gen3EncounterResolver.resolve(table, method)!!
                    val pctSum = resolved.entries.sumOf { it.effectivePercent }
                    assertTrue("Resolved sum $pctSum != 100 for $version ${table.mapName} $method", abs(pctSum - 100.0) < 1e-6)
                }
            }
            assertTrue("Expected >90 encounter maps for $version, got $encounterMapCount", encounterMapCount > 90)
        }
    }

    @Test
    fun spotChecksIconicHoennAndKantoMapsAndExclusives() {
        // Emerald Route 101 (group 0, num 16): Wurmple 45%, Poochyena 45%, Zigzagoon 10%
        val em101 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 16)
        assertNotNull(em101)
        assertEquals("Route 101", em101!!.mapName)
        val res101 = Gen3EncounterResolver.resolve(em101, EncounterMethod.WALK)!!
        assertEquals(3, res101.entries.size)
        val bySpecies101 = res101.entries.associateBy { it.speciesName }
        assertEquals(45.0, bySpecies101["Wurmple"]!!.effectivePercent, 1e-6)
        assertEquals(45.0, bySpecies101["Poochyena"]!!.effectivePercent, 1e-6)
        assertEquals(10.0, bySpecies101["Zigzagoon"]!!.effectivePercent, 1e-6)

        // Emerald Route 119 (group 0, num 34): has Feebas special note & 5 methods
        val em119 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 34)
        assertNotNull(em119)
        assertEquals("Route 119", em119!!.mapName)
        assertTrue(em119.specialNote?.contains("Feebas") == true)
        assertEquals(
            listOf(
                EncounterMethod.WALK,
                EncounterMethod.SURF,
                EncounterMethod.OLD_ROD,
                EncounterMethod.GOOD_ROD,
                EncounterMethod.SUPER_ROD
            ),
            em119.availableMethods
        )

        // Ruby vs Sapphire Granite Cave B1F exclusives (Mawile #355 in Ruby vs Sableye #322 in Sapphire)
        val rubyMaps = Gen3EncounterDatabase.getVersionMaps(Gen3Version.RUBY)!!.values
        val sapphireMaps = Gen3EncounterDatabase.getVersionMaps(Gen3Version.SAPPHIRE)!!.values
        val rubyGranite = rubyMaps.first { it.mapName == "Granite Cave B1F" }
        val sapphireGranite = sapphireMaps.first { it.mapName == "Granite Cave B1F" }
        val rubyGraniteWalk = Gen3EncounterResolver.resolve(rubyGranite, EncounterMethod.WALK)!!.entries.map { it.speciesName }
        val sapphireGraniteWalk = Gen3EncounterResolver.resolve(sapphireGranite, EncounterMethod.WALK)!!.entries.map { it.speciesName }
        assertTrue("Mawile" in rubyGraniteWalk)
        assertFalse("Sableye" in rubyGraniteWalk)
        assertTrue("Sableye" in sapphireGraniteWalk)
        assertFalse("Mawile" in sapphireGraniteWalk)

        // FireRed vs LeafGreen Route 24 / Viridian Forest / Route 1
        val frMaps = Gen3EncounterDatabase.getVersionMaps(Gen3Version.FIRERED)!!.values
        val lgMaps = Gen3EncounterDatabase.getVersionMaps(Gen3Version.LEAFGREEN)!!.values
        val frRoute1 = frMaps.first { it.mapName == "Route 1" }
        val frRes1 = Gen3EncounterResolver.resolve(frRoute1, EncounterMethod.WALK)!!.entries.associateBy { it.speciesName }
        assertEquals(50.0, frRes1["Pidgey"]!!.effectivePercent, 1e-6)
        assertEquals(50.0, frRes1["Rattata"]!!.effectivePercent, 1e-6)

        val frRoute24 = frMaps.first { it.mapName == "Route 24" }
        val lgRoute24 = lgMaps.first { it.mapName == "Route 24" }
        val frNames24 = Gen3EncounterResolver.resolve(frRoute24, EncounterMethod.WALK)!!.entries.map { it.speciesName }
        val lgNames24 = Gen3EncounterResolver.resolve(lgRoute24, EncounterMethod.WALK)!!.entries.map { it.speciesName }
        assertTrue("Oddish" in frNames24)
        assertTrue("Bellsprout" in lgNames24)

        // Unknown version returns null cleanly
        assertNull(Gen3EncounterDatabase.getMap(Gen3Version.UNKNOWN, 0, 16))
    }

    @Test
    fun formatsPokemonAccentsInMapNamesCleanly() {
        val oldaleCenter = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 2, 2)
        assertNotNull(oldaleCenter)
        assertEquals("Oldale Town Pokémon Center 1F", oldaleCenter!!.mapName)

        for (version in listOf(
            Gen3Version.EMERALD,
            Gen3Version.RUBY,
            Gen3Version.SAPPHIRE,
            Gen3Version.FIRERED,
            Gen3Version.LEAFGREEN
        )) {
            val maps = Gen3EncounterDatabase.getVersionMaps(version)!!.values
            assertFalse(
                "Broken 'Pok ' found in $version map names",
                maps.any { it.mapName.contains("Pok ") }
            )
        }
    }
}
