package com.rgds.pokestatsgen3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MemoryReaderTest {
    @Test
    fun rejectsMissingTerminatorAndOversizedResponses() {
        assertNull(MemoryReader.readBoundedLine("abc".reader().buffered(), 4))
        assertNull(MemoryReader.readBoundedLine("abcde\n".reader().buffered(), 4))
        assertEquals("abc", MemoryReader.readBoundedLine("abc\r\n".reader().buffered(), 4))
    }

    @Test
    fun timesOutSilentReaderAndReconnects() {
        val pipe = PipedInputStream()
        val writer = PipedOutputStream(pipe)
        val stopped = CountDownLatch(1)
        val silent = FakeProcess(pipe) { writer.close(); stopped.countDown() }
        val ready = FakeProcess(ByteArrayInputStream("{\"status\":\"OK\"}\n".toByteArray()))
        val processes = ArrayDeque(listOf(silent, ready))
        MemoryReader("unused", startProcess = { processes.removeFirst() }).use { reader ->
            assertNull(reader.probe())
            assertTrue(stopped.await(2, TimeUnit.SECONDS))
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
            var next: ProbeResult? = null
            while (next == null && System.nanoTime() < deadline) {
                Thread.sleep(25)
                next = reader.probe()
            }
            assertEquals("OK", next?.status)
        }
    }

    private class FakeProcess(
        private val source: InputStream,
        private val onDestroy: () -> Unit = {}
    ) : Process() {
        @Volatile private var alive = true
        private val output = ByteArrayOutputStream()
        override fun getInputStream() = source
        override fun getOutputStream() = output
        override fun getErrorStream() = ByteArrayInputStream(byteArrayOf())
        override fun waitFor() = 0
        override fun exitValue() = if (alive) throw IllegalThreadStateException() else 0
        override fun destroy() {
            alive = false
            onDestroy()
        }
    }
}
