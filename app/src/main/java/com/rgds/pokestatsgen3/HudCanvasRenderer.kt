package com.rgds.pokestatsgen3

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

data class OverlayUiState(
    val gameShortName: String,
    val selectedTab: Int,
    val party: List<DecodedPokemon?>,
    val enemy: DecodedPokemon?,
    val autoWildEnabled: Boolean,
    val brightnessMode: BrightnessMode,
    val activeBrightnessMode: BrightnessMode
)

sealed class HudAction {
    data class SelectTab(val index: Int) : HudAction()
    data object ToggleAutoWild : HudAction()
    data object CycleBrightness : HudAction()
    data object Sleep : HudAction()
    data object Wake : HudAction()
    data object Close : HudAction()
}

object HudCanvasRenderer {
    const val WIDTH = 640
    const val HEIGHT = 480

    private val COLOR_BG = Color.parseColor("#0B101D")
    private val COLOR_CARD = Color.parseColor("#141B2D")
    private val COLOR_ROW_EVEN = Color.parseColor("#141B2D")
    private val COLOR_ROW_ODD = Color.parseColor("#1A233A")
    private val COLOR_BORDER = Color.parseColor("#273654")
    private val COLOR_TEXT_PRIMARY = Color.parseColor("#F1F5F9")
    private val COLOR_TEXT_SECONDARY = Color.parseColor("#B8C4D9")
    private val COLOR_TEXT_MUTED = Color.parseColor("#7D8DA8")
    private val COLOR_ACCENT = Color.parseColor("#56B6F7")
    private val COLOR_CYAN = Color.parseColor("#4FC3F7")
    private val COLOR_GREEN = Color.parseColor("#69F0AE")
    private val COLOR_RED_SOFT = Color.parseColor("#EF9A9A")
    private val COLOR_GOLD = Color.parseColor("#FFD54F")
    private val COLOR_AMBER = Color.parseColor("#FFB74D")
    private val COLOR_SHINY_BG = Color.parseColor("#2A220F")
    private val COLOR_AUTO_ON_BG = Color.parseColor("#183229")
    private val COLOR_GAME_EMERALD = Color.parseColor("#10B981")
    private val COLOR_GAME_RUBY = Color.parseColor("#EF4444")
    private val COLOR_GAME_SAPPHIRE = Color.parseColor("#3B82F6")
    private val COLOR_GAME_FIRERED = Color.parseColor("#FF7043")
    private val COLOR_GAME_LEAFGREEN = Color.parseColor("#A3E635")

    private val tabRects = ArrayList<RectF>(7).apply {
        var x = 10f
        for (i in 0 until 7) {
            val w = if (i == 0) 58f else 44f
            add(RectF(x, 12f, x + w, 48f))
            x += w + 5f
        }
    }
    private val gameBadgeRect = RectF(476f, 12f, 584f, 48f)
    private val closeRect = RectF(592f, 12f, 630f, 48f)
    private val headerRect = RectF(10f, 56f, 630f, 126f)
    private val shinyBadgeRect = RectF(552f, 64f, 618f, 84f)
    private val tableRect = RectF(10f, 134f, 630f, 414f)

