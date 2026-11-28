package com.rgds.pokestatsgen3

data class Gen3GameConfig(
    val code: String,
    val name: String,
    val shortName: String,
    val partyAddr: Int,
    val partyCountAddr: Int,
    val enemyAddr: Int,
    val seedAddr: Int,
    val seed0Addr: Int,
    val isJapanese: Boolean = false
)

object Gen3Games {
    private val EMERALD_US_LAYOUT = Gen3GameConfig(
        code = "BPEE",
        name = "Emerald (USA/EU)",
        shortName = "Emerald US",
        partyAddr = 0x020244EC,
        partyCountAddr = 0x020244E9,
        enemyAddr = 0x02024744,
        seedAddr = 0x03005D80,
        seed0Addr = 0x02020000
    )

    private val FRLG_US_LAYOUT = Gen3GameConfig(
        code = "BPRE",
        name = "FireRed / LeafGreen (USA/EU)",
        shortName = "FRLG US",
        partyAddr = 0x02024284,
        partyCountAddr = 0x02024029,
        enemyAddr = 0x0202402C,
        seedAddr = 0x03004F50,
        seed0Addr = 0x02020000
    )

    private val RS_US_LAYOUT = Gen3GameConfig(
        code = "AXVE",
        name = "Ruby / Sapphire (USA)",
        shortName = "RS US",
        partyAddr = 0x03004360,
        partyCountAddr = 0x03004350,
        enemyAddr = 0x030045C0,
        seedAddr = 0x03004818,
        seed0Addr = 0x02020000
    )

    private val RS_EU_LAYOUT = Gen3GameConfig(
        code = "AXVS",
        name = "Ruby / Sapphire (EU)",
        shortName = "RS EU",
        partyAddr = 0x03004370,
        partyCountAddr = 0x03004360,
        enemyAddr = 0x030045D0,
        seedAddr = 0x03004828,
        seed0Addr = 0x02020000
    )

    private val RSE_JP_LAYOUT = Gen3GameConfig(
        code = "BPEJ",
        name = "Ruby / Sapphire / Emerald (Japan)",
        shortName = "RSE JP",
        partyAddr = 0x02024190,
        partyCountAddr = 0x0202418D,
        enemyAddr = 0x020243E8,
        seedAddr = 0x03005AE0,
        seed0Addr = 0x02020000,
        isJapanese = true
    )

    private val FRLG_JP_LAYOUT = Gen3GameConfig(
        code = "BPRJ",
        name = "FireRed / LeafGreen (Japan)",
        shortName = "FRLG JP",
        partyAddr = 0x020241E4,
        partyCountAddr = 0x02023F89,
        enemyAddr = 0x02023F8C,
        seedAddr = 0x03005040,
        seed0Addr = 0x02020000,
        isJapanese = true
    )

    val uniqueLayouts: List<Gen3GameConfig> = listOf(
        EMERALD_US_LAYOUT,
        FRLG_US_LAYOUT,
        RS_US_LAYOUT,
        RS_EU_LAYOUT,
        RSE_JP_LAYOUT,
        FRLG_JP_LAYOUT
    )

