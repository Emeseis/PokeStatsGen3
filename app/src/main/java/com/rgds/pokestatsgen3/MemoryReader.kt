package com.rgds.pokestatsgen3

import android.content.Context
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

data class GameIdentity(
    val pid: Int,
    val processStart: Long,
    val gpspBase: String,
    val gameCode: String,
    val revision: Int,
    val romIdentity: String
)

data class ProbeResult(
    val status: String,
    val pid: Int,
    val gpspBase: String,
    val gpspSize: Long,
    val ewramMapped: Boolean,
    val iwramMapped: Boolean,
    val romPath: String,
    val gameCode: String,
    val identity: GameIdentity? = null
) {
    val isReady: Boolean get() = status == "OK" && ewramMapped && iwramMapped
}

data class MemorySnapshot(
    val status: String,
    val pid: Int,
    val gpspBase: String,
    val gpspSize: Long,
    val romPath: String,
    val gameCode: String,
    val partyCount: Int,
    val seed0: Int,
    val seed: Long,
    val partyBytes: ByteArray,
    val enemyBytes: ByteArray,
    val battleTypeFlags: Long = 0L,
    val battlersCount: Int = 0,
    val absentBattlerFlags: Int = 0,
    val battlerPartyIndexes: IntArray = intArrayOf(0, 0, 0, 0),
    val battlerPositions: IntArray = intArrayOf(0, 1, 2, 3),
    val monToSwitchIntoIds: IntArray = intArrayOf(6, 6, 6, 6),
    val mapValid: Boolean = false,
    val mapGroup: Int = -1,
    val mapNum: Int = -1,
    val inBattleValid: Boolean = false,
    val inBattle: Boolean = false,
    val repelSteps: Int = 0,
    val playerX: Int = 0,
    val playerY: Int = 0,
    val avatarValid: Boolean = false,
    val avatarFlags: Int = 0,
    val playerGfxId: Int = 0,
    val specialItemId: Int = 0,
    val fluteByte: Int = 0,
    val playerFacing: Int = 0,
    val dexValid: Boolean = false,
    val dexOwned: ByteArray = ByteArray(0),
    val dexSeen: ByteArray = ByteArray(0),
    val roamerActive: Boolean = false,
    val roamerSpecies: Int = 0,
    val roamerLevel: Int = 0,
    val roamerMapGroup: Int = 0,
    val roamerMapNum: Int = 0,
    val outbreakActive: Boolean = false,
    val outbreakSpecies: Int = 0,
    val outbreakLevel: Int = 0,
    val outbreakProb: Int = 0,
    val outbreakMapGroup: Int = 0,
    val outbreakMapNum: Int = 0,
    val feebasSeedValid: Boolean = false,
    val feebasSeed: Int = 0,
    val identity: GameIdentity? = null,
    val repelValid: Boolean = false,
    val fluteValid: Boolean = false,
    val weather: Int? = null,
    val playerPositionValid: Boolean = false,
    val daycareStep: Int? = null
) {
    val isOk: Boolean
        get() = status == "OK" &&
            partyBytes.size == Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE &&
            (enemyBytes.size == Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE ||
                enemyBytes.size == Gen3Decoder.MON_SIZE)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MemorySnapshot) return false
        return status == other.status &&
            pid == other.pid &&
            gpspBase == other.gpspBase &&
            gpspSize == other.gpspSize &&
            romPath == other.romPath &&
            gameCode == other.gameCode &&
            partyCount == other.partyCount &&
            seed0 == other.seed0 &&
            seed == other.seed &&
            partyBytes.contentEquals(other.partyBytes) &&
            enemyBytes.contentEquals(other.enemyBytes) &&
            battleTypeFlags == other.battleTypeFlags &&
            battlersCount == other.battlersCount &&
            absentBattlerFlags == other.absentBattlerFlags &&
            battlerPartyIndexes.contentEquals(other.battlerPartyIndexes) &&
            battlerPositions.contentEquals(other.battlerPositions) &&
            monToSwitchIntoIds.contentEquals(other.monToSwitchIntoIds) &&
            mapValid == other.mapValid &&
            mapGroup == other.mapGroup &&
            mapNum == other.mapNum &&
            inBattleValid == other.inBattleValid &&
            inBattle == other.inBattle &&
            repelSteps == other.repelSteps &&
            playerX == other.playerX &&
            playerY == other.playerY &&
            avatarValid == other.avatarValid &&
            avatarFlags == other.avatarFlags &&
            playerGfxId == other.playerGfxId &&
            specialItemId == other.specialItemId &&
            fluteByte == other.fluteByte &&
            playerFacing == other.playerFacing &&
            dexValid == other.dexValid &&
            dexOwned.contentEquals(other.dexOwned) &&
            dexSeen.contentEquals(other.dexSeen) &&
            roamerActive == other.roamerActive &&
            roamerSpecies == other.roamerSpecies &&
            roamerLevel == other.roamerLevel &&
            roamerMapGroup == other.roamerMapGroup &&
            roamerMapNum == other.roamerMapNum &&
            outbreakActive == other.outbreakActive &&
            outbreakSpecies == other.outbreakSpecies &&
            outbreakLevel == other.outbreakLevel &&
            outbreakProb == other.outbreakProb &&
            outbreakMapGroup == other.outbreakMapGroup &&
            outbreakMapNum == other.outbreakMapNum &&
            feebasSeedValid == other.feebasSeedValid &&
            feebasSeed == other.feebasSeed &&
            identity == other.identity && repelValid == other.repelValid && fluteValid == other.fluteValid &&
            weather == other.weather && playerPositionValid == other.playerPositionValid && daycareStep == other.daycareStep
    }

    override fun hashCode(): Int {
        var result = status.hashCode()
        result = 31 * result + pid
        result = 31 * result + gpspBase.hashCode()
        result = 31 * result + gpspSize.hashCode()
        result = 31 * result + romPath.hashCode()
        result = 31 * result + gameCode.hashCode()
        result = 31 * result + partyCount
        result = 31 * result + seed0
        result = 31 * result + seed.hashCode()
        result = 31 * result + partyBytes.contentHashCode()
        result = 31 * result + enemyBytes.contentHashCode()
        result = 31 * result + battleTypeFlags.hashCode()
        result = 31 * result + battlersCount
        result = 31 * result + absentBattlerFlags
        result = 31 * result + battlerPartyIndexes.contentHashCode()
        result = 31 * result + battlerPositions.contentHashCode()
        result = 31 * result + monToSwitchIntoIds.contentHashCode()
        result = 31 * result + mapValid.hashCode()
        result = 31 * result + mapGroup
        result = 31 * result + mapNum
        result = 31 * result + inBattleValid.hashCode()
        result = 31 * result + inBattle.hashCode()
        result = 31 * result + repelSteps
        result = 31 * result + playerX
        result = 31 * result + playerY
        result = 31 * result + avatarValid.hashCode()
        result = 31 * result + avatarFlags
        result = 31 * result + playerGfxId
        result = 31 * result + specialItemId
        result = 31 * result + fluteByte
        result = 31 * result + playerFacing
        result = 31 * result + dexValid.hashCode()
        result = 31 * result + dexOwned.contentHashCode()
        result = 31 * result + dexSeen.contentHashCode()
        result = 31 * result + roamerActive.hashCode()
        result = 31 * result + roamerSpecies
        result = 31 * result + roamerLevel
        result = 31 * result + roamerMapGroup
        result = 31 * result + roamerMapNum
        result = 31 * result + outbreakActive.hashCode()
        result = 31 * result + outbreakSpecies
        result = 31 * result + outbreakLevel
        result = 31 * result + outbreakProb
        result = 31 * result + outbreakMapGroup
        result = 31 * result + outbreakMapNum
        result = 31 * result + feebasSeedValid.hashCode()
        result = 31 * result + feebasSeed
        result = 31 * result + (identity?.hashCode() ?: 0)
        result = 31 * result + repelValid.hashCode()
        result = 31 * result + fluteValid.hashCode()
        result = 31 * result + (weather ?: -1)
        result = 31 * result + playerPositionValid.hashCode()
        result = 31 * result + (daycareStep ?: -1)
        return result
    }
}