    private val autoWildRect = RectF(10f, 424f, 211f, 470f)
    private val brightnessRect = RectF(219f, 424f, 421f, 470f)
    private val sleepRect = RectF(429f, 424f, 630f, 470f)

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
        val tabLabels = arrayOf("WILD", "P1", "P2", "P3", "P4", "P5", "P6")
        for (i in tabLabels.indices) {
            val rect = tabRects[i]
            val selected = (i == state.selectedTab)
            val mon = if (i == 0) state.enemy else state.party.getOrNull(i - 1)
            val available = mon != null

            var bg = COLOR_CARD
            var border = COLOR_BORDER
            var fg = COLOR_TEXT_MUTED
            if (i == 0) {
                when {
                    selected && mon?.isShiny == true -> {
                        bg = COLOR_GOLD; border = COLOR_GOLD; fg = Color.parseColor("#111111")
                    }
                    selected -> {
                        bg = COLOR_AMBER; border = COLOR_AMBER; fg = Color.parseColor("#111111")
                    }
                    mon?.isShiny == true -> {
                        bg = COLOR_CARD; border = COLOR_GOLD; fg = COLOR_GOLD
                    }
                    mon != null -> {
                        bg = COLOR_CARD; border = COLOR_AMBER; fg = COLOR_AMBER
                    }
                }
            } else {
                when {
                    selected -> {
                        bg = COLOR_ACCENT; border = COLOR_ACCENT; fg = COLOR_BG
                    }
                    available -> {
                        bg = COLOR_CARD; border = COLOR_BORDER; fg = COLOR_TEXT_PRIMARY
                    }
                }
            }

            val alpha = if (available || selected) 255 else 90
            drawPill(canvas, rect, 8f, bg, border, alpha)
            drawCenteredText(canvas, tabLabels[i], rect, fg, 12f, sansBoldTypeface, alpha)
        }

        val gameColor = resolveGameColor(state.gameShortName)
        drawPill(canvas, gameBadgeRect, 8f, COLOR_CARD, gameColor, 255)
        drawCenteredText(canvas, state.gameShortName, gameBadgeRect, gameColor, 12f, sansBoldTypeface, 255)

        drawPill(canvas, closeRect, 8f, COLOR_CARD, COLOR_RED_SOFT, 255)
        drawCenteredText(canvas, "\u00D7", closeRect, COLOR_RED_SOFT, 18f, sansBoldTypeface, 255)

