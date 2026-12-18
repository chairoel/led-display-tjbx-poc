package com.mascill.bx.protocol.frame

import com.mascill.bx.protocol.command.Bx5Commands
import org.junit.Assert.assertArrayEquals
import org.junit.Test

/**
 * Golden test: the Ping frame the BX-5U1 panel actually answered (hardware, 14 Dec 2026 09:57).
 *
 * TX captured from the log (42 bytes), addr=3, device 55 02, randomNumber=0x1B.
 * If this test fails, the bytes on the wire have changed and a Ping to the real panel is likely to fail too.
 */
class PingGoldenFrameTest {

    private val capturedTx = hex(
        "A5 A5 A5 A5 A5 A5 A5 A5 " +
            "03 00 00 00 05 00 55 02 00 00 0A 00 00 90 96 1B 00 00 00 00 00 00 " +
            "05 00 1E 78 25 " +
            "01 A2 00 00 00 " +
            "5A 5A",
    )

    @Test
    fun `ping frame matches bytes accepted by the BX-5U1 panel`() {
        val header = Bx5MessageHeader(
            dstAddr = byteArrayOf(0x03, 0x00),
            deviceType = Bx5MessageHeader.DEVICE_TYPE_BX_U2,
            randomNumber = 0x1B,
        )

        val frame = BxMessage.escape(BxMessage(header, Bx5Commands.buildPing()).serialize())

        assertArrayEquals(capturedTx, frame)
    }

    private fun hex(s: String): ByteArray =
        s.trim().split(" ").filter { it.isNotEmpty() }
            .map { it.toInt(16).toByte() }.toByteArray()
}
