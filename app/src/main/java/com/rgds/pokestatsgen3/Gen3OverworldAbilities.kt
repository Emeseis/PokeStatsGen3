package com.rgds.pokestatsgen3

enum class OverworldAbility(
    val displayName: String,
    val shortBadge: String,
    val emeraldOnly: Boolean
) {
    STATIC("Static", "STATIC", true),
    MAGNET_PULL("Magnet Pull", "MAGNET PULL", true),
    HUSTLE("Hustle", "HUSTLE", true),
    PRESSURE("Pressure", "PRESSURE", true),
    VITAL_SPIRIT("Vital Spirit", "VITAL SPIRIT", true),
    INTIMIDATE("Intimidate", "INTIMIDATE", true),
    KEEN_EYE("Keen Eye", "KEEN EYE", true),
    SYNCHRONIZE("Synchronize", "SYNC", true),
    CUTE_CHARM("Cute Charm", "CUTE CHARM", true),
    COMPOUND_EYES("Compound Eyes", "COMP.EYES", true),
    STICKY_HOLD("Sticky Hold", "BITE \u2191", true),
    SUCTION_CUPS("Suction Cups", "BITE \u2191", true),
    SWARM("Swarm", "SWARM", true),
    SAND_VEIL("Sand Veil", "SAND VEIL", true),
    ILLUMINATE("Illuminate", "ENC 2\u00D7", false),
    ARENA_TRAP("Arena Trap", "ENC 2\u00D7", false),
    STENCH("Stench", "ENC 0.5\u00D7", false),
    WHITE_SMOKE("White Smoke", "ENC 0.5\u00D7", false)
}

enum class FluteState(val badge: String, val rateMultiplier: Double) {
    NONE("", 1.0),
    WHITE_FLUTE("WHITE FLUTE", 1.5),
    BLACK_FLUTE("BLACK FLUTE", 0.5);

    companion object {
        fun fromSnapshot(fluteByte: Int, version: Gen3Version): FluteState {
            val (whiteMask, blackMask) = when (version) {
                Gen3Version.EMERALD, Gen3Version.RUBY, Gen3Version.SAPPHIRE -> 0x20 to 0x40
                Gen3Version.FIRERED, Gen3Version.LEAFGREEN -> 0x08 to 0x10
                Gen3Version.UNKNOWN -> return NONE
            }
            return when {
                (fluteByte and whiteMask) != 0 -> WHITE_FLUTE
                (fluteByte and blackMask) != 0 -> BLACK_FLUTE
                else -> NONE
            }
        }
    }
}

enum class RepelMode(val label: String) {
    AUTO("AUTO"),
    PREVIEW("PREV"),
    OFF("OFF");

    fun next(): RepelMode = when (this) {
        AUTO -> PREVIEW
        PREVIEW -> OFF
        OFF -> AUTO
    }
}

/**
 * Gen 3 species -> (abilitySlot 0, abilitySlot 1) mapping for overworld encounter abilities.
 * Matches pret pokeemerald/src/data/pokemon/species_info.h (single-ability species repeat slot 0).
 */
