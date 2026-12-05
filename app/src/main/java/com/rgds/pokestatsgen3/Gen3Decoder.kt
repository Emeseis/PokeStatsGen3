package com.rgds.pokestatsgen3

data class PokemonStats(
    val hp: Int,
    val atk: Int,
    val def: Int,
    val spA: Int,
    val spD: Int,
    val spe: Int
) {
    val total: Int get() = hp + atk + def + spA + spD + spe
    fun asList(): List<Int> = listOf(hp, atk, def, spA, spD, spe)
}

data class NatureInfo(
    val id: Int,
    val name: String,
    val increasedStatIndex: Int,
    val decreasedStatIndex: Int,
    val modifiers: List<String>
) {
    val summary: String
        get() {
            if (increasedStatIndex == decreasedStatIndex) return "Neutral"
            return "+${Gen3Decoder.STAT_SHORT_LABELS[increasedStatIndex]} / -${Gen3Decoder.STAT_SHORT_LABELS[decreasedStatIndex]}"
        }
}

data class HiddenPower(
    val type: String,
    val power: Int
)

data class DecodedPokemon(
    val personality: Long,
    val otId: Long,
    val tid: Int,
    val sid: Int,
    val nickname: String,
    val otName: String,
    val speciesId: Int,
    val speciesName: String,
    val level: Int,
    val currentHp: Int,
    val stats: PokemonStats,
    val ivs: PokemonStats,
    val evs: PokemonStats,
    val nature: NatureInfo,
    val hiddenPower: HiddenPower,
    val shinyValue: Int,
    val isShiny: Boolean,
    val experience: Long,
    val moves: List<Int>,
    val pp: List<Int>,
    val isEgg: Boolean,
    val checksumValid: Boolean,
    val abilitySlot: Int = 0,
    val heldItem: Int = 0,
    val friendship: Int = 0
) {
    val pidHex: String get() = "%08X".format(personality)
}

object Gen3Decoder {
    const val MON_SIZE = 100
    const val PARTY_SIZE = 6

    internal val STAT_SHORT_LABELS = arrayOf("HP", "Atk", "Def", "SpA", "SpD", "Spe")

    private val NATURE_NAMES = arrayOf(
        "HARDY", "LONELY", "BRAVE", "ADAMANT", "NAUGHTY",
        "BOLD", "DOCILE", "RELAXED", "IMPISH", "LAX",
        "TIMID", "HASTY", "SERIOUS", "JOLLY", "NAIVE",
        "MODEST", "MILD", "QUIET", "BASHFUL", "RASH",
        "CALM", "GENTLE", "SASSY", "CAREFUL", "QUIRKY"
    )

    // Maps Gen 3 nature stat index (0=Atk, 1=Def, 2=Spe, 3=SpA, 4=SpD) to display stat index (0=HP..5=Spe).
    private val NATURE_TO_DISPLAY_STAT = intArrayOf(1, 2, 5, 3, 4)

    private val HIDDEN_POWER_TYPES = arrayOf(
        "FIGHTING", "FLYING", "POISON", "GROUND", "ROCK", "BUG", "GHOST", "STEEL",
        "FIRE", "WATER", "GRASS", "ELECTRIC", "PSYCHIC", "ICE", "DRAGON", "DARK"
    )

    private val SUBSTRUCT_SELECTOR: Array<IntArray> = arrayOf(
        intArrayOf(0, 1, 2, 3),
        intArrayOf(0, 1, 3, 2),
        intArrayOf(0, 2, 1, 3),
        intArrayOf(0, 3, 1, 2),
        intArrayOf(0, 2, 3, 1),
        intArrayOf(0, 3, 2, 1),
        intArrayOf(1, 0, 2, 3),
        intArrayOf(1, 0, 3, 2),
        intArrayOf(2, 0, 1, 3),
        intArrayOf(3, 0, 1, 2),
        intArrayOf(2, 0, 3, 1),
        intArrayOf(3, 0, 2, 1),
        intArrayOf(1, 2, 0, 3),
        intArrayOf(1, 3, 0, 2),
        intArrayOf(2, 1, 0, 3),
        intArrayOf(3, 1, 0, 2),
        intArrayOf(2, 3, 0, 1),
        intArrayOf(3, 2, 0, 1),
        intArrayOf(1, 2, 3, 0),
        intArrayOf(1, 3, 2, 0),
        intArrayOf(2, 1, 3, 0),
        intArrayOf(3, 1, 2, 0),
        intArrayOf(2, 3, 1, 0),
        intArrayOf(3, 2, 1, 0)
    )

