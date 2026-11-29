package com.rgds.pokestatsgen3

enum class PokemonType(val displayName: String, val shortCode: String) {
    NORMAL("Normal", "NOR"),
    FIRE("Fire", "FIR"),
    WATER("Water", "WAT"),
    ELECTRIC("Electric", "ELE"),
    GRASS("Grass", "GRA"),
    ICE("Ice", "ICE"),
    FIGHTING("Fighting", "FIG"),
    POISON("Poison", "POI"),
    GROUND("Ground", "GRO"),
    FLYING("Flying", "FLY"),
    PSYCHIC("Psychic", "PSY"),
    BUG("Bug", "BUG"),
    ROCK("Rock", "ROC"),
    GHOST("Ghost", "GHO"),
    DRAGON("Dragon", "DRA"),
    DARK("Dark", "DAR"),
    STEEL("Steel", "STE")
}

enum class DefensiveAbility(val displayName: String) {
    LEVITATE("Levitate"),
    WONDER_GUARD("Wonder Guard"),
    FLASH_FIRE("Flash Fire"),
    WATER_ABSORB("Water Absorb"),
    VOLT_ABSORB("Volt Absorb"),
    THICK_FAT("Thick Fat")
}

data class DefenseBand(
    val eighthMultiplier: Int,
    val label: String,
    val types: List<PokemonType>
)

data class TypeDefenseProfile(
    val primaryType: PokemonType,
    val secondaryType: PokemonType?,
    val appliedAbility: DefensiveAbility?,
    val weaknessBands: List<DefenseBand>,
    val resistanceBands: List<DefenseBand>
) {
    val allBands: List<DefenseBand>
        get() = weaknessBands + resistanceBands
}

/**
 * Gen 3 type effectiveness chart, species type table (386 valid species using Gen 3 internal IDs),
 * and Gen 3 defensive ability modifiers.
 */
object Gen3TypeChart {
    private val WEAKNESS_BAND_ORDER = listOf(32, 16)
    private val RESISTANCE_BAND_ORDER = listOf(4, 2, 1, 0)

    // Half-multipliers [atk][def]: 0 = 0x, 1 = 0.5x, 2 = 1x, 4 = 2x (Gen 2-5 rules: Steel resists Ghost & Dark).
    private val ATTACK_VS_DEFENSE: Array<IntArray> = arrayOf(
        //              NOR FIR WAT ELE GRA ICE FIG POI GRO FLY PSY BUG ROC GHO DRA DAR STE
        /* NORMAL   */ intArrayOf(2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  1,  0,  2,  2,  1),
        /* FIRE     */ intArrayOf(2,  1,  1,  2,  4,  4,  2,  2,  2,  2,  2,  4,  1,  2,  1,  2,  4),
        /* WATER    */ intArrayOf(2,  4,  1,  2,  1,  2,  2,  2,  4,  2,  2,  2,  4,  2,  1,  2,  2),
        /* ELECTRIC */ intArrayOf(2,  2,  4,  1,  1,  2,  2,  2,  0,  4,  2,  2,  2,  2,  1,  2,  2),
        /* GRASS    */ intArrayOf(2,  1,  4,  2,  1,  2,  2,  1,  4,  1,  2,  1,  4,  2,  1,  2,  1),
        /* ICE      */ intArrayOf(2,  1,  1,  2,  4,  1,  2,  2,  4,  4,  2,  2,  2,  2,  4,  2,  1),
        /* FIGHTING */ intArrayOf(4,  2,  2,  2,  2,  4,  2,  1,  2,  1,  1,  1,  4,  0,  2,  4,  4),
        /* POISON   */ intArrayOf(2,  2,  2,  2,  4,  2,  2,  1,  1,  2,  2,  2,  1,  1,  2,  2,  0),
        /* GROUND   */ intArrayOf(2,  4,  2,  4,  1,  2,  2,  4,  2,  0,  2,  1,  4,  2,  2,  2,  4),
        /* FLYING   */ intArrayOf(2,  2,  2,  1,  4,  2,  4,  2,  2,  2,  2,  4,  1,  2,  2,  2,  1),
        /* PSYCHIC  */ intArrayOf(2,  2,  2,  2,  2,  2,  4,  4,  2,  2,  1,  2,  2,  2,  2,  0,  1),
        /* BUG      */ intArrayOf(2,  1,  2,  2,  4,  2,  1,  1,  2,  1,  4,  2,  2,  1,  2,  4,  1),
        /* ROCK     */ intArrayOf(2,  4,  2,  2,  2,  4,  1,  2,  1,  4,  2,  4,  2,  2,  2,  2,  1),
        /* GHOST    */ intArrayOf(0,  2,  2,  2,  2,  2,  2,  2,  2,  2,  4,  2,  2,  4,  2,  1,  1),
        /* DRAGON   */ intArrayOf(2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  2,  4,  2,  1),
        /* DARK     */ intArrayOf(2,  2,  2,  2,  2,  2,  1,  2,  2,  2,  4,  2,  2,  4,  2,  1,  1),
        /* STEEL    */ intArrayOf(2,  1,  1,  1,  2,  4,  2,  2,  2,  2,  2,  2,  4,  2,  2,  2,  1)
    )