    val byCode: Map<String, Gen3GameConfig> = mapOf(
        // English (USA/EU)
        "AXVE" to RS_US_LAYOUT.copy(code = "AXVE", name = "Ruby (USA)", shortName = "Ruby US"),
        "AXPE" to RS_US_LAYOUT.copy(code = "AXPE", name = "Sapphire (USA)", shortName = "Sapphire US"),
        "BPEE" to EMERALD_US_LAYOUT.copy(code = "BPEE", name = "Emerald (USA)", shortName = "Emerald US"),
        "BPRE" to FRLG_US_LAYOUT.copy(code = "BPRE", name = "FireRed (USA)", shortName = "FireRed US"),
        "BPGE" to FRLG_US_LAYOUT.copy(code = "BPGE", name = "LeafGreen (USA)", shortName = "LeafGreen US"),

        // Deutsch
        "AXVD" to RS_EU_LAYOUT.copy(code = "AXVD", name = "Rubin (Germany)", shortName = "Rubin DE"),
        "AXPD" to RS_EU_LAYOUT.copy(code = "AXPD", name = "Saphir (Germany)", shortName = "Saphir DE"),
        "BPED" to EMERALD_US_LAYOUT.copy(code = "BPED", name = "Smaragd (Germany)", shortName = "Smaragd DE"),
        "BPRD" to FRLG_US_LAYOUT.copy(code = "BPRD", name = "Feuerrote (Germany)", shortName = "FireRed DE"),
        "BPGD" to FRLG_US_LAYOUT.copy(code = "BPGD", name = "Blattgruene (Germany)", shortName = "LeafGreen DE"),

        // French
        "AXVF" to RS_EU_LAYOUT.copy(code = "AXVF", name = "Rubis (France)", shortName = "Rubis FR"),
        "AXPF" to RS_EU_LAYOUT.copy(code = "AXPF", name = "Saphir (France)", shortName = "Saphir FR"),
        "BPEF" to EMERALD_US_LAYOUT.copy(code = "BPEF", name = "Emeraude (France)", shortName = "Emeraude FR"),
        "BPRF" to FRLG_US_LAYOUT.copy(code = "BPRF", name = "RougeFeu (France)", shortName = "FireRed FR"),
        "BPGF" to FRLG_US_LAYOUT.copy(code = "BPGF", name = "VertFeuille (France)", shortName = "LeafGreen FR"),

        // Italian
        "AXVI" to RS_EU_LAYOUT.copy(code = "AXVI", name = "Rubino (Italy)", shortName = "Rubino IT"),
        "AXPI" to RS_EU_LAYOUT.copy(code = "AXPI", name = "Zaffiro (Italy)", shortName = "Zaffiro IT"),
        "BPEI" to EMERALD_US_LAYOUT.copy(code = "BPEI", name = "Smeraldo (Italy)", shortName = "Smeraldo IT"),
        "BPRI" to FRLG_US_LAYOUT.copy(code = "BPRI", name = "RossoFuoco (Italy)", shortName = "FireRed IT"),
        "BPGI" to FRLG_US_LAYOUT.copy(code = "BPGI", name = "VerdeFoglia (Italy)", shortName = "LeafGreen IT"),

        // Spanish
        "AXVS" to RS_EU_LAYOUT.copy(code = "AXVS", name = "Rubí (Spain)", shortName = "Rubi ES"),
        "AXPS" to RS_EU_LAYOUT.copy(code = "AXPS", name = "Safiro (Spain)", shortName = "Safiro ES"),
        "BPES" to EMERALD_US_LAYOUT.copy(code = "BPES", name = "Esmeralda (Spain)", shortName = "Esmeralda ES"),
        "BPRS" to FRLG_US_LAYOUT.copy(code = "BPRS", name = "RojoFuego (Spain)", shortName = "FireRed ES"),
        "BPGS" to FRLG_US_LAYOUT.copy(code = "BPGS", name = "VerdeHoja (Spain)", shortName = "LeafGreen ES"),

        // Japanese
        "AXVJ" to RSE_JP_LAYOUT.copy(code = "AXVJ", name = "Ruby (Japan)", shortName = "Ruby JP"),
        "AXPJ" to RSE_JP_LAYOUT.copy(code = "AXPJ", name = "Sapphire (Japan)", shortName = "Sapphire JP"),
        "BPEJ" to RSE_JP_LAYOUT.copy(code = "BPEJ", name = "Emerald (Japan)", shortName = "Emerald JP"),
        "BPRJ" to FRLG_JP_LAYOUT.copy(code = "BPRJ", name = "FireRed (Japan)", shortName = "FireRed JP"),
        "BPGJ" to FRLG_JP_LAYOUT.copy(code = "BPGJ", name = "LeafGreen (Japan)", shortName = "LeafGreen JP")
    )

    fun findByGameCode(gameCode: String?): Gen3GameConfig? {
        if (gameCode.isNullOrBlank()) return null
        val normalized = gameCode.trim().uppercase().removePrefix("AGB-")
        return byCode[normalized]
    }

    fun findByRomPath(romPath: String?): Gen3GameConfig? {
        if (romPath.isNullOrBlank()) return null
        val lower = romPath.lowercase()

        val regionSuffix = when {
            lower.contains("(japan)") || lower.contains("(jp)") -> 'J'
            lower.contains("(spain)") || lower.contains("(es)") -> 'S'
            lower.contains("(germany)") || lower.contains("(de)") -> 'D'
            lower.contains("(france)") || lower.contains("(fr)") -> 'F'
            lower.contains("(italy)") || lower.contains("(it)") -> 'I'
            else -> 'E'
        }

        val prefix = when {
            lower.contains("emerald") || lower.contains("esmeralda") || lower.contains("smaragd") ||
                lower.contains("emeraude") || lower.contains("smeraldo") -> "BPE"
            lower.contains("firered") || lower.contains("fire red") || lower.contains("rojofuego") ||
                lower.contains("feuerrot") || lower.contains("rougefeu") || lower.contains("rossofuoco") -> "BPR"
            lower.contains("leafgreen") || lower.contains("leaf green") || lower.contains("verdehoja") ||
                lower.contains("blattgr") || lower.contains("vertfeuille") || lower.contains("verdefoglia") -> "BPG"
            lower.contains("sapphire") || lower.contains("safiro") || lower.contains("saphir") ||
                lower.contains("zaffiro") -> "AXP"
            lower.contains("ruby") || lower.contains("rubi") || lower.contains("rubí") ||
                lower.contains("rubin") || lower.contains("rubis") || lower.contains("rubino") -> "AXV"
            else -> return null
        }

        return byCode["$prefix$regionSuffix"]
    }
}