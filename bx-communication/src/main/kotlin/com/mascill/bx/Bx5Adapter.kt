package com.mascill.bx

import android.util.Log
import com.mascill.bx.internal.BX5_DEBUG_TAG
import com.mascill.bx.internal.Bx5CommandExecutor
import com.mascill.bx.internal.Bx5Diagnostics
import com.mascill.bx.internal.Bx5FileTransfer
import com.mascill.bx.internal.Bx5TextWriter
import com.mascill.bx.internal.INTER_COMMAND_DELAY_MS
import com.mascill.bx.internal.NoMatchingText
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.CaptionFontStyle
import com.mascill.bx.model.DisplayTarget
import com.mascill.bx.model.PingResult
import com.mascill.bx.model.RunningTextPayload
import com.mascill.bx.protocol.BAUD_RATE_57600
import com.mascill.bx.protocol.BAUD_RATE_9600
import com.mascill.bx.protocol.command.Bx5Commands
import com.mascill.bx.protocol.frame.Bx5ByteUtils
import com.mascill.bx.protocol.frame.Bx5FrameBuilder
import com.mascill.bx.protocol.frame.Bx5MessageHeader
import com.mascill.bx.protocol.response.Bx5ResponseParser
import com.mascill.bx.protocol.response.ParsedResponse
import kotlinx.coroutines.delay

/**
 * ONBON BX-5 protocol session.
 *
 * Holds connection state (address and which screens are online) and is the entry
 * point used by the app. The work is split across internal classes:
 *
 * - [Bx5CommandExecutor] sends one command and parses the reply
 * - [Bx5FileTransfer] runs SFT, SRD, RDB, GMV, SWF, WFB, and EFT
 * - [Bx5TextWriter] turns a text payload into a program file for one screen
 * - [Bx5Diagnostics] sweeps baud rates and pings several frame formats
 *
 * Flow taken from a real TJBX.exe console log (4 Nov 2026):
 *
 * Connect:
 *   - ProgramLock(UNLOCK)
 *   - Ping
 *
 * WriteProgram (per screen):
 *   1. SFT — StartFileTransf
 *   2. SRD + RDB — StartReadDir, then ReadDirBlock until LastBlockFlag = 1
 *   3. GMV — GetMemVolume (check free memory)
 *   4. SWF — StartWriteFile
 *   5. WFB — WriteFileBlock loop
 *   6. EFT — EndFileTransf
 *   → write program success
 *
 * Disconnect:
 *   - ProgramLock(SAVE_NO_POWER)
 *
 * Baud rate: 57600, matching TJBX.exe.
 *
 * @param transport serial send and receive path
 * @param sections app preset that maps a BTID to one payload section. Without a
 *   real preset, no screen receives text.
 */