    private val CHARMAP_WESTERN: Array<String> = arrayOf(
        " ", "À", "Á", "Â", "Ç", "È", "É", "Ê", "Ë", "Ì", "こ", "Î", "Ï", "Ò", "Ó", "Ô",
        "Œ", "Ù", "Ú", "Û", "Ñ", "ß", "à", "á", "ね", "ç", "è", "é", "ê", "ë", "ì", "ま",
        "î", "ï", "ò", "ó", "ô", "œ", "ù", "ú", "û", "ñ", "º", "ª", "", "&", "+", "あ",
        "ぃ", "ぅ", "ぇ", "ぉ", "v", "=", "ょ", "が", "ぎ", "ぐ", "げ", "ご", "ざ", "じ", "ず", "ぜ",
        "ぞ", "だ", "ぢ", "づ", "で", "ど", "ば", "び", "ぶ", "べ", "ぼ", "ぱ", "ぴ", "ぷ", "ぺ", "ぽ",
        "っ", "¿", "¡", "P\u200dk", "M\u200dn", "P\u200do", "K\u200dé", "", "", "", "Í", "%", "(", ")", "セ", "ソ",
        "タ", "チ", "ツ", "テ", "ト", "ナ", "ニ", "ヌ", "â", "ノ", "ハ", "ヒ", "フ", "ヘ", "ホ", "í",
        "ミ", "ム", "メ", "モ", "ヤ", "ユ", "ヨ", "ラ", "リ", "⬆", "⬇", "⬅", "➡", "ヲ", "ン", "ァ",
        "ィ", "ゥ", "ェ", "ォ", "ャ", "ュ", "ョ", "ガ", "ギ", "グ", "ゲ", "ゴ", "ザ", "ジ", "ズ", "ゼ",
        "ゾ", "ダ", "ヂ", "ヅ", "デ", "ド", "バ", "ビ", "ブ", "ベ", "ボ", "パ", "ピ", "プ", "ペ", "ポ",
        "ッ", "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "!", "?", ".", "-", "・",
        "…", "“", "”", "‘", "’", "♂", "♀", "$", ",", "×", "/", "A", "B", "C", "D", "E",
        "F", "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U",
        "V", "W", "X", "Y", "Z", "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k",
        "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z", "▶",
        ":", "Ä", "Ö", "Ü", "ä", "ö", "ü", "⬆", "⬇", "⬅", "", "", "", "", "", ""
    )

    private val CHARMAP_JP: Array<String> = arrayOf(
        " ", "あ", "い", "う", "え", "お", "か", "き", "く", "け", "こ", "さ", "し", "す", "せ", "そ",
        "た", "ち", "つ", "て", "と", "な", "に", "ぬ", "ね", "の", "は", "ひ", "ふ", "へ", "ほ", "ま",
        "み", "む", "め", "も", "や", "ゆ", "よ", "ら", "り", "る", "れ", "ろ", "わ", "を", "ん", "あ",
        "ぃ", "ぅ", "ぇ", "ぉ", "ゃ", "ゅ", "ょ", "が", "ぎ", "ぐ", "げ", "ご", "ざ", "じ", "ず", "ぜ",
        "ぞ", "だ", "ぢ", "づ", "で", "ど", "ば", "び", "ぶ", "べ", "ぼ", "ぱ", "ぴ", "ぷ", "ぺ", "ぽ",
        "っ", "ア", "イ", "ウ", "エ", "オ", "カ", "キ", "ク", "ケ", "コ", "サ", "シ", "ス", "セ", "ソ",
        "タ", "チ", "ツ", "テ", "ト", "ナ", "ニ", "ヌ", "ネ", "ノ", "ハ", "ヒ", "フ", "ヘ", "ホ", "マ",
        "ミ", "ム", "メ", "モ", "ヤ", "ユ", "ヨ", "ラ", "リ", "ル", "レ", "ロ", "ワ", "ヲ", "ン", "ァ",
        "ィ", "ゥ", "ェ", "ォ", "ャ", "ュ", "ョ", "ガ", "ギ", "グ", "ゲ", "ゴ", "ザ", "ジ", "ズ", "ゼ",
        "ゾ", "ダ", "ヂ", "ヅ", "デ", "ド", "バ", "ビ", "ブ", "ベ", "ボ", "パ", "ピ", "プ", "ペ", "ポ",
        "ッ", "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "!", "?", "。", "-", "・",
        "…", "『", "』", "「", "」", "♂", "♀", "円", ".", "×", "/", "A", "B", "C", "D", "E",
        "F", "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U",
        "V", "W", "X", "Y", "Z", "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k",
        "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z", "▶",
        ":", "Ä", "Ö", "Ü", "ä", "ö", "ü", "⬆", "⬇", "⬅", "", "", "", "", "", ""
    )

    fun readUInt16LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    fun readUInt32LE(bytes: ByteArray, offset: Int): Long {
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }

