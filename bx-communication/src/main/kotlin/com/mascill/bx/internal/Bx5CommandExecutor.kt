package com.mascill.bx.internal

import android.util.Log
import com.mascill.bx.Bx5ProtocolException
import com.mascill.bx.BxTransport
import com.mascill.bx.protocol.command.Bx5Commands
import com.mascill.bx.protocol.frame.Bx5ByteUtils
import com.mascill.bx.protocol.frame.Bx5FrameBuilder
import com.mascill.bx.protocol.response.Bx5ResponseParser
import com.mascill.bx.protocol.response.ErrorType
import com.mascill.bx.protocol.response.ParsedResponse

/** Logcat tag for one command exchange. */
private const val TAG = BX5_DEBUG_TAG

/** Number of raw frame or reply bytes included in the log. */
private const val LOG_PREVIEW_BYTES = 80

/** Number of unescaped reply bytes included in the log. */
private const val LOG_UNESCAPED_PREVIEW_BYTES = 60

/**
 * Sends one BX-5 command through [BxTransport] and parses the reply.
 *
 * Shared by the session, the file transfer, and the text writer.
 *
 * @param transport serial path
 * @param commandTimeoutMs wait limit for one reply, in milliseconds
 */
internal class Bx5CommandExecutor(
    private val transport: BxTransport,
    private val commandTimeoutMs: Long = DEFAULT_COMMAND_TIMEOUT_MS,
) {

    /**
     * Build a frame for [commandBody], send it, and return the raw reply.
     *
     * Does not parse the reply. [sendCommand] does that.
     *
     * @param builder frame builder for the current controller address
     * @param commandBody command body from [Bx5Commands], without the envelope
     */
    suspend fun exchange(
        builder: Bx5FrameBuilder,
        commandBody: ByteArray,
    ): Result<ByteArray> {
        val frame = builder.buildFrame(commandBody)
        val name = Bx5Commands.commandName(commandBody)
        val seq = builder.currentSequence()

        // ── DEBUG: Log command body & frame ──
        Log.d(TAG, "── exchange() ──")
        Log.d(TAG, "  cmd=$name  seq=$seq")
        Log.d(TAG, "  cmdBody (${commandBody.size} B): ${commandBody.joinToString(" ") { "%02X".format(it) }}")
        Log.d(TAG, "  frame   (${frame.size} B): ${frame.take(LOG_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) }}" +
            if (frame.size > LOG_PREVIEW_BYTES) " …(${frame.size - LOG_PREVIEW_BYTES} more)" else "")
        emitStatus("TX $name · seq=$seq · ${frame.size} B")

        val startMs = System.currentTimeMillis()
        val result = transport.sendAndReceive(
            data = frame,
            timeoutMs = commandTimeoutMs,
            isComplete = Bx5ResponseParser::isCompleteFrame,
            hasFrameStart = Bx5ResponseParser::hasFrameStart,
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        result.fold(
            onSuccess = { data ->
                Log.d(TAG, "  RX OK (${data.size} B) in ${elapsedMs}ms: " +
                    data.take(LOG_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) } +
                    if (data.size > LOG_PREVIEW_BYTES) " …" else "")
            },
            onFailure = { e ->
                Log.w(TAG, "  RX FAIL in ${elapsedMs}ms: ${e.message}")
            },
        )
        return result
    }

    /** One-line description of [parsed], for logs and the status tab. */
    fun describe(parsed: ParsedResponse): String = when (parsed) {
        is ParsedResponse.Ack -> "ACK"
        is ParsedResponse.AckWithData -> "ACK+${parsed.data.size}B"
        is ParsedResponse.Nack -> "NACK ${parsed.errorType.description}"
        is ParsedResponse.CrcError -> "CRC error"
        is ParsedResponse.PingStatus ->
            "Ping ${parsed.screenWidth}x${parsed.screenHeight} fw=${parsed.firmwareVersion}"
        is ParsedResponse.MemVolume -> "Mem ${parsed.availableBytes}/${parsed.totalBytes}"
        is ParsedResponse.DirSize -> "Dir ${parsed.dirNum} files"
        is ParsedResponse.DirBlock -> "Dir ${parsed.fileNames.size} files"
        is ParsedResponse.Error -> parsed.message
    }

    /**
     * Send one command and parse the reply.
     *
     * ACK, ping, memory volume, directory size, and directory block replies succeed.
     * [ErrorType.FILE_NOT_EXIST] also succeeds, because delete treats that NACK as
     * "already gone". Any other NACK, CRC error, or parse error fails with
     * [Bx5ProtocolException]. A missing reply is returned as the transport failure.
     *
     * @param builder frame builder for the current controller address
     * @param commandBody command body from [Bx5Commands], without the envelope
     */
    suspend fun sendCommand(
        builder: Bx5FrameBuilder,
        commandBody: ByteArray,
    ): Result<ParsedResponse> {
        return try {
            val name = Bx5Commands.commandName(commandBody)
            Log.d(TAG, "sendCommand($name) →")
            val response = exchange(builder, commandBody)

            response.fold(
                onSuccess = { data ->
                    val stripped = Bx5ResponseParser.stripWrapper(data)
                    val unescaped = Bx5ByteUtils.unescape(stripped)
                    Log.d(TAG, "  unescaped (${unescaped.size} B): " +
                        unescaped.take(LOG_UNESCAPED_PREVIEW_BYTES).joinToString(" ") { "%02X".format(it) } +
                        if (unescaped.size > LOG_UNESCAPED_PREVIEW_BYTES) " …" else "")
                    val parsed = Bx5ResponseParser.parseResponse(unescaped)
                    Log.i(TAG, "  parsed: ${describe(parsed)}")
                    emitStatus("RX $name · ${describe(parsed)} · ${data.size} B")

                    when (parsed) {
                        is ParsedResponse.Ack,
                        is ParsedResponse.AckWithData,
                        is ParsedResponse.PingStatus,
                        is ParsedResponse.MemVolume,
                        is ParsedResponse.DirSize,
                        -> {
                            Log.d(TAG, "  → OK ($name)")
                            Result.success(parsed)
                        }

                        is ParsedResponse.Nack -> {
                            if (parsed.errorType == ErrorType.FILE_NOT_EXIST) {
                                Log.d(TAG, "  → NACK FILE_NOT_EXIST (OK for delete)")
                                Result.success(parsed)
                            } else {
                                Log.e(TAG, "  → NACK: ${parsed.errorType.name} (${parsed.errorType.description})")
                                Result.failure(
                                    Bx5ProtocolException("NACK: ${parsed.errorType.description}"),
                                )
                            }
                        }
                        is ParsedResponse.CrcError -> {
                            Log.e(TAG, "  → CRC ERROR in response")
                            Result.failure(Bx5ProtocolException("CRC error"))
                        }
                        is ParsedResponse.Error -> {
                            Log.e(TAG, "  → PARSE ERROR: ${parsed.errorType} ${parsed.message}")
                            Result.failure(Bx5ProtocolException(parsed.message))
                        }
                        else -> {
                            Log.d(TAG, "  → OTHER response type: ${parsed::class.simpleName}")
                            Result.success(parsed)
                        }
                    }
                },
                onFailure = {
                    Log.e(TAG, "  → exchange FAILED for $name: ${it.message}")
                    Result.failure(it)
                },
            )
        } catch (e: Exception) {
            Log.e(TAG, "  → sendCommand EXCEPTION: ${e.message}", e)
            Result.failure(e)
        }
    }

    /** Forward a protocol-level status line to [BxTransport.emitStatus]. */
    fun emitStatus(message: String) {
        transport.emitStatus(message)
    }

    /** Forward a protocol-level error line to [BxTransport.emitError]. */
    fun emitError(message: String) {
        transport.emitError(message)
    }
}
