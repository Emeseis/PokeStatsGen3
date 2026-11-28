package com.rgds.pokestatsgen3

import android.content.Context
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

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
    val enemyBytes: ByteArray
) {
    val isOk: Boolean get() = status == "OK" && partyBytes.size == Gen3Decoder.MON_SIZE * Gen3Decoder.PARTY_SIZE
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
        val cmd = "SNAP %X %X %X %X %X".format(
            game.partyAddr,
            game.partyCountAddr,
            game.enemyAddr,
            game.seedAddr,
            game.seed0Addr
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
        runCatching {
            stdinWriter?.apply {
                write("QUIT\n")
                flush()
                close()
            }
        }
        runCatching { stdoutReader?.close() }
        runCatching { process?.destroy() }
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
                .redirectErrorStream(false)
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
                enemyBytes = hexToBytes(enemyHex)
            )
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
            val token = "\"$key\":"
            var idx = json.indexOf(token)
            while (idx >= 0) {
                val beforeOk = idx == 0 || json[idx - 1] == '{' || json[idx - 1] == ',' || json[idx - 1].isWhitespace()
                if (beforeOk) {
                    var pos = idx + token.length
                    while (pos < json.length && json[pos].isWhitespace()) pos++
                    return pos
                }
                idx = json.indexOf(token, idx + token.length)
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