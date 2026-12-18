package com.mascill.bx.internal

import android.util.Log
import com.mascill.bx.BxTransport
import com.mascill.bx.protocol.BAUD_RATE_115200
import com.mascill.bx.protocol.BAUD_RATE_19200
import com.mascill.bx.protocol.BAUD_RATE_38400
import com.mascill.bx.protocol.BAUD_RATE_57600
import com.mascill.bx.protocol.BAUD_RATE_9600
import com.mascill.bx.protocol.DEFAULT_CONTROLLER_ADDRESS
import com.mascill.bx.protocol.command.Bx5Commands
import com.mascill.bx.protocol.frame.Bx5FrameBuilder
import com.mascill.bx.protocol.frame.Bx5MessageHeader
import kotlinx.coroutines.delay

/** Logcat tag for baud-rate and ping diagnostics. */
private const val TAG = BX5_DEBUG_TAG

/** Reply wait for each diagnostic attempt, and the passive-listen duration, in milliseconds. */
private const val DIAGNOSTIC_TIMEOUT_MS = 2_000L

/** Pause between diagnostic attempts, in milliseconds. */
private const val DIAGNOSTIC_PAUSE_MS = 100L

/** Baud rates the sweep tries, in order. */
private val SWEEP_BAUD_RATES = listOf(
    BAUD_RATE_9600,
    BAUD_RATE_19200,
    BAUD_RATE_38400,
    BAUD_RATE_57600,
    BAUD_RATE_115200,
)

/** Extra controller addresses tried by the diagnostic ping, besides the default and the config address. */
private val PROBE_ADDRESSES = listOf(0x01, 0x02, 0x04)

/** Broadcast address `0xFEFF` tried by the diagnostic ping. */
private const val PROBE_ADDRESS_FEFF = 0xFEFF

/** Leading frame bytes included in the baud-sweep log. */
private const val SWEEP_FRAME_PREVIEW_BYTES = 30

/** Leading reply bytes included in the baud-sweep log. */
private const val SWEEP_RESPONSE_PREVIEW_BYTES = 20

/** Leading frame bytes included in the diagnostic-ping log. */
private const val PING_FRAME_PREVIEW_BYTES = 40

/** Leading reply bytes included in the diagnostic-ping log. */
private const val PING_RESPONSE_PREVIEW_BYTES = 30

/**
 * Diagnostics for a controller that does not answer.
 *
 * Sweeps baud rates and pings several addresses.
 *
 * @param transport serial path. The sweep opens and closes it; the ping expects it open.
 */
internal class Bx5Diagnostics(
    private val transport: BxTransport,
) {

    /**
     * Sweep every baud rate and find the one the controller answers.
     *
     * Rates tried: 9600, 19200, 38400, 57600, 115200. The port is closed before
     * each attempt and again at the end.
     *
     * @param portName serial port to test
     * @param onProgress reports each attempt to the UI
     * @return the first baud rate that answered, and the full report. The baud rate
     *   is null when every rate failed.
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

        var workingBaudRate: Int? = null

        for (baud in SWEEP_BAUD_RATES) {
            val line = "▶ Testing $baud baud..."
            Log.i(TAG, line)
            onProgress(line)
            results.appendLine(line)

            // Disconnect first
            transport.disconnect()
            delay(DIAGNOSTIC_PAUSE_MS)

            // Connect with new baud rate
            val connectResult = transport.connect(portName, baud)
            if (connectResult.isFailure) {
                val msg = "❌ $baud: connect failed — ${connectResult.exceptionOrNull()?.message}"
                Log.w(TAG, msg)
                results.appendLine(msg)
                continue
            }

            // Build ping frame with correct protocol format
            val tempBuilder = Bx5FrameBuilder.createDefault(controllerAddress = DEFAULT_CONTROLLER_ADDRESS)
            val frame = tempBuilder.buildFrame(Bx5Commands.buildPing())

            Log.d(TAG, "  frame: ${frame.take(SWEEP_FRAME_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }}")

            // Send and wait for response
            transport.drainIncoming()
            val result = transport.sendAndReceive(
                data = frame,
                timeoutMs = DIAGNOSTIC_TIMEOUT_MS,
                isComplete = { it.isNotEmpty() },
            )

            result.fold(
                onSuccess = { data ->
                    val msg = "✅ $baud: GOT RESPONSE! ${data.size}B = " +
                        data.take(SWEEP_RESPONSE_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }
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
            delay(DIAGNOSTIC_PAUSE_MS)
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
     * Ping several addresses and report which ones the controller answers.
     *
     * Tries the BX-5U1 address, [PROBE_ADDRESSES], the broadcast address, and
     * [configControllerAddress]. The port must already be open. After the addressed
     * pings, listens passively for stray RX bytes.
     *
     * @return the full text report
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
        /**
         * One diagnostic ping.
         *
         * @property label text written to the report
         * @property controllerAddress address placed in the frame header
         */
        data class TestConfig(
            val label: String,
            val controllerAddress: Int,
        )

        val configs = listOf(
            TestConfig("addr=$DEFAULT_CONTROLLER_ADDRESS (BX-5U1)", DEFAULT_CONTROLLER_ADDRESS),
        ) + PROBE_ADDRESSES.map { TestConfig("addr=0x%02X".format(it), it) } + listOf(
            TestConfig("addr=0xFEFF (broadcast)", PROBE_ADDRESS_FEFF),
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
            Log.d(TAG, "  frame: ${frame.take(PING_FRAME_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }}" +
                if (frame.size > PING_FRAME_PREVIEW_BYTES) " …" else "")
            transport.emitStatus(line)

            // Send and wait 2 seconds
            val result = transport.sendAndReceive(
                data = frame,
                timeoutMs = DIAGNOSTIC_TIMEOUT_MS,
                isComplete = { it.isNotEmpty() }, // Accept ANY response
            )

            result.fold(
                onSuccess = { data ->
                    val msg = "✅ ${config.label}: GOT RESPONSE! ${data.size}B = " +
                        data.take(PING_RESPONSE_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }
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
            delay(DIAGNOSTIC_PAUSE_MS) // Brief pause between tests
        }

        // Also test: can we receive ANYTHING at all? (passive listen)
        Log.i(TAG, "▶ Passive listen test (2s)...")
        transport.emitStatus("▶ Passive listen: waiting 2s for any stray data...")
        transport.drainIncoming()
        val stray = kotlinx.coroutines.withTimeoutOrNull(DIAGNOSTIC_TIMEOUT_MS) {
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
