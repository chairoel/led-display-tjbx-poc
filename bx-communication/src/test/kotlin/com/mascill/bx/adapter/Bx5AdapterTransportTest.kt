package com.mascill.bx.adapter

import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.transport.BxTransport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeoutException

/** Bx5Adapter hanya bicara lewat [BxTransport], jadi bisa diuji tanpa port serial. */
@OptIn(ExperimentalCoroutinesApi::class)
class Bx5AdapterTransportTest {

    private class FakeTransport(
        private val connectResult: Result<Unit> = Result.success(Unit),
    ) : BxTransport {
        val connects = mutableListOf<Pair<String, Int>>()
        val sent = mutableListOf<ByteArray>()
        val statuses = mutableListOf<String>()
        var disconnects = 0

        override suspend fun connect(portName: String, baudRate: Int): Result<Unit> {
            connects += portName to baudRate
            return connectResult
        }

        override fun disconnect() {
            disconnects++
        }

        override suspend fun sendAndReceive(
            data: ByteArray,
            timeoutMs: Long,
            isComplete: (ByteArray) -> Boolean,
            hasFrameStart: (ByteArray) -> Boolean,
        ): Result<ByteArray> {
            sent += data
            return Result.failure(TimeoutException("tidak ada controller"))
        }

        override fun drainIncoming() = Unit

        override suspend fun receiveChunk(): ByteArray = ByteArray(0)

        override fun emitStatus(message: String) {
            statuses += message
        }

        override fun emitError(message: String) {
            statuses += message
        }
    }

    @Test
    fun connectFailsWhenTransportFails_andSendsNothing() = runTest {
        val transport = FakeTransport(connectResult = Result.failure(Exception("port tidak ada")))
        val adapter = Bx5Adapter(transport)

        val result = adapter.connect("/dev/ttyS1", 57600, Bx5ScreenConfig())

        assertTrue(result.isFailure)
        assertEquals(listOf("/dev/ttyS1" to 57600), transport.connects)
        assertTrue(transport.sent.isEmpty())
    }

    @Test
    fun pingBeforeConnectFails_andDoesNotTouchTransport() = runTest {
        val transport = FakeTransport()
        val adapter = Bx5Adapter(transport)

        val result = adapter.ping()

        assertTrue(result.isFailure)
        assertTrue(transport.connects.isEmpty())
        assertTrue(transport.sent.isEmpty())
    }

    @Test
    fun connectSendsWellFormedFramesThroughTransport() = runTest {
        val transport = FakeTransport()
        val adapter = Bx5Adapter(transport)

        val result = adapter.connect("/dev/ttyS1", 57600, Bx5ScreenConfig())

        // Fake tidak pernah menjawab, jadi Ping gagal dan connect gagal.
        assertTrue(result.isFailure)
        assertFalse(transport.sent.isEmpty())
        transport.sent.forEach { frame ->
            assertTrue("frame harus diawali 8 byte A5", frame.take(8).all { it == 0xA5.toByte() })
            assertEquals(listOf(0x5A.toByte(), 0x5A.toByte()), frame.takeLast(2))
        }
        assertTrue(transport.statuses.isNotEmpty())
    }
}
