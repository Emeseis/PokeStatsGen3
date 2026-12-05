package com.rgds.pokestatsgen3

import android.content.Context
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.util.Locale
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
        val lines = BoundedReader(input)
        val output = process.outputStream.bufferedWriter(Charsets.UTF_8)
        val worker = Executors.newSingleThreadExecutor { work ->
            Thread(work, "PokeStatsReaderIPC").apply { isDaemon = true }
        }
    }

    private val snapshotCommands = HashMap<Gen3GameConfig, String>()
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
        val cmd = snapshotCommands.getOrPut(game) {
            "SNAP %X %X %X %X %X %X %X %X %d %X %X %X %X %X %X %X %d %X %X %X %X %X %d %X %X".format(
                Locale.ROOT,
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
        }
        val line = sendCommand(cmd) ?: return null
        return parseSnapshotJson(line)
    }

    @Synchronized
    fun readRaw(gbaAddr: Int, length: Int): ByteArray? {
        if (length !in 1..262_144) return null
        val line = sendCommand("READ %X %d".format(Locale.ROOT, gbaAddr, length), length * 2 + 128) ?: return null
        val fields = FlatJson.parse(line) ?: return null
        if (fields.string("status") != "OK") return null
        val hex = fields.string("hex") ?: return null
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
            current.lines.readLine(maxChars)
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
        internal fun readBoundedLine(reader: BufferedReader, limit: Int): String? =
            BoundedReader(reader).readLine(limit)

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
            val fields = FlatJson.parse(json) ?: return null
            val status = fields.string("status") ?: return null
            return ProbeResult(
                status = status,
                pid = fields.long("pid")?.toInt() ?: -1,
                gpspBase = fields.string("gpspBase") ?: "",
                gpspSize = fields.long("gpspSize") ?: 0L,
                ewramMapped = fields.boolean("ewramMapped") ?: false,
                iwramMapped = fields.boolean("iwramMapped") ?: false,
                romPath = fields.string("romPath") ?: "",
                gameCode = fields.string("gameCode") ?: "",
                identity = parseIdentity(fields)
            )
        }

        fun parseSnapshotJson(json: String): MemorySnapshot? {
            val fields = FlatJson.parse(json) ?: return null
            val status = fields.string("status") ?: return null
            val partyHex = fields.string("partyHex") ?: ""
            val enemyHex = fields.string("enemyHex") ?: ""
            val defaultPositions = intArrayOf(0, 1, 2, 3)
            return MemorySnapshot(
                status = status,
                pid = fields.long("pid")?.toInt() ?: -1,
                gpspBase = fields.string("gpspBase") ?: "",
                gpspSize = fields.long("gpspSize") ?: 0L,
                romPath = fields.string("romPath") ?: "",
                gameCode = fields.string("gameCode") ?: "",
                partyCount = fields.long("partyCount")?.toInt() ?: 0,
                seed0 = fields.long("seed0")?.toInt() ?: 0,
                seed = fields.long("seed") ?: 0L,
                partyBytes = hexToBytes(partyHex),
                enemyBytes = hexToBytes(enemyHex),
                battleTypeFlags = fields.long("battleTypeFlags") ?: 0L,
                battlersCount = fields.long("battlersCount")?.toInt() ?: 0,
                absentBattlerFlags = fields.long("absentBattlerFlags")?.toInt() ?: 0,
                battlerPartyIndexes = parseIntCsv(fields.string("battlerPartyIndexes"), 4, IntArray(4)),
                battlerPositions = parseIntCsv(fields.string("battlerPositions"), 4, defaultPositions),
                monToSwitchIntoIds = parseIntCsv(fields.string("monToSwitchIntoIds"), 4, intArrayOf(6, 6, 6, 6)),
                mapValid = fields.boolean("mapValid") ?: false,
                mapGroup = fields.long("mapGroup")?.toInt() ?: -1,
                mapNum = fields.long("mapNum")?.toInt() ?: -1,
                inBattleValid = fields.boolean("inBattleValid") ?: false,
                inBattle = fields.boolean("inBattle") ?: false,
                repelSteps = fields.long("repelSteps")?.toInt() ?: 0,
                playerX = fields.long("playerX")?.toInt() ?: 0,
                playerY = fields.long("playerY")?.toInt() ?: 0,
                avatarValid = fields.boolean("avatarValid") ?: false,
                avatarFlags = fields.long("avatarFlags")?.toInt() ?: 0,
                playerGfxId = fields.long("playerGfxId")?.toInt() ?: 0,
                specialItemId = fields.long("specialItemId")?.toInt() ?: 0,
                fluteByte = fields.long("fluteByte")?.toInt() ?: 0,
                playerFacing = fields.long("playerFacing")?.toInt() ?: 0,
                dexValid = fields.boolean("dexValid") ?: false,
                dexOwned = hexToBytes(fields.string("dexOwnedHex") ?: ""),
                dexSeen = hexToBytes(fields.string("dexSeenHex") ?: ""),
                roamerActive = fields.boolean("roamerActive") ?: false,
                roamerSpecies = fields.long("roamerSpecies")?.toInt() ?: 0,
                roamerLevel = fields.long("roamerLevel")?.toInt() ?: 0,
                roamerMapGroup = fields.long("roamerMapGroup")?.toInt() ?: 0,
                roamerMapNum = fields.long("roamerMapNum")?.toInt() ?: 0,
                outbreakActive = fields.boolean("outbreakActive") ?: false,
                outbreakSpecies = fields.long("outbreakSpecies")?.toInt() ?: 0,
                outbreakLevel = fields.long("outbreakLevel")?.toInt() ?: 0,
                outbreakProb = fields.long("outbreakProb")?.toInt() ?: 0,
                outbreakMapGroup = fields.long("outbreakMapGroup")?.toInt() ?: 0,
                outbreakMapNum = fields.long("outbreakMapNum")?.toInt() ?: 0,
                feebasSeedValid = fields.boolean("feebasSeedValid") ?: false,
                feebasSeed = fields.long("feebasSeed")?.toInt() ?: 0,
                identity = parseIdentity(fields),
                repelValid = fields.boolean("repelValid") ?: false,
                fluteValid = fields.boolean("fluteValid") ?: false,
                weather = fields.long("weather")?.toInt()?.takeIf { it in 0..255 },
                playerPositionValid = fields.boolean("playerPositionValid") ?: false,
                daycareStep = fields.long("daycareStep")?.toInt()?.takeIf { it in 0..255 }
            )
        }

        private fun parseIdentity(fields: FlatJson): GameIdentity? {
            val pid = fields.long("pid")?.toInt()?.takeIf { it > 0 } ?: return null
            val started = fields.long("processStart")?.takeIf { it > 0 } ?: return null
            val base = fields.string("gpspBase")?.takeIf { it.isNotBlank() } ?: return null
            val code = fields.string("gameCode")?.takeIf { it.length == 4 } ?: return null
            val revision = fields.long("romRevision")?.toInt()?.takeIf { it in 0..255 } ?: return null
            val rom = fields.string("romIdentity")?.takeIf { it.isNotBlank() } ?: return null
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

    }
}

private class BoundedReader(private val reader: BufferedReader) {
    private val buffer = CharArray(4096)
    private var next = 0
    private var end = 0

    fun readLine(limit: Int): String? {
        val result = StringBuilder(minOf(limit, buffer.size))
        while (true) {
            if (next == end) {
                end = reader.read(buffer)
                if (end < 0) return null
                next = 0
            }
            val start = next
            while (next < end && buffer[next] != '\n') next++
            val length = next - start
            if (result.length + length > limit) return null
            result.append(buffer, start, length)
            if (next < end) {
                next++
                return result.toString().trimEnd('\r')
            }
        }
    }
}
