package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Gen3EncounterModifiersTest {

    private fun fakeMon(
        speciesId: Int,
        level: Int,
        currentHp: Int = 30,
        abilitySlot: Int = 0,
        natureId: Int = 0,
        isEgg: Boolean = false,
        heldItem: Int = 0
    ): DecodedPokemon {
        val stats = PokemonStats(30, 15, 15, 15, 15, 15)
        return DecodedPokemon(
            personality = abilitySlot.toLong(),
            otId = 0x12345678L,
            tid = 1,
            sid = 2,
            nickname = "MON",
            otName = "PLAYER",
            speciesId = speciesId,
            speciesName = SpeciesTable.getName(speciesId),
            level = level,
            currentHp = currentHp,
            stats = stats,
            ivs = stats,
            evs = PokemonStats(0, 0, 0, 0, 0, 0),
            nature = Gen3Decoder.getNature(natureId),
            hiddenPower = HiddenPower("DARK", 50),
            shinyValue = 100,
            isShiny = false,
            experience = 100L,
            moves = listOf(1, 0, 0, 0),
            pp = listOf(35, 0, 0, 0),
            isEgg = isEgg,
            checksumValid = true,
            abilitySlot = abilitySlot,
            heldItem = heldItem
        )
    }

    private fun partyOf(vararg mons: DecodedPokemon?): List<DecodedPokemon?> =
        List(Gen3Decoder.PARTY_SIZE) { i -> mons.getOrNull(i) }

    @Test
    fun staticAndMagnetPullBoostExactRatesInEmeraldOnly() {
        // Emerald Route 110 (0, 25): 6 Electric slots: Electrike (#337, 20%+10%=30%), Minun (#354, 10%+5%=15%), Plusle (#353, 1%+1%=2%)
        val route110 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 25)!!
        val pikachu = fakeMon(speciesId = 25, level = 15, abilitySlot = 0) // Static

        val emModifiers = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(pikachu), RepelMode.AUTO, 0, 0)
        val emResolved = Gen3EncounterResolver.resolve(route110, EncounterMethod.WALK, emModifiers)!!
        val emByName = emResolved.entries.associateBy { it.speciesName }

        // Static formula: 50% uniform among 6 Electric slots (50/6 = 8.3333% per slot -> +16.6667% per 2 slots) + 50% normal
        assertEquals(50.0 / 3.0 + 15.0, emByName["Electrike"]!!.effectivePercent, 1e-6)
        assertEquals(50.0 / 3.0 + 7.5, emByName["Minun"]!!.effectivePercent, 1e-6)
        assertEquals(50.0 / 3.0 + 1.0, emByName["Plusle"]!!.effectivePercent, 1e-6)
        assertEquals(1, emByName["Electrike"]!!.deltaSign)
        assertEquals(1, emByName["Plusle"]!!.deltaSign)
        assertTrue("STATIC" in emResolved.activeBadges)

        // Same Pikachu in FireRed must NOT activate Static (Emerald-only overworld ability)
        val frModifiers = EncounterModifiers.fromSession(Gen3Version.FIRERED, partyOf(pikachu), RepelMode.AUTO, 0, 0)
        assertNull(frModifiers.leadAbility)
        val frResolved = Gen3EncounterResolver.resolve(route110, EncounterMethod.WALK, frModifiers)!!
        val frByName = frResolved.entries.associateBy { it.speciesName }
        assertEquals(30.0, frByName["Electrike"]!!.effectivePercent, 1e-6)
        assertEquals(15.0, frByName["Minun"]!!.effectivePercent, 1e-6)
        assertEquals(2.0, frByName["Plusle"]!!.effectivePercent, 1e-6)

        // Magnet Pull on Emerald Route 113 (0, 28): Skarmory (#227) in slots 9 and 11 (4% + 1% = 5%)
        val route113 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 28)!!
        val magnemite = fakeMon(speciesId = 81, level = 15) // Magnet Pull
        val magMod = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(magnemite), RepelMode.AUTO, 0, 0)
        val magRes = Gen3EncounterResolver.resolve(route113, EncounterMethod.WALK, magMod)!!.entries.associateBy { it.speciesName }
        // 50% * (2/2) + 50% * 5% = 52.5%
        assertEquals(52.5, magRes["Skarmory"]!!.effectivePercent, 1e-6)
    }

    @Test
    fun repelTrickFiltersLevelsUsesFirstAliveAndHandlesFaintedLeadAbility() {
        // Synthetic table:
        // Slot 0 (weight 50): Zigzagoon (#288) Lv 10..11 -> 25% Lv10, 25% Lv11
        // Slot 1 (weight 50): Ralts (#392) Lv 12..13 -> 25% Lv12, 25% Lv13
        val table = MapEncounterTable(
            mapGroup = 0,
            mapNum = 99,
            mapName = "Test Route",
            slotsByMethod = mapOf(
                EncounterMethod.WALK to listOf(
                    RawEncounterSlot(288, 10, 11, 50),
                    RawEncounterSlot(392, 12, 13, 50)
                )
            )
        )

        // Slot 0 fainted Magnemite (Magnet Pull still active in Emerald), Slot 1 alive Mudkip Lv 11 -> Repel Lv 11!
        val faintedLead = fakeMon(speciesId = 81, level = 5, currentHp = 0)
        val aliveSecond = fakeMon(speciesId = 283, level = 11, currentHp = 30)
        val mods = EncounterModifiers.fromSession(
            version = Gen3Version.EMERALD,
            party = partyOf(faintedLead, aliveSecond),
            repelMode = RepelMode.AUTO,
            repelSteps = 45,
            fluteByte = 0
        )
        assertEquals(OverworldAbility.MAGNET_PULL, mods.leadAbility)
        assertEquals(11, mods.repelLevel)
        assertTrue(mods.isRepelActive)

        val res = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, mods)!!
        assertTrue(res.repelApplied)
        // Surviving mass: 25% (Zigzagoon Lv11) + 50% (Ralts Lv12..13) = 75%
        assertEquals(75.0, res.effectivePassRatePercent, 1e-6)
        assertEquals(0, res.blockedSpeciesCount)
        val byName = res.entries.associateBy { it.speciesName }
        // Zigzagoon surviving range narrows from 10-11 to 11-11, rate = 25/75 = 33.333%
        assertEquals(11, byName["Zigzagoon"]!!.minLevel)
        assertEquals(11, byName["Zigzagoon"]!!.maxLevel)
        assertEquals(100.0 / 3.0, byName["Zigzagoon"]!!.effectivePercent, 1e-6)
        // Ralts rate = 50/75 = 66.666%
        assertEquals(200.0 / 3.0, byName["Ralts"]!!.effectivePercent, 1e-6)

        // Repel Lv 12 blocks Zigzagoon completely -> 100% Ralts, 1 blocked species, 50% pass rate
        val simLv12 = mods.copy(repelLevel = 12, repelMode = RepelMode.PREVIEW)
        val res12 = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, simLv12)!!
        assertEquals(1, res12.entries.size)
        assertEquals("Ralts", res12.entries[0].speciesName)
        assertEquals(100.0, res12.entries[0].effectivePercent, 1e-6)
        assertEquals(1, res12.blockedSpeciesCount)
        assertEquals(50.0, res12.effectivePassRatePercent, 1e-6)
        assertFalse(res12.allBlockedByRepel)
        assertEquals(1, res12.blockedEntries.size)
        assertEquals("Zigzagoon", res12.blockedEntries[0].speciesName)
        assertTrue(res12.blockedEntries[0].blockedByRepel)
        assertEquals(0.0, res12.blockedEntries[0].effectivePercent, 1e-6)
        assertEquals(10, res12.blockedEntries[0].minLevel)
        assertEquals(11, res12.blockedEntries[0].maxLevel)
        assertEquals(11, res12.maxUnlockLevel)

        // Repel Lv 20 blocks everything
        val simLv20 = mods.copy(repelLevel = 20, repelMode = RepelMode.PREVIEW)
        val res20 = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, simLv20)!!
        assertTrue(res20.allBlockedByRepel)
        assertTrue(res20.entries.isEmpty())
        assertEquals(0.0, res20.effectivePassRatePercent, 1e-6)
        assertEquals(listOf("Ralts", "Zigzagoon"), res20.blockedEntries.map { it.speciesName })
        assertTrue(res20.blockedEntries.all { it.blockedByRepel && it.effectivePercent == 0.0 })
        assertEquals(13, res20.maxUnlockLevel)

        // Repel OFF restores base rates
        val offRes = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, mods.copy(repelMode = RepelMode.OFF))!!
        assertFalse(offRes.repelApplied)
        assertEquals(100.0, offRes.effectivePassRatePercent, 1e-6)
        assertTrue(offRes.blockedEntries.isEmpty())
        assertNull(offRes.maxUnlockLevel)
    }

    @Test
    fun pressureCombinesWithRepelTrickAndFishingIgnoresRepel() {
        val table = MapEncounterTable(
            mapGroup = 0,
            mapNum = 100,
            mapName = "Test Pressure Route",
            slotsByMethod = mapOf(
                EncounterMethod.WALK to listOf(
                    RawEncounterSlot(288, 10, 12, 50), // range=3: normal Lv12=1/3, Pressure Lv12=1/2!
                    RawEncounterSlot(392, 10, 10, 50)
                ),
                EncounterMethod.SUPER_ROD to listOf(
                    RawEncounterSlot(129, 10, 15, 100)
                )
            )
        )

        // Absol (#376) has Pressure
        val absol = fakeMon(speciesId = 376, level = 12)
        val mods = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(absol), RepelMode.PREVIEW, 0, 0)
        val res = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, mods)!!
        // Only Zigzagoon Lv12 survives Repel Lv12 -> mass = 0.5 * 0.5 = 0.25 (25% pass rate vs 16.67% without Pressure!)
        assertEquals(25.0, res.effectivePassRatePercent, 1e-6)
        assertEquals(1, res.entries.size)
        assertEquals(100.0, res.entries[0].effectivePercent, 1e-6)
        assertTrue("PRESSURE" in res.activeBadges)

        // Fishing ignores Repel
        val fishRes = Gen3EncounterResolver.resolve(table, EncounterMethod.SUPER_ROD, mods)!!
        assertFalse(fishRes.repelApplicable)
        assertFalse(fishRes.repelApplied)
        assertEquals(100.0, fishRes.effectivePassRatePercent, 1e-6)
        assertEquals(10, fishRes.entries[0].minLevel)
        assertEquals(15, fishRes.entries[0].maxLevel)
    }

    @Test
    fun intimidateCancelsLowLevelAndFlutesPlusBadgesAreAccurate() {
        val table = MapEncounterTable(
            mapGroup = 0,
            mapNum = 101,
            mapName = "Flute & Intimidate Route",
            slotsByMethod = mapOf(
                EncounterMethod.WALK to listOf(
                    RawEncounterSlot(288, 5, 5, 50),  // <= 15 - 5 -> halved by Intimidate
                    RawEncounterSlot(392, 14, 14, 50) // > 10 -> unaffected
                ),
                EncounterMethod.OLD_ROD to listOf(
                    RawEncounterSlot(129, 5, 5, 100)
                )
            )
        )

        // Gyarados (#130) Lv15 has Intimidate + White Flute (0x20 in Emerald) + Cleanse Tag (190)
        val gyarados = fakeMon(speciesId = 130, level = 15, heldItem = EncounterModifiers.ITEM_CLEANSE_TAG)
        val mods = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(gyarados), RepelMode.AUTO, 0, 0x20)
        val res = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, mods)!!
        // Surviving mass: 0.5*0.5 + 0.5*1.0 = 0.75 -> Zigzagoon = 33.33%, Ralts = 66.67%
        assertEquals(75.0, res.effectivePassRatePercent, 1e-6)
        assertEquals(100.0 / 3.0, res.entries.first { it.speciesId == 288 }.effectivePercent, 1e-6)
        assertEquals(200.0 / 3.0, res.entries.first { it.speciesId == 392 }.effectivePercent, 1e-6)
        // White Flute (1.5) * Cleanse Tag (2/3) = 1.0
        assertEquals(1.0, res.encounterRateMultiplier, 1e-6)
        assertEquals(listOf("INTIMIDATE", "WHITE FLUTE"), res.activeBadges)

        // FireRed Black Flute (0x10) + Staryu Illuminate (#120, universal ability) -> 0.5 * 2.0 = 1.0; without flute = 2.0
        assertEquals(FluteState.BLACK_FLUTE, FluteState.fromSnapshot(0x10, Gen3Version.FIRERED))
        assertEquals(FluteState.WHITE_FLUTE, FluteState.fromSnapshot(0x08, Gen3Version.LEAFGREEN))
        val staryu = fakeMon(speciesId = 120, level = 15)
        val frMods = EncounterModifiers.fromSession(Gen3Version.FIRERED, partyOf(staryu), RepelMode.AUTO, 0, 0)
        val frRes = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, frMods)!!
        assertEquals(2.0, frRes.encounterRateMultiplier, 1e-6)
        assertEquals(listOf("ENC 2\u00D7"), frRes.activeBadges)

        // Synchronize Ralts (#392) Modest (natureId = 15) badge
        val ralts = fakeMon(speciesId = 392, level = 10, natureId = 15)
        val syncMods = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(ralts), RepelMode.AUTO, 0, 0)
        val syncRes = Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, syncMods)!!
        assertEquals(listOf("SYNC: MODEST"), syncRes.activeBadges)

        // Octillery (#224) Suction Cups shows BITE ↑ only on fishing
        val octillery = fakeMon(speciesId = 224, level = 20)
        val octMods = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(octillery), RepelMode.AUTO, 0, 0)
        assertTrue(Gen3EncounterResolver.resolve(table, EncounterMethod.WALK, octMods)!!.activeBadges.isEmpty())
        assertEquals(listOf("BITE \u2191"), Gen3EncounterResolver.resolve(table, EncounterMethod.OLD_ROD, octMods)!!.activeBadges)
    }

    @Test
    fun formattingHelpersAndSandVeilSwarmScoping() {
        assertEquals("1.5\u00D7", HudFormatting.formatRateMultiplier(1.5))
        assertEquals("0.67\u00D7", HudFormatting.formatRateMultiplier(0.67))
        assertEquals("2\u00D7", HudFormatting.formatRateMultiplier(2.0))
        assertEquals("0.5\u00D7", HudFormatting.formatRateMultiplier(0.5))
        assertEquals("12.5%", HudFormatting.formatPercent(12.5))
        assertEquals("20%", HudFormatting.formatPercent(20.0))

        // Sandshrew (#27) has Sand Veil: 0.5x + badge ONLY on Route 111 (0, 26) in Emerald
        val sandshrew = fakeMon(speciesId = 27, level = 20)
        val sandMods = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(sandshrew), RepelMode.AUTO, 0, 0)
        val route111 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 26)!!
        val res111 = Gen3EncounterResolver.resolve(route111, EncounterMethod.WALK, sandMods)!!
        assertEquals(0.5, res111.encounterRateMultiplier, 1e-6)
        assertTrue("SAND VEIL" in res111.activeBadges)
        assertEquals("Sand Veil", res111.modifierSummary)

        val route101 = Gen3EncounterDatabase.getMap(Gen3Version.EMERALD, 0, 16)!!
        val res101 = Gen3EncounterResolver.resolve(route101, EncounterMethod.WALK, sandMods)!!
        assertEquals(1.0, res101.encounterRateMultiplier, 1e-6)
        assertFalse("SAND VEIL" in res101.activeBadges)
        assertNull(res101.modifierSummary)

        // Beedrill (#15) has Swarm ability: badge only on WALK, not OLD_ROD
        val beedrill = fakeMon(speciesId = 15, level = 20)
        val swarmMods = EncounterModifiers.fromSession(Gen3Version.EMERALD, partyOf(beedrill), RepelMode.AUTO, 0, 0)
        val mixedTable = MapEncounterTable(
            mapGroup = 0,
            mapNum = 102,
            mapName = "Swarm Ability Test",
            slotsByMethod = mapOf(
                EncounterMethod.WALK to listOf(RawEncounterSlot(288, 5, 5, 100)),
                EncounterMethod.OLD_ROD to listOf(RawEncounterSlot(129, 5, 5, 100))
            )
        )
        assertTrue("SWARM" in Gen3EncounterResolver.resolve(mixedTable, EncounterMethod.WALK, swarmMods)!!.activeBadges)
        assertFalse("SWARM" in Gen3EncounterResolver.resolve(mixedTable, EncounterMethod.OLD_ROD, swarmMods)!!.activeBadges)
    }
}
