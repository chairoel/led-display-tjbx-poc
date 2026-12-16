package com.mascill.bx.adapter

import com.mascill.bx.access.Bx5Adapter
import com.mascill.bx.access.Bx5ScreenConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bx5Adapter hanya bicara lewat BxTransport, jadi bisa diuji tanpa port serial. */
class Bx5AdapterTransportTest {

    @Test
    fun connectFailsWhenTransportFails_andSendsNothing() = runTest {
        val transport = FakeBxTransport(connectResult = Result.failure(Exception("port tidak ada")))
        val adapter = Bx5Adapter(transport)

        val result = adapter.connect("/dev/ttyS1", 57600, Bx5ScreenConfig())

        assertTrue(result.isFailure)
        assertEquals(listOf("/dev/ttyS1" to 57600), transport.connects)
        assertTrue(transport.sent.isEmpty())
    }

    @Test
    fun pingBeforeConnectFails_andDoesNotTouchTransport() = runTest {
        val transport = FakeBxTransport()
        val adapter = Bx5Adapter(transport)

        val result = adapter.ping()

        assertTrue(result.isFailure)
        assertTrue(transport.connects.isEmpty())
        assertTrue(transport.sent.isEmpty())
    }

    @Test
    fun connectSendsWellFormedFramesThroughTransport() = runTest {
        val transport = FakeBxTransport()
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

    @Test
    fun connectClosesTransportWhenControllerIsSilent() = runTest {
        val transport = FakeBxTransport()
        val adapter = Bx5Adapter(transport)

        adapter.connect("/dev/ttyS1", 57600, Bx5ScreenConfig())

        assertEquals(1, transport.disconnects)
    }

    @Test
    fun connectScreensFailsWhenNoScreenAnswers() = runTest {
        val transport = FakeBxTransport()
        val adapter = Bx5Adapter(transport)
        val probed = mutableListOf<Int>()

        val result = adapter.connectScreens(
            portName = "/dev/ttyS1",
            baudRate = 57600,
            screens = listOf(Bx5ScreenConfig(controllerAddress = 1), Bx5ScreenConfig(controllerAddress = 2)),
            onScreenProbed = { index, _ -> probed += index },
        )

        assertTrue(result.isFailure)
        assertEquals(listOf(0, 1), probed)
        assertEquals(2, transport.sent.size)
        assertEquals(1, transport.disconnects)
    }
}