    private fun t(type: PokemonType): Pair<PokemonType, PokemonType?> = type to null
    private fun t(primary: PokemonType, secondary: PokemonType): Pair<PokemonType, PokemonType?> =
        primary to secondary

    private val SPECIES_TYPES: Map<Int, Pair<PokemonType, PokemonType?>> = mapOf(
        // Kanto (#1..#151)
        1 to t(PokemonType.GRASS, PokemonType.POISON),
        2 to t(PokemonType.GRASS, PokemonType.POISON),
        3 to t(PokemonType.GRASS, PokemonType.POISON),
        4 to t(PokemonType.FIRE),
        5 to t(PokemonType.FIRE),
        6 to t(PokemonType.FIRE, PokemonType.FLYING),
        7 to t(PokemonType.WATER),
        8 to t(PokemonType.WATER),
        9 to t(PokemonType.WATER),
        10 to t(PokemonType.BUG),
        11 to t(PokemonType.BUG),
        12 to t(PokemonType.BUG, PokemonType.FLYING),
        13 to t(PokemonType.BUG, PokemonType.POISON),
        14 to t(PokemonType.BUG, PokemonType.POISON),
        15 to t(PokemonType.BUG, PokemonType.POISON),
        16 to t(PokemonType.NORMAL, PokemonType.FLYING),
        17 to t(PokemonType.NORMAL, PokemonType.FLYING),
        18 to t(PokemonType.NORMAL, PokemonType.FLYING),
        19 to t(PokemonType.NORMAL),
        20 to t(PokemonType.NORMAL),
        21 to t(PokemonType.NORMAL, PokemonType.FLYING),
        22 to t(PokemonType.NORMAL, PokemonType.FLYING),
        23 to t(PokemonType.POISON),
        24 to t(PokemonType.POISON),
        25 to t(PokemonType.ELECTRIC),
        26 to t(PokemonType.ELECTRIC),
        27 to t(PokemonType.GROUND),
        28 to t(PokemonType.GROUND),
        29 to t(PokemonType.POISON),
        30 to t(PokemonType.POISON),
        31 to t(PokemonType.POISON, PokemonType.GROUND),
        32 to t(PokemonType.POISON),
        33 to t(PokemonType.POISON),
        34 to t(PokemonType.POISON, PokemonType.GROUND),
        35 to t(PokemonType.NORMAL),
        36 to t(PokemonType.NORMAL),
        37 to t(PokemonType.FIRE),
        38 to t(PokemonType.FIRE),
        39 to t(PokemonType.NORMAL),
        40 to t(PokemonType.NORMAL),
        41 to t(PokemonType.POISON, PokemonType.FLYING),
        42 to t(PokemonType.POISON, PokemonType.FLYING),
        43 to t(PokemonType.GRASS, PokemonType.POISON),
        44 to t(PokemonType.GRASS, PokemonType.POISON),
        45 to t(PokemonType.GRASS, PokemonType.POISON),
        46 to t(PokemonType.BUG, PokemonType.GRASS),
        47 to t(PokemonType.BUG, PokemonType.GRASS),
        48 to t(PokemonType.BUG, PokemonType.POISON),
        49 to t(PokemonType.BUG, PokemonType.POISON),
        50 to t(PokemonType.GROUND),
        51 to t(PokemonType.GROUND),
        52 to t(PokemonType.NORMAL),
        53 to t(PokemonType.NORMAL),
        54 to t(PokemonType.WATER),
        55 to t(PokemonType.WATER),
        56 to t(PokemonType.FIGHTING),
        57 to t(PokemonType.FIGHTING),
        58 to t(PokemonType.FIRE),
        59 to t(PokemonType.FIRE),
        60 to t(PokemonType.WATER),
        61 to t(PokemonType.WATER),
        62 to t(PokemonType.WATER, PokemonType.FIGHTING),
        63 to t(PokemonType.PSYCHIC),
        64 to t(PokemonType.PSYCHIC),
        65 to t(PokemonType.PSYCHIC),
        66 to t(PokemonType.FIGHTING),
        67 to t(PokemonType.FIGHTING),
        68 to t(PokemonType.FIGHTING),
        69 to t(PokemonType.GRASS, PokemonType.POISON),
        70 to t(PokemonType.GRASS, PokemonType.POISON),
        71 to t(PokemonType.GRASS, PokemonType.POISON),
        72 to t(PokemonType.WATER, PokemonType.POISON),
        73 to t(PokemonType.WATER, PokemonType.POISON),
        74 to t(PokemonType.ROCK, PokemonType.GROUND),
        75 to t(PokemonType.ROCK, PokemonType.GROUND),
        76 to t(PokemonType.ROCK, PokemonType.GROUND),
        77 to t(PokemonType.FIRE),
        78 to t(PokemonType.FIRE),
        79 to t(PokemonType.WATER, PokemonType.PSYCHIC),
        80 to t(PokemonType.WATER, PokemonType.PSYCHIC),
        81 to t(PokemonType.ELECTRIC, PokemonType.STEEL),
        82 to t(PokemonType.ELECTRIC, PokemonType.STEEL),
        83 to t(PokemonType.NORMAL, PokemonType.FLYING),
        84 to t(PokemonType.NORMAL, PokemonType.FLYING),
        85 to t(PokemonType.NORMAL, PokemonType.FLYING),
        86 to t(PokemonType.WATER),
        87 to t(PokemonType.WATER, PokemonType.ICE),
        88 to t(PokemonType.POISON),
        89 to t(PokemonType.POISON),
        90 to t(PokemonType.WATER),
        91 to t(PokemonType.WATER, PokemonType.ICE),
        92 to t(PokemonType.GHOST, PokemonType.POISON),
        93 to t(PokemonType.GHOST, PokemonType.POISON),
        94 to t(PokemonType.GHOST, PokemonType.POISON),
        95 to t(PokemonType.ROCK, PokemonType.GROUND),
        96 to t(PokemonType.PSYCHIC),
        97 to t(PokemonType.PSYCHIC),
        98 to t(PokemonType.WATER),
        99 to t(PokemonType.WATER),
        100 to t(PokemonType.ELECTRIC),
        101 to t(PokemonType.ELECTRIC),
        102 to t(PokemonType.GRASS, PokemonType.PSYCHIC),
        103 to t(PokemonType.GRASS, PokemonType.PSYCHIC),
        104 to t(PokemonType.GROUND),
        105 to t(PokemonType.GROUND),
        106 to t(PokemonType.FIGHTING),
        107 to t(PokemonType.FIGHTING),
        108 to t(PokemonType.NORMAL),
        109 to t(PokemonType.POISON),
        110 to t(PokemonType.POISON),
        111 to t(PokemonType.GROUND, PokemonType.ROCK),
        112 to t(PokemonType.GROUND, PokemonType.ROCK),
        113 to t(PokemonType.NORMAL),
        114 to t(PokemonType.GRASS),
        115 to t(PokemonType.NORMAL),
        116 to t(PokemonType.WATER),
        117 to t(PokemonType.WATER),
        118 to t(PokemonType.WATER),
        119 to t(PokemonType.WATER),
        120 to t(PokemonType.WATER),
        121 to t(PokemonType.WATER, PokemonType.PSYCHIC),
        122 to t(PokemonType.PSYCHIC),
        123 to t(PokemonType.BUG, PokemonType.FLYING),
        124 to t(PokemonType.ICE, PokemonType.PSYCHIC),
        125 to t(PokemonType.ELECTRIC),
        126 to t(PokemonType.FIRE),
        127 to t(PokemonType.BUG),
        128 to t(PokemonType.NORMAL),
        129 to t(PokemonType.WATER),
        130 to t(PokemonType.WATER, PokemonType.FLYING),
        131 to t(PokemonType.WATER, PokemonType.ICE),
        132 to t(PokemonType.NORMAL),
        133 to t(PokemonType.NORMAL),
        134 to t(PokemonType.WATER),
        135 to t(PokemonType.ELECTRIC),
        136 to t(PokemonType.FIRE),
        137 to t(PokemonType.NORMAL),
        138 to t(PokemonType.ROCK, PokemonType.WATER),
        139 to t(PokemonType.ROCK, PokemonType.WATER),
        140 to t(PokemonType.ROCK, PokemonType.WATER),
        141 to t(PokemonType.ROCK, PokemonType.WATER),
        142 to t(PokemonType.ROCK, PokemonType.FLYING),
        143 to t(PokemonType.NORMAL),
        144 to t(PokemonType.ICE, PokemonType.FLYING),
        145 to t(PokemonType.ELECTRIC, PokemonType.FLYING),
        146 to t(PokemonType.FIRE, PokemonType.FLYING),
        147 to t(PokemonType.DRAGON),
        148 to t(PokemonType.DRAGON),
        149 to t(PokemonType.DRAGON, PokemonType.FLYING),
        150 to t(PokemonType.PSYCHIC),
        151 to t(PokemonType.PSYCHIC),

        // Johto (#152..#251)
        152 to t(PokemonType.GRASS),
        153 to t(PokemonType.GRASS),
        154 to t(PokemonType.GRASS),
        155 to t(PokemonType.FIRE),
        156 to t(PokemonType.FIRE),
        157 to t(PokemonType.FIRE),
        158 to t(PokemonType.WATER),
        159 to t(PokemonType.WATER),
        160 to t(PokemonType.WATER),
        161 to t(PokemonType.NORMAL),
        162 to t(PokemonType.NORMAL),
        163 to t(PokemonType.NORMAL, PokemonType.FLYING),
        164 to t(PokemonType.NORMAL, PokemonType.FLYING),
        165 to t(PokemonType.BUG, PokemonType.FLYING),
        166 to t(PokemonType.BUG, PokemonType.FLYING),
        167 to t(PokemonType.BUG, PokemonType.POISON),
        168 to t(PokemonType.BUG, PokemonType.POISON),
        169 to t(PokemonType.POISON, PokemonType.FLYING),
        170 to t(PokemonType.WATER, PokemonType.ELECTRIC),
        171 to t(PokemonType.WATER, PokemonType.ELECTRIC),
        172 to t(PokemonType.ELECTRIC),
        173 to t(PokemonType.NORMAL),
        174 to t(PokemonType.NORMAL),
        175 to t(PokemonType.NORMAL),
        176 to t(PokemonType.NORMAL, PokemonType.FLYING),
        177 to t(PokemonType.PSYCHIC, PokemonType.FLYING),
        178 to t(PokemonType.PSYCHIC, PokemonType.FLYING),
        179 to t(PokemonType.ELECTRIC),
        180 to t(PokemonType.ELECTRIC),
        181 to t(PokemonType.ELECTRIC),
        182 to t(PokemonType.GRASS),
        183 to t(PokemonType.WATER),
        184 to t(PokemonType.WATER),
        185 to t(PokemonType.ROCK),
        186 to t(PokemonType.WATER),
        187 to t(PokemonType.GRASS, PokemonType.FLYING),
        188 to t(PokemonType.GRASS, PokemonType.FLYING),
        189 to t(PokemonType.GRASS, PokemonType.FLYING),
        190 to t(PokemonType.NORMAL),
        191 to t(PokemonType.GRASS),
        192 to t(PokemonType.GRASS),
        193 to t(PokemonType.BUG, PokemonType.FLYING),
        194 to t(PokemonType.WATER, PokemonType.GROUND),
        195 to t(PokemonType.WATER, PokemonType.GROUND),
        196 to t(PokemonType.PSYCHIC),
        197 to t(PokemonType.DARK),
        198 to t(PokemonType.DARK, PokemonType.FLYING),
        199 to t(PokemonType.WATER, PokemonType.PSYCHIC),
        200 to t(PokemonType.GHOST),
        201 to t(PokemonType.PSYCHIC),
        202 to t(PokemonType.PSYCHIC),
        203 to t(PokemonType.NORMAL, PokemonType.PSYCHIC),
        204 to t(PokemonType.BUG),
        205 to t(PokemonType.BUG, PokemonType.STEEL),
        206 to t(PokemonType.NORMAL),
        207 to t(PokemonType.GROUND, PokemonType.FLYING),
        208 to t(PokemonType.STEEL, PokemonType.GROUND),
        209 to t(PokemonType.NORMAL),
        210 to t(PokemonType.NORMAL),
        211 to t(PokemonType.WATER, PokemonType.POISON),
        212 to t(PokemonType.BUG, PokemonType.STEEL),
        213 to t(PokemonType.BUG, PokemonType.ROCK),
        214 to t(PokemonType.BUG, PokemonType.FIGHTING),
        215 to t(PokemonType.DARK, PokemonType.ICE),
        216 to t(PokemonType.NORMAL),
        217 to t(PokemonType.NORMAL),
        218 to t(PokemonType.FIRE),
        219 to t(PokemonType.FIRE, PokemonType.ROCK),
        220 to t(PokemonType.ICE, PokemonType.GROUND),
        221 to t(PokemonType.ICE, PokemonType.GROUND),
        222 to t(PokemonType.WATER, PokemonType.ROCK),
        223 to t(PokemonType.WATER),
        224 to t(PokemonType.WATER),
        225 to t(PokemonType.ICE, PokemonType.FLYING),
        226 to t(PokemonType.WATER, PokemonType.FLYING),
        227 to t(PokemonType.STEEL, PokemonType.FLYING),
        228 to t(PokemonType.DARK, PokemonType.FIRE),
        229 to t(PokemonType.DARK, PokemonType.FIRE),
        230 to t(PokemonType.WATER, PokemonType.DRAGON),
        231 to t(PokemonType.GROUND),
        232 to t(PokemonType.GROUND),
        233 to t(PokemonType.NORMAL),
        234 to t(PokemonType.NORMAL),
        235 to t(PokemonType.NORMAL),
        236 to t(PokemonType.FIGHTING),
        237 to t(PokemonType.FIGHTING),
        238 to t(PokemonType.ICE, PokemonType.PSYCHIC),
        239 to t(PokemonType.ELECTRIC),
        240 to t(PokemonType.FIRE),
        241 to t(PokemonType.NORMAL),
        242 to t(PokemonType.NORMAL),
        243 to t(PokemonType.ELECTRIC),
        244 to t(PokemonType.FIRE),
        245 to t(PokemonType.WATER),
        246 to t(PokemonType.ROCK, PokemonType.GROUND),
        247 to t(PokemonType.ROCK, PokemonType.GROUND),
        248 to t(PokemonType.ROCK, PokemonType.DARK),
        249 to t(PokemonType.PSYCHIC, PokemonType.FLYING),
        250 to t(PokemonType.FIRE, PokemonType.FLYING),
        251 to t(PokemonType.PSYCHIC, PokemonType.GRASS),

        // Hoenn (#277..#411 in Gen 3 internal species order)
        277 to t(PokemonType.GRASS),
        278 to t(PokemonType.GRASS),
        279 to t(PokemonType.GRASS),
        280 to t(PokemonType.FIRE),
        281 to t(PokemonType.FIRE, PokemonType.FIGHTING),
        282 to t(PokemonType.FIRE, PokemonType.FIGHTING),
        283 to t(PokemonType.WATER),
        284 to t(PokemonType.WATER, PokemonType.GROUND),
        285 to t(PokemonType.WATER, PokemonType.GROUND),
        286 to t(PokemonType.DARK),
        287 to t(PokemonType.DARK),
        288 to t(PokemonType.NORMAL),
        289 to t(PokemonType.NORMAL),
        290 to t(PokemonType.BUG),
        291 to t(PokemonType.BUG),
        292 to t(PokemonType.BUG, PokemonType.FLYING),
        293 to t(PokemonType.BUG),
        294 to t(PokemonType.BUG, PokemonType.POISON),
        295 to t(PokemonType.WATER, PokemonType.GRASS),
        296 to t(PokemonType.WATER, PokemonType.GRASS),
        297 to t(PokemonType.WATER, PokemonType.GRASS),
        298 to t(PokemonType.GRASS),
        299 to t(PokemonType.GRASS, PokemonType.DARK),
        300 to t(PokemonType.GRASS, PokemonType.DARK),
        301 to t(PokemonType.BUG, PokemonType.GROUND),
        302 to t(PokemonType.BUG, PokemonType.FLYING),
        303 to t(PokemonType.BUG, PokemonType.GHOST),
        304 to t(PokemonType.NORMAL, PokemonType.FLYING),
        305 to t(PokemonType.NORMAL, PokemonType.FLYING),
        306 to t(PokemonType.GRASS),
        307 to t(PokemonType.GRASS, PokemonType.FIGHTING),
        308 to t(PokemonType.NORMAL),
        309 to t(PokemonType.WATER, PokemonType.FLYING),
        310 to t(PokemonType.WATER, PokemonType.FLYING),
        311 to t(PokemonType.BUG, PokemonType.WATER),
        312 to t(PokemonType.BUG, PokemonType.FLYING),
        313 to t(PokemonType.WATER),
        314 to t(PokemonType.WATER),
        315 to t(PokemonType.NORMAL),
        316 to t(PokemonType.NORMAL),
        317 to t(PokemonType.NORMAL),
        318 to t(PokemonType.GROUND, PokemonType.PSYCHIC),
        319 to t(PokemonType.GROUND, PokemonType.PSYCHIC),
        320 to t(PokemonType.ROCK),
        321 to t(PokemonType.FIRE),
        322 to t(PokemonType.DARK, PokemonType.GHOST),
        323 to t(PokemonType.WATER, PokemonType.GROUND),
        324 to t(PokemonType.WATER, PokemonType.GROUND),
        325 to t(PokemonType.WATER),
        326 to t(PokemonType.WATER),
        327 to t(PokemonType.WATER, PokemonType.DARK),
        328 to t(PokemonType.WATER),
        329 to t(PokemonType.WATER),
        330 to t(PokemonType.WATER, PokemonType.DARK),
        331 to t(PokemonType.WATER, PokemonType.DARK),
        332 to t(PokemonType.GROUND),
        333 to t(PokemonType.GROUND, PokemonType.DRAGON),
        334 to t(PokemonType.GROUND, PokemonType.DRAGON),
        335 to t(PokemonType.FIGHTING),
        336 to t(PokemonType.FIGHTING),
        337 to t(PokemonType.ELECTRIC),
        338 to t(PokemonType.ELECTRIC),
        339 to t(PokemonType.FIRE, PokemonType.GROUND),
        340 to t(PokemonType.FIRE, PokemonType.GROUND),
        341 to t(PokemonType.ICE, PokemonType.WATER),
        342 to t(PokemonType.ICE, PokemonType.WATER),
        343 to t(PokemonType.ICE, PokemonType.WATER),
        344 to t(PokemonType.GRASS),
        345 to t(PokemonType.GRASS, PokemonType.DARK),
        346 to t(PokemonType.ICE),
        347 to t(PokemonType.ICE),
        348 to t(PokemonType.ROCK, PokemonType.PSYCHIC),
        349 to t(PokemonType.ROCK, PokemonType.PSYCHIC),
        350 to t(PokemonType.NORMAL),
        351 to t(PokemonType.PSYCHIC),
        352 to t(PokemonType.PSYCHIC),
        353 to t(PokemonType.ELECTRIC),
        354 to t(PokemonType.ELECTRIC),
        355 to t(PokemonType.STEEL),
        356 to t(PokemonType.FIGHTING, PokemonType.PSYCHIC),
        357 to t(PokemonType.FIGHTING, PokemonType.PSYCHIC),
        358 to t(PokemonType.NORMAL, PokemonType.FLYING),
        359 to t(PokemonType.DRAGON, PokemonType.FLYING),
        360 to t(PokemonType.PSYCHIC),
        361 to t(PokemonType.GHOST),
        362 to t(PokemonType.GHOST),
        363 to t(PokemonType.GRASS, PokemonType.POISON),
        364 to t(PokemonType.NORMAL),
        365 to t(PokemonType.NORMAL),
        366 to t(PokemonType.NORMAL),
        367 to t(PokemonType.POISON),
        368 to t(PokemonType.POISON),
        369 to t(PokemonType.GRASS, PokemonType.FLYING),
        370 to t(PokemonType.NORMAL),
        371 to t(PokemonType.NORMAL),
        372 to t(PokemonType.NORMAL),
        373 to t(PokemonType.WATER),
        374 to t(PokemonType.WATER),
        375 to t(PokemonType.WATER),
        376 to t(PokemonType.DARK),
        377 to t(PokemonType.GHOST),
        378 to t(PokemonType.GHOST),
        379 to t(PokemonType.POISON),
        380 to t(PokemonType.NORMAL),
        381 to t(PokemonType.WATER, PokemonType.ROCK),
        382 to t(PokemonType.STEEL, PokemonType.ROCK),
        383 to t(PokemonType.STEEL, PokemonType.ROCK),
        384 to t(PokemonType.STEEL, PokemonType.ROCK),
        385 to t(PokemonType.NORMAL),
        386 to t(PokemonType.BUG),
        387 to t(PokemonType.BUG),
        388 to t(PokemonType.ROCK, PokemonType.GRASS),
        389 to t(PokemonType.ROCK, PokemonType.GRASS),
        390 to t(PokemonType.ROCK, PokemonType.BUG),
        391 to t(PokemonType.ROCK, PokemonType.BUG),
        392 to t(PokemonType.PSYCHIC),
        393 to t(PokemonType.PSYCHIC),
        394 to t(PokemonType.PSYCHIC),
        395 to t(PokemonType.DRAGON),
        396 to t(PokemonType.DRAGON),
        397 to t(PokemonType.DRAGON, PokemonType.FLYING),
        398 to t(PokemonType.STEEL, PokemonType.PSYCHIC),
        399 to t(PokemonType.STEEL, PokemonType.PSYCHIC),
        400 to t(PokemonType.STEEL, PokemonType.PSYCHIC),
        401 to t(PokemonType.ROCK),
        402 to t(PokemonType.ICE),
        403 to t(PokemonType.STEEL),
        404 to t(PokemonType.WATER),
        405 to t(PokemonType.GROUND),
        406 to t(PokemonType.DRAGON, PokemonType.FLYING),
        407 to t(PokemonType.DRAGON, PokemonType.PSYCHIC),
        408 to t(PokemonType.DRAGON, PokemonType.PSYCHIC),
        409 to t(PokemonType.STEEL, PokemonType.PSYCHIC),
        410 to t(PokemonType.PSYCHIC),
        411 to t(PokemonType.PSYCHIC)
    )