class MemoryReader(
    private val binaryPath: String,
    private val useSu: Boolean = true,
    private val shouldContinue: () -> Boolean = { true },
    private val startProcess: (() -> Process)? = null
) : Closeable {
    private class Connection(val process: Process) {
        val input = process.inputStream.bufferedReader(Charsets.UTF_8)
        val output = process.outputStream.bufferedWriter(Charsets.UTF_8)
        val worker = Executors.newSingleThreadExecutor { work ->
            Thread(work, "PokeStatsReaderIPC").apply { isDaemon = true }
        }
    }

    private var connection: Connection? = null
    private var retiring: Thread? = null
    private var retryAtNs = 0L
    private var failureCount = 0

    @Synchronized
    fun probe(): ProbeResult? {
        val line = sendCommand("PROBE") ?: return null
        return parseProbeJson(line)
    }

    @Synchronized
    fun readSnapshot(game: Gen3GameConfig): MemorySnapshot? {
        val cmd = "SNAP %X %X %X %X %X %X %X %X %d %X %X %X %X %X %X %X %d %X %X %X %X %X %d %X %X".format(
            game.partyAddr,
            game.partyCountAddr,
            game.enemyAddr,
            game.seedAddr,
            game.seed0Addr,
            game.battleTypeFlagsAddr,
            game.battlersCountAddr,
            game.saveBlock1Addr,
            if (game.saveBlock1IsPtr) 1 else 0,
            game.inBattleAddr,
            game.repelVarOffset,
            game.playerAvatarAddr,
            game.objectEventsAddr,
            game.specialVarItemIdAddr,
            game.fluteFlagOffset,
            game.saveBlock2Addr,
            if (game.saveBlock2IsPtr) 1 else 0,
            game.roamerOffset,
            game.roamerLocAddr,
            game.outbreakOffset,
            game.feebasSeedOffset,
            game.battleStructAddr,
            if (game.battleStructIsPtr) 1 else 0,
            game.monToSwitchIntoIdOffset,
            game.daycareStepOffset
        )
        val line = sendCommand(cmd) ?: return null
        return parseSnapshotJson(line)
    }

    @Synchronized
    fun readRaw(gbaAddr: Int, length: Int): ByteArray? {
        if (length !in 1..262_144) return null
        val line = sendCommand("READ %X %d".format(gbaAddr, length), length * 2 + 128) ?: return null
        if (extractJsonString(line, "status") != "OK") return null
        val hex = extractJsonString(line, "hex") ?: return null
        return hexToBytes(hex)
    }

    @Synchronized
    override fun close() {
        val stale = connection ?: return
        connection = null
        stale.worker.shutdownNow()
        retiring = Thread({
            runCatching {
                stale.process.destroyForcibly()
                stale.process.waitFor(200, TimeUnit.MILLISECONDS)
            }
            runCatching { stale.input.close() }
            runCatching { stale.output.close() }
            stale.worker.awaitTermination(1, TimeUnit.SECONDS)
        }, "PokeStatsReaderCleanup").apply {
            isDaemon = true
            start()
        }
    }

    private fun ensureConnection(): Connection? {
        connection?.takeIf { it.process.isAlive }?.let { return it }
        close()
        if (retiring?.isAlive == true || System.nanoTime() < retryAtNs) return null

        return try {
            val proc = startProcess?.invoke() ?: run {
                val pb = if (useSu) {
                    ProcessBuilder("su", "-c", "$binaryPath --daemon")
                } else {
                    ProcessBuilder(binaryPath, "--daemon")
                }
                pb.redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start()
            }
            Connection(proc).also { connection = it }
        } catch (_: Exception) {
            noteFailure()
            null
        }
    }

    private fun noteFailure() {
        failureCount = (failureCount + 1).coerceAtMost(5)
        retryAtNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(150L shl (failureCount - 1))
    }

    private fun sendCommand(command: String, maxChars: Int = 8_192): String? {
        if (!shouldContinue()) return null
        val current = ensureConnection() ?: return null
        val response = current.worker.submit<String?> {
            current.output.write(command)
            current.output.newLine()
            current.output.flush()
            readBoundedLine(current.input, maxChars)
        }
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(750)
        try {
            while (shouldContinue()) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0L) break
                try {
                    val line = response.get(minOf(remaining, TimeUnit.MILLISECONDS.toNanos(50)), TimeUnit.NANOSECONDS)
                    if (line == null || !line.startsWith('{') || !line.endsWith('}')) break
                    failureCount = 0
                    return line
                } catch (_: TimeoutException) {
                    // Check system pause and shutdown while the worker owns the pipe.
                }
            }
        } catch (_: ExecutionException) {
            // Reconnect on the next eligible poll.
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        response.cancel(true)
        close()
        if (shouldContinue()) noteFailure()
        return null
    }

    companion object {
        internal fun readBoundedLine(reader: BufferedReader, limit: Int): String? {
            val line = StringBuilder(minOf(limit, 4_096))
            while (true) {
                when (val ch = reader.read()) {
                    -1 -> return null
                    '\n'.code -> return line.toString().trimEnd('\r')
                    else -> {
                        if (line.length == limit) return null
                        line.append(ch.toChar())
                    }
                }
            }
        }

        private const val FALLBACK_BINARY = "/data/local/tmp/pokestats_reader"

        fun resolveBinaryPath(context: Context): String {
            val bundled = File(context.applicationInfo.nativeLibraryDir, "libpokestats_reader.so")
            if (bundled.exists() && bundled.canExecute()) {
                return bundled.absolutePath
            }
            val fallback = File(FALLBACK_BINARY)
            if (fallback.exists()) {
                return fallback.absolutePath
            }
            return bundled.absolutePath
        }

        fun parseProbeJson(json: String): ProbeResult? {
            val status = extractJsonString(json, "status") ?: return null
            return ProbeResult(
                status = status,
                pid = extractJsonLong(json, "pid")?.toInt() ?: -1,
                gpspBase = extractJsonString(json, "gpspBase") ?: "",
                gpspSize = extractJsonLong(json, "gpspSize") ?: 0L,
                ewramMapped = extractJsonBoolean(json, "ewramMapped") ?: false,
                iwramMapped = extractJsonBoolean(json, "iwramMapped") ?: false,
                romPath = extractJsonString(json, "romPath") ?: "",
                gameCode = extractJsonString(json, "gameCode") ?: "",
                identity = parseIdentity(json)
            )
        }

        fun parseSnapshotJson(json: String): MemorySnapshot? {
            val status = extractJsonString(json, "status") ?: return null
            val partyHex = extractJsonString(json, "partyHex") ?: ""
            val enemyHex = extractJsonString(json, "enemyHex") ?: ""
            val defaultPositions = intArrayOf(0, 1, 2, 3)
            return MemorySnapshot(
                status = status,
                pid = extractJsonLong(json, "pid")?.toInt() ?: -1,
                gpspBase = extractJsonString(json, "gpspBase") ?: "",
                gpspSize = extractJsonLong(json, "gpspSize") ?: 0L,
                romPath = extractJsonString(json, "romPath") ?: "",
                gameCode = extractJsonString(json, "gameCode") ?: "",
                partyCount = extractJsonLong(json, "partyCount")?.toInt() ?: 0,
                seed0 = extractJsonLong(json, "seed0")?.toInt() ?: 0,
                seed = extractJsonLong(json, "seed") ?: 0L,
                partyBytes = hexToBytes(partyHex),
                enemyBytes = hexToBytes(enemyHex),
                battleTypeFlags = extractJsonLong(json, "battleTypeFlags") ?: 0L,
                battlersCount = extractJsonLong(json, "battlersCount")?.toInt() ?: 0,
                absentBattlerFlags = extractJsonLong(json, "absentBattlerFlags")?.toInt() ?: 0,
                battlerPartyIndexes = parseIntCsv(extractJsonString(json, "battlerPartyIndexes"), 4, IntArray(4)),
                battlerPositions = parseIntCsv(extractJsonString(json, "battlerPositions"), 4, defaultPositions),
                monToSwitchIntoIds = parseIntCsv(extractJsonString(json, "monToSwitchIntoIds"), 4, intArrayOf(6, 6, 6, 6)),
                mapValid = extractJsonBoolean(json, "mapValid") ?: false,
                mapGroup = extractJsonLong(json, "mapGroup")?.toInt() ?: -1,
                mapNum = extractJsonLong(json, "mapNum")?.toInt() ?: -1,
                inBattleValid = extractJsonBoolean(json, "inBattleValid") ?: false,
                inBattle = extractJsonBoolean(json, "inBattle") ?: false,
                repelSteps = extractJsonLong(json, "repelSteps")?.toInt() ?: 0,
                playerX = extractJsonLong(json, "playerX")?.toInt() ?: 0,
                playerY = extractJsonLong(json, "playerY")?.toInt() ?: 0,
                avatarValid = extractJsonBoolean(json, "avatarValid") ?: false,
                avatarFlags = extractJsonLong(json, "avatarFlags")?.toInt() ?: 0,
                playerGfxId = extractJsonLong(json, "playerGfxId")?.toInt() ?: 0,
                specialItemId = extractJsonLong(json, "specialItemId")?.toInt() ?: 0,
                fluteByte = extractJsonLong(json, "fluteByte")?.toInt() ?: 0,
                playerFacing = extractJsonLong(json, "playerFacing")?.toInt() ?: 0,
                dexValid = extractJsonBoolean(json, "dexValid") ?: false,
                dexOwned = hexToBytes(extractJsonString(json, "dexOwnedHex") ?: ""),
                dexSeen = hexToBytes(extractJsonString(json, "dexSeenHex") ?: ""),
                roamerActive = extractJsonBoolean(json, "roamerActive") ?: false,
                roamerSpecies = extractJsonLong(json, "roamerSpecies")?.toInt() ?: 0,
                roamerLevel = extractJsonLong(json, "roamerLevel")?.toInt() ?: 0,
                roamerMapGroup = extractJsonLong(json, "roamerMapGroup")?.toInt() ?: 0,
                roamerMapNum = extractJsonLong(json, "roamerMapNum")?.toInt() ?: 0,
                outbreakActive = extractJsonBoolean(json, "outbreakActive") ?: false,
                outbreakSpecies = extractJsonLong(json, "outbreakSpecies")?.toInt() ?: 0,
                outbreakLevel = extractJsonLong(json, "outbreakLevel")?.toInt() ?: 0,
                outbreakProb = extractJsonLong(json, "outbreakProb")?.toInt() ?: 0,
                outbreakMapGroup = extractJsonLong(json, "outbreakMapGroup")?.toInt() ?: 0,
                outbreakMapNum = extractJsonLong(json, "outbreakMapNum")?.toInt() ?: 0,
                feebasSeedValid = extractJsonBoolean(json, "feebasSeedValid") ?: false,
                feebasSeed = extractJsonLong(json, "feebasSeed")?.toInt() ?: 0,
                identity = parseIdentity(json),
                repelValid = extractJsonBoolean(json, "repelValid") ?: false,
                fluteValid = extractJsonBoolean(json, "fluteValid") ?: false,
                weather = extractJsonLong(json, "weather")?.toInt()?.takeIf { it in 0..255 },
                playerPositionValid = extractJsonBoolean(json, "playerPositionValid") ?: false,
                daycareStep = extractJsonLong(json, "daycareStep")?.toInt()?.takeIf { it in 0..255 }
            )
        }

        private fun parseIdentity(json: String): GameIdentity? {
            val pid = extractJsonLong(json, "pid")?.toInt()?.takeIf { it > 0 } ?: return null
            val started = extractJsonLong(json, "processStart")?.takeIf { it > 0 } ?: return null
            val base = extractJsonString(json, "gpspBase")?.takeIf { it.isNotBlank() } ?: return null
            val code = extractJsonString(json, "gameCode")?.takeIf { it.length == 4 } ?: return null
            val revision = extractJsonLong(json, "romRevision")?.toInt()?.takeIf { it in 0..255 } ?: return null
            val rom = extractJsonString(json, "romIdentity")?.takeIf { it.isNotBlank() } ?: return null
            return GameIdentity(pid, started, base, code, revision, rom)
        }

        private fun parseIntCsv(csv: String?, expectedSize: Int, fallback: IntArray): IntArray {
            if (csv.isNullOrBlank()) return fallback
            val parts = csv.split(',')
            if (parts.size != expectedSize) return fallback
            val out = IntArray(expectedSize)
            for (i in 0 until expectedSize) {
                out[i] = parts[i].trim().toIntOrNull() ?: return fallback
            }
            return out
        }

        fun hexToBytes(hex: String): ByteArray {
            if (hex.isEmpty() || hex.length % 2 != 0) return ByteArray(0)
            val out = ByteArray(hex.length / 2)
            for (i in out.indices) {
                val hi = Character.digit(hex[i * 2], 16)
                val lo = Character.digit(hex[i * 2 + 1], 16)
                if (hi < 0 || lo < 0) return ByteArray(0)
                out[i] = ((hi shl 4) or lo).toByte()
            }
            return out
        }

        private fun findValueStart(json: String, key: String): Int {
            var i = 0
            val n = json.length
            while (i < n) {
                if (json[i] != '"') {
                    i++
                    continue
                }
                val strStart = i + 1
                var j = strStart
                var hasEscape = false
                while (j < n) {
                    val c = json[j]
                    if (c == '\\') {
                        hasEscape = true
                        j += 2
                    } else if (c == '"') {
                        break
                    } else {
                        j++
                    }
                }
                if (j >= n) return -1

                var afterQuote = j + 1
                while (afterQuote < n && json[afterQuote].isWhitespace()) afterQuote++
                if (afterQuote < n && json[afterQuote] == ':') {
                    val matches = !hasEscape &&
                        (j - strStart) == key.length &&
                        json.regionMatches(strStart, key, 0, key.length)
                    if (matches) {
                        var pos = afterQuote + 1
                        while (pos < n && json[pos].isWhitespace()) pos++
                        return pos
                    }
                }
                i = j + 1
            }
            return -1
        }

        private fun extractJsonString(json: String, key: String): String? {
            var pos = findValueStart(json, key)
            if (pos < 0 || pos >= json.length || json[pos] != '"') return null
            pos++
            val sb = StringBuilder()
            while (pos < json.length) {
                val ch = json[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\' && pos < json.length) {
                    when (val esc = json[pos++]) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= json.length) {
                                val code = json.substring(pos, pos + 4).toIntOrNull(16)
                                if (code != null) {
                                    sb.append(code.toChar())
                                    pos += 4
                                }
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            return null
        }

        private fun extractJsonLong(json: String, key: String): Long? {
            val pos = findValueStart(json, key)
            if (pos < 0 || pos >= json.length) return null
            var end = pos
            if (json[end] == '-') end++
            while (end < json.length && json[end].isDigit()) end++
            if (end == pos) return null
            return json.substring(pos, end).toLongOrNull()
        }

        private fun extractJsonBoolean(json: String, key: String): Boolean? {
            val pos = findValueStart(json, key)
            if (pos < 0 || pos >= json.length) return null
            return when {
                json.startsWith("true", pos) -> true
                json.startsWith("false", pos) -> false
                else -> null
            }
        }
    }
}