    fun decodeString(bytes: ByteArray, offset: Int, maxLen: Int, isJapanese: Boolean = false): String {
        val map = if (isJapanese) CHARMAP_JP else CHARMAP_WESTERN
        val sb = StringBuilder(maxLen)
        val end = minOf(bytes.size, offset + maxLen)
        for (i in offset until end) {
            val ch = bytes[i].toInt() and 0xFF
            if (ch == 0xFF) break
            sb.append(map[ch])
        }
        return sb.toString()
    }

    fun getNature(natureId: Int): NatureInfo {
        val id = ((natureId % 25) + 25) % 25
        val pos = id / 5
        val neg = id % 5
        val temp = arrayOf("", "", "", "", "")
        if (pos == neg) {
            temp[pos] = "+/-"
        } else {
            temp[pos] = "+10%"
            temp[neg] = "-10%"
        }
        val modifiers = listOf("", temp[0], temp[1], temp[3], temp[4], temp[2])
        return NatureInfo(
            id = id,
            name = NATURE_NAMES[id],
            increasedStatIndex = NATURE_TO_DISPLAY_STAT[pos],
            decreasedStatIndex = NATURE_TO_DISPLAY_STAT[neg],
            modifiers = modifiers
        )
    }

    fun getHiddenPower(ivs: PokemonStats): HiddenPower {
        val order = intArrayOf(ivs.hp, ivs.atk, ivs.def, ivs.spe, ivs.spA, ivs.spD)
        var typeSum = 0
        var powerSum = 0
        for (i in order.indices) {
            val v = order[i]
            val bit = 1 shl i
            if (v % 2 != 0) typeSum += bit
            if (v % 4 >= 2) powerSum += bit
        }
        val typeIdx = (typeSum * 15) / 63
        val power = ((powerSum * 40) / 63) + 30
        return HiddenPower(HIDDEN_POWER_TYPES[typeIdx], power)
    }

    fun decodePokemon(
        bytes: ByteArray,
        offset: Int = 0,
        isJapanese: Boolean = false,
        requireSpeciesValid: Boolean = true
    ): DecodedPokemon? {
        if (offset < 0 || offset > bytes.size - MON_SIZE) return null

        val headerFlags = bytes[offset + 19].toInt() and 0xFF
        if (headerFlags and 1 != 0) return null // Bad Egg
        val personality = readUInt32LE(bytes, offset + 0)
        val otId = readUInt32LE(bytes, offset + 4)
        if (personality == 0L && otId == 0L) return null

        val storedChecksum = readUInt16LE(bytes, offset + 28)
        val key = otId xor personality
        val pSel = SUBSTRUCT_SELECTOR[(personality % 24L).toInt()]

        val ss = Array(4) { LongArray(3) }
        var checksumSum = 0L
        for (s in 0 until 4) {
            val blockOffset = offset + 32 + pSel[s] * 12
            for (i in 0 until 3) {
                val word = readUInt32LE(bytes, blockOffset + i * 4) xor key
                ss[s][i] = word
                checksumSum += (word and 0xFFFFL) + ((word ushr 16) and 0xFFFFL)
            }
        }

        val calcChecksum = (checksumSum and 0xFFFFL).toInt()
        if (calcChecksum != storedChecksum) return null

        val speciesId = (ss[0][0] and 0xFFFFL).toInt()
        if (requireSpeciesValid && !SpeciesTable.isValidSpecies(speciesId)) return null

        val level = bytes[offset + 84].toInt() and 0xFF
        val currentHp = readUInt16LE(bytes, offset + 86)
        val stats = PokemonStats(
            hp = readUInt16LE(bytes, offset + 88),
            atk = readUInt16LE(bytes, offset + 90),
            def = readUInt16LE(bytes, offset + 92),
            spA = readUInt16LE(bytes, offset + 96),
            spD = readUInt16LE(bytes, offset + 98),
            spe = readUInt16LE(bytes, offset + 94)
        )

        if (level !in 1..100 || stats.hp == 0 || currentHp > stats.hp) return null

        val evs = PokemonStats(
            hp = (ss[2][0] and 0xFFL).toInt(),
            atk = ((ss[2][0] ushr 8) and 0xFFL).toInt(),
            def = ((ss[2][0] ushr 16) and 0xFFL).toInt(),
            spA = (ss[2][1] and 0xFFL).toInt(),
            spD = ((ss[2][1] ushr 8) and 0xFFL).toInt(),
            spe = ((ss[2][0] ushr 24) and 0xFFL).toInt()
        )

        val ivFlags = ss[3][1]
        val ivs = PokemonStats(
            hp = (ivFlags and 0x1FL).toInt(),
            atk = ((ivFlags ushr 5) and 0x1FL).toInt(),
            def = ((ivFlags ushr 10) and 0x1FL).toInt(),
            spA = ((ivFlags ushr 20) and 0x1FL).toInt(),
            spD = ((ivFlags ushr 25) and 0x1FL).toInt(),
            spe = ((ivFlags ushr 15) and 0x1FL).toInt()
        )

        val moves = listOf(
            (ss[1][0] and 0xFFFFL).toInt(),
            ((ss[1][0] ushr 16) and 0xFFFFL).toInt(),
            (ss[1][1] and 0xFFFFL).toInt(),
            ((ss[1][1] ushr 16) and 0xFFFFL).toInt()
        )
        val pp = listOf(
            (ss[1][2] and 0xFFL).toInt(),
            ((ss[1][2] ushr 8) and 0xFFL).toInt(),
            ((ss[1][2] ushr 16) and 0xFFL).toInt(),
            ((ss[1][2] ushr 24) and 0xFFL).toInt()
        )

        val language = bytes[offset + 18].toInt() and 0xFF
        val useJapaneseCharmap = when (language) {
            1 -> true
            in 2..7 -> false
            else -> isJapanese
        }
        val isEgg = ((headerFlags ushr 2) and 1) != 0 || ((ivFlags ushr 30) and 1L) != 0L
        val abilitySlot = ((ivFlags ushr 31) and 1L).toInt()
        val shinyValue = (((key ushr 16) and 0xFFFFL) xor (key and 0xFFFFL)).toInt()
        val nature = getNature((personality % 25L).toInt())

        return DecodedPokemon(
            personality = personality,
            otId = otId,
            tid = (otId and 0xFFFFL).toInt(),
            sid = ((otId ushr 16) and 0xFFFFL).toInt(),
            nickname = decodeString(bytes, offset + 8, 10, useJapaneseCharmap),
            otName = decodeString(bytes, offset + 20, 7, useJapaneseCharmap),
            speciesId = speciesId,
            speciesName = SpeciesTable.getName(speciesId),
            level = level,
            currentHp = currentHp,
            stats = stats,
            ivs = ivs,
            evs = evs,
            nature = nature,
            hiddenPower = getHiddenPower(ivs),
            shinyValue = shinyValue,
            isShiny = shinyValue < 8,
            experience = ss[0][1],
            moves = moves,
            pp = pp,
            isEgg = isEgg,
            checksumValid = true,
            abilitySlot = abilitySlot,
            heldItem = ((ss[0][0] ushr 16) and 0xFFFFL).toInt(),
            friendship = ((ss[0][2] ushr 8) and 0xFFL).toInt()
        )
    }