    // Maps Gen 3 internal species ID -> (abilitySlot 0, abilitySlot 1) for defensive abilities.
    // Species with a single ability in Gen 3 repeat it in both slots to match Gen 3 ability resolution.
    private val DEFENSIVE_ABILITIES: Map<Int, Pair<DefensiveAbility?, DefensiveAbility?>> = mapOf(
        // Levitate (all single-ability in Gen 3)
        92 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        93 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        94 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        109 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        110 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        200 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        201 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        318 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        319 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        333 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        334 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        348 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        349 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        361 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        407 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        408 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),
        411 to (DefensiveAbility.LEVITATE to DefensiveAbility.LEVITATE),

        // Wonder Guard
        303 to (DefensiveAbility.WONDER_GUARD to DefensiveAbility.WONDER_GUARD),

        // Flash Fire
        37 to (DefensiveAbility.FLASH_FIRE to DefensiveAbility.FLASH_FIRE),
        38 to (DefensiveAbility.FLASH_FIRE to DefensiveAbility.FLASH_FIRE),
        136 to (DefensiveAbility.FLASH_FIRE to DefensiveAbility.FLASH_FIRE),
        58 to (null to DefensiveAbility.FLASH_FIRE),
        59 to (null to DefensiveAbility.FLASH_FIRE),
        77 to (null to DefensiveAbility.FLASH_FIRE),
        78 to (null to DefensiveAbility.FLASH_FIRE),
        228 to (null to DefensiveAbility.FLASH_FIRE),
        229 to (null to DefensiveAbility.FLASH_FIRE),

