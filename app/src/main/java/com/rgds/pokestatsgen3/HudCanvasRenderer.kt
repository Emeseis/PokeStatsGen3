package com.rgds.pokestatsgen3

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Locale

object HudCanvasRenderer {
    const val WIDTH = HudLayout.WIDTH
    const val HEIGHT = HudLayout.HEIGHT

    private const val COLOR_BG = 0xFF0B101D.toInt()
    private const val COLOR_CARD = 0xFF141B2D.toInt()
    private const val COLOR_ROW_EVEN = 0xFF141B2D.toInt()
    private const val COLOR_ROW_ODD = 0xFF1A233A.toInt()
    private const val COLOR_ROW_BLOCKED_EVEN = 0xFF0E1422.toInt()
    private const val COLOR_ROW_BLOCKED_ODD = 0xFF111828.toInt()
    private const val COLOR_BORDER = 0xFF273654.toInt()
    private const val COLOR_TEXT_PRIMARY = 0xFFF1F5F9.toInt()
    private const val COLOR_TEXT_SECONDARY = 0xFFB8C4D9.toInt()
    private const val COLOR_TEXT_MUTED = 0xFF7D8DA8.toInt()
    private const val COLOR_DARK_TEXT = 0xFF111111.toInt()
    private const val COLOR_ACCENT = 0xFF56B6F7.toInt()
    private const val COLOR_CYAN = 0xFF4FC3F7.toInt()
    private const val COLOR_GREEN = 0xFF69F0AE.toInt()
    private const val COLOR_RED_SOFT = 0xFFEF9A9A.toInt()
    private const val COLOR_GOLD = 0xFFFFD54F.toInt()
    private const val COLOR_AMBER = 0xFFFFB74D.toInt()
    private const val COLOR_SHINY_BG = 0xFF2A220F.toInt()
    private const val COLOR_AUTO_ON_BG = 0xFF183229.toInt()
    private const val COLOR_CLOSE_BG = 0xFF331820.toInt()
    private const val COLOR_FOE = 0xFFFF7043.toInt()
    private const val COLOR_FOE_MUTED = 0xFFB24C2D.toInt()
    private const val COLOR_GAME_EMERALD = 0xFF10B981.toInt()
    private const val COLOR_GAME_RUBY = 0xFFEF4444.toInt()
    private const val COLOR_GAME_SAPPHIRE = 0xFF3B82F6.toInt()
    private const val COLOR_GAME_FIRERED = 0xFFFF7043.toInt()
    private const val COLOR_GAME_LEAFGREEN = 0xFFA3E635.toInt()
    private const val COLOR_MAP_TAB = 0xFF009999.toInt()
    private const val COLOR_MAP_TAB_MUTED = 0xFF006B6B.toInt()
    private const val COLOR_MAP_TAB_TEXT = 0xFF26B8B8.toInt()
    private const val COLOR_METHOD_WALK = 0xFF6BB37E.toInt()
    private const val COLOR_METHOD_SURF = 0xFF5CA4E0.toInt()
    private const val COLOR_METHOD_OLD_ROD = 0xFFC49A6C.toInt()
    private const val COLOR_METHOD_GOOD_ROD = 0xFFD98276.toInt()
    private const val COLOR_METHOD_SUPER_ROD = 0xFFA78BFA.toInt()
    private const val COLOR_METHOD_ROCK_SMASH = 0xFFA6343A.toInt()
    private const val COLOR_METHOD_ROCK_SMASH_TEXT = 0xFFD96B70.toInt()
    private const val COLOR_AMBER_MUTED = 0xFFB47B2B.toInt()
    private const val COLOR_BAR_TRACK = 0xFF1F2B47.toInt()

    // Multiplier text colors calibrated for dark card surfaces
    private const val COLOR_MULT_4X = 0xFFA3E635.toInt()
    private const val COLOR_MULT_2X = 0xFF34D399.toInt()
    private const val COLOR_MULT_HALF = 0xFFF87171.toInt()
    private const val COLOR_MULT_QUARTER = 0xFFDC2626.toInt()
    private const val COLOR_MULT_ZERO = 0xFF94A3B8.toInt()

    private val TAB_LABELS = arrayOf("WILD", "P1", "P2", "P3", "P4", "P5", "P6", "MAP")
    private val STAT_LABELS = arrayOf("HP", "Attack", "Defense", "Sp. Atk", "Sp. Def", "Speed")

    private val TYPE_COLORS = intArrayOf(
        0xFFC6C6A7.toInt(), // NORMAL
        0xFFFF8A4C.toInt(), // FIRE
        0xFF60A5FA.toInt(), // WATER
        0xFFFACC15.toInt(), // ELECTRIC
        0xFF6EE76B.toInt(), // GRASS
        0xFF67E8F9.toInt(), // ICE
        0xFFE06055.toInt(), // FIGHTING
        0xFFC074D8.toInt(), // POISON
        0xFFE2C275.toInt(), // GROUND
        0xFFA5B4FC.toInt(), // FLYING
        0xFFF472B6.toInt(), // PSYCHIC
        0xFFB8C93A.toInt(), // BUG
        0xFFC9B468.toInt(), // ROCK
        0xFF9B88D9.toInt(), // GHOST
        0xFF8B74FF.toInt(), // DRAGON
        0xFFA8907F.toInt(), // DARK
        0xFFB8C4D4.toInt()  // STEEL
    )

    private fun HudRect.toRectF() = RectF(left, top, right, bottom)

    private val tabRects = HudLayout.tabRects.map { it.toRectF() }
    private val gameBadgeRect = HudLayout.gameBadgeRect.toRectF()
    private val closeRect = HudLayout.closeRect.toRectF()
    private val headerRect = HudLayout.headerRect.toRectF()
    private val shinyBadgeRect = HudLayout.shinyBadgeRect.toRectF()
    private val statsCardRect = HudLayout.statsCardRect.toRectF()
    private val typeDefenseCardRect = HudLayout.typeDefenseCardRect.toRectF()
    private val typeDefenseBodyRect = HudLayout.typeDefenseBodyRect.toRectF()
    private val mapCardRect = HudLayout.mapCardRect.toRectF()
    private val mapBodyRect = HudLayout.mapBodyRect.toRectF()
    private val repelPillRect = HudLayout.repelPillRect.toRectF()

    private val autoModeRect = HudLayout.autoModeRect.toRectF()
    private val brightnessRect = HudLayout.brightnessRect.toRectF()
    private val sleepRect = HudLayout.sleepRect.toRectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val sansTypeface: Typeface? by lazy {
        runCatching {
            Typeface.DEFAULT ?: Typeface.createFromFile("/system/fonts/Roboto-Regular.ttf")
        }.getOrNull()
    }
    private val sansBoldTypeface: Typeface? by lazy {
        runCatching {
            Typeface.DEFAULT_BOLD ?: sansTypeface?.let { Typeface.create(it, Typeface.BOLD) }
        }.getOrNull()
    }
    private val monoTypeface: Typeface? by lazy {
        runCatching {
            Typeface.MONOSPACE ?: Typeface.createFromFile("/system/fonts/DroidSansMono.ttf")
        }.getOrNull()
    }
    private val monoBoldTypeface: Typeface? by lazy {
        runCatching {
            val base = monoTypeface ?: sansTypeface
            if (base != null) Typeface.create(base, Typeface.BOLD) else sansBoldTypeface
        }.getOrNull()
    }

