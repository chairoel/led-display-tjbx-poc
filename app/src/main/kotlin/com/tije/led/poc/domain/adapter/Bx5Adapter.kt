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
import com.tije.led.poc.protocol.bx5.FileType
import com.tije.led.poc.protocol.bx5.ParsedResponse
import com.tije.led.poc.protocol.bx5.ProgramLockType
import com.tije.led.poc.protocol.bx5.TextCaptionArea
import com.tije.led.poc.serial.SerialPortManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

/**
 * LED adapter untuk ONBON BX-5 binary protocol.
 *
 * Flow berdasarkan log console TJBX.exe real (4 Nov 2026):
 *
 * Connect:
 *   - ProgramLock(UNLOCK)
 *   - Ping
 *
 * WriteProgram (per-screen):
 *   1. SFT — StartFileTransf
 *   2. RDB — ReadDirBlock (check existing files)
 *   3. GMV — GetMemVolume (verify memory)
 *   4. SWF — StartWriteFile ← BARU
 *   5. WFB — WriteFileBlock loop
 *   6. EFT — EndFileTransf
 *   → write program success
 *
 * Disconnect:
 *   - ProgramLock(SAVE_NO_POWER)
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
        val result = serialPortManager.connect(portName, baudRate)
        if (result.isFailure) return result

        // Post-connect: Unlock + Ping (sekali saja, berdasarkan log TJBX.exe real)
        val builder = frameBuilder ?: return result

        emitStatus("Unlocking program...")
        sendCommand(builder, Bx5Commands.buildProgramLock(ProgramLockType.UNLOCK))
        delay(interCommandDelayMs)

        emitStatus("Pinging controller...")
        val pingResult = ping()
        pingResult.fold(
            onSuccess = { info ->
                emitStatus("Ping OK: ${info.controllerType}")
            },
            onFailure = {
                emitStatus("Ping warning: ${it.message}")
            },
        )
        delay(interCommandDelayMs)

        return Result.success(Unit)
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
            // Generate program file from payload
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

            // Execute WriteProgram flow (sesuai log TJBX.exe real)
            // Flow: SFT → RDB → GMV → SWF → WFB → EFT
            // ProgramLock sudah dipanggil saat connect, Save saat disconnect
            transferProgramFile(builder, programFile)
                .onFailure { return Result.failure(it) }

            emitStatus("Screen 1: write program success.")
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
        // Save program sebelum disconnect (sesuai log TJBX.exe real)
        frameBuilder?.let { builder ->
            emitStatus("Saving program to flash...")
            sendCommand(builder, Bx5Commands.buildProgramLock(ProgramLockType.SAVE_NO_POWER))
        }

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

    /**
     * Transfer program file ke controller.
     *
     * Flow sesuai log TJBX.exe real (4 Nov 2026):
     * SFT → RDB → GMV → SWF → WFB → EFT → write program success
     */
    private suspend fun transferProgramFile(
        builder: Bx5FrameBuilder,
        programFile: com.tije.led.poc.protocol.bx5.ProgramFileData,
    ): Result<Unit> {
        val fileName = programFile.fileName
        val fileData = programFile.data
        val fileLen = fileData.size

        // Step 1: SFT — StartFileTransf
        emitStatus("Screen 1: SFT.")
        sendCommand(
            builder,
            Bx5Commands.buildStartFileTransf(fileName, fileLen, overwrite = true),
        ).onFailure { return Result.failure(it) }
        delay(interCommandDelayMs)

        // Step 2: RDB — ReadDirBlock (check existing files)
        emitStatus("Screen 1: RDB.")
        sendCommand(builder, Bx5Commands.buildStartReadDir(FileType.PROGRAM))
        // Ignore result — informational only, sesuai TJBX.exe
        delay(interCommandDelayMs)

        // Step 3: GMV — GetMemVolume
        emitStatus("Screen 1: GMV.")
        val memResult = getMemoryVolume(builder)
        memResult.fold(
            onSuccess = { memVolume ->
                if (memVolume.availableBytes < fileLen) {
                    return Result.failure(
                        Bx5ProtocolException(
                            "MEM not enough: need $fileLen bytes, " +
                            "available ${memVolume.availableBytes}",
                        ),
                    )
                }
            },
            onFailure = {
                emitStatus("GMV: Warning — could not check memory, continuing...")
            },
        )
        delay(interCommandDelayMs)

        // Step 4: SWF — StartWriteFile (BARU! berdasarkan log TJBX.exe)
        emitStatus("Screen 1: SWF.")
        sendCommand(
            builder,
            Bx5Commands.buildStartWriteFile(fileName, fileLen),
        ).onFailure {
            // Jika SWF gagal, coba tanpa SWF (fallback untuk controller yang tidak support)
            emitStatus("SWF: Command failed (cmd 0x13 not supported?), trying direct write...")
        }
        delay(interCommandDelayMs)

        // Step 5: WFB — WriteFileBlock (loop)
        var offset = 0
        var blockNum = 0
        while (offset < fileLen) {
            val remaining = fileLen - offset
            val blockSize = minOf(remaining, fileBlockSize)
            val blockData = fileData.copyOfRange(offset, offset + blockSize)

            blockNum++
            if (blockNum == 1) {
                emitStatus("Screen 1: WFB.")
            }

            sendCommand(builder, Bx5Commands.buildWriteFileBlock(offset, blockData))
                .onFailure { return Result.failure(it) }

            offset += blockSize
            delay(interCommandDelayMs)
        }

        // Step 6: EFT — EndFileTransf
        emitStatus("Screen 1: EFT.")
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
