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
    val monToSwitchIntoIdOffset: Int = 0,
    val daycareStepOffset: Int = 0
)

object Gen3Games {
    val uniqueLayouts: List<Gen3GameConfig> = listOf(
        Gen3Layouts.EMERALD_US_LAYOUT,
        Gen3Layouts.FRLG_US_LAYOUT,
        Gen3Layouts.RS_US_LAYOUT,
        Gen3Layouts.RS_EU_LAYOUT,
        Gen3Layouts.EMERALD_JP_LAYOUT,
        Gen3Layouts.RS_JP_LAYOUT,
        Gen3Layouts.FRLG_JP_LAYOUT
    )

    val byCode: Map<String, Gen3GameConfig> = mapOf(
        // English (USA/EU)
        "AXVE" to Gen3Layouts.RS_US_LAYOUT.copy(code = "AXVE", name = "Ruby (USA)", shortName = "Ruby US", version = Gen3Version.RUBY),
        "AXPE" to Gen3Layouts.RS_US_LAYOUT.copy(code = "AXPE", name = "Sapphire (USA)", shortName = "Sapphire US", version = Gen3Version.SAPPHIRE),
        "BPEE" to Gen3Layouts.EMERALD_US_LAYOUT.copy(code = "BPEE", name = "Emerald (USA)", shortName = "Emerald US", version = Gen3Version.EMERALD),
        "BPRE" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPRE", name = "FireRed (USA)", shortName = "FireRed US", version = Gen3Version.FIRERED),
        "BPGE" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPGE", name = "LeafGreen (USA)", shortName = "LeafGreen US", version = Gen3Version.LEAFGREEN),

        // Deutsch
        "AXVD" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXVD", name = "Rubin (Germany)", shortName = "Rubin DE", version = Gen3Version.RUBY),
        "AXPD" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXPD", name = "Saphir (Germany)", shortName = "Saphir DE", version = Gen3Version.SAPPHIRE),
        "BPED" to Gen3Layouts.EMERALD_US_LAYOUT.copy(code = "BPED", name = "Smaragd (Germany)", shortName = "Smaragd DE", version = Gen3Version.EMERALD),
        "BPRD" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPRD", name = "Feuerrote (Germany)", shortName = "FireRed DE", seedAddr = Gen3Layouts.FRLG_DE_SEED, version = Gen3Version.FIRERED),
        "BPGD" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPGD", name = "Blattgruene (Germany)", shortName = "LeafGreen DE", seedAddr = Gen3Layouts.FRLG_DE_SEED, version = Gen3Version.LEAFGREEN),

        // French
        "AXVF" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXVF", name = "Rubis (France)", shortName = "Rubis FR", version = Gen3Version.RUBY),
        "AXPF" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXPF", name = "Saphir (France)", shortName = "Saphir FR", version = Gen3Version.SAPPHIRE),
        "BPEF" to Gen3Layouts.EMERALD_US_LAYOUT.copy(code = "BPEF", name = "Emeraude (France)", shortName = "Emeraude FR", version = Gen3Version.EMERALD),
        "BPRF" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPRF", name = "RougeFeu (France)", shortName = "FireRed FR", version = Gen3Version.FIRERED),
        "BPGF" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPGF", name = "VertFeuille (France)", shortName = "LeafGreen FR", version = Gen3Version.LEAFGREEN),

        // Italian
        "AXVI" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXVI", name = "Rubino (Italy)", shortName = "Rubino IT", version = Gen3Version.RUBY),
        "AXPI" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXPI", name = "Zaffiro (Italy)", shortName = "Zaffiro IT", version = Gen3Version.SAPPHIRE),
        "BPEI" to Gen3Layouts.EMERALD_US_LAYOUT.copy(code = "BPEI", name = "Smeraldo (Italy)", shortName = "Smeraldo IT", version = Gen3Version.EMERALD),
        "BPRI" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPRI", name = "RossoFuoco (Italy)", shortName = "FireRed IT", version = Gen3Version.FIRERED),
        "BPGI" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPGI", name = "VerdeFoglia (Italy)", shortName = "LeafGreen IT", version = Gen3Version.LEAFGREEN),

        // Spanish
        "AXVS" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXVS", name = "Rubí (Spain)", shortName = "Rubi ES", version = Gen3Version.RUBY),
        "AXPS" to Gen3Layouts.RS_EU_LAYOUT.copy(code = "AXPS", name = "Safiro (Spain)", shortName = "Safiro ES", version = Gen3Version.SAPPHIRE),
        "BPES" to Gen3Layouts.EMERALD_US_LAYOUT.copy(code = "BPES", name = "Esmeralda (Spain)", shortName = "Esmeralda ES", version = Gen3Version.EMERALD),
        "BPRS" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPRS", name = "RojoFuego (Spain)", shortName = "FireRed ES", version = Gen3Version.FIRERED),
        "BPGS" to Gen3Layouts.FRLG_US_LAYOUT.copy(code = "BPGS", name = "VerdeHoja (Spain)", shortName = "LeafGreen ES", version = Gen3Version.LEAFGREEN),

        // Japanese
        "AXVJ" to Gen3Layouts.RS_JP_LAYOUT.copy(code = "AXVJ", name = "Ruby (Japan)", shortName = "Ruby JP", version = Gen3Version.RUBY),
        "AXPJ" to Gen3Layouts.RS_JP_LAYOUT.copy(code = "AXPJ", name = "Sapphire (Japan)", shortName = "Sapphire JP", version = Gen3Version.SAPPHIRE),
        "BPEJ" to Gen3Layouts.EMERALD_JP_LAYOUT.copy(code = "BPEJ", name = "Emerald (Japan)", shortName = "Emerald JP", version = Gen3Version.EMERALD),
        "BPRJ" to Gen3Layouts.FRLG_JP_LAYOUT.copy(code = "BPRJ", name = "FireRed (Japan)", shortName = "FireRed JP", version = Gen3Version.FIRERED),
        "BPGJ" to Gen3Layouts.FRLG_JP_LAYOUT.copy(code = "BPGJ", name = "LeafGreen (Japan)", shortName = "LeafGreen JP", version = Gen3Version.LEAFGREEN)
    )

    internal fun findConfirmedLayout(identity: GameIdentity): Gen3GameConfig? {
        // Existing tables describe the original layout. Additional revisions need their own fixtures.
        return if (identity.revision == 0) findByGameCode(identity.gameCode) else null
    }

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