    fun draw(canvas: Canvas, state: OverlayUiState) {
        if (state.brightnessMode == BrightnessMode.SLEEP) {
            canvas.drawColor(Color.BLACK)
            return
        }

        canvas.drawColor(COLOR_BG)

        // 1. Top tabs
        for (i in TAB_LABELS.indices) {
            val rect = tabRects[i]
            val selected = (i == state.selectedTab)
            val mon = when (i) {
                HudSessionState.WILD_TAB -> state.enemy
                HudSessionState.MAP_TAB -> null
                else -> state.party.getOrNull(i - 1)
            }
            val available = when (i) {
                HudSessionState.WILD_TAB -> state.enemy != null
                HudSessionState.MAP_TAB -> state.mapValid
                else -> mon != null
            }

            var bg = COLOR_CARD
            var border = COLOR_BORDER
            var fg = COLOR_TEXT_MUTED
            when (i) {
                HudSessionState.WILD_TAB -> {
                    val isWildShiny = state.anyEnemyShiny || (mon?.isShiny == true)
                    val isTrainer = state.battleKind == BattleKind.TRAINER
                    val tabAccent = if (isTrainer) COLOR_FOE else COLOR_AMBER
                    val tabMuted = if (isTrainer) COLOR_FOE_MUTED else COLOR_AMBER_MUTED
                    when {
                        selected && isWildShiny -> {
                            bg = COLOR_GOLD; border = COLOR_GOLD; fg = COLOR_DARK_TEXT
                        }
                        selected -> {
                            bg = tabAccent; border = tabAccent; fg = COLOR_DARK_TEXT
                        }
                        isWildShiny -> {
                            bg = COLOR_CARD; border = COLOR_GOLD; fg = COLOR_GOLD
                        }
                        mon != null && state.inBattle -> {
                            bg = COLOR_CARD; border = tabAccent; fg = tabAccent
                        }
                        mon != null -> {
                            bg = COLOR_CARD; border = tabMuted; fg = tabAccent
                        }
                    }
                }
                HudSessionState.MAP_TAB -> {
                    when {
                        selected -> {
                            bg = COLOR_MAP_TAB; border = COLOR_MAP_TAB; fg = COLOR_BG
                        }
                        available -> {
                            bg = COLOR_CARD; border = COLOR_MAP_TAB_MUTED; fg = COLOR_MAP_TAB_TEXT
                        }
                    }
                }
                else -> {
                    when {
                        selected -> {
                            bg = COLOR_ACCENT; border = COLOR_ACCENT; fg = COLOR_BG
                        }
                        available -> {
                            bg = COLOR_CARD; border = COLOR_BORDER; fg = COLOR_TEXT_PRIMARY
                        }
                    }
                }
            }

            val alpha = if (available || selected) 255 else 90
            drawPill(canvas, rect, 8f, bg, border, alpha)
            val tabLabel = if (i == HudSessionState.WILD_TAB) {
                if (state.enemyCount > 1 && state.inBattle) {
                    val prefix = if (state.battleKind == BattleKind.TRAINER) "F" else "W"
                    "$prefix ${state.selectedEnemyIndex + 1}/${state.enemyCount}"
                } else {
                    when (state.battleKind) {
                        BattleKind.TRAINER -> "FOE"
                        BattleKind.WILD -> "WILD"
                        BattleKind.NONE -> "NONE"
                    }
                }
            } else {
                TAB_LABELS[i]
            }
            drawCenteredText(canvas, tabLabel, rect, fg, 12f, sansBoldTypeface, alpha)
        }

        val gameColor = resolveGameColor(state.gameVersion, state.gameShortName)
        drawGameTitleIndicator(canvas, state.gameShortName, gameColor)

        drawPill(canvas, closeRect, 8f, COLOR_CLOSE_BG, COLOR_RED_SOFT, 255)
        drawCenteredText(canvas, "\u00D7", closeRect, COLOR_RED_SOFT, 18f, sansBoldTypeface, 255)

        if (state.selectedTab == HudSessionState.MAP_TAB) {
            drawMapHeaderCard(canvas, state)
            drawMapEncountersCard(canvas, state)
        } else {
            drawPokemonBody(canvas, state)
        }

        // 4. Footer buttons
        val autoLabel = if (state.autoModeEnabled) "Auto: ON" else "Auto: OFF"
        drawPill(
            canvas,
            autoModeRect,
            8f,
            if (state.autoModeEnabled) COLOR_AUTO_ON_BG else COLOR_CARD,
            if (state.autoModeEnabled) COLOR_GREEN else COLOR_BORDER,
            255
        )
        drawCenteredText(
            canvas,
            autoLabel,
            autoModeRect,
            if (state.autoModeEnabled) COLOR_GREEN else COLOR_TEXT_SECONDARY,
            12f,
            sansBoldTypeface,
            255
        )

        drawPill(canvas, brightnessRect, 8f, COLOR_CARD, COLOR_ACCENT, 255)
        drawCenteredText(canvas, "Brightness: ${state.activeBrightnessMode.label}", brightnessRect, COLOR_ACCENT, 12f, sansBoldTypeface, 255)

        drawPill(canvas, sleepRect, 8f, COLOR_CARD, COLOR_BORDER, 255)
        drawCenteredText(canvas, "Turn Off Screen", sleepRect, COLOR_TEXT_SECONDARY, 12f, sansBoldTypeface, 255)
    }

    private fun drawPokemonBody(canvas: Canvas, state: OverlayUiState) {
        // 2. Active Pokemon Header Card
        val activeMon = if (state.selectedTab == HudSessionState.WILD_TAB) state.enemy else state.party.getOrNull(state.selectedTab - 1)
        val shiny = activeMon?.isShiny == true
        drawPill(
            canvas,
            headerRect,
            10f,
            if (shiny) COLOR_SHINY_BG else COLOR_CARD,
            if (shiny) COLOR_GOLD else COLOR_BORDER,
            255
        )

        if (activeMon == null) {
            val hasParty = state.party.any { it != null }
            val msg = when {
                state.selectedTab == HudSessionState.WILD_TAB -> "No active battle"
                !hasParty -> "No Pok\u00E9mon in Party"
                else -> "Empty slot"
            }
            val subMsg = if (state.selectedTab != HudSessionState.WILD_TAB && !hasParty) {
                "Waiting for first Pok\u00E9mon..."
            } else {
                "Waiting for valid Pok\u00E9mon..."
            }
            drawText(canvas, msg, 24f, 84f, COLOR_TEXT_PRIMARY, 17f, sansBoldTypeface, Paint.Align.LEFT)
            drawText(canvas, subMsg, 24f, 110f, COLOR_TEXT_MUTED, 12f, monoTypeface, Paint.Align.LEFT)
        } else {
            val rightEdge = if (shiny) {
                drawPill(canvas, shinyBadgeRect, 6f, COLOR_GOLD, COLOR_GOLD, 255)
                drawCenteredText(canvas, "★ SHINY", shinyBadgeRect, COLOR_DARK_TEXT, 11f, sansBoldTypeface, 255)
                shinyBadgeRect.left - 10f
            } else {
                616f
            }
            val natureWidth = drawNatureRightAligned(canvas, activeMon.nature, rightEdge, 82f)
            val lvStr = "Lv ${activeMon.level}"
            drawText(canvas, lvStr, rightEdge - natureWidth - 12f, 82f, COLOR_CYAN, 14f, sansBoldTypeface, Paint.Align.RIGHT)
            val lvWidth = textPaint.measureText(lvStr)
            val lvLeftX = rightEdge - natureWidth - 12f - lvWidth

            val showWildDexIcon = state.selectedTab == HudSessionState.WILD_TAB &&
                state.battleKind == BattleKind.WILD &&
                state.enemyDexStatus != DexStatus.UNKNOWN &&
                !activeMon.isEgg
            val titleStartX = if (showWildDexIcon) {
                drawPokeballStatusIcon(canvas, state.enemyDexStatus, 28f, 77f, 5.2f)
                40f
            } else {
                24f
            }
            val preview = state.selectedTab == HudSessionState.WILD_TAB && state.enemyIsPreview
            val title = (if (preview) "NEXT " else "") + activeMon.speciesName.uppercase()
            val types = if (!activeMon.isEgg) Gen3TypeChart.getTypes(activeMon.speciesId) else null
            val suffixWidth = measureHeaderTypesWidth(types, activeMon.isEgg)

            var titleSize = 17f
            textPaint.typeface = sansBoldTypeface
            textPaint.textSize = titleSize
            var titleWidth = textPaint.measureText(title)
            val maxTitleRight = lvLeftX - 10f
            val neededExtra = if (suffixWidth > 0f) 10f + suffixWidth else 0f
            while (titleSize > 12f && titleStartX + titleWidth + neededExtra > maxTitleRight) {
                titleSize -= 1f
                textPaint.textSize = titleSize
                titleWidth = textPaint.measureText(title)
            }

            drawText(canvas, title, titleStartX, 83f, COLOR_TEXT_PRIMARY, titleSize, sansBoldTypeface, Paint.Align.LEFT)
            drawHeaderTypes(canvas, types, activeMon.isEgg, titleStartX + titleWidth + 10f, 82f)

            drawPokemonHeaderSecondLine(canvas, activeMon, state)
        }

        // 3. Stats Table Card (Left) + Type Defenses Card (Right)
        drawStatsCard(canvas, activeMon)
        drawTypeDefensesCard(canvas, activeMon, state)
    }

