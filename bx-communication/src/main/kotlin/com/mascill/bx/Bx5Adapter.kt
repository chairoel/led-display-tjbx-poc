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
 * Sesi protokol ONBON BX-5: menyimpan keadaan koneksi (alamat, screen online) dan
 * menjadi pintu masuk untuk app. Kerja per bagian dipisah ke kelas internal:
 *
 * - [Bx5CommandExecutor]: kirim satu perintah, parse jawaban
 * - [Bx5FileTransfer]: SFT, SRD, RDB, GMV, SWF, WFB, EFT
 * - [Bx5TextWriter]: payload teks jadi program file untuk satu screen
 * - [Bx5Diagnostics]: sweep baud rate dan ping berbagai format
 *
 * Flow berdasarkan log console TJBX.exe real (4 Nov 2026):
 *
 * Connect:
 *   - ProgramLock(UNLOCK)
 *   - Ping
 *
 * WriteProgram (per-screen):
 *   1. SFT — StartFileTransf
 *   2. SRD + RDB — StartReadDir, lalu ReadDirBlock sampai LastBlockFlag = 1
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
    private val transport: BxTransport,
    /** Preset app: BTID → bagian payload. Tanpa ini tidak ada screen yang menerima teks. */
    private val sections: BtidSections = BtidSections { _, _ -> null },
) {

    val adapterName: String = "BX-5 Protocol"

    private var frameBuilder: Bx5FrameBuilder? = null
    private var screenConfig: Bx5ScreenConfig = Bx5ScreenConfig()

    /** Screen yang menjawab Ping terakhir. Kirim teks hanya ke daftar ini. */
    private var onlineScreens: List<Bx5ScreenConfig> = emptyList()

    private val executor = Bx5CommandExecutor(transport)
    private val fileTransfer = Bx5FileTransfer(executor)
    private val textWriter = Bx5TextWriter(executor, fileTransfer)
    private val diagnostics = Bx5Diagnostics(transport)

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
        // Hasil UNLOCK hanya dicatat. TJBX.exe tidak menggagalkan koneksi karena ini;
        // Ping di bawah yang menentukan apakah controller benar-benar menjawab.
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
        // Bx5ProtocolException = controller menjawab tetapi isinya NACK / CRC / tidak terduga,
        // jadi masih hidup: cukup peringatan. Selain itu (timeout, I/O) = tidak ada controller.
        pingResult.exceptionOrNull()?.takeIf { it !is Bx5ProtocolException }?.let { cause ->
            // Port serial terbuka belum berarti controller ada. Tutup port supaya tidak bocor,
            // dan laporkan gagal agar UI tidak menampilkan Connected.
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
                                    // 0 dibiarkan 0. Pemanggil yang mengisi config tidak boleh
                                    // menganggap ukuran config saat ini sebagai hasil ukur panel.
                                    screenWidth = parsed.screenWidth,
                                    screenHeight = parsed.screenHeight,
                                    colorType = parsed.colorType,
                                    brightness = parsed.brightness,
                                    isOn = parsed.isOn,
                                    baudRate = decodeBaudRate(parsed.baudrate),
                                    controllerAddress = address,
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
                // Timeout / tanpa balasan = gagal, bukan "sukses dengan isConnected=false".
                onFailure = {
                    Result.failure(it)
                },
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Alamat yang dipakai perintah berikutnya, termasuk PING di Quick Actions. */
    fun sessionAddress(): Int? = frameBuilder?.destinationAddress()

    /**
     * Ping satu alamat di bus yang sama, tanpa mengubah alamat sesi connect.
     * Port serial harus sudah terbuka. Satu panggilan = satu alamat.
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
     * Buka port, lalu Ping setiap screen satu per satu.
     * CONNECT berhasil bila minimal satu screen menjawab. Yang menjawab disimpan
     * dan dipakai kirim teks. Yang diam tidak dipakai.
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
     * Ping tiap screen. Port harus sudah terbuka.
     * Memperbarui [onlineScreens] dengan yang menjawab.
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
                    screen.withPing(ping.screenWidth, ping.screenHeight, ping.colorType)
                },
                onFailure = { screen.copy(online = false, pingNote = "tidak menjawab") },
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

    /** BTID boleh diganti selagi terhubung. Kirim berikutnya memakai nilai ini. */
    fun updateOnlineBtid(address: Int, btid: String) {
        onlineScreens = onlineScreens.map { screen ->
            if (screen.controllerAddress == address) screen.copy(btid = btid) else screen
        }
        if (screenConfig.controllerAddress == address) {
            screenConfig = screenConfig.copy(btid = btid)
        }
    }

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
     * Turn screen on.
     */
    suspend fun turnOn(): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))
        return executor.sendCommand(builder, Bx5Commands.buildSwitchScreen(turnOn = true))
            .map { }
    }

    /**
     * Turn screen off.
     */
    suspend fun turnOff(): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))
        return executor.sendCommand(builder, Bx5Commands.buildSwitchScreen(turnOn = false))
            .map { }
    }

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
    ): Pair<Int?, String> = diagnostics.diagnosticBaudRateSweep(portName, onProgress)

    /**
     * Diagnostic: coba ping dengan berbagai format frame untuk cari mana yang direspon controller.
     * Juga coba broadcast address dan tanpa wrapper.
     */
    suspend fun diagnosticPing(): String =
        diagnostics.diagnosticPing(screenConfig.controllerAddress)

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
        private const val TAG = BX5_DEBUG_TAG

        /** Default BX-5 baud rate */
        const val DEFAULT_BAUD_RATE = BAUD_RATE_57600

        /** Kode baud rate pada balasan Ping. */
        private const val BAUD_CODE_9600 = 1
        private const val BAUD_CODE_57600 = 2

        /** Ukuran layar panel uji BX-5U1. */
        private const val TEST_PANEL_WIDTH = 64
        private const val TEST_PANEL_HEIGHT = 16

        /** Ukuran layar bus Transjakarta: front 128×32, indoor/side/rear 96×16. */
        private const val FRONT_WIDTH = 128
        private const val FRONT_HEIGHT = 32
        private const val SIDE_WIDTH = 96
        private const val SIDE_HEIGHT = 16
    }
}