    fun decodeParty(
        partyBytes: ByteArray,
        partyCount: Int,
        isJapanese: Boolean = false
    ): List<DecodedPokemon?> {
        val count = partyCount.coerceIn(0, PARTY_SIZE)
        return List(PARTY_SIZE) { index ->
            if (index >= count) {
                null
            } else {
                decodePokemon(partyBytes, index * MON_SIZE, isJapanese)
            }
        }
    }
}
/** Single-session cache for the six slots; snapshot byte arrays are immutable after parsing. */
internal class PokemonSlotCache {
    private class Slot(val bytes: ByteArray, val japanese: Boolean, val mon: DecodedPokemon?)

    private val slots = arrayOfNulls<Slot>(Gen3Decoder.PARTY_SIZE)
    private var lastPartyBytes: ByteArray? = null
    private var lastPartyCount = -1
    private var lastPartyLanguage = false
    private var lastParty: List<DecodedPokemon?> = emptyList()

    fun decodeParty(bytes: ByteArray, count: Int, japanese: Boolean): List<DecodedPokemon?> {
        if (count == lastPartyCount && japanese == lastPartyLanguage &&
            lastPartyBytes?.contentEquals(bytes) == true
        ) return lastParty

        lastPartyBytes = bytes
        lastPartyCount = count
        lastPartyLanguage = japanese
        lastParty = List(Gen3Decoder.PARTY_SIZE) { if (it < count) decode(bytes, it, japanese) else null }
        return lastParty
    }

    fun decode(bytes: ByteArray, index: Int, japanese: Boolean): DecodedPokemon? {
        val size = Gen3Decoder.MON_SIZE
        val offset = index * size
        if (index !in slots.indices || offset > bytes.size - size) return null
        val recent = slots[index]
        if (recent != null && recent.japanese == japanese) {
            var i = 0
            while (i < size && recent.bytes[i] == bytes[offset + i]) i++
            if (i == size) return recent.mon
        }
        val mon = Gen3Decoder.decodePokemon(bytes, offset, japanese)
        slots[index] = Slot(bytes.copyOfRange(offset, offset + size), japanese, mon)
        return mon
    }

    fun clear() {
        slots.fill(null)
        lastPartyBytes = null
        lastParty = emptyList()
    }
}