    private fun drawPokemonHeaderSecondLine(canvas: Canvas, activeMon: DecodedPokemon, state: OverlayUiState) {
        val baseline = 111f
        val leftX = 24f
        val rightX = 616f
        val maxTotalWidth = rightX - leftX

        if (state.showTechnicalInfo) {
            val leftText = "PID: %s  TID: %05d  SID: %05d".format(
                Locale.US,
                activeMon.pidHex,
                activeMon.tid,
                activeMon.sid
            )
            val rightText = formatRngFrameLabel(state.rngFrame)
            val leftRuns = listOf(TextRun(leftText, COLOR_TEXT_SECONDARY, bold = false, mono = true))
            val rightRuns = if (rightText.isNotEmpty()) {
                listOf(TextRun(rightText, COLOR_CYAN, bold = true, mono = true))
            } else {
                emptyList()
            }
            var size = 11f
            while (size > 9f) {
                val leftW = measureRuns(leftRuns, size)
                val rightW = if (rightRuns.isNotEmpty()) measureRuns(rightRuns, size) + 12f else 0f
                if (leftW + rightW <= maxTotalWidth) break
                size -= 0.5f
            }
            drawRuns(canvas, leftRuns, leftX, baseline, size)
            if (rightRuns.isNotEmpty()) {
                drawRuns(canvas, rightRuns, rightX - measureRuns(rightRuns, size), baseline, size)
            }
            return
        }

        if (activeMon.isEgg) {
            val itemName = Gen3ItemTable.getName(activeMon.heldItem)
            val leftRuns = mutableListOf(TextRun("Pok\u00E9mon Egg", COLOR_TEXT_SECONDARY, bold = true))
            if (itemName != null) {
                leftRuns.add(TextRun("  \u00B7  ", COLOR_TEXT_MUTED, bold = true))
                leftRuns.add(TextRun("Item: ", COLOR_TEXT_SECONDARY, bold = true))
                leftRuns.add(TextRun(itemName, COLOR_AMBER, bold = true))
            }
            drawRuns(canvas, leftRuns, leftX, baseline, 12f)
            return
        }

        val profile = Gen3TypeChart.getDefenseProfile(activeMon.speciesId, activeMon.abilitySlot)
        val abilityName = profile?.appliedAbility?.displayName
            ?: Gen3AbilityTable.getAbilityName(activeMon.speciesId, activeMon.abilitySlot)
        val abilityColor = when {
            profile?.appliedAbility != null -> COLOR_CYAN
            abilityName != null -> COLOR_TEXT_PRIMARY
            else -> COLOR_TEXT_MUTED
        }
        val itemName = Gen3ItemTable.getName(activeMon.heldItem)
        val isWildMon = state.selectedTab == HudSessionState.WILD_TAB && state.battleKind == BattleKind.WILD
        val evYield = SpeciesTable.getEvYield(activeMon.speciesId)

        val leftRuns = mutableListOf(
            TextRun("Ability: ", COLOR_TEXT_SECONDARY, bold = true),
            TextRun(abilityName ?: "\u2014", abilityColor, bold = true)
        )
        if (itemName != null) {
            leftRuns.add(TextRun("  \u00B7  ", COLOR_TEXT_MUTED, bold = true))
            if (isWildMon) {
                leftRuns.add(TextRun("\u2605 Item: $itemName", COLOR_GOLD, bold = true))
            } else {
                leftRuns.add(TextRun("Item: ", COLOR_TEXT_SECONDARY, bold = true))
                leftRuns.add(TextRun(itemName, COLOR_AMBER, bold = true))
            }
        }
        val rightRuns = listOf(
            TextRun("EV Yield: ", COLOR_TEXT_SECONDARY, bold = true),
            TextRun(evYield, COLOR_TEXT_PRIMARY, bold = true)
        )

        var size = 12f
        while (size > 9.5f && measureRuns(leftRuns, size) + measureRuns(rightRuns, size) + 14f > maxTotalWidth) {
            size -= 0.5f
        }
        drawRuns(canvas, leftRuns, leftX, baseline, size)
        drawRuns(canvas, rightRuns, rightX - measureRuns(rightRuns, size), baseline, size)
    }

    private fun drawMapHeaderCard(canvas: Canvas, state: OverlayUiState) {
        drawPill(canvas, headerRect, 10f, COLOR_CARD, COLOR_BORDER, 255)
        val mapState = state.mapState
        if (!state.mapValid || mapState == null) {
            drawText(canvas, "OVERWORLD MAP", 24f, 84f, COLOR_TEXT_PRIMARY, 17f, sansBoldTypeface, Paint.Align.LEFT)
            drawText(canvas, "Waiting for valid map coordinates...", 24f, 110f, COLOR_TEXT_MUTED, 12f, monoTypeface, Paint.Align.LEFT)
            return
        }

        val rightLimitX = drawMapHeaderBadges(canvas, state, mapState)

        val title = mapState.mapName.uppercase()
        var titleSize = 17f
        textPaint.typeface = sansBoldTypeface
        textPaint.textSize = titleSize
        val maxWidth = (rightLimitX - 12f) - 24f
        while (titleSize > 12f && textPaint.measureText(title) > maxWidth) {
            titleSize -= 1f
            textPaint.textSize = titleSize
        }
        drawText(canvas, title, 24f, 82f, COLOR_TEXT_PRIMARY, titleSize, sansBoldTypeface, Paint.Align.LEFT)

        val methods = mapState.availableMethods
        if (methods.isEmpty()) {
            drawText(canvas, "Safe area \u2014 no wild encounters", 24f, 110f, COLOR_TEXT_MUTED, 12f, monoTypeface, Paint.Align.LEFT)
        } else {
            for ((method, rect) in HudLayout.methodPillRects(methods)) {
                val selected = method == mapState.selectedMethod
                val methodColor = resolveMethodColor(method)
                val isDarkMethod = method == EncounterMethod.ROCK_SMASH
                val selectedFg = if (isDarkMethod) COLOR_TEXT_PRIMARY else COLOR_BG
                val unselectedBorder = withAlpha(methodColor, if (isDarkMethod) 175 else 110)
                val unselectedFg = if (isDarkMethod) COLOR_METHOD_ROCK_SMASH_TEXT else withAlpha(methodColor, 215)
                val rectF = rect.toRectF()
                drawPill(
                    canvas,
                    rectF,
                    6f,
                    if (selected) methodColor else COLOR_ROW_ODD,
                    if (selected) methodColor else unselectedBorder,
                    255
                )
                drawCenteredText(
                    canvas,
                    method.shortLabel,
                    rectF,
                    if (selected) selectedFg else unselectedFg,
                    11f,
                    sansBoldTypeface,
                    255
                )
            }
            drawRepelPill(canvas, mapState)
        }
    }

    private fun drawMapHeaderBadges(canvas: Canvas, state: OverlayUiState, mapState: ResolvedMapMethod): Float {
        if (state.inBattle) {
            val tag = "IN BATTLE"
            val tagColor = if (state.battleKind == BattleKind.TRAINER) COLOR_FOE else COLOR_AMBER
            textPaint.typeface = monoBoldTypeface
            textPaint.textSize = 11f
            val w = textPaint.measureText(tag)
            drawText(canvas, tag, 616f, 81f, tagColor, 11f, monoBoldTypeface, Paint.Align.RIGHT)
            return 616f - w
        }
        val badges = mapState.activeBadges
        if (badges.isEmpty()) {
            val tag = "MAP ${mapState.mapGroup}:${mapState.mapNum}"
            textPaint.typeface = monoBoldTypeface
            textPaint.textSize = 11f
            val w = textPaint.measureText(tag)
            drawText(canvas, tag, 616f, 81f, COLOR_TEXT_MUTED, 11f, monoBoldTypeface, Paint.Align.RIGHT)
            return 616f - w
        }

        var rightX = 620f
        textPaint.typeface = sansBoldTypeface
        textPaint.textSize = 10f
        for (badge in badges.asReversed()) {
            val pillW = textPaint.measureText(badge) + 14f
            val rect = RectF(rightX - pillW, 64f, rightX, 85f)
            val isHighlight = badge.startsWith("\u2605") || badge == "SWARM!"
            val bg = if (isHighlight) COLOR_SHINY_BG else COLOR_ROW_ODD
            val border = when {
                isHighlight -> COLOR_GOLD
                badge == "WHITE FLUTE" -> COLOR_TEXT_PRIMARY
                badge == "BLACK FLUTE" -> COLOR_TEXT_MUTED
                badge == "CLEANSE TAG" -> COLOR_AMBER
                else -> COLOR_CYAN
            }
            drawPill(canvas, rect, 6f, bg, border, 255)
            drawCenteredText(canvas, badge, rect, border, 10f, sansBoldTypeface, 255)
            rightX -= (pillW + 6f)
        }
        return rightX
    }

    private fun drawRepelPill(canvas: Canvas, mapState: ResolvedMapMethod) {
        if (!mapState.repelApplicable) {
            drawPill(canvas, repelPillRect, 6f, COLOR_CARD, COLOR_BORDER, 140)
            drawCenteredText(canvas, "Repel: N/A", repelPillRect, COLOR_TEXT_MUTED, 10.5f, sansBoldTypeface, 140)
            return
        }

        val (bg, border, fg, label) = when {
            mapState.repelMode == RepelMode.AUTO && mapState.repelSteps > 0 ->
                Quad(COLOR_AUTO_ON_BG, COLOR_GREEN, COLOR_GREEN, "Repel: ${mapState.repelSteps}")
            mapState.repelMode == RepelMode.AUTO ->
                Quad(COLOR_ROW_ODD, COLOR_BORDER, COLOR_TEXT_SECONDARY, "Repel: AUTO")
            mapState.repelMode == RepelMode.PREVIEW -> {
                val lvTxt = mapState.repelLevel?.toString() ?: "-"
                Quad(COLOR_SHINY_BG, COLOR_AMBER, COLOR_AMBER, "Repel: PREV $lvTxt")
            }
            else ->
                Quad(COLOR_CARD, COLOR_BORDER, COLOR_TEXT_MUTED, "Repel: OFF")
        }
        drawPill(canvas, repelPillRect, 6f, bg, border, 255)
        drawCenteredText(canvas, label, repelPillRect, fg, 10.5f, sansBoldTypeface, 255)
    }