        // 2. Active Pokemon Header Card
        val activeMon = if (state.selectedTab == 0) state.enemy else state.party.getOrNull(state.selectedTab - 1)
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
                state.selectedTab == 0 -> "No active battle"
                !hasParty -> "No Pokémon in Party"
                else -> "Empty slot"
            }
            val subMsg = if (state.selectedTab != 0 && !hasParty) {
                "Waiting for first Pokémon..."
            } else {
                "Waiting for valid Pokémon..."
            }
            drawText(canvas, msg, 24f, 84f, COLOR_TEXT_PRIMARY, 17f, sansBoldTypeface, Paint.Align.LEFT)
            drawText(canvas, subMsg, 24f, 110f, COLOR_TEXT_MUTED, 12f, monoTypeface, Paint.Align.LEFT)
        } else {
            val nick = activeMon.nickname.ifBlank { activeMon.speciesName.uppercase() }
            val title = "$nick / ${activeMon.speciesName}"
            drawText(canvas, title, 24f, 83f, COLOR_TEXT_PRIMARY, 17f, sansBoldTypeface, Paint.Align.LEFT)

            val natureStr = "${activeMon.nature.name} (${activeMon.nature.summary})"
            val rightEdge = if (shiny) {
                drawPill(canvas, shinyBadgeRect, 6f, COLOR_GOLD, COLOR_GOLD, 255)
                drawCenteredText(canvas, "★ SHINY", shinyBadgeRect, Color.parseColor("#111111"), 11f, sansBoldTypeface, 255)
                shinyBadgeRect.left - 10f
            } else {
                616f
            }
            drawText(canvas, natureStr, rightEdge, 82f, COLOR_TEXT_SECONDARY, 13f, sansBoldTypeface, Paint.Align.RIGHT)
            val natureWidth = textPaint.measureText(natureStr)
            drawText(canvas, "Lv ${activeMon.level}", rightEdge - natureWidth - 12f, 82f, COLOR_CYAN, 14f, sansBoldTypeface, Paint.Align.RIGHT)

            val meta = "PID: %s  HPwr: %s (%d)  TID: %05d  SID: %05d".format(
                activeMon.pidHex,
                activeMon.hiddenPower.type,
                activeMon.hiddenPower.power,
                activeMon.tid,
                activeMon.sid
            )
            drawText(canvas, meta, 24f, 111f, COLOR_TEXT_MUTED, 11f, monoTypeface, Paint.Align.LEFT)
            val evYield = "EV Yield: ${SpeciesTable.getEvYield(activeMon.speciesId)}"
            drawText(canvas, evYield, 616f, 111f, COLOR_GREEN, 11f, monoBoldTypeface, Paint.Align.RIGHT)
        }

        // 3. Stats Table Card
        drawPill(canvas, tableRect, 10f, COLOR_CARD, COLOR_BORDER, 255)
        val colXStat = 24f
        val colXVal = 310f
        val colXIv = 408f
        val colXEv = 506f
        val colXMod = 612f

        drawText(canvas, "STAT", colXStat, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.LEFT)
        drawText(canvas, "VAL", colXVal, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "IV", colXIv, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "EV", colXEv, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, "MOD", colXMod, 158f, COLOR_TEXT_MUTED, 11f, sansBoldTypeface, Paint.Align.RIGHT)

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(22f, 168f, 618f, 169.5f, fillPaint)

        val statLabels = arrayOf("HP", "Attack", "Defense", "Sp. Atk", "Sp. Def", "Speed")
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
            canvas.drawRect(20f, top, 620f, bottom, fillPaint)

            val baseline = top + 22f
            drawText(canvas, statLabels[i], colXStat, baseline, COLOR_TEXT_PRIMARY, 14f, sansTypeface, Paint.Align.LEFT)

            if (activeMon == null) {
                drawText(canvas, "-", colXVal, baseline, COLOR_TEXT_PRIMARY, 15f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(canvas, "-", colXIv, baseline, COLOR_TEXT_MUTED, 15f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(canvas, "-", colXEv, baseline, COLOR_TEXT_SECONDARY, 14f, monoTypeface, Paint.Align.RIGHT)
            } else {
                val valStr = statVals!![i].toString()
                val iv = ivVals!![i]
                val ev = evVals!![i]
                val mod = mods!![i]

                drawText(canvas, valStr, colXVal, baseline, COLOR_TEXT_PRIMARY, 15f, monoBoldTypeface, Paint.Align.RIGHT)
                val ivColor = when {
                    iv == 31 -> COLOR_GOLD
                    iv >= 28 -> COLOR_CYAN
                    iv == 0 -> COLOR_RED_SOFT
                    else -> COLOR_TEXT_PRIMARY
                }
                drawText(canvas, iv.toString(), colXIv, baseline, ivColor, 15f, monoBoldTypeface, Paint.Align.RIGHT)
                drawText(
                    canvas,
                    ev.toString(),
                    colXEv,
                    baseline,
                    if (ev > 0) COLOR_TEXT_PRIMARY else COLOR_TEXT_MUTED,
                    14f,
                    monoTypeface,
                    Paint.Align.RIGHT
                )
                if (mod.isNotEmpty()) {
                    val modColor = when (mod) {
                        "+10%" -> COLOR_GREEN
                        "-10%" -> COLOR_RED_SOFT
                        else -> COLOR_TEXT_MUTED
                    }
                    drawText(canvas, mod, colXMod, baseline, modColor, 13f, monoBoldTypeface, Paint.Align.RIGHT)
                }
            }
        }

        fillPaint.color = COLOR_BORDER
        canvas.drawRect(22f, 373f, 618f, 374.5f, fillPaint)

        val totalBaseY = 398f
        drawText(canvas, "TOTAL", colXStat, totalBaseY, COLOR_ACCENT, 13f, sansBoldTypeface, Paint.Align.LEFT)
        val totalStatStr = activeMon?.stats?.total?.toString() ?: "-"
        val totalIvStr = if (activeMon != null) "[IV ${activeMon.ivs.total}]" else "[IV -]"
        val totalEvStr = if (activeMon != null) "${activeMon.evs.total} / 510" else "- / 510"
        drawText(canvas, totalStatStr, colXVal, totalBaseY, COLOR_TEXT_PRIMARY, 14f, monoBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, totalIvStr, colXIv, totalBaseY, COLOR_CYAN, 12f, monoBoldTypeface, Paint.Align.RIGHT)
        drawText(canvas, totalEvStr, colXMod, totalBaseY, COLOR_TEXT_SECONDARY, 13f, monoBoldTypeface, Paint.Align.RIGHT)

        // 4. Footer buttons
        val autoLabel = if (state.autoWildEnabled) "Auto-Wild: ON" else "Auto-Wild: OFF"
        drawPill(
            canvas,
            autoWildRect,
            8f,
            if (state.autoWildEnabled) COLOR_AUTO_ON_BG else COLOR_CARD,
            if (state.autoWildEnabled) COLOR_GREEN else COLOR_BORDER,
            255
        )
        drawCenteredText(
            canvas,
            autoLabel,
            autoWildRect,
            if (state.autoWildEnabled) COLOR_GREEN else COLOR_TEXT_SECONDARY,
            12f,
            sansBoldTypeface,
            255
        )

        drawPill(canvas, brightnessRect, 8f, COLOR_CARD, COLOR_ACCENT, 255)
        drawCenteredText(canvas, "Brightness: ${state.activeBrightnessMode.label}", brightnessRect, COLOR_ACCENT, 12f, sansBoldTypeface, 255)

        drawPill(canvas, sleepRect, 8f, COLOR_CARD, COLOR_BORDER, 255)
        drawCenteredText(canvas, "Turn Off Screen", sleepRect, COLOR_TEXT_SECONDARY, 12f, sansBoldTypeface, 255)
    }

    fun hitTest(x: Float, y: Float, state: OverlayUiState): HudAction? {
        if (state.brightnessMode == BrightnessMode.SLEEP) {
            return HudAction.Wake
        }

        val slop = 4f
        for (i in tabRects.indices) {
            val r = tabRects[i]
            if (x >= r.left - slop && x <= r.right + slop && y >= r.top - slop && y <= r.bottom + slop) {
                val mon = if (i == 0) state.enemy else state.party.getOrNull(i - 1)
                if (mon != null || i == state.selectedTab) {
                    return HudAction.SelectTab(i)
                }
                return null
            }
        }

        if (containsWithSlop(closeRect, x, y, slop)) return HudAction.Close
        if (containsWithSlop(autoWildRect, x, y, slop)) return HudAction.ToggleAutoWild
        if (containsWithSlop(brightnessRect, x, y, slop)) return HudAction.CycleBrightness
        if (containsWithSlop(sleepRect, x, y, slop)) return HudAction.Sleep
        return null
    }

    private fun resolveGameColor(gameShortName: String): Int {
        return when {
            gameShortName.startsWith("Emerald", ignoreCase = true) -> COLOR_GAME_EMERALD
            gameShortName.startsWith("Ruby", ignoreCase = true) -> COLOR_GAME_RUBY
            gameShortName.startsWith("Sapphire", ignoreCase = true) -> COLOR_GAME_SAPPHIRE
            gameShortName.startsWith("FireRed", ignoreCase = true) -> COLOR_GAME_FIRERED
            gameShortName.startsWith("LeafGreen", ignoreCase = true) -> COLOR_GAME_LEAFGREEN
            else -> COLOR_ACCENT
        }
    }

    private fun containsWithSlop(rect: RectF, x: Float, y: Float, slop: Float): Boolean {
        return x >= rect.left - slop && x <= rect.right + slop && y >= rect.top - slop && y <= rect.bottom + slop
    }

    private fun drawPill(canvas: Canvas, rect: RectF, radius: Float, fill: Int, stroke: Int, alpha: Int) {
        fillPaint.color = fill
        fillPaint.alpha = alpha
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        fillPaint.alpha = 255

        strokePaint.color = stroke
        strokePaint.alpha = alpha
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
        textPaint.color = color
        textPaint.alpha = alpha
        textPaint.textSize = sizeSp
        textPaint.typeface = tf
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, rect.centerX(), baseline, textPaint)
        textPaint.alpha = 255
    }
}