        // Water Absorb
        134 to (DefensiveAbility.WATER_ABSORB to DefensiveAbility.WATER_ABSORB),
        60 to (DefensiveAbility.WATER_ABSORB to null),
        61 to (DefensiveAbility.WATER_ABSORB to null),
        62 to (DefensiveAbility.WATER_ABSORB to null),
        186 to (DefensiveAbility.WATER_ABSORB to null),
        131 to (DefensiveAbility.WATER_ABSORB to null),
        194 to (null to DefensiveAbility.WATER_ABSORB),
        195 to (null to DefensiveAbility.WATER_ABSORB),
        226 to (null to DefensiveAbility.WATER_ABSORB),

        // Volt Absorb
        135 to (DefensiveAbility.VOLT_ABSORB to DefensiveAbility.VOLT_ABSORB),
        170 to (DefensiveAbility.VOLT_ABSORB to null),
        171 to (DefensiveAbility.VOLT_ABSORB to null),

        // Thick Fat
        86 to (DefensiveAbility.THICK_FAT to DefensiveAbility.THICK_FAT),
        87 to (DefensiveAbility.THICK_FAT to DefensiveAbility.THICK_FAT),
        241 to (DefensiveAbility.THICK_FAT to DefensiveAbility.THICK_FAT),
        341 to (DefensiveAbility.THICK_FAT to DefensiveAbility.THICK_FAT),
        342 to (DefensiveAbility.THICK_FAT to DefensiveAbility.THICK_FAT),
        343 to (DefensiveAbility.THICK_FAT to DefensiveAbility.THICK_FAT),
        183 to (DefensiveAbility.THICK_FAT to null),
        184 to (DefensiveAbility.THICK_FAT to null),
        335 to (DefensiveAbility.THICK_FAT to null),
        336 to (DefensiveAbility.THICK_FAT to null),
        350 to (DefensiveAbility.THICK_FAT to null),
        351 to (DefensiveAbility.THICK_FAT to null),
        352 to (DefensiveAbility.THICK_FAT to null),
        143 to (null to DefensiveAbility.THICK_FAT)
    )

    fun getTypes(speciesId: Int): Pair<PokemonType, PokemonType?>? = SPECIES_TYPES[speciesId]

    fun getDefensiveAbility(speciesId: Int, abilitySlot: Int = 0): DefensiveAbility? {
        val pair = DEFENSIVE_ABILITIES[speciesId] ?: return null
        return if ((abilitySlot and 1) == 1) pair.second else pair.first
    }

    fun getDefenseProfile(speciesId: Int, abilitySlot: Int = 0): TypeDefenseProfile? {
        val (primary, secondary) = SPECIES_TYPES[speciesId] ?: return null
        val ability = getDefensiveAbility(speciesId, abilitySlot)

        val buckets = HashMap<Int, MutableList<PokemonType>>()
        for (atkType in PokemonType.entries) {
            val eff = calculateEighths(atkType, primary, secondary, ability)
            if (eff == 8) continue
            buckets.getOrPut(eff) { ArrayList() }.add(atkType)
        }

        val weaknessBands = WEAKNESS_BAND_ORDER.mapNotNull { mult ->
            val types = buckets[mult]
            if (types.isNullOrEmpty()) null else DefenseBand(mult, formatMultiplier(mult), types)
        }
        val resistanceBands = RESISTANCE_BAND_ORDER.mapNotNull { mult ->
            val types = buckets[mult]
            if (types.isNullOrEmpty()) null else DefenseBand(mult, formatMultiplier(mult), types)
        }

        return TypeDefenseProfile(
            primaryType = primary,
            secondaryType = secondary,
            appliedAbility = ability,
            weaknessBands = weaknessBands,
            resistanceBands = resistanceBands
        )
    }

    private fun calculateEighths(
        atkType: PokemonType,
        primary: PokemonType,
        secondary: PokemonType?,
        ability: DefensiveAbility?
    ): Int {
        val m1 = ATTACK_VS_DEFENSE[atkType.ordinal][primary.ordinal]
        val m2 = if (secondary != null) ATTACK_VS_DEFENSE[atkType.ordinal][secondary.ordinal] else 2
        var eff = m1 * m2 * 2

        when (ability) {
            DefensiveAbility.LEVITATE -> if (atkType == PokemonType.GROUND) eff = 0
            DefensiveAbility.FLASH_FIRE -> if (atkType == PokemonType.FIRE) eff = 0
            DefensiveAbility.WATER_ABSORB -> if (atkType == PokemonType.WATER) eff = 0
            DefensiveAbility.VOLT_ABSORB -> if (atkType == PokemonType.ELECTRIC) eff = 0
            DefensiveAbility.THICK_FAT -> if (atkType == PokemonType.FIRE || atkType == PokemonType.ICE) eff /= 2
            DefensiveAbility.WONDER_GUARD -> if (eff <= 8) eff = 0
            null -> Unit
        }
        return eff
    }

    fun formatMultiplier(eighthMultiplier: Int): String {
        return when (eighthMultiplier) {
            32 -> "4\u00D7"
            16 -> "2\u00D7"
            8 -> "1\u00D7"
            4 -> "1/2\u00D7"
            2 -> "1/4\u00D7"
            1 -> "1/8\u00D7"
            0 -> "0\u00D7"
            else -> "${eighthMultiplier / 8.0}\u00D7"
        }
    }
}