    private fun drawMapEncountersCard(canvas: Canvas, state: OverlayUiState) {
        drawPill(canvas, mapCardRect, 10f, COLOR_CARD, COLOR_BORDER, 255)
        val mapState = state.mapState
        if (!state.mapValid || mapState == null) {
            drawCenteredText(canvas, "Waiting for map data...", mapBodyRect, COLOR_TEXT_MUTED, 13f, sansTypeface, 255)
            return
        }

        val displayEntries = mapState.entries + mapState.blockedEntries
        if (displayEntries.isEmpty()) {
            drawCenteredText(canvas, "No wild encounters in this area", mapBodyRect, COLOR_TEXT_MUTED, 14f, sansTypeface, 255)
            fillPaint.color = COLOR_BORDER
            canvas.drawRect(20f, 373f, 620f, 374.5f, fillPaint)
            val roamer = mapState.activeRoamer
            val (note, noteColor) = when {
                mapState.specialNote != null -> mapState.specialNote to COLOR_TEXT_MUTED
                roamer != null && !roamer.isOnCurrentMap ->
                    "\u2605 ${roamer.speciesName} Lv${roamer.level} @ ${roamer.mapName}" to COLOR_AMBER
                else -> "Move to a route, cave, or water tile" to COLOR_TEXT_MUTED
            }
            drawText(canvas, note, 24f, 398f, noteColor, 11f, sansTypeface, Paint.Align.LEFT)
            return
        }

        val headerY: Float
        val dividerY: Float
        val rowStartY: Float
        val rowsHeight: Float
        if (mapState.allBlockedByRepel) {
            val bannerRect = RectF(18f, 140f, 622f, 164f)
            drawPill(canvas, bannerRect, 6f, COLOR_SHINY_BG, COLOR_AMBER_MUTED, 255)
            textPaint.typeface = sansBoldTypeface
            textPaint.textSize = 11.5f
            val fm = textPaint.fontMetrics
            val bannerBaseline = bannerRect.centerY() - (fm.ascent + fm.descent) / 2f
            val lvStr = mapState.repelLevel?.toString() ?: "?"
            drawText(
                canvas,
                "Repel Lv $lvStr blocks all encounters",
                28f,
                bannerBaseline,
                COLOR_AMBER,
                11.5f,
                sansBoldTypeface,
                Paint.Align.LEFT
            )
            val unlockLv = mapState.maxUnlockLevel
            if (unlockLv != null) {
                drawText(
                    canvas,
                    "Need lead \u2264 Lv $unlockLv to unlock",
                    612f,
                    bannerBaseline,
                    COLOR_GOLD,
                    11.5f,
                    sansBoldTypeface,
                    Paint.Align.RIGHT
                )
            } else {
                drawText(
                    canvas,
                    "Tap Repel pill to switch OFF",
                    612f,
                    bannerBaseline,
                    COLOR_TEXT_SECONDARY,
                    11f,
                    sansTypeface,
                    Paint.Align.RIGHT
                )
            }
            headerY = 182f
            dividerY = 190f
            rowStartY = 193f
            rowsHeight = 178f
        } else {
            headerY = 158f
            dividerY = 168f
            rowStartY = 172f
            rowsHeight = 200f
        }

        val methodBarColor = resolveMethodColor(mapState.selectedMethod)
        if (displayEntries.size <= 7) {
            drawSingleColumnEncounters(canvas, displayEntries, mapState.dexValid, headerY, dividerY, rowStartY, rowsHeight, methodBarColor)
        } else {
            drawCompactTwoColumnEncounters(canvas, displayEntries, mapState.dexValid, headerY, dividerY, rowStartY, rowsHeight)
        }

        drawMapCardFooter(canvas, mapState)
    }

    private fun drawMapCardFooter(canvas: Canvas, mapState: ResolvedMapMethod) {
        fillPaint.color = COLOR_BORDER
        canvas.drawRect(20f, 373f, 620f, 374.5f, fillPaint)

        val totalBaseY = 398f
        val roamer = mapState.activeRoamer
        val remoteRoamer = if (roamer != null && !roamer.isOnCurrentMap) roamer else null
        val leftText = when {
            mapState.specialNote != null -> "\u2605 ${mapState.specialNote}"
            mapState.modifierSummary != null && remoteRoamer != null ->
                "${mapState.modifierSummary} \u00B7 ${remoteRoamer.speciesName} @ ${remoteRoamer.mapName}"
            mapState.modifierSummary != null -> mapState.modifierSummary
            remoteRoamer != null ->
                "\u2605 ${remoteRoamer.speciesName} Lv${remoteRoamer.level} @ ${remoteRoamer.mapName}"
            else -> "${mapState.entries.size} species \u00B7 ${mapState.selectedMethod?.label.orEmpty()}"
        }
        val leftColor = when {
            mapState.feebasRadar?.isFacingFeebasTile == true -> COLOR_GREEN
            mapState.specialNote != null -> COLOR_GOLD
            mapState.modifierSummary != null -> COLOR_CYAN
            remoteRoamer != null -> COLOR_AMBER
            else -> COLOR_TEXT_MUTED
        }

        val dexSuffix = if (mapState.dexValid && mapState.dexTotalCount > 0) {
            " \u00B7 Dex ${mapState.caughtCount}/${mapState.dexTotalCount}"
        } else {
            ""
        }
        val rightText: String
        val rightColor: Int
        when {
            mapState.blockedSpeciesCount > 0 || mapState.effectivePassRatePercent < 99.9 -> {
                val blockedSuffix = if (mapState.blockedSpeciesCount > 0) " (-${mapState.blockedSpeciesCount})" else ""
                rightText = "Eff: ${formatPercent(mapState.effectivePassRatePercent)}$blockedSuffix$dexSuffix"
                rightColor = if (mapState.effectivePassRatePercent < 50.0 || mapState.allBlockedByRepel) COLOR_AMBER else COLOR_CYAN
            }
            kotlin.math.abs(mapState.encounterRateMultiplier - 1.0) > 0.01 -> {
                rightText = if (dexSuffix.isNotEmpty()) {
                    "Enc ${formatRateMultiplier(mapState.encounterRateMultiplier)}$dexSuffix"
                } else {
                    "Enc Rate: ${formatRateMultiplier(mapState.encounterRateMultiplier)}"
                }
                rightColor = if (mapState.encounterRateMultiplier > 1.0) COLOR_GREEN else COLOR_RED_SOFT
            }
            mapState.dexValid && mapState.dexTotalCount > 0 -> {
                rightText = "Dex: ${mapState.caughtCount}/${mapState.dexTotalCount}"
                rightColor = if (mapState.caughtCount == mapState.dexTotalCount) COLOR_GREEN else COLOR_CYAN
            }
            mapState.modifierSummary != null -> {
                rightText = "${mapState.entries.size} species"
                rightColor = COLOR_TEXT_MUTED
            }
            else -> {
                rightText = "Base encounter rates"
                rightColor = COLOR_TEXT_MUTED
            }
        }

        val displayedRight = if (mapState.oddsEstimated) "~ $rightText" else rightText
        drawText(canvas, displayedRight, 616f, totalBaseY, rightColor, 11f, monoBoldTypeface, Paint.Align.RIGHT)
        textPaint.typeface = monoBoldTypeface
        textPaint.textSize = 11f
        val rightWidth = textPaint.measureText(displayedRight)
        val maxLeftWidth = (616f - rightWidth - 14f) - 24f
        var leftSize = 11f
        textPaint.typeface = sansTypeface
        textPaint.textSize = leftSize
        while (leftSize > 9f && textPaint.measureText(leftText) > maxLeftWidth) {
            leftSize -= 0.5f
            textPaint.textSize = leftSize
        }
        drawText(canvas, leftText, 24f, totalBaseY, leftColor, leftSize, sansTypeface, Paint.Align.LEFT)
    }

