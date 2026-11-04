package com.tije.led.poc.domain.adapter

import com.tije.led.poc.domain.model.Bx5ScreenConfig
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.SectionPayload
import com.tije.led.poc.protocol.bx5.Bx5ByteUtils
import com.tije.led.poc.protocol.bx5.Bx5Commands
import com.tije.led.poc.protocol.bx5.Bx5FrameBuilder
import com.tije.led.poc.protocol.bx5.Bx5MessageHeader
import com.tije.led.poc.protocol.bx5.Bx5ProgramFile
import com.tije.led.poc.protocol.bx5.Bx5ResponseParser
import com.tije.led.poc.protocol.bx5.ErrorType
import com.tije.led.poc.protocol.bx5.ParsedResponse
import com.tije.led.poc.protocol.bx5.ProgramLockType
import com.tije.led.poc.protocol.bx5.TextCaptionArea
import com.tije.led.poc.serial.SerialPortManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

/**
 * LED adapter untuk ONBON BX-5 binary protocol.
 *
 * Mengimplementasi full WriteProgram flow:
 * 1. ProgramLock(UNLOCK)
 * 2. Ping (verify connection)
 * 3. GetMemVolume (check space)
 * 4. DeletePrograms
 * 5. Render text → Bitmap → Encode → BxProgramFile
 * 6. StartFileTransf → WriteFileBlock loop → EndFileTransf
 * 7. ProgramLock(SAVE_NO_POWER)
 *
 * Baud rate: 57600 (sesuai TJBX.exe)
 */
