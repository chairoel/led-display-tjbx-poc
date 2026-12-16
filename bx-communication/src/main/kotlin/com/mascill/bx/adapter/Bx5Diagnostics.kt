package com.mascill.bx.adapter

import android.util.Log
import com.mascill.bx.protocol.bx5.Bx5Commands
import com.mascill.bx.protocol.bx5.Bx5FrameBuilder
import com.mascill.bx.protocol.bx5.Bx5MessageHeader
import com.mascill.bx.transport.BxTransport
import kotlinx.coroutines.delay

private const val TAG = "Bx5Debug"

/** Alat diagnosis saat controller tidak menjawab: sweep baud rate dan ping beberapa format. */
internal class Bx5Diagnostics(
    private val transport: BxTransport,
) {

    /**
     * Diagnostic: Sweep semua baud rate untuk cari yang direspon controller.
     * Test: 9600, 19200, 38400, 57600, 115200
     *
     * @param portName Serial port to test
     * @param onProgress Callback untuk update progress ke UI
     * @return Pair(workingBaudRate, fullReport) — workingBaudRate null jika semua gagal
     */
    suspend fun diagnosticBaudRateSweep(
        portName: String,
        onProgress: (String) -> Unit = {},
    ): Pair<Int?, String> {
        val results = StringBuilder()
        results.appendLine("╔══════════════════════════════════════")
        results.appendLine("║ BAUD RATE SWEEP — Testing all rates")
        results.appendLine("╚══════════════════════════════════════")
        Log.i(TAG, results.toString())
        onProgress("🔍 Starting baud rate sweep...")

        val baudRates = listOf(9600, 19200, 38400, 57600, 115200)
        var workingBaudRate: Int? = null

        for (baud in baudRates) {
            val line = "▶ Testing $baud baud..."
            Log.i(TAG, line)
            onProgress(line)
            results.appendLine(line)

            // Disconnect first
            transport.disconnect()
            delay(100)

            // Connect with new baud rate
            val connectResult = transport.connect(portName, baud)
            if (connectResult.isFailure) {
                val msg = "❌ $baud: connect failed — ${connectResult.exceptionOrNull()?.message}"
                Log.w(TAG, msg)
                results.appendLine(msg)
                continue
            }

            // Build ping frame with correct protocol format
            val tempBuilder = Bx5FrameBuilder.createDefault(controllerAddress = 3)
            val frame = tempBuilder.buildFrame(Bx5Commands.buildPing())

            Log.d(TAG, "  frame: ${frame.take(30).joinToString(" ") { "%02X".format(it) }}")

            // Send and wait for response
            transport.drainIncoming()
            val result = transport.sendAndReceive(
                data = frame,
                timeoutMs = 2000,
                isComplete = { it.isNotEmpty() },
            )

            result.fold(
                onSuccess = { data ->
                    val msg = "✅ $baud: GOT RESPONSE! ${data.size}B = " +
                        data.take(20).joinToString(" ") { "%02X".format(it) }
                    Log.w(TAG, msg)
                    results.appendLine(msg)
                    onProgress(msg)
                    if (workingBaudRate == null) {
                        workingBaudRate = baud
                    }
                },
                onFailure = {
                    val msg = "❌ $baud: no response"
                    Log.d(TAG, msg)
                    results.appendLine(msg)
                },
            )
            delay(100)
        }

        // Final summary
        results.appendLine("═══════════════════════════════════════")
        if (workingBaudRate != null) {
            val summary = "✅ FOUND! Controller responds at $workingBaudRate baud"
            results.appendLine(summary)
            Log.w(TAG, summary)
            onProgress(summary)
        } else {
            val summary = "❌ No response at any baud rate"
            results.appendLine(summary)
            Log.e(TAG, summary)
            onProgress(summary)
        }

        // Disconnect at the end
        transport.disconnect()

        val report = results.toString()
        Log.i(TAG, "BAUD RATE SWEEP COMPLETE:\n$report")
        return Pair(workingBaudRate, report)
    }

    /**
     * Diagnostic: coba ping dengan berbagai format frame untuk cari mana yang direspon controller.
     * Juga coba broadcast address dan tanpa wrapper.
     */
    suspend fun diagnosticPing(configControllerAddress: Int): String {
        val results = StringBuilder()
        results.appendLine("╔══════════════════════════════════════")
        results.appendLine("║ DIAGNOSTIC PING — Testing all formats")
        results.appendLine("╚══════════════════════════════════════")
        Log.i(TAG, results.toString())
        transport.emitStatus("🔍 Starting diagnostic ping...")

        val pingBody = Bx5Commands.buildPing()

        // Test different controller addresses with correct frame format
        data class TestConfig(
            val label: String,
            val controllerAddress: Int,
        )

        val configs = listOf(
            TestConfig("addr=3 (BX-5U1)", 3),
            TestConfig("addr=0x01", 0x01),
            TestConfig("addr=0x02", 0x02),
            TestConfig("addr=0x04", 0x04),
            TestConfig("addr=0xFEFF (broadcast)", 0xFEFF),
            TestConfig("addr=${configControllerAddress} (config)", configControllerAddress),
        )

        for (config in configs) {
            val builder = Bx5FrameBuilder(
                Bx5MessageHeader.withAddress(
                    controllerAddress = config.controllerAddress,
                    deviceType = Bx5MessageHeader.DEVICE_TYPE_BX_U2,
                ),
            )
            val frame = builder.buildFrame(pingBody)

            val line = "▶ ${config.label}: ${frame.size}B"
            Log.i(TAG, line)
            Log.d(TAG, "  frame: ${frame.take(40).joinToString(" ") { "%02X".format(it) }}" +
                if (frame.size > 40) " …" else "")
            transport.emitStatus(line)

            // Send and wait 2 seconds
            val result = transport.sendAndReceive(
                data = frame,
                timeoutMs = 2000,
                isComplete = { it.isNotEmpty() }, // Accept ANY response
            )

            result.fold(
                onSuccess = { data ->
                    val msg = "✅ ${config.label}: GOT RESPONSE! ${data.size}B = " +
                        data.take(30).joinToString(" ") { "%02X".format(it) }
                    Log.w(TAG, msg)
                    results.appendLine(msg)
                    transport.emitStatus(msg)
                },
                onFailure = {
                    val msg = "❌ ${config.label}: no response"
                    Log.d(TAG, msg)
                    results.appendLine(msg)
                },
            )
            delay(100) // Brief pause between tests
        }

        // Also test: can we receive ANYTHING at all? (passive listen)
        Log.i(TAG, "▶ Passive listen test (2s)...")
        transport.emitStatus("▶ Passive listen: waiting 2s for any stray data...")
        transport.drainIncoming()
        val stray = kotlinx.coroutines.withTimeoutOrNull(2000) {
            transport.receiveChunk()
        }
        if (stray != null) {
            val msg = "⚡ Passive: received ${stray.size}B = " +
                stray.joinToString(" ") { "%02X".format(it) }
            Log.w(TAG, msg)
            results.appendLine(msg)
            transport.emitStatus(msg)
        } else {
            val msg = "⬛ Passive: nothing received (RX line may be dead)"
            Log.w(TAG, msg)
            results.appendLine(msg)
            transport.emitStatus(msg)
        }

        val summary = results.toString()
        Log.i(TAG, "DIAGNOSTIC COMPLETE:\n$summary")
        transport.emitStatus("Diagnostic complete — check log")
        return summary
    }
}
