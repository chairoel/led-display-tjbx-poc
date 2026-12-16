package com.mascill.bx.adapter

import com.mascill.bx.protocol.bx5.Bx5FrameBuilder
import com.mascill.bx.protocol.bx5.ProgramFileData
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Bx5FileTransferTest {

    private val file = ProgramFileData(
        fileName = "P000",
        data = ByteArray(1200) { it.toByte() },
        bitmapWidth = 96,
        bitmapHeight = 16,
    )

    @Test
    fun transferStopsAtFirstCommandWhenControllerIsSilent() = runTest {
        val transport = FakeBxTransport()
        val transfer = Bx5FileTransfer(Bx5CommandExecutor(transport))

        val result = transfer.transferProgramFile(Bx5FrameBuilder.createDefault(1), file)

        assertTrue(result.isFailure)
        assertEquals("hanya SFT yang boleh terkirim", 1, transport.sent.size)
        assertTrue(transport.statuses.any { it.startsWith("SFT") })
    }
}