class Bx5Adapter(
    private val serialPortManager: SerialPortManager,
) : LEDAdapter {

    override val adapterName: String = "BX-5 Protocol"

    private var frameBuilder: Bx5FrameBuilder? = null
    private var screenConfig: Bx5ScreenConfig = Bx5ScreenConfig()

    /** Command response timeout in milliseconds */
    private var commandTimeoutMs = 3000L

    /** Block size for file transfer (should be less than FrameLenMax) */
    private val fileBlockSize = 512

    /** Delay between commands (ms) */
    private val interCommandDelayMs = 50L

    override suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig?,
    ): Result<Unit> {
        this.screenConfig = screenConfig ?: Bx5ScreenConfig()

        // Create frame builder with controller address
        val header = Bx5MessageHeader(
            dstAddr = this.screenConfig.controllerAddress.toByte(),
            deviceType = Bx5MessageHeader.DEVICE_TYPE_BX5_R5,
            frameLenMax = 1024,
        )
        frameBuilder = Bx5FrameBuilder(header)

        // Connect to serial port (BX-5 default baud rate is 57600)
        return serialPortManager.connect(portName, baudRate)
    }

    override suspend fun ping(): Result<PingResult> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))

        return try {
            val frame = builder.buildFrame(Bx5Commands.buildPing())
            val response = serialPortManager.sendAndReceive(frame, commandTimeoutMs)

            response.fold(
                onSuccess = { data ->
                    val unescaped = Bx5ByteUtils.unescape(data)
                    when (val parsed = Bx5ResponseParser.parseResponse(unescaped)) {
                        is ParsedResponse.PingStatus -> {
                            Result.success(
                                PingResult(
                                    isConnected = true,
                                    controllerType = "BX-5 (type=${parsed.controllerType})",
                                    firmwareVersion = parsed.firmwareVersion,
                                    screenWidth = parsed.screenWidth.takeIf { it > 0 }
                                        ?: screenConfig.width,
                                    screenHeight = parsed.screenHeight.takeIf { it > 0 }
                                        ?: screenConfig.height,
                                    colorType = parsed.colorType.takeIf { it > 0 }
                                        ?: screenConfig.colorType,
                                    brightness = parsed.brightness,
                                    isOn = parsed.isOn,
                                    baudRate = parsed.baudrate, // Baud rate dari controller
                                ),
                            )
                        }
                        is ParsedResponse.Ack, is ParsedResponse.AckWithData -> {
                            // Simple ACK without detailed status
                            Result.success(
                                PingResult(
                                    isConnected = true,
                                    controllerType = "BX-5 (ACK)",
                                    screenWidth = screenConfig.width,
                                    screenHeight = screenConfig.height,
                                    colorType = screenConfig.colorType,
                                ),
                            )
                        }
                        is ParsedResponse.Nack -> {
                            Result.failure(
                                Bx5ProtocolException("NACK: ${parsed.errorType.description}"),
                            )
                        }
                        is ParsedResponse.CrcError -> {
                            Result.failure(Bx5ProtocolException("CRC error in response"))
                        }
                        is ParsedResponse.Error -> {
                            Result.failure(
                                Bx5ProtocolException("Parse error: ${parsed.message}"),
                            )
                        }
                        else -> {
                            Result.failure(Bx5ProtocolException("Unexpected response type"))
                        }
                    }
                },
                onFailure = { e ->
                    Result.success(PingResult(isConnected = false))
                },
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))

        return try {
            // Step 1: Unlock program
            emitStatus("Unlocking program...")
            sendCommand(builder, Bx5Commands.buildProgramLock(ProgramLockType.UNLOCK))
                .onFailure { return Result.failure(it) }
            delay(interCommandDelayMs)

            // Step 2: Ping (verify connection)
            emitStatus("Verifying connection...")
            val pingResult = ping().getOrNull()
            if (pingResult?.isConnected != true) {
                return Result.failure(Bx5ProtocolException("Connection verification failed"))
            }
            delay(interCommandDelayMs)

            // Step 3: Get memory volume
            emitStatus("Checking memory...")
            val memResult = getMemoryVolume(builder)
            if (memResult.isFailure) {
                emitStatus("Warning: Could not check memory, continuing anyway...")
            }
            delay(interCommandDelayMs)

            // Step 4: Delete old programs
            emitStatus("Deleting old programs...")
            sendCommand(builder, Bx5Commands.buildFileDelete("P000.PRG"))
            // Ignore delete errors (file may not exist)
            delay(interCommandDelayMs)

            // Step 5: Generate program file from payload
            emitStatus("Generating program file...")
            val areas = buildTextCaptionAreas(payload)
            if (areas.isEmpty()) {
                return Result.failure(IllegalArgumentException("No text areas to send"))
            }

            // Use first enabled area for now (can extend to multi-area later)
            val programFile = Bx5ProgramFile.generateProgramFile(
                areaConfig = areas.first(),
                screenWidth = screenConfig.width,
                screenHeight = screenConfig.height,
                colorType = screenConfig.colorType,
            )

            // Step 6: Transfer file
            emitStatus("Transferring program file: ${programFile.fileName}")
            transferProgramFile(builder, programFile)
                .onFailure { return Result.failure(it) }

            // Step 7: Save program (non-volatile)
            emitStatus("Saving program...")
            delay(interCommandDelayMs)
            sendCommand(builder, Bx5Commands.buildProgramLock(ProgramLockType.SAVE_NO_POWER))
                .onFailure {
                    // Try to save even if previous steps had warnings
                    emitStatus("Warning: Save command failed, but transfer may have succeeded")
                }

            emitStatus("Program sent successfully!")
            Result.success(Unit)
        } catch (e: Exception) {
            emitError("SendText failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Turn screen on.
     */
    suspend fun turnOn(): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))
        return sendCommand(builder, Bx5Commands.buildSwitchScreen(turnOn = true))
            .map { Unit }
    }

    /**
     * Turn screen off.
     */
    suspend fun turnOff(): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))
        return sendCommand(builder, Bx5Commands.buildSwitchScreen(turnOn = false))
            .map { Unit }
    }

    override suspend fun disconnect() {
        frameBuilder?.resetSequence()
        frameBuilder = null
        serialPortManager.disconnect()
    }

    override val logFlow: SharedFlow<LogEntry> = serialPortManager.logFlow

    // -------------------------------------------------------------------------
    // Private Helper Methods
    // -------------------------------------------------------------------------

    private suspend fun sendCommand(
        builder: Bx5FrameBuilder,
        commandBody: ByteArray,
    ): Result<ParsedResponse> {
        return try {
            val frame = builder.buildFrame(commandBody)
            val response = serialPortManager.sendAndReceive(frame, commandTimeoutMs)

            response.fold(
                onSuccess = { data ->
                    val unescaped = Bx5ByteUtils.unescape(data)
                    val parsed = Bx5ResponseParser.parseResponse(unescaped)

                    when (parsed) {
                        is ParsedResponse.Ack,
                        is ParsedResponse.AckWithData,
                        is ParsedResponse.PingStatus,
                        is ParsedResponse.MemVolume,
                        -> Result.success(parsed)

                        is ParsedResponse.Nack -> {
                            if (parsed.errorType == ErrorType.FILE_NOT_EXIST) {
                                // File not exist is OK for delete
                                Result.success(parsed)
                            } else {
                                Result.failure(
                                    Bx5ProtocolException("NACK: ${parsed.errorType.description}"),
                                )
                            }
                        }
                        is ParsedResponse.CrcError -> {
                            Result.failure(Bx5ProtocolException("CRC error"))
                        }
                        is ParsedResponse.Error -> {
                            Result.failure(Bx5ProtocolException(parsed.message))
                        }
                        else -> Result.success(parsed)
                    }
                },
                onFailure = { Result.failure(it) },
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun getMemoryVolume(builder: Bx5FrameBuilder): Result<ParsedResponse.MemVolume> {
        return sendCommand(builder, Bx5Commands.buildGetMemVolume()).mapCatching { parsed ->
            when (parsed) {
                is ParsedResponse.MemVolume -> parsed
                else -> throw Bx5ProtocolException("Unexpected response for GetMemVolume")
            }
        }
    }

    private suspend fun transferProgramFile(
        builder: Bx5FrameBuilder,
        programFile: com.tije.led.poc.protocol.bx5.ProgramFileData,
    ): Result<Unit> {
        val fileName = programFile.fileName
        val fileData = programFile.data
        val fileLen = fileData.size

        // StartFileTransf
        emitStatus("Starting transfer: $fileName ($fileLen bytes)")
        sendCommand(
            builder,
            Bx5Commands.buildStartFileTransf(fileName, fileLen, overwrite = true),
        ).onFailure { return Result.failure(it) }
        delay(interCommandDelayMs)

        // WriteFileBlock loop
        var offset = 0
        var blockNum = 0
        while (offset < fileLen) {
            val remaining = fileLen - offset
            val blockSize = minOf(remaining, fileBlockSize)
            val blockData = fileData.copyOfRange(offset, offset + blockSize)

            blockNum++
            emitStatus("Sending block $blockNum: offset=$offset, size=$blockSize")

            sendCommand(builder, Bx5Commands.buildWriteFileBlock(offset, blockData))
                .onFailure { return Result.failure(it) }

            offset += blockSize
            delay(interCommandDelayMs)
        }

        // EndFileTransf
        emitStatus("Ending transfer...")
        sendCommand(builder, Bx5Commands.buildEndFileTransf())
            .onFailure { return Result.failure(it) }

        return Result.success(Unit)
    }

    private fun buildTextCaptionAreas(payload: RunningTextPayload): List<TextCaptionArea> {
        val areas = mutableListOf<TextCaptionArea>()

        // Build combined text from enabled sections
        fun addSection(section: SectionPayload, prefix: String) {
            if (!section.enabled) return

            val text = buildString {
                if (section.staticText.isNotBlank()) {
                    append(section.staticText)
                }
                if (section.dynamicText.isNotBlank()) {
                    if (isNotEmpty()) append(" ")
                    append(section.dynamicText)
                }
            }

            if (text.isNotBlank()) {
                areas.add(
                    TextCaptionArea(
                        text = text,
                        textColor = section.staticColor.argb,
                        fontSize = screenConfig.fontSize,
                        scrollSpeed = screenConfig.scrollSpeed,
                        displayMode = Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT,
                    ),
                )
            }
        }

        // For now, combine all enabled sections into one
        // (BX-5 supports multiple areas, but we'll start simple)
        val combinedText = buildString {
            listOf(
                payload.indoor to "Indoor",
                payload.side to "Side",
                payload.frontRear to "FrontRear",
            ).forEach { (section, _) ->
                if (section.enabled) {
                    if (section.staticText.isNotBlank()) {
                        if (isNotEmpty()) append(" | ")
                        append(section.staticText)
                    }
                    if (section.dynamicText.isNotBlank()) {
                        if (isNotEmpty()) append(" ")
                        append(section.dynamicText)
                    }
                }
            }
        }

        if (combinedText.isNotBlank()) {
            // Use the color from the first enabled section with content
            val primarySection = listOf(payload.indoor, payload.side, payload.frontRear)
                .firstOrNull { it.enabled && (it.staticText.isNotBlank() || it.dynamicText.isNotBlank()) }
                ?: payload.indoor

            areas.add(
                TextCaptionArea(
                    text = combinedText,
                    textColor = primarySection.staticColor.argb,
                    fontSize = screenConfig.fontSize,
                    scrollSpeed = screenConfig.scrollSpeed,
                    displayMode = Bx5ProgramFile.DISPLAY_MODE_SCROLL_LEFT,
                ),
            )
        }

        return areas
    }

    private fun emitStatus(message: String) {
        serialPortManager.emitStatus(message)
    }

    private fun emitError(message: String) {
        serialPortManager.emitError(message)
    }

    companion object {
        /** Default BX-5 baud rate */
        const val DEFAULT_BAUD_RATE = 57600
    }
}

/**
 * Exception for BX-5 protocol errors.
 */
class Bx5ProtocolException(message: String) : Exception(message)
