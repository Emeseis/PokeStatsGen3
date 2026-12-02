package com.rgds.pokestatsgen3

enum class Gen3Version {
    RUBY,
    SAPPHIRE,
    EMERALD,
    FIRERED,
    LEAFGREEN,
    UNKNOWN
}

data class Gen3GameConfig(
    val code: String,
    val name: String,
    val shortName: String,
    val partyAddr: Int,
    val partyCountAddr: Int,
    val enemyAddr: Int,
    val seedAddr: Int,
    val seed0Addr: Int,
    val battleTypeFlagsAddr: Int,
    val battlersCountAddr: Int,
    val isJapanese: Boolean = false,
    val version: Gen3Version = Gen3Version.UNKNOWN,
    val saveBlock1Addr: Int = 0,
    val saveBlock1IsPtr: Boolean = false,
    val inBattleAddr: Int = 0,
    val repelVarOffset: Int = 0,
    val playerAvatarAddr: Int = 0,
    val objectEventsAddr: Int = 0,
    val specialVarItemIdAddr: Int = 0,
    val fluteFlagOffset: Int = 0,
    val saveBlock2Addr: Int = 0,
    val saveBlock2IsPtr: Boolean = false,
    val roamerOffset: Int = 0,
    val roamerLocAddr: Int = 0,
    val outbreakOffset: Int = 0,
    val feebasSeedOffset: Int = 0,
    val battleStructAddr: Int = 0,
    val battleStructIsPtr: Boolean = false,
    val monToSwitchIntoIdOffset: Int = 0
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
        seed0Addr = 0x02020000,
        battleTypeFlagsAddr = 0x02022FEC,
        battlersCountAddr = 0x0202406C,
        version = Gen3Version.EMERALD,
        saveBlock1Addr = 0x03005D8C,
        saveBlock1IsPtr = true,
        inBattleAddr = 0x030026F9,
        repelVarOffset = 0x13DE,
        playerAvatarAddr = 0x02037590,
        objectEventsAddr = 0x02037350,
        specialVarItemIdAddr = 0x0203CE7C,
        fluteFlagOffset = 0x1385,
        saveBlock2Addr = 0x03005D90,
        saveBlock2IsPtr = true,
        roamerOffset = 0x31DC,
        roamerLocAddr = 0x0203BC86,
        outbreakOffset = 0x2B90,
        feebasSeedOffset = 0x2E6A,
        battleStructAddr = 0x0202449C,
        battleStructIsPtr = true,
        monToSwitchIntoIdOffset = 0x5C
    )

    private val FRLG_US_LAYOUT = Gen3GameConfig(
        code = "BPRE",
        name = "FireRed / LeafGreen (USA/EU)",
        shortName = "FRLG US",
        partyAddr = 0x02024284,
        partyCountAddr = 0x02024029,
        enemyAddr = 0x0202402C,
        seedAddr = 0x03005000,
        seed0Addr = 0x02020000,
        battleTypeFlagsAddr = 0x02022B4C,
        battlersCountAddr = 0x02023BCC,
        saveBlock1Addr = 0x03005008,
        saveBlock1IsPtr = true,
        inBattleAddr = 0x03003529,
        repelVarOffset = 0x1040,
        playerAvatarAddr = 0x02037078,
        objectEventsAddr = 0x02036E38,
        specialVarItemIdAddr = 0x0203AD30,
        fluteFlagOffset = 0x0FE0,
        saveBlock2Addr = 0x0300500C,
        saveBlock2IsPtr = true,
        roamerOffset = 0x30D0,
        roamerLocAddr = 0x0203F3AE,
        battleStructAddr = 0x02023FE8,
        battleStructIsPtr = true,
        monToSwitchIntoIdOffset = 0x5C
    )

    private val RS_US_LAYOUT = Gen3GameConfig(
        code = "AXVE",
        name = "Ruby / Sapphire (USA)",
        shortName = "RS US",
        partyAddr = 0x03004360,
        partyCountAddr = 0x03004350,
        enemyAddr = 0x030045C0,
        seedAddr = 0x03004818,
        seed0Addr = 0x02020000,
        battleTypeFlagsAddr = 0x020239F8,
        battlersCountAddr = 0x02024A68,
        saveBlock1Addr = 0x02025734,
        saveBlock1IsPtr = false,
        inBattleAddr = 0x03001BAD,
        repelVarOffset = 0x1380,
        playerAvatarAddr = 0x0202E858,
        objectEventsAddr = 0x030048A0,
        specialVarItemIdAddr = 0x0203855E,
        fluteFlagOffset = 0x1329,
        saveBlock2Addr = 0x02024EA4,
        saveBlock2IsPtr = false,
        roamerOffset = 0x3144,
        roamerLocAddr = 0x02039302,
        outbreakOffset = 0x2AFC,
        feebasSeedOffset = 0x2DD6,
        battleStructAddr = 0x02000000,
        battleStructIsPtr = false,
        monToSwitchIntoIdOffset = 0x16068
    )

    private val RS_EU_LAYOUT = Gen3GameConfig(
        code = "AXVS",
        name = "Ruby / Sapphire (EU)",
        shortName = "RS EU",
        partyAddr = 0x03004370,
        partyCountAddr = 0x03004360,
        enemyAddr = 0x030045D0,
        seedAddr = 0x03004828,
        seed0Addr = 0x02020000,
        battleTypeFlagsAddr = 0x020239F8,
        battlersCountAddr = 0x02024A68,
        saveBlock1Addr = 0x02025734,
        saveBlock1IsPtr = false,
        inBattleAddr = 0x03001BAD,
        repelVarOffset = 0x1380,
        playerAvatarAddr = 0x0202E858,
        objectEventsAddr = 0x030048B0,
        specialVarItemIdAddr = 0x0203855E,
        fluteFlagOffset = 0x1329,
        saveBlock2Addr = 0x02024EA4,
        saveBlock2IsPtr = false,
        roamerOffset = 0x3144,
        roamerLocAddr = 0x02039302,
        outbreakOffset = 0x2AFC,
        feebasSeedOffset = 0x2DD6,
        battleStructAddr = 0x02000000,
        battleStructIsPtr = false,
        monToSwitchIntoIdOffset = 0x16068
    )

    private val EMERALD_JP_LAYOUT = Gen3GameConfig(
        code = "BPEJ",
        name = "Emerald (Japan)",
        shortName = "Emerald JP",
        partyAddr = 0x02024190,
        partyCountAddr = 0x0202418D,
        enemyAddr = 0x020243E8,
        seedAddr = 0x03005AE0,
        seed0Addr = 0x02020000,
        battleTypeFlagsAddr = 0x02022C90,
        battlersCountAddr = 0x02023D10,
        isJapanese = true,
        version = Gen3Version.EMERALD,
        saveBlock1Addr = 0x03005AEC,
        saveBlock1IsPtr = true,
        inBattleAddr = 0,
        repelVarOffset = 0x13DE,
        fluteFlagOffset = 0x1385,
        saveBlock2Addr = 0x03005AF0,
        saveBlock2IsPtr = true,
        roamerOffset = 0x31DC,
        outbreakOffset = 0x2B90,
        feebasSeedOffset = 0x2E6A,
        battleStructAddr = 0x02024140,
        battleStructIsPtr = true,
        monToSwitchIntoIdOffset = 0x5C
    )

    private val RS_JP_LAYOUT = Gen3GameConfig(
        code = "AXVJ",
        name = "Ruby / Sapphire (Japan)",
        shortName = "RS JP",
        partyAddr = 0x03004290,
        partyCountAddr = 0x03004280,
        enemyAddr = 0x030044F0,
        seedAddr = 0x03004748,
        seed0Addr = 0x02020000,
        battleTypeFlagsAddr = 0x02023758,
        battlersCountAddr = 0x020247C8,
        isJapanese = true,
        saveBlock1Addr = 0x02025494,
        saveBlock1IsPtr = false,
        inBattleAddr = 0,
        repelVarOffset = 0x1380,
        fluteFlagOffset = 0x1329,
        saveBlock2Addr = 0x02024C04,
        saveBlock2IsPtr = false,
        roamerOffset = 0x3144,
        outbreakOffset = 0x2AFC,
        feebasSeedOffset = 0x2DD6,
        battleStructAddr = 0x02000000,
        battleStructIsPtr = false,
        monToSwitchIntoIdOffset = 0x16068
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
        battleTypeFlagsAddr = 0x02022AAC,
        battlersCountAddr = 0x02023B2C,
        isJapanese = true,
        saveBlock1Addr = 0,
        saveBlock1IsPtr = true,
        inBattleAddr = 0,
        repelVarOffset = 0x1040,
        fluteFlagOffset = 0x0FE0,
        battleStructAddr = 0x02023F48,
        battleStructIsPtr = true,
        monToSwitchIntoIdOffset = 0x5C
    )

    val uniqueLayouts: List<Gen3GameConfig> = listOf(
        EMERALD_US_LAYOUT,
        FRLG_US_LAYOUT,
        RS_US_LAYOUT,
        RS_EU_LAYOUT,
        EMERALD_JP_LAYOUT,
        RS_JP_LAYOUT,
        FRLG_JP_LAYOUT
    )

    val byCode: Map<String, Gen3GameConfig> = mapOf(
        // English (USA/EU)
        "AXVE" to RS_US_LAYOUT.copy(code = "AXVE", name = "Ruby (USA)", shortName = "Ruby US", version = Gen3Version.RUBY),
        "AXPE" to RS_US_LAYOUT.copy(code = "AXPE", name = "Sapphire (USA)", shortName = "Sapphire US", version = Gen3Version.SAPPHIRE),
        "BPEE" to EMERALD_US_LAYOUT.copy(code = "BPEE", name = "Emerald (USA)", shortName = "Emerald US", version = Gen3Version.EMERALD),
        "BPRE" to FRLG_US_LAYOUT.copy(code = "BPRE", name = "FireRed (USA)", shortName = "FireRed US", version = Gen3Version.FIRERED),
        "BPGE" to FRLG_US_LAYOUT.copy(code = "BPGE", name = "LeafGreen (USA)", shortName = "LeafGreen US", version = Gen3Version.LEAFGREEN),

        // Deutsch
        "AXVD" to RS_EU_LAYOUT.copy(code = "AXVD", name = "Rubin (Germany)", shortName = "Rubin DE", version = Gen3Version.RUBY),
        "AXPD" to RS_EU_LAYOUT.copy(code = "AXPD", name = "Saphir (Germany)", shortName = "Saphir DE", version = Gen3Version.SAPPHIRE),
        "BPED" to EMERALD_US_LAYOUT.copy(code = "BPED", name = "Smaragd (Germany)", shortName = "Smaragd DE", version = Gen3Version.EMERALD),
        "BPRD" to FRLG_US_LAYOUT.copy(code = "BPRD", name = "Feuerrote (Germany)", shortName = "FireRed DE", seedAddr = 0x03004F50, version = Gen3Version.FIRERED),
        "BPGD" to FRLG_US_LAYOUT.copy(code = "BPGD", name = "Blattgruene (Germany)", shortName = "LeafGreen DE", seedAddr = 0x03004F50, version = Gen3Version.LEAFGREEN),

        // French
        "AXVF" to RS_EU_LAYOUT.copy(code = "AXVF", name = "Rubis (France)", shortName = "Rubis FR", version = Gen3Version.RUBY),
        "AXPF" to RS_EU_LAYOUT.copy(code = "AXPF", name = "Saphir (France)", shortName = "Saphir FR", version = Gen3Version.SAPPHIRE),
        "BPEF" to EMERALD_US_LAYOUT.copy(code = "BPEF", name = "Emeraude (France)", shortName = "Emeraude FR", version = Gen3Version.EMERALD),
        "BPRF" to FRLG_US_LAYOUT.copy(code = "BPRF", name = "RougeFeu (France)", shortName = "FireRed FR", version = Gen3Version.FIRERED),
        "BPGF" to FRLG_US_LAYOUT.copy(code = "BPGF", name = "VertFeuille (France)", shortName = "LeafGreen FR", version = Gen3Version.LEAFGREEN),

        // Italian
        "AXVI" to RS_EU_LAYOUT.copy(code = "AXVI", name = "Rubino (Italy)", shortName = "Rubino IT", version = Gen3Version.RUBY),
        "AXPI" to RS_EU_LAYOUT.copy(code = "AXPI", name = "Zaffiro (Italy)", shortName = "Zaffiro IT", version = Gen3Version.SAPPHIRE),
        "BPEI" to EMERALD_US_LAYOUT.copy(code = "BPEI", name = "Smeraldo (Italy)", shortName = "Smeraldo IT", version = Gen3Version.EMERALD),
        "BPRI" to FRLG_US_LAYOUT.copy(code = "BPRI", name = "RossoFuoco (Italy)", shortName = "FireRed IT", version = Gen3Version.FIRERED),
        "BPGI" to FRLG_US_LAYOUT.copy(code = "BPGI", name = "VerdeFoglia (Italy)", shortName = "LeafGreen IT", version = Gen3Version.LEAFGREEN),

        // Spanish
        "AXVS" to RS_EU_LAYOUT.copy(code = "AXVS", name = "Rubí (Spain)", shortName = "Rubi ES", version = Gen3Version.RUBY),
        "AXPS" to RS_EU_LAYOUT.copy(code = "AXPS", name = "Safiro (Spain)", shortName = "Safiro ES", version = Gen3Version.SAPPHIRE),
        "BPES" to EMERALD_US_LAYOUT.copy(code = "BPES", name = "Esmeralda (Spain)", shortName = "Esmeralda ES", version = Gen3Version.EMERALD),
        "BPRS" to FRLG_US_LAYOUT.copy(code = "BPRS", name = "RojoFuego (Spain)", shortName = "FireRed ES", version = Gen3Version.FIRERED),
        "BPGS" to FRLG_US_LAYOUT.copy(code = "BPGS", name = "VerdeHoja (Spain)", shortName = "LeafGreen ES", version = Gen3Version.LEAFGREEN),

        // Japanese
        "AXVJ" to RS_JP_LAYOUT.copy(code = "AXVJ", name = "Ruby (Japan)", shortName = "Ruby JP", version = Gen3Version.RUBY),
        "AXPJ" to RS_JP_LAYOUT.copy(code = "AXPJ", name = "Sapphire (Japan)", shortName = "Sapphire JP", version = Gen3Version.SAPPHIRE),
        "BPEJ" to EMERALD_JP_LAYOUT.copy(code = "BPEJ", name = "Emerald (Japan)", shortName = "Emerald JP", version = Gen3Version.EMERALD),
        "BPRJ" to FRLG_JP_LAYOUT.copy(code = "BPRJ", name = "FireRed (Japan)", shortName = "FireRed JP", version = Gen3Version.FIRERED),
        "BPGJ" to FRLG_JP_LAYOUT.copy(code = "BPGJ", name = "LeafGreen (Japan)", shortName = "LeafGreen JP", version = Gen3Version.LEAFGREEN)
    )

    fun findByGameCode(gameCode: String?): Gen3GameConfig? {
        if (gameCode.isNullOrBlank()) return null
        val normalized = gameCode.trim().uppercase().removePrefix("AGB-")
        return byCode[normalized]
    }

    fun findByRomPath(romPath: String?): Gen3GameConfig? {
        if (romPath.isNullOrBlank()) return null
        val lower = romPath
            .substringAfterLast('#')
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .lowercase()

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