class Bx5Adapter(
    private val transport: BxTransport,
    private val sections: BtidSections = BtidSections { _, _ -> null },
) {

    /** Name shown for this protocol. */
    val adapterName: String = "BX-5 Protocol"

    /** Frame builder for the address currently selected. Null when disconnected. */
    private var frameBuilder: Bx5FrameBuilder? = null

    /** Screen used by single-screen connect, and the first screen that answered a probe. */
    private var screenConfig: Bx5ScreenConfig = Bx5ScreenConfig()

    /** Screens that answered the latest Ping. Text is sent only to this list. */
    private var onlineScreens: List<Bx5ScreenConfig> = emptyList()

    /** Sends one command and parses the reply. */
    private val executor = Bx5CommandExecutor(transport)

    /** Program-file transfer: SFT through EFT. */
    private val fileTransfer = Bx5FileTransfer(executor)

    /** Builds a program file from a text payload and transfers it. */
    private val textWriter = Bx5TextWriter(executor, fileTransfer)

    /** Baud-rate sweep and multi-format ping. */
    private val diagnostics = Bx5Diagnostics(transport)

    /**
     * Open [portName], unlock the program, and ping the controller.
     *
     * A [Bx5ProtocolException] from Ping means the controller replied with a NACK,
     * a CRC error, or unexpected content, so the session stays open. Any other
     * Ping failure closes the port: an open serial port alone does not mean a
     * controller is present.
     *
     * @param baudRate serial baud rate. The BX-5 default is [DEFAULT_BAUD_RATE]
     * @param screenConfig screen for this session, or the BX-5U1 defaults when null
     */
    suspend fun connect(
        portName: String,
        baudRate: Int,
        screenConfig: Bx5ScreenConfig?,
    ): Result<Unit> {
        this.screenConfig = screenConfig ?: Bx5ScreenConfig()

        // ── DEBUG: Log screen config & possible TJBX screen match ──
        Log.i(TAG, "┌─────────────────────────────────────────────────")
        Log.i(TAG, "│ BX5 CONNECT")
        Log.i(TAG, "│ port=$portName  baud=$baudRate")
        Log.i(TAG, "│ screenConfig: ${this.screenConfig.width}x${this.screenConfig.height}" +
            "  colorType=${this.screenConfig.colorType}" +
            "  fontSize=${this.screenConfig.fontSize}" +
            "  fontStyle=${this.screenConfig.fontStyle}" +
            "  scrollSpeed=${this.screenConfig.scrollSpeed}" +
            "  ctrlAddr=${this.screenConfig.controllerAddress}")
        Log.i(TAG, "│ TJBX.txt screen match (best guess):")
        Log.i(TAG, "│   Screen 1: ${FRONT_WIDTH}x$FRONT_HEIGHT BTID=${DisplayTarget.FRONT_REAR.prefix} (Front)")
        Log.i(TAG, "│   Screen 2:  ${SIDE_WIDTH}x$SIDE_HEIGHT BTID=${DisplayTarget.INDOOR.prefix} (Indoor)")
        Log.i(TAG, "│   Screen 3:  ${SIDE_WIDTH}x$SIDE_HEIGHT BTID=${DisplayTarget.SIDE.prefix} (Side)")
        Log.i(TAG, "│   Screen 4:  ${SIDE_WIDTH}x$SIDE_HEIGHT BTID=${DisplayTarget.SIDE.prefix} (Side/Rear)")
        val matchedScreen = when {
            this.screenConfig.width == TEST_PANEL_WIDTH && this.screenConfig.height == TEST_PANEL_HEIGHT ->
                "Panel uji BX-5U1 ${TEST_PANEL_WIDTH}x$TEST_PANEL_HEIGHT " +
                    "(bukan layar bus ${SIDE_WIDTH}x$SIDE_HEIGHT / ${FRONT_WIDTH}x$FRONT_HEIGHT)"
            this.screenConfig.width == FRONT_WIDTH && this.screenConfig.height == FRONT_HEIGHT ->
                "Screen 1 (Front ${FRONT_WIDTH}x$FRONT_HEIGHT)"
            this.screenConfig.width == SIDE_WIDTH && this.screenConfig.height == SIDE_HEIGHT ->
                "Screen 2/3/4 (${SIDE_WIDTH}x$SIDE_HEIGHT) — bisa Indoor/Side/Rear"
            else -> "UNKNOWN — tidak cocok dengan TJBX.txt"
        }
        Log.w(TAG, "│ ⚠ Kemungkinan screen: $matchedScreen")
        Log.i(TAG, "└─────────────────────────────────────────────────")
        executor.emitStatus("Config: ${this.screenConfig.width}x${this.screenConfig.height} " +
            "color=${this.screenConfig.colorType} addr=${this.screenConfig.controllerAddress} → $matchedScreen")

        // Create frame builder with controller address (2-byte LE)
        val header = Bx5MessageHeader.withAddress(
            controllerAddress = this.screenConfig.controllerAddress,
            deviceType = Bx5MessageHeader.DEVICE_TYPE_BX_U2,
        )
        frameBuilder = Bx5FrameBuilder(header)
        Log.d(TAG, "FrameBuilder created: dstAddr=[%02X %02X] deviceType=[%02X %02X]".format(
            header.dstAddr[0], header.dstAddr[1], header.deviceType[0], header.deviceType[1]))

        // Connect to serial port (BX-5 default baud rate is 57600)
        val result = transport.connect(portName, baudRate)
        if (result.isFailure) {
            Log.e(TAG, "Serial connect FAILED: ${result.exceptionOrNull()?.message}")
            return result
        }
        Log.i(TAG, "Serial port connected OK")

        // Post-connect: Unlock + Ping (sekali saja, berdasarkan log TJBX.exe real)
        val builder = frameBuilder ?: return result

        executor.emitStatus("Unlocking program...")
        Log.d(TAG, "Sending ProgramLock(UNLOCK)...")
        // The UNLOCK result is only logged. TJBX.exe does not fail the connection on it.
        // The Ping below decides whether the controller actually replied.
        executor.sendCommand(builder, Bx5Commands.buildProgramLock(locked = false)).onFailure {
            Log.w(TAG, "⚠ ProgramLock(UNLOCK) failed (ignored): ${it.message}")
        }
        delay(INTER_COMMAND_DELAY_MS)

        executor.emitStatus("Pinging controller...")
        Log.d(TAG, "Sending Ping...")
        val pingResult = ping()
        pingResult.fold(
            onSuccess = { info ->
                executor.emitStatus("Ping OK: ${info.controllerType}")
                Log.i(TAG, "┌── PING RESULT ──")
                Log.i(TAG, "│ controllerType=${info.controllerType}")
                Log.i(TAG, "│ firmwareVersion=${info.firmwareVersion}")
                Log.i(TAG, "│ screenSize=${info.screenWidth}x${info.screenHeight}")
                Log.i(TAG, "│ colorType=${info.colorType}  brightness=${info.brightness}")
                Log.i(TAG, "│ isOn=${info.isOn}  baudRate=${info.baudRate}")
                Log.i(TAG, "└──────────────────")
            },
            onFailure = {
                executor.emitStatus("Ping warning: ${it.message}")
                Log.e(TAG, "Ping failed: ${it.message}")
            },
        )
        // Bx5ProtocolException means the controller replied, but with a NACK, a CRC error,
        // or unexpected content, so it is alive and this is only a warning. Anything else
        // (timeout, I/O) means no controller answered.
        pingResult.exceptionOrNull()?.takeIf { it !is Bx5ProtocolException }?.let { cause ->
            // An open serial port does not mean a controller is present. Close the port so it
            // is not leaked, and fail so the UI does not show Connected.
            executor.emitError("Controller tidak menjawab Ping: ${cause.message}")
            frameBuilder?.resetSequence()
            frameBuilder = null
            transport.disconnect()
            return Result.failure(
                Bx5ProtocolException(
                    "Controller tidak menjawab Ping (${cause.message}). " +
                        "Periksa port, baud rate, dan alamat controller.",
                ),
            )
        }
        delay(INTER_COMMAND_DELAY_MS)

        return Result.success(Unit)
    }

    /**
     * Ping the controller at the current session address.
     *
     * A timeout or a missing reply is a failure. A reported width or height of 0
     * stays 0: callers must not treat the current config size as a measured size.
     *
     * @return controller status, or a failure when the session is closed or the reply is unusable
     */
    suspend fun ping(): Result<PingResult> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))

        val address = builder.destinationAddress()
        return try {
            val response = executor.exchange(builder, Bx5Commands.buildPing())

            response.fold(
                onSuccess = { data ->
                    val stripped = Bx5ResponseParser.stripWrapper(data)
                    val unescaped = Bx5ByteUtils.unescape(stripped)
                    val parsed = Bx5ResponseParser.parseResponse(unescaped)
                    executor.emitStatus("RX Ping · ${executor.describe(parsed)} · ${data.size} B")
                    when (parsed) {
                        is ParsedResponse.PingStatus -> {
                            Result.success(
                                PingResult(
                                    isConnected = true,
                                    controllerType = "BX-5 (type=${parsed.controllerType})",
                                    firmwareVersion = parsed.firmwareVersion,
                                    // Leave 0 as 0. A caller filling in config must not treat the
                                    // current config size as a measured panel size.
                                    screenWidth = parsed.screenWidth,
                                    screenHeight = parsed.screenHeight,
                                    colorType = parsed.colorType,
                                    brightness = parsed.brightness,
                                    isOn = parsed.isOn,
                                    baudRate = decodeBaudRate(parsed.baudrate),
                                    controllerAddress = address,
                                    responseAddress = parsed.address,
                                ),
                            )
                        }
                        is ParsedResponse.Ack, is ParsedResponse.AckWithData -> {
                            // Simple ACK without detailed status
                            Result.success(
                                PingResult(
                                    isConnected = true,
                                    controllerType = "BX-5 (ACK)",
                                    controllerAddress = address,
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
                // A timeout or a missing reply is a failure, not success with isConnected=false.
                onFailure = {
                    Result.failure(it)
                },
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Address used by the next command, including Ping from Quick Actions.
     *
     * Null when [connect] has not opened a session.
     */
    fun sessionAddress(): Int? = frameBuilder?.destinationAddress()

    /**
     * Ping one address on the same bus without changing the session address.
     *
     * The serial port must already be open. One call pings one [address].
     */
    suspend fun pingAddress(address: Int): Result<PingResult> {
        val saved = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))
        frameBuilder = Bx5FrameBuilder.createDefault(address)
        return try {
            ping()
        } finally {
            frameBuilder = saved
        }
    }

    /**
     * Open the port, then ping each screen one at a time.
     *
     * Connect succeeds when at least one screen answers. Screens that answer are
     * stored and later receive text. Silent screens are left unused.
     *
     * @param screens screens to probe, in caller order
     * @param onScreenProbed called with the screen index and the config after its Ping
     */
    suspend fun connectScreens(
        portName: String,
        baudRate: Int,
        screens: List<Bx5ScreenConfig>,
        onScreenProbed: (Int, Bx5ScreenConfig) -> Unit,
    ): Result<Unit> {
        Log.i(TAG, "BX5 CONNECT screens=${screens.size} port=$portName baud=$baudRate")
        val opened = transport.connect(portName, baudRate)
        if (opened.isFailure) {
            Log.e(TAG, "Serial connect FAILED: ${opened.exceptionOrNull()?.message}")
            return opened
        }
        frameBuilder = Bx5FrameBuilder.createDefault(
            screens.firstOrNull()?.controllerAddress ?: Bx5ScreenConfig().controllerAddress,
        )
        probeScreens(screens, onScreenProbed)
        if (onlineScreens.isEmpty()) {
            executor.emitError("Tidak ada screen yang menjawab Ping")
            frameBuilder = null
            transport.disconnect()
            return Result.failure(
                Bx5ProtocolException(
                    "Tidak ada screen yang menjawab Ping. Periksa port, baud rate, dan alamat.",
                ),
            )
        }
        val summary = onlineScreens.joinToString { "alamat ${it.controllerAddress}" }
        executor.emitStatus("Terhubung: $summary")
        Log.i(TAG, "CONNECT online: $summary")
        return Result.success(Unit)
    }

    /**
     * Ping each screen. The port must already be open.
     *
     * Replaces [onlineScreens] with the screens that answer, and points the session
     * at the first of those screens.
     *
     * @param onScreenProbed called with the screen index and the config after its Ping
     * @return every probed screen, including the ones that did not answer
     */
    suspend fun probeScreens(
        screens: List<Bx5ScreenConfig>,
        onScreenProbed: (Int, Bx5ScreenConfig) -> Unit,
    ): List<Bx5ScreenConfig> {
        if (frameBuilder == null) {
            frameBuilder = Bx5FrameBuilder.createDefault(
                screens.firstOrNull()?.controllerAddress ?: Bx5ScreenConfig().controllerAddress,
            )
        }
        val probed = screens.mapIndexed { index, screen ->
            executor.emitStatus(
                "Ping screen ${index + 1}/${screens.size} · alamat ${screen.controllerAddress}",
            )
            val updated = pingAddress(screen.controllerAddress).fold(
                onSuccess = { ping ->
                    screen.withPing(
                        ping.screenWidth,
                        ping.screenHeight,
                        ping.colorType,
                        ping.responseAddress,
                    )
                },
                onFailure = {
                    screen.copy(online = false, pingNote = "tidak menjawab", responseAddress = null)
                },
            )
            onScreenProbed(index, updated)
            updated
        }
        onlineScreens = probed.filter { it.online }
        onlineScreens.firstOrNull()?.let { first ->
            screenConfig = first
            frameBuilder = Bx5FrameBuilder.createDefault(first.controllerAddress)
        }
        return probed
    }

    /**
     * Replace the BTID of an online screen while the session stays open.
     *
     * The next [sendText] uses [btid]. Screens with a different [address] are unchanged.
     */
    fun updateOnlineBtid(address: Int, btid: String) {
        onlineScreens = onlineScreens.map { screen ->
            if (screen.controllerAddress == address) screen.copy(btid = btid) else screen
        }
        if (screenConfig.controllerAddress == address) {
            screenConfig = screenConfig.copy(btid = btid)
        }
    }

    /**
     * Replace the caption font of an online screen while the session stays open.
     *
     * The next [sendText] rasterizes with [fontStyle]. Screens with a different
     * [address] are unchanged. Width, height, and the open port stay as they are.
     */
    fun updateOnlineFontStyle(address: Int, fontStyle: CaptionFontStyle) {
        onlineScreens = onlineScreens.map { screen ->
            if (screen.controllerAddress == address) screen.copy(fontStyle = fontStyle) else screen
        }
        if (screenConfig.controllerAddress == address) {
            screenConfig = screenConfig.copy(fontStyle = fontStyle)
        }
    }

    /**
     * Write [payload] to every online screen.
     *
     * Each screen is unlocked, then only the section selected by its BTID is written.
     * A screen with no matching text is skipped. The call fails when no screen accepts
     * the text, and also when a transfer fails for a screen that did have text.
     */
    suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
        if (frameBuilder == null) {
            return Result.failure(IllegalStateException("Not connected"))
        }
        val targets = onlineScreens.ifEmpty { listOf(screenConfig) }
        var wrote = 0
        val skipped = mutableListOf<String>()
        for (screen in targets) {
            frameBuilder = Bx5FrameBuilder.createDefault(screen.controllerAddress)
            screenConfig = screen
            val builder = frameBuilder
                ?: return Result.failure(IllegalStateException("Not connected"))
            executor.emitStatus("Unlock screen ${screen.controllerAddress}...")
            executor.sendCommand(builder, Bx5Commands.buildProgramLock(locked = false)).onFailure {
                Log.w(TAG, "⚠ ProgramLock(UNLOCK) addr=${screen.controllerAddress} failed (ignored): ${it.message}")
            }
            delay(INTER_COMMAND_DELAY_MS)
            val result = textWriter.write(builder, screenConfig, payload, sections)
            if (result.isSuccess) {
                wrote++
            } else if (result.exceptionOrNull() is NoMatchingText) {
                skipped += "${screen.controllerAddress} (${screen.btid})"
            } else {
                return result
            }
        }
        if (wrote == 0) {
            val detail = if (skipped.isEmpty()) "" else " Dilewati: ${skipped.joinToString()}."
            return Result.failure(
                IllegalArgumentException("Tidak ada screen yang menerima teks ini.$detail"),
            )
        }
        if (skipped.isNotEmpty()) {
            executor.emitStatus("Dilewati (BTID tidak cocok): ${skipped.joinToString()}")
        }
        return Result.success(Unit)
    }

    /**
     * Turn the screen at the current session address on.
     *
     * Fails when [connect] has not opened a session.
     */
    suspend fun turnOn(): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))
        return executor.sendCommand(builder, Bx5Commands.buildSwitchScreen(turnOn = true))
            .map { }
    }

    /**
     * Turn the screen at the current session address off.
     *
     * Fails when [connect] has not opened a session.
     */
    suspend fun turnOff(): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))
        return executor.sendCommand(builder, Bx5Commands.buildSwitchScreen(turnOn = false))
            .map { }
    }

    /**
     * Sweep every baud rate and find the one the controller answers.
     *
     * Rates tried: 9600, 19200, 38400, 57600, 115200. The port is closed at the end.
     *
     * @param portName serial port to test
     * @param onProgress reports each attempt to the UI
     * @return the first baud rate that answered, and the full report. The baud rate
     *   is null when every rate failed.
     */
    suspend fun diagnosticBaudRateSweep(
        portName: String,
        onProgress: (String) -> Unit = {},
    ): Pair<Int?, String> = diagnostics.diagnosticBaudRateSweep(portName, onProgress)

    /**
     * Ping several frame formats and report which ones the controller answers.
     *
     * Also tries the broadcast address. The port must already be open. Delegates to
     * [Bx5Diagnostics.diagnosticPing] using this session's controller address.
     */
    suspend fun diagnosticPing(): String =
        diagnostics.diagnosticPing(screenConfig.controllerAddress)

    /**
     * Lock each online screen so its program is saved to flash, then close the port.
     *
     * Clears the session address and the online-screen list.
     */
    suspend fun disconnect() {
        Log.i(TAG, "DISCONNECT — saving program to flash...")
        val targets = onlineScreens.ifEmpty {
            frameBuilder?.let { listOf(screenConfig) }.orEmpty()
        }
        for (screen in targets) {
            val builder = Bx5FrameBuilder.createDefault(screen.controllerAddress)
            frameBuilder = builder
            executor.emitStatus("Saving program to flash · alamat ${screen.controllerAddress}...")
            executor.sendCommand(builder, Bx5Commands.buildProgramLock(locked = true))
        }

        frameBuilder?.resetSequence()
        frameBuilder = null
        onlineScreens = emptyList()
        transport.disconnect()
        Log.i(TAG, "DISCONNECT — done")
    }

    /**
     * Ping returns a baud code, not the numeric rate.
     * 0x01 = 9600, 0x02 = 57600. A value already above 255 is left as-is.
     */
    private fun decodeBaudRate(code: Int): Int = when (code) {
        BAUD_CODE_9600 -> BAUD_RATE_9600
        BAUD_CODE_57600 -> DEFAULT_BAUD_RATE
        else -> code
    }

    companion object {
        /** Logcat tag for this session. */
        private const val TAG = BX5_DEBUG_TAG

        /** Default BX-5 baud rate. Matches TJBX.exe. */
        const val DEFAULT_BAUD_RATE = BAUD_RATE_57600

        /** Baud-rate code for 9600 in a Ping reply. */
        private const val BAUD_CODE_9600 = 1

        /** Baud-rate code for 57600 in a Ping reply. */
        private const val BAUD_CODE_57600 = 2

        /** Width of the BX-5U1 test panel, in pixels. */
        private const val TEST_PANEL_WIDTH = 64

        /** Height of the BX-5U1 test panel, in pixels. */
        private const val TEST_PANEL_HEIGHT = 16

        /** Width of a Transjakarta front screen, in pixels. */
        private const val FRONT_WIDTH = 128

        /** Height of a Transjakarta front screen, in pixels. */
        private const val FRONT_HEIGHT = 32

        /** Width of a Transjakarta indoor, side, or rear screen, in pixels. */
        private const val SIDE_WIDTH = 96

        /** Height of a Transjakarta indoor, side, or rear screen, in pixels. */
        private const val SIDE_HEIGHT = 16
    }
}
