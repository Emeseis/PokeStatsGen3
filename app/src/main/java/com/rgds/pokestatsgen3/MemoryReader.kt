package com.rgds.pokestatsgen3

import android.content.Context
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit

data class ProbeResult(
    val status: String,
    val pid: Int,
    val gpspBase: String,
    val gpspSize: Long,
    val ewramMapped: Boolean,
    val iwramMapped: Boolean,
    val romPath: String,
    val gameCode: String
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
    val battlerPositions: IntArray = intArrayOf(0, 1, 2, 3)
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
            battlerPositions.contentEquals(other.battlerPositions)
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
        return result
    }
}

class MemoryReader(
    private val binaryPath: String,
    private val useSu: Boolean = true
) : Closeable {
    private var process: Process? = null
    private var stdinWriter: BufferedWriter? = null
    private var stdoutReader: BufferedReader? = null

    @Synchronized
    fun probe(): ProbeResult? {
        val line = sendCommand("PROBE") ?: return null
        return parseProbeJson(line)
    }

    @Synchronized
    fun readSnapshot(game: Gen3GameConfig): MemorySnapshot? {
        val cmd = "SNAP %X %X %X %X %X %X %X".format(
            game.partyAddr,
            game.partyCountAddr,
            game.enemyAddr,
            game.seedAddr,
            game.seed0Addr,
            game.battleTypeFlagsAddr,
            game.battlersCountAddr
        )
        val line = sendCommand(cmd) ?: return null
        return parseSnapshotJson(line)
    }

    @Synchronized
    fun readRaw(gbaAddr: Int, length: Int): ByteArray? {
        val line = sendCommand("READ %X %d".format(gbaAddr, length)) ?: return null
        if (extractJsonString(line, "status") != "OK") return null
        val hex = extractJsonString(line, "hex") ?: return null
        return hexToBytes(hex)
    }

    @Synchronized
    override fun close() {
        val proc = process
        runCatching {
            stdinWriter?.apply {
                write("QUIT\n")
                flush()
                close()
            }
        }
        runCatching { stdoutReader?.close() }
        if (proc != null) {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(200, TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                }
            }
        }
        stdinWriter = null
        stdoutReader = null
        process = null
    }

    private fun ensureProcess(): Boolean {
        val current = process
        if (current != null && current.isAlive) return true
        close()

        return try {
            val pb = if (useSu) ProcessBuilder("su", "-c", "$binaryPath --daemon") else ProcessBuilder(binaryPath, "--daemon")
            val proc = pb
                .redirectError(ProcessBuilder.Redirect.to(File("/dev/null")))
                .start()
            process = proc
            stdinWriter = BufferedWriter(OutputStreamWriter(proc.outputStream, Charsets.UTF_8))
            stdoutReader = BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8))
            true
        } catch (_: Exception) {
            close()
            false
        }
    }

    private fun sendCommand(command: String): String? {
        repeat(2) {
            if (!ensureProcess()) return null
            try {
                val writer = stdinWriter ?: return@repeat
                val reader = stdoutReader ?: return@repeat
                writer.write(command)
                writer.newLine()
                writer.flush()
                val response = reader.readLine()
                if (response != null) return response
            } catch (_: Exception) {
                // Retry once with a fresh daemon process.
            }
            close()
        }
        return null
    }

    companion object {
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
                gameCode = extractJsonString(json, "gameCode") ?: ""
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
                battlerPositions = parseIntCsv(extractJsonString(json, "battlerPositions"), 4, defaultPositions)
            )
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