object Gen3OverworldAbilities {
    private val ABILITIES: Map<Int, Pair<OverworldAbility?, OverworldAbility?>> = mapOf(
        12 to (OverworldAbility.COMPOUND_EYES to OverworldAbility.COMPOUND_EYES),
        15 to (OverworldAbility.SWARM to OverworldAbility.SWARM),
        16 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        17 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        18 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        21 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        22 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        23 to (OverworldAbility.INTIMIDATE to null),
        24 to (OverworldAbility.INTIMIDATE to null),
        25 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        26 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        27 to (OverworldAbility.SAND_VEIL to OverworldAbility.SAND_VEIL),
        28 to (OverworldAbility.SAND_VEIL to OverworldAbility.SAND_VEIL),
        35 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        36 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        39 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        40 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        48 to (OverworldAbility.COMPOUND_EYES to OverworldAbility.COMPOUND_EYES),
        50 to (OverworldAbility.SAND_VEIL to OverworldAbility.ARENA_TRAP),
        51 to (OverworldAbility.SAND_VEIL to OverworldAbility.ARENA_TRAP),
        56 to (OverworldAbility.VITAL_SPIRIT to OverworldAbility.VITAL_SPIRIT),
        57 to (OverworldAbility.VITAL_SPIRIT to OverworldAbility.VITAL_SPIRIT),
        58 to (OverworldAbility.INTIMIDATE to null),
        59 to (OverworldAbility.INTIMIDATE to null),
        63 to (OverworldAbility.SYNCHRONIZE to null),
        64 to (OverworldAbility.SYNCHRONIZE to null),
        65 to (OverworldAbility.SYNCHRONIZE to null),
        81 to (OverworldAbility.MAGNET_PULL to null),
        82 to (OverworldAbility.MAGNET_PULL to null),
        83 to (OverworldAbility.KEEN_EYE to null),
        88 to (OverworldAbility.STENCH to OverworldAbility.STICKY_HOLD),
        89 to (OverworldAbility.STENCH to OverworldAbility.STICKY_HOLD),
        100 to (null to OverworldAbility.STATIC),
        101 to (null to OverworldAbility.STATIC),
        107 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        120 to (OverworldAbility.ILLUMINATE to null),
        121 to (OverworldAbility.ILLUMINATE to null),
        123 to (OverworldAbility.SWARM to OverworldAbility.SWARM),
        125 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        128 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        130 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        142 to (null to OverworldAbility.PRESSURE),
        144 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        145 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        146 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        150 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        151 to (OverworldAbility.SYNCHRONIZE to OverworldAbility.SYNCHRONIZE),
        161 to (null to OverworldAbility.KEEN_EYE),
        162 to (null to OverworldAbility.KEEN_EYE),
        163 to (null to OverworldAbility.KEEN_EYE),
        164 to (null to OverworldAbility.KEEN_EYE),
        165 to (OverworldAbility.SWARM to null),
        166 to (OverworldAbility.SWARM to null),
        167 to (OverworldAbility.SWARM to null),
        168 to (OverworldAbility.SWARM to null),
        170 to (null to OverworldAbility.ILLUMINATE),
        171 to (null to OverworldAbility.ILLUMINATE),
        172 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        173 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        174 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        175 to (OverworldAbility.HUSTLE to null),
        176 to (OverworldAbility.HUSTLE to null),
        177 to (OverworldAbility.SYNCHRONIZE to null),
        178 to (OverworldAbility.SYNCHRONIZE to null),
        179 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        180 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        181 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        193 to (null to OverworldAbility.COMPOUND_EYES),
        196 to (OverworldAbility.SYNCHRONIZE to OverworldAbility.SYNCHRONIZE),
        197 to (OverworldAbility.SYNCHRONIZE to OverworldAbility.SYNCHRONIZE),
        207 to (null to OverworldAbility.SAND_VEIL),
        209 to (OverworldAbility.INTIMIDATE to null),
        210 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        212 to (OverworldAbility.SWARM to OverworldAbility.SWARM),
        214 to (OverworldAbility.SWARM to null),
        215 to (null to OverworldAbility.KEEN_EYE),
        222 to (OverworldAbility.HUSTLE to null),
        223 to (OverworldAbility.HUSTLE to OverworldAbility.HUSTLE),
        224 to (OverworldAbility.SUCTION_CUPS to OverworldAbility.SUCTION_CUPS),
        225 to (OverworldAbility.VITAL_SPIRIT to OverworldAbility.HUSTLE),
        227 to (OverworldAbility.KEEN_EYE to null),
        234 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        237 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        239 to (OverworldAbility.STATIC to OverworldAbility.STATIC),
        243 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        244 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        245 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        249 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        250 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        287 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        292 to (OverworldAbility.SWARM to OverworldAbility.SWARM),
        301 to (OverworldAbility.COMPOUND_EYES to OverworldAbility.COMPOUND_EYES),
        309 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        310 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        312 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        315 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        316 to (OverworldAbility.CUTE_CHARM to OverworldAbility.CUTE_CHARM),
        320 to (null to OverworldAbility.MAGNET_PULL),
        321 to (OverworldAbility.WHITE_SMOKE to OverworldAbility.WHITE_SMOKE),
        322 to (OverworldAbility.KEEN_EYE to OverworldAbility.KEEN_EYE),
        332 to (null to OverworldAbility.ARENA_TRAP),
        337 to (OverworldAbility.STATIC to null),
        338 to (OverworldAbility.STATIC to null),
        344 to (OverworldAbility.SAND_VEIL to OverworldAbility.SAND_VEIL),
        345 to (OverworldAbility.SAND_VEIL to OverworldAbility.SAND_VEIL),
        355 to (null to OverworldAbility.INTIMIDATE),
        362 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        365 to (OverworldAbility.VITAL_SPIRIT to OverworldAbility.VITAL_SPIRIT),
        367 to (null to OverworldAbility.STICKY_HOLD),
        368 to (null to OverworldAbility.STICKY_HOLD),
        376 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE),
        386 to (OverworldAbility.ILLUMINATE to OverworldAbility.SWARM),
        388 to (OverworldAbility.SUCTION_CUPS to OverworldAbility.SUCTION_CUPS),
        389 to (OverworldAbility.SUCTION_CUPS to OverworldAbility.SUCTION_CUPS),
        392 to (OverworldAbility.SYNCHRONIZE to null),
        393 to (OverworldAbility.SYNCHRONIZE to null),
        394 to (OverworldAbility.SYNCHRONIZE to null),
        397 to (OverworldAbility.INTIMIDATE to OverworldAbility.INTIMIDATE),
        410 to (OverworldAbility.PRESSURE to OverworldAbility.PRESSURE)
    )

    fun getAbility(speciesId: Int, abilitySlot: Int = 0): OverworldAbility? {
        val pair = ABILITIES[speciesId] ?: return null
        return if ((abilitySlot and 1) == 1) pair.second else pair.first
    }

    fun getActiveAbility(lead: DecodedPokemon?, version: Gen3Version): OverworldAbility? {
        if (lead == null || lead.isEgg) return null
        val ability = getAbility(lead.speciesId, lead.abilitySlot) ?: return null
        if (ability.emeraldOnly && version != Gen3Version.EMERALD) return null
        return ability
    }
}