    private fun drawSingleColumnEncounters(
        canvas: Canvas,
        entries: List<ResolvedEncounterEntry>,
        dexValid: Boolean,
        headerY: Float = 158f,
        dividerY: Float = 168f,
        rowStartY: Float = 172f,
        rowsHeight: Float = 200f,
        defaultBarColor: Int = COLOR_MAP_TAB
    ) {
        val colName = if (dexValid) 38f else 24f
        val colTypes = 198f
        val colLv = 334f
        val colEv = 356f
        val colRate = 524f
        val barLeft = 536f
        val barRight = 616f

        drawText(canvas, "POK\u00C9MON", colName, headerY, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.LEFT)
        drawText(canvas, "TYPES", colTypes, headerY, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.LEFT)
        drawText(canvas, "LV", colLv, headerY, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "EV YIELD", colEv, headerY, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.LEFT)
        drawText(canvas, "RATE", colRate, headerY, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(20f, dividerY, 620f, dividerY + 1.5f, fillPaint)

        val rowHeight = (rowsHeight / entries.size).coerceAtMost(33f)

        for ((i, entry) in entries.withIndex()) {
            val top = rowStartY + i * rowHeight
            val bottom = top + rowHeight
            val blocked = entry.blockedByRepel
            fillPaint.color = when {
                blocked && i % 2 == 0 -> COLOR_ROW_BLOCKED_EVEN
                blocked -> COLOR_ROW_BLOCKED_ODD
                i % 2 == 0 -> COLOR_ROW_EVEN
                else -> COLOR_ROW_ODD
            }
            canvas.drawRect(18f, top, 622f, bottom, fillPaint)

            val baseline = top + (rowHeight + 10f) / 2f
            if (blocked) {
                val dimAlpha = 115
                if (dexValid) {
                    drawPokeballStatusIcon(canvas, entry.dexStatus, 28f, top + rowHeight / 2f, 4.3f, dimAlpha)
                }
                drawText(canvas, entry.speciesName, colName, baseline, withAlpha(COLOR_TEXT_PRIMARY, dimAlpha), 13f, sansBoldTypeface, Paint.Align.LEFT)
                drawCompactTypes(canvas, entry.primaryType, entry.secondaryType, colTypes, baseline, 11.5f, dimAlpha)
                drawText(canvas, formatLevelRange(entry.minLevel, entry.maxLevel), colLv, baseline, withAlpha(COLOR_CYAN, dimAlpha), 12.5f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(canvas, entry.evYield, colEv, baseline, withAlpha(COLOR_TEXT_SECONDARY, dimAlpha), 11.5f, monoTypeface, Paint.Align.LEFT)
                drawText(canvas, "0%", colRate, baseline, withAlpha(COLOR_RED_SOFT, 165), 13f, monoBoldTypeface, Paint.Align.RIGHT)

                val badgeRect = RectF(barLeft, top + (rowHeight - 16f) / 2f, barRight, top + (rowHeight + 16f) / 2f)
                drawPill(canvas, badgeRect, 4f, COLOR_BG, withAlpha(COLOR_AMBER_MUTED, 170), 255)
                drawCenteredText(canvas, "\u2264 Lv ${entry.maxLevel}", badgeRect, COLOR_AMBER, 10.5f, monoBoldTypeface, 210)
            } else {
                val rateColor = resolveDeltaColor(entry.deltaSign, defaultColor = COLOR_TEXT_PRIMARY)
                val barColor = resolveDeltaColor(entry.deltaSign, defaultColor = defaultBarColor)

                if (dexValid) {
                    drawPokeballStatusIcon(canvas, entry.dexStatus, 28f, top + rowHeight / 2f, 4.3f)
                }
                drawText(canvas, entry.speciesName, colName, baseline, COLOR_TEXT_PRIMARY, 13f, sansBoldTypeface, Paint.Align.LEFT)
                drawCompactTypes(canvas, entry.primaryType, entry.secondaryType, colTypes, baseline, 11.5f)
                drawText(canvas, formatLevelRange(entry.minLevel, entry.maxLevel), colLv, baseline, COLOR_CYAN, 12.5f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(canvas, entry.evYield, colEv, baseline, COLOR_TEXT_SECONDARY, 11.5f, monoTypeface, Paint.Align.LEFT)
                drawText(canvas, formatPercent(entry.effectivePercent), colRate, baseline, rateColor, 13f, monoBoldTypeface, Paint.Align.RIGHT)

                drawRateBar(canvas, barLeft, top + (rowHeight - 8f) / 2f, barRight, top + (rowHeight + 8f) / 2f, entry.effectivePercent, barColor)
            }
        }
    }

    private fun drawCompactTwoColumnEncounters(
        canvas: Canvas,
        entries: List<ResolvedEncounterEntry>,
        dexValid: Boolean,
        headerY: Float = 158f,
        dividerY: Float = 168f,
        rowStartY: Float = 172f,
        rowsHeight: Float = 200f
    ) {
        val leftNameX = if (dexValid) 35f else 22f
        val leftTypeX = if (dexValid) 146f else 142f
        val rightNameX = if (dexValid) 345f else 332f
        val rightTypeX = if (dexValid) 456f else 452f

        drawText(canvas, "POK\u00C9MON", leftNameX, headerY, COLOR_TEXT_MUTED, 10.5f, sansBoldTypeface, Paint.Align.LEFT)
        drawText(canvas, "LV", 228f, headerY, COLOR_TEXT_MUTED, 10.5f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "RATE", 308f, headerY, COLOR_TEXT_MUTED, 10.5f, sansBoldTypeface, Paint.Align.RIGHT)

        drawText(canvas, "POK\u00C9MON", rightNameX, headerY, COLOR_TEXT_MUTED, 10.5f, sansBoldTypeface, Paint.Align.LEFT)
        drawText(canvas, "LV", 538f, headerY, COLOR_TEXT_MUTED, 10.5f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "RATE", 616f, headerY, COLOR_TEXT_MUTED, 10.5f, sansBoldTypeface, Paint.Align.RIGHT)

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(20f, dividerY, 620f, dividerY + 1.5f, fillPaint)
        canvas.drawRect(319.5f, headerY - 14f, 321f, 370f, fillPaint)

        val rows = ((entries.size + 1) / 2).coerceIn(1, 6)
        val rowHeight = (rowsHeight / rows).coerceAtMost(33f)

        for (r in 0 until rows) {
            val top = rowStartY + r * rowHeight
            val bottom = top + rowHeight
            val leftEntry = entries.getOrNull(r)
            val rightEntry = entries.getOrNull(r + rows)

            fillPaint.color = when {
                leftEntry?.blockedByRepel == true && r % 2 == 0 -> COLOR_ROW_BLOCKED_EVEN
                leftEntry?.blockedByRepel == true -> COLOR_ROW_BLOCKED_ODD
                r % 2 == 0 -> COLOR_ROW_EVEN
                else -> COLOR_ROW_ODD
            }
            canvas.drawRect(18f, top, 316f, bottom, fillPaint)

            fillPaint.color = when {
                rightEntry?.blockedByRepel == true && r % 2 == 0 -> COLOR_ROW_BLOCKED_EVEN
                rightEntry?.blockedByRepel == true -> COLOR_ROW_BLOCKED_ODD
                r % 2 == 0 -> COLOR_ROW_EVEN
                else -> COLOR_ROW_ODD
            }
            canvas.drawRect(324f, top, 622f, bottom, fillPaint)

            val baseline = top + (rowHeight + 9f) / 2f
            val centerY = top + rowHeight / 2f

            leftEntry?.let { left ->
                if (dexValid) {
                    drawPokeballStatusIcon(canvas, left.dexStatus, 26f, centerY, 3.8f, if (left.blockedByRepel) 115 else 255)
                }
                drawCompactCell(canvas, left, leftNameX, leftTypeX, 228f, 308f, baseline)
            }
            rightEntry?.let { right ->
                if (dexValid) {
                    drawPokeballStatusIcon(canvas, right.dexStatus, 336f, centerY, 3.8f, if (right.blockedByRepel) 115 else 255)
                }
                drawCompactCell(canvas, right, rightNameX, rightTypeX, 538f, 616f, baseline)
            }
        }
    }

    private fun drawPokeballStatusIcon(
        canvas: Canvas,
        status: DexStatus,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Int = 255
    ) {
        when (status) {
            DexStatus.CAUGHT -> {
                val ballRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                fillPaint.color = withAlpha(0xFFEF5350.toInt(), alpha)
                canvas.drawArc(ballRect, 180f, 180f, true, fillPaint)
                fillPaint.color = withAlpha(COLOR_TEXT_PRIMARY, alpha)
                canvas.drawArc(ballRect, 0f, 180f, true, fillPaint)
                fillPaint.color = withAlpha(COLOR_BG, alpha)
                canvas.drawRect(cx - radius, cy - 0.8f, cx + radius, cy + 0.8f, fillPaint)
                canvas.drawCircle(cx, cy, radius * 0.42f, fillPaint)
                fillPaint.color = withAlpha(COLOR_TEXT_PRIMARY, alpha)
                canvas.drawCircle(cx, cy, radius * 0.24f, fillPaint)
                val prevStroke = strokePaint.strokeWidth
                strokePaint.strokeWidth = 0.9f
                strokePaint.color = withAlpha(COLOR_BG, alpha)
                canvas.drawCircle(cx, cy, radius, strokePaint)
                strokePaint.strokeWidth = prevStroke
            }
            DexStatus.SEEN -> {
                val prevStroke = strokePaint.strokeWidth
                strokePaint.strokeWidth = 1.1f
                strokePaint.color = withAlpha(COLOR_TEXT_MUTED, alpha)
                canvas.drawCircle(cx, cy, radius, strokePaint)
                canvas.drawLine(cx - radius, cy, cx - radius * 0.35f, cy, strokePaint)
                canvas.drawLine(cx + radius * 0.35f, cy, cx + radius, cy, strokePaint)
                canvas.drawCircle(cx, cy, radius * 0.32f, strokePaint)
                strokePaint.strokeWidth = prevStroke
            }
            DexStatus.UNSEEN -> {
                fillPaint.color = withAlpha(COLOR_BORDER, alpha)
                canvas.drawCircle(cx, cy, radius * 0.42f, fillPaint)
            }
            DexStatus.UNKNOWN -> Unit
        }
    }

    private fun drawCompactCell(
        canvas: Canvas,
        entry: ResolvedEncounterEntry,
        nameX: Float,
        typeX: Float,
        lvRightX: Float,
        rateRightX: Float,
        baseline: Float
    ) {
        if (entry.blockedByRepel) {
            val dimAlpha = 115
            drawText(canvas, entry.speciesName, nameX, baseline, withAlpha(COLOR_TEXT_PRIMARY, dimAlpha), 11.5f, sansBoldTypeface, Paint.Align.LEFT)
            drawCompactTypes(canvas, entry.primaryType, entry.secondaryType, typeX, baseline, 10f, dimAlpha)
            drawText(canvas, formatLevelRange(entry.minLevel, entry.maxLevel), lvRightX, baseline, withAlpha(COLOR_CYAN, dimAlpha), 11f, monoBoldTypeface, Paint.Align.RIGHT)
            drawText(canvas, "\u2264${entry.maxLevel}", rateRightX - 28f, baseline, withAlpha(COLOR_AMBER, 200), 10f, monoBoldTypeface, Paint.Align.RIGHT)
            drawText(canvas, "0%", rateRightX, baseline, withAlpha(COLOR_RED_SOFT, 165), 11f, monoBoldTypeface, Paint.Align.RIGHT)
        } else {
            val rateColor = resolveDeltaColor(entry.deltaSign, defaultColor = COLOR_TEXT_PRIMARY)
            drawText(canvas, entry.speciesName, nameX, baseline, COLOR_TEXT_PRIMARY, 11.5f, sansBoldTypeface, Paint.Align.LEFT)
            drawCompactTypes(canvas, entry.primaryType, entry.secondaryType, typeX, baseline, 10f)
            drawText(canvas, formatLevelRange(entry.minLevel, entry.maxLevel), lvRightX, baseline, COLOR_CYAN, 11f, monoBoldTypeface, Paint.Align.RIGHT)
            drawText(canvas, formatPercent(entry.effectivePercent), rateRightX, baseline, rateColor, 11.5f, monoBoldTypeface, Paint.Align.RIGHT)
        }
    }

    private fun drawCompactTypes(
        canvas: Canvas,
        primary: PokemonType?,
        secondary: PokemonType?,
        startX: Float,
        baseline: Float,
        sizeSp: Float,
        alpha: Int = 255
    ) {
        if (primary == null) return
        drawText(canvas, primary.shortCode, startX, baseline, withAlpha(TYPE_COLORS[primary.ordinal], alpha), sizeSp, monoBoldTypeface, Paint.Align.LEFT)
        if (secondary != null) {
            val x = startX + textPaint.measureText(primary.shortCode) + 3f
            drawText(canvas, "/", x, baseline, withAlpha(COLOR_TEXT_MUTED, alpha), sizeSp, monoTypeface, Paint.Align.LEFT)
            val x2 = x + textPaint.measureText("/") + 3f
            drawText(canvas, secondary.shortCode, x2, baseline, withAlpha(TYPE_COLORS[secondary.ordinal], alpha), sizeSp, monoBoldTypeface, Paint.Align.LEFT)
        }
    }

    private fun drawRateBar(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, percent: Double, fillColor: Int) {
        fillPaint.color = COLOR_BAR_TRACK
        canvas.drawRoundRect(left, top, right, bottom, 4f, 4f, fillPaint)
        val frac = (percent / 100.0).coerceIn(0.0, 1.0).toFloat()
        if (frac > 0f) {
            val fillRight = (left + (right - left) * frac).coerceAtLeast(left + 4f)
            fillPaint.color = fillColor
            canvas.drawRoundRect(left, top, fillRight, bottom, 4f, 4f, fillPaint)
        }
    }

    private fun resolveDeltaColor(deltaSign: Int, defaultColor: Int): Int {
        return when {
            deltaSign > 0 -> COLOR_GREEN
            deltaSign < 0 -> COLOR_RED_SOFT
            else -> defaultColor
        }
    }

    internal fun formatRateMultiplier(mult: Double): String = HudFormatting.formatRateMultiplier(mult)

    private data class Quad(val bg: Int, val border: Int, val fg: Int, val label: String)

    private data class TextRun(
        val text: String,
        val color: Int,
        val bold: Boolean = false,
        val mono: Boolean = false,
        val gapAfter: Float = 0f
    )

    private fun resolveTypeface(bold: Boolean, mono: Boolean): Typeface? {
        return when {
            mono && bold -> monoBoldTypeface
            mono -> monoTypeface
            bold -> sansBoldTypeface
            else -> sansTypeface
        }
    }

    private fun measureRuns(runs: List<TextRun>, sizeSp: Float): Float {
        var total = 0f
        textPaint.textSize = sizeSp
        for (run in runs) {
            textPaint.typeface = resolveTypeface(run.bold, run.mono)
            total += textPaint.measureText(run.text) + run.gapAfter
        }
        return total
    }

    private fun drawRuns(canvas: Canvas, runs: List<TextRun>, startX: Float, baselineY: Float, sizeSp: Float) {
        var x = startX
        for (run in runs) {
            val tf = resolveTypeface(run.bold, run.mono)
            drawText(canvas, run.text, x, baselineY, run.color, sizeSp, tf, Paint.Align.LEFT)
            x += textPaint.measureText(run.text) + run.gapAfter
        }
    }

    private fun resolvePokemonType(typeName: String): PokemonType? {
        return PokemonType.values().firstOrNull { it.name.equals(typeName, ignoreCase = true) }
    }

    internal fun formatRngFrameLabel(rngFrame: RngFrameInfo?): String =
        HudFormatting.formatRngFrameLabel(rngFrame)

    private fun formatLevelRange(minLv: Int, maxLv: Int): String {
        return if (minLv == maxLv) "Lv $minLv" else "$minLv-$maxLv"
    }

    internal fun formatPercent(percent: Double): String = HudFormatting.formatPercent(percent)

    fun hitTest(x: Float, y: Float, state: OverlayUiState): HudAction? = HudLayout.hitTest(x, y, state)

    private fun drawStatsCard(canvas: Canvas, activeMon: DecodedPokemon?) {
        drawPill(canvas, statsCardRect, 10f, COLOR_CARD, COLOR_BORDER, 255)
        val colXStat = 22f
        val colXVal = 132f
        val colXIv = 186f
        val colXEv = 242f
        val colXMod = 304f

        drawText(canvas, "STAT", colXStat, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.LEFT)
        drawText(canvas, "VAL", colXVal, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "IV", colXIv, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "EV", colXEv, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "MOD", colXMod, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(20f, 168f, 306f, 169.5f, fillPaint)

        val rowHeight = 33f
        val rowStartY = 172f
        val statVals = activeMon?.stats?.asList()
        val ivVals = activeMon?.ivs?.asList()
        val evVals = activeMon?.evs?.asList()
        val mods = activeMon?.nature?.modifiers

        for (i in 0 until 6) {
            val top = rowStartY + i * rowHeight
            val bottom = top + rowHeight
            fillPaint.color = if (i % 2 == 0) COLOR_ROW_EVEN else COLOR_ROW_ODD
            canvas.drawRect(18f, top, 308f, bottom, fillPaint)

            val baseline = top + 22f
            drawText(canvas, STAT_LABELS[i], colXStat, baseline, COLOR_TEXT_PRIMARY, 13f, sansTypeface, Paint.Align.LEFT)

            if (activeMon == null) {
                drawText(canvas, "-", colXVal, baseline, COLOR_TEXT_PRIMARY, 14f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(canvas, "-", colXIv, baseline, COLOR_TEXT_MUTED, 14f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(canvas, "-", colXEv, baseline, COLOR_TEXT_SECONDARY, 13f, monoTypeface, Paint.Align.RIGHT)
            } else {
                val valStr = statVals!![i].toString()
                val iv = ivVals!![i]
                val ev = evVals!![i]
                val mod = mods!![i]

                drawText(canvas, valStr, colXVal, baseline, COLOR_TEXT_PRIMARY, 14f, monoBoldTypeface, Paint.Align.RIGHT)
                val ivColor = when {
                    iv == 31 -> COLOR_GOLD
                    iv >= 28 -> COLOR_CYAN
                    iv == 0 -> COLOR_RED_SOFT
                    else -> COLOR_TEXT_PRIMARY
                }
                drawText(canvas, iv.toString(), colXIv, baseline, ivColor, 14f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(
                    canvas,
                    ev.toString(),
                    colXEv,
                    baseline,
                    if (ev > 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                    13f,
                    monoTypeface,
                    Paint.Align.RIGHT
                )
                if (mod.isNotEmpty()) {
                    val modColor = when (mod) {
                        "+10%" -> COLOR_GREEN
                        "-10%" -> COLOR_RED_SOFT
                        else -> COLOR_TEXT_MUTED
                    }
                    drawText(canvas, mod, colXMod, baseline, modColor, 12f, monoBoldTypeface, Paint.Align.RIGHT)
                }
            }
        }

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(20f, 373f, 306f, 374.5f, fillPaint)

        val totalBaseY = 398f
        drawText(canvas, "TOTAL", colXStat, totalBaseY, COLOR_ACCENT, 12f, sansBoldTypeface, Paint.Align.LEFT)
        val totalStatStr = activeMon?.stats?.total?.toString() ?: "-"
        val totalIvStr = activeMon?.ivs?.total?.toString() ?: "-"
        val totalEvStr = if (activeMon != null) "${activeMon.evs.total}/510" else "-/510"
        drawText(canvas, totalStatStr, colXVal, totalBaseY, COLOR_TEXT_PRIMARY, 13f, monoBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, totalIvStr, colXIv, totalBaseY, COLOR_CYAN, 13f, monoBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, totalEvStr, colXMod, totalBaseY, COLOR_TEXT_SECONDARY, 12f, monoTypeface, Paint.Align.RIGHT)
    }

    private fun drawTypeDefensesCard(canvas: Canvas, activeMon: DecodedPokemon?, state: OverlayUiState) {
        drawPill(canvas, typeDefenseCardRect, 10f, COLOR_CARD, COLOR_BORDER, 255)
        drawText(canvas, "BASE TYPE DEFENSES", 336f, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.LEFT)

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(334f, 168f, 620f, 169.5f, fillPaint)

        if (activeMon == null) {
            drawCenteredText(
                canvas,
                "-",
                typeDefenseBodyRect,
                COLOR_TEXT_MUTED,
                15f,
                monoBoldTypeface,
                255
            )
            fillPaint.color = COLOR_BORDER
            canvas.drawRect(334f, 373f, 620f, 374.5f, fillPaint)
            return
        }

        if (activeMon.isEgg) {
            val cycles = activeMon.friendship.coerceAtLeast(0)
            val booster = Gen3AbilityTable.findEggHatchBooster(state.party, state.gameVersion)
            val effectiveCycles = if (booster != null) (cycles + 1) / 2 else cycles
            val steps = effectiveCycles * 256
            val centerX = typeDefenseBodyRect.centerX()
            val centerY = typeDefenseBodyRect.centerY()

            if (cycles == 0) {
                drawText(canvas, "READY TO HATCH!", centerX, centerY - 8f, COLOR_GREEN, 15f, sansBoldTypeface, Paint.Align.CENTER)
                drawText(canvas, "Take a few steps", centerX, centerY + 14f, COLOR_TEXT_SECONDARY, 12f, sansTypeface, Paint.Align.CENTER)
            } else {
                val mainY = if (booster != null) centerY - 18f else centerY - 8f
                val subY = if (booster != null) centerY + 4f else centerY + 14f
                drawText(
                    canvas,
                    "HATCH IN ~%,d STEPS".format(Locale.US, steps),
                    centerX,
                    mainY,
                    COLOR_CYAN,
                    15f,
                    sansBoldTypeface,
                    Paint.Align.CENTER
                )
                drawText(
                    canvas,
                    "$cycles egg cycle${if (cycles == 1) "" else "s"} left",
                    centerX,
                    subY,
                    COLOR_TEXT_SECONDARY,
                    12f,
                    monoTypeface,
                    Paint.Align.CENTER
                )
                if (booster != null) {
                    drawText(
                        canvas,
                        "2\u00D7 speed ($booster)",
                        centerX,
                        centerY + 26f,
                        COLOR_GREEN,
                        12f,
                        sansBoldTypeface,
                        Paint.Align.CENTER
                    )
                }
            }
            fillPaint.color = COLOR_BORDER
            canvas.drawRect(334f, 373f, 620f, 374.5f, fillPaint)
            val eggFooter = if (booster != null) "256 steps/cycle \u00B7 Emerald 2\u00D7" else "256 steps/cycle"
            drawText(canvas, eggFooter, 336f, 398f, COLOR_TEXT_MUTED, 11f, sansTypeface, Paint.Align.LEFT)
            return
        }

        val profile = Gen3TypeChart.getDefenseProfile(activeMon.speciesId, activeMon.abilitySlot)
        if (profile == null) {
            fillPaint.color = COLOR_BORDER
            canvas.drawRect(334f, 373f, 620f, 374.5f, fillPaint)
            return
        }

        val bodyTop = typeDefenseBodyRect.top
        val bodyBottom = typeDefenseBodyRect.bottom
        val multRightX = 364f
        val typesStartX = 376f
        val colStep = 35f
        val colsPerRow = 6
        val fontSize = 13f

        val hasWeak = profile.weaknessBands.isNotEmpty()
        val hasRes = profile.resistanceBands.isNotEmpty()
        val noWeakHeader = !hasWeak

        val weakChunks = profile.weaknessBands.map { it to it.types.chunked(colsPerRow) }
        val resChunks = profile.resistanceBands.map { it to it.types.chunked(colsPerRow) }
        val totalLines = (if (noWeakHeader) 1 else weakChunks.sumOf { it.second.size }) + resChunks.sumOf { it.second.size }

        val availableHeight = bodyBottom - bodyTop
        val lineHeight = if (totalLines <= 6) 33f else (availableHeight / totalLines).coerceAtLeast(22f)
        val baselineOffset = if (lineHeight == 33f) 22f else (lineHeight + fontSize * 0.72f) / 2f

        var y = bodyTop
        var rowIndex = 0

        if (noWeakHeader) {
            val rowBottom = (y + lineHeight).coerceAtMost(bodyBottom)
            fillPaint.color = if (rowIndex % 2 == 0) COLOR_ROW_EVEN else COLOR_ROW_ODD
            canvas.drawRect(332f, y, 622f, rowBottom, fillPaint)
            val baseline = y + baselineOffset
            drawText(canvas, "No weaknesses", typesStartX, baseline, COLOR_TEXT_MUTED, 12f, sansTypeface, Paint.Align.LEFT)
            y = rowBottom
            rowIndex++
        } else {
            for ((band, rows) in weakChunks) {
                y = drawGridBand(
                    canvas, band, rows, y, lineHeight, baselineOffset, fontSize, multRightX, typesStartX, colStep, rowIndex, bodyBottom
                )
                rowIndex++
            }
        }

        if (hasRes) {
            for ((band, rows) in resChunks) {
                y = drawGridBand(
                    canvas, band, rows, y, lineHeight, baselineOffset, fontSize, multRightX, typesStartX, colStep, rowIndex, bodyBottom
                )
                rowIndex++
            }
        }

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(334f, 373f, 620f, 374.5f, fillPaint)

        val totalBaseY = 398f
        val hpType = resolvePokemonType(activeMon.hiddenPower.type)
        val hpFullLabel = hpType?.displayName?.uppercase(Locale.US) ?: activeMon.hiddenPower.type.uppercase(Locale.US)
        val hpColor = if (hpType != null) TYPE_COLORS[hpType.ordinal] else COLOR_TEXT_PRIMARY
        val fullLeftRuns = listOf(
            TextRun("Hidden Power:", COLOR_TEXT_SECONDARY, bold = true, gapAfter = 4.5f),
            TextRun(hpFullLabel, hpColor, bold = true, gapAfter = 3.5f),
            TextRun("(${activeMon.hiddenPower.power})", COLOR_TEXT_PRIMARY, bold = true, mono = true)
        )
        val shortLeftRuns = if (hpType != null) {
            listOf(
                TextRun("Hidden Power:", COLOR_TEXT_SECONDARY, bold = true, gapAfter = 4.5f),
                TextRun(hpType.shortCode, hpColor, bold = true, mono = true, gapAfter = 3.5f),
                TextRun("(${activeMon.hiddenPower.power})", COLOR_TEXT_PRIMARY, bold = true, mono = true)
            )
        } else {
            fullLeftRuns
        }
        val rightRuns = if (state.selectedTab in 1..Gen3Decoder.PARTY_SIZE) {
            val friendVal = activeMon.friendship.coerceIn(0, 255)
            val friendColor = if (friendVal >= 220) COLOR_GREEN else COLOR_TEXT_PRIMARY
            listOf(
                TextRun("Friendship:", COLOR_TEXT_SECONDARY, bold = true, gapAfter = 4f),
                TextRun(friendVal.toString(), friendColor, bold = true, mono = true)
            )
        } else {
            emptyList()
        }

        val maxFooterWidth = 280f
        var chosenLeftRuns = fullLeftRuns
        var footerSize = 11.5f
        var fullFits = false
        while (footerSize >= 10.5f) {
            val lw = measureRuns(fullLeftRuns, footerSize)
            val rw = if (rightRuns.isNotEmpty()) measureRuns(rightRuns, footerSize) + 8f else 0f
            if (lw + rw <= maxFooterWidth) {
                fullFits = true
                break
            }
            footerSize -= 0.5f
        }
        if (!fullFits) {
            chosenLeftRuns = shortLeftRuns
            footerSize = 11.5f
            while (footerSize > 9f) {
                val lw = measureRuns(chosenLeftRuns, footerSize)
                val rw = if (rightRuns.isNotEmpty()) measureRuns(rightRuns, footerSize) + 8f else 0f
                if (lw + rw <= maxFooterWidth) break
                footerSize -= 0.5f
            }
        }
        drawRuns(canvas, chosenLeftRuns, 336f, totalBaseY, footerSize)
        if (rightRuns.isNotEmpty()) {
            drawRuns(canvas, rightRuns, 616f - measureRuns(rightRuns, footerSize), totalBaseY, footerSize)
        }
    }

    private fun drawGridBand(
        canvas: Canvas,
        band: DefenseBand,
        rows: List<List<PokemonType>>,
        startY: Float,
        lineHeight: Float,
        baselineOffset: Float,
        fontSize: Float,
        multRightX: Float,
        typesStartX: Float,
        colStep: Float,
        rowIndex: Int,
        bodyBottom: Float
    ): Float {
        val bandHeight = rows.size * lineHeight
        val bandBottom = (startY + bandHeight).coerceAtMost(bodyBottom)
        fillPaint.color = if (rowIndex % 2 == 0) COLOR_ROW_EVEN else COLOR_ROW_ODD
        canvas.drawRect(332f, startY, 622f, bandBottom, fillPaint)

        val multColor = resolveMultiplierColor(band.eighthMultiplier)
        val firstBaseline = startY + baselineOffset
        drawText(
            canvas,
            band.label,
            multRightX,
            firstBaseline,
            multColor,
            fontSize,
            sansBoldTypeface,
            Paint.Align.RIGHT
        )

        for ((lineIdx, rowTypes) in rows.withIndex()) {
            val baseline = startY + lineIdx * lineHeight + baselineOffset
            for ((colIdx, type) in rowTypes.withIndex()) {
                drawText(
                    canvas,
                    type.shortCode,
                    typesStartX + colIdx * colStep,
                    baseline,
                    TYPE_COLORS[type.ordinal],
                    fontSize,
                    monoBoldTypeface,
                    Paint.Align.LEFT
                )
            }
        }
        return bandBottom
    }

    private fun drawNatureRightAligned(
        canvas: Canvas,
        nature: NatureInfo,
        rightX: Float,
        baselineY: Float
    ): Float {
        val size = 13f
        if (nature.increasedStatIndex == nature.decreasedStatIndex) {
            val neutralText = "${nature.name} (Neutral)"
            drawText(canvas, neutralText, rightX, baselineY, COLOR_TEXT_SECONDARY, size, sansBoldTypeface, Paint.Align.RIGHT)
            return textPaint.measureText(neutralText)
        }

        val labels = Gen3Decoder.STAT_SHORT_LABELS
        val prefix = "${nature.name} ("
        val posStr = "+${labels[nature.increasedStatIndex]}"
        val sep = " / "
        val negStr = "-${labels[nature.decreasedStatIndex]}"
        val suffix = ")"

        textPaint.textSize = size
        textPaint.typeface = sansBoldTypeface
        val totalWidth = textPaint.measureText(prefix) +
            textPaint.measureText(posStr) +
            textPaint.measureText(sep) +
            textPaint.measureText(negStr) +
            textPaint.measureText(suffix)

        var x = rightX - totalWidth
        drawText(canvas, prefix, x, baselineY, COLOR_TEXT_SECONDARY, size, sansBoldTypeface, Paint.Align.LEFT)
        x += textPaint.measureText(prefix)
        drawText(canvas, posStr, x, baselineY, COLOR_GREEN, size, sansBoldTypeface, Paint.Align.LEFT)
        x += textPaint.measureText(posStr)
        drawText(canvas, sep, x, baselineY, COLOR_TEXT_SECONDARY, size, sansBoldTypeface, Paint.Align.LEFT)
        x += textPaint.measureText(sep)
        drawText(canvas, negStr, x, baselineY, COLOR_RED_SOFT, size, sansBoldTypeface, Paint.Align.LEFT)
        x += textPaint.measureText(negStr)
        drawText(canvas, suffix, x, baselineY, COLOR_TEXT_SECONDARY, size, sansBoldTypeface, Paint.Align.LEFT)
        return totalWidth
    }

    private fun measureHeaderTypesWidth(
        types: Pair<PokemonType, PokemonType?>?,
        isEgg: Boolean
    ): Float {
        val size = 13f
        if (isEgg) {
            textPaint.textSize = size
            textPaint.typeface = sansBoldTypeface
            return textPaint.measureText("EGG")
        }
        if (types == null) return 0f
        textPaint.textSize = size
        textPaint.typeface = sansBoldTypeface
        var w = textPaint.measureText(types.first.displayName.uppercase())
        val secondary = types.second
        if (secondary != null) {
            textPaint.typeface = sansTypeface
            w += textPaint.measureText(" / ")
            textPaint.typeface = sansBoldTypeface
            w += textPaint.measureText(secondary.displayName.uppercase())
        }
        return w
    }

    private fun drawHeaderTypes(
        canvas: Canvas,
        types: Pair<PokemonType, PokemonType?>?,
        isEgg: Boolean,
        startX: Float,
        baselineY: Float
    ) {
        val size = 13f
        if (isEgg) {
            drawText(canvas, "EGG", startX, baselineY, COLOR_TEXT_MUTED, size, sansBoldTypeface, Paint.Align.LEFT)
            return
        }
        if (types == null) return
        val primary = types.first
        val primaryLabel = primary.displayName.uppercase()
        drawText(canvas, primaryLabel, startX, baselineY, TYPE_COLORS[primary.ordinal], size, sansBoldTypeface, Paint.Align.LEFT)
        val secondary = types.second ?: return
        var x = startX + textPaint.measureText(primaryLabel)
        val sep = " / "
        drawText(canvas, sep, x, baselineY, COLOR_TEXT_MUTED, size, sansTypeface, Paint.Align.LEFT)
        x += textPaint.measureText(sep)
        drawText(canvas, secondary.displayName.uppercase(), x, baselineY, TYPE_COLORS[secondary.ordinal], size, sansBoldTypeface, Paint.Align.LEFT)
    }

    private fun resolveMultiplierColor(eighthMultiplier: Int): Int {
        return when (eighthMultiplier) {
            32 -> COLOR_MULT_4X
            16 -> COLOR_MULT_2X
            4 -> COLOR_MULT_HALF
            2, 1 -> COLOR_MULT_QUARTER
            else -> COLOR_MULT_ZERO
        }
    }

    private fun resolveGameColor(version: Gen3Version, gameShortName: String): Int {
        return when (version) {
            Gen3Version.EMERALD -> COLOR_GAME_EMERALD
            Gen3Version.RUBY -> COLOR_GAME_RUBY
            Gen3Version.SAPPHIRE -> COLOR_GAME_SAPPHIRE
            Gen3Version.FIRERED -> COLOR_GAME_FIRERED
            Gen3Version.LEAFGREEN -> COLOR_GAME_LEAFGREEN
            Gen3Version.UNKNOWN -> when {
                gameShortName.startsWith("Emerald", ignoreCase = true) -> COLOR_GAME_EMERALD
                gameShortName.startsWith("Ruby", ignoreCase = true) -> COLOR_GAME_RUBY
                gameShortName.startsWith("Sapphire", ignoreCase = true) -> COLOR_GAME_SAPPHIRE
                gameShortName.startsWith("FireRed", ignoreCase = true) -> COLOR_GAME_FIRERED
                gameShortName.startsWith("LeafGreen", ignoreCase = true) -> COLOR_GAME_LEAFGREEN
                else -> COLOR_ACCENT
            }
        }
    }

    private fun resolveMethodColor(method: EncounterMethod?): Int {
        return when (method) {
            EncounterMethod.WALK -> COLOR_METHOD_WALK
            EncounterMethod.SURF -> COLOR_METHOD_SURF
            EncounterMethod.OLD_ROD -> COLOR_METHOD_OLD_ROD
            EncounterMethod.GOOD_ROD -> COLOR_METHOD_GOOD_ROD
            EncounterMethod.SUPER_ROD -> COLOR_METHOD_SUPER_ROD
            EncounterMethod.ROCK_SMASH -> COLOR_METHOD_ROCK_SMASH
            null -> COLOR_MAP_TAB
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
    }

    private fun drawGameTitleIndicator(canvas: Canvas, gameName: String, gameColor: Int) {
        val dotRadius = 3.2f
        val gap = 6f
        val maxWidth = (gameBadgeRect.width() - 12f).coerceAtLeast(20f)
        var textSize = 13f
        textPaint.typeface = sansBoldTypeface
        textPaint.textSize = textSize
        while (textSize > 10f && dotRadius * 2f + gap + textPaint.measureText(gameName) > maxWidth) {
            textSize -= 0.5f
            textPaint.textSize = textSize
        }
        val textWidth = textPaint.measureText(gameName)
        val totalWidth = dotRadius * 2f + gap + textWidth
        val startX = gameBadgeRect.centerX() - totalWidth / 2f
        val centerY = gameBadgeRect.centerY()

        fillPaint.color = gameColor
        canvas.drawCircle(startX + dotRadius, centerY, dotRadius, fillPaint)

        val fm = textPaint.fontMetrics
        val baseline = centerY - (fm.ascent + fm.descent) / 2f
        drawText(canvas, gameName, startX + dotRadius * 2f + gap, baseline, gameColor, textSize, sansBoldTypeface, Paint.Align.LEFT)
    }

    private fun drawPill(canvas: Canvas, rect: RectF, radius: Float, fill: Int, stroke: Int, alpha: Int) {
        val fillAlpha = ((fill ushr 24) * alpha) / 255
        fillPaint.color = fill
        fillPaint.alpha = fillAlpha
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        fillPaint.alpha = 255

        val strokeAlpha = ((stroke ushr 24) * alpha) / 255
        strokePaint.color = stroke
        strokePaint.alpha = strokeAlpha
        canvas.drawRoundRect(rect, radius, radius, strokePaint)
        strokePaint.alpha = 255
    }

    private fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        color: Int,
        sizeSp: Float,
        tf: Typeface?,
        align: Paint.Align
    ) {
        textPaint.color = color
        textPaint.textSize = sizeSp
        textPaint.typeface = tf
        textPaint.textAlign = align
        canvas.drawText(text, x, y, textPaint)
    }

    private fun drawCenteredText(
        canvas: Canvas,
        text: String,
        rect: RectF,
        color: Int,
        sizeSp: Float,
        tf: Typeface?,
        alpha: Int
    ) {
        val effectiveAlpha = ((color ushr 24) * alpha) / 255
        textPaint.color = color
        textPaint.alpha = effectiveAlpha
        textPaint.textSize = sizeSp
        textPaint.typeface = tf
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, rect.centerX(), baseline, textPaint)
        textPaint.alpha = 255
    }
}
