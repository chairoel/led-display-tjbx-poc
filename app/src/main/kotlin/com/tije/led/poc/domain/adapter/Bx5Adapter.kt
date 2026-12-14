package com.tije.led.poc.domain.adapter

import android.util.Log
import com.tije.led.poc.domain.model.Bx5ScreenConfig
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.domain.model.RunningTextPayload
import com.tije.led.poc.domain.model.TjbxScreens
import com.tije.led.poc.protocol.bx5.Bx5BitmapRenderer
import com.tije.led.poc.protocol.bx5.Bx5ByteUtils
import com.tije.led.poc.protocol.bx5.Bx5Commands
import com.tije.led.poc.protocol.bx5.Bx5FrameBuilder
import com.tije.led.poc.protocol.bx5.Bx5MessageHeader
import com.tije.led.poc.protocol.bx5.Bx5ProgramFile
import com.tije.led.poc.protocol.bx5.Bx5ResponseParser
import com.tije.led.poc.protocol.bx5.ErrorType
import com.tije.led.poc.protocol.bx5.ParsedResponse
import com.tije.led.poc.serial.SerialPortManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withTimeoutOrNull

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
    private val serialPortManager: SerialPortManager,
) : LEDAdapter {

    override val adapterName: String = "BX-5 Protocol"

    private var frameBuilder: Bx5FrameBuilder? = null
    private var screenConfig: Bx5ScreenConfig = Bx5ScreenConfig()

    /** Screen yang menjawab Ping terakhir. Kirim teks hanya ke daftar ini. */
    private var onlineScreens: List<Bx5ScreenConfig> = emptyList()

    /** Command response timeout in milliseconds */
    private var commandTimeoutMs = 3_000L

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
        Log.i(TAG, "│   Screen 1: 128x32 BTID=\$200 (Front)")
        Log.i(TAG, "│   Screen 2:  96x16 BTID=\$000 (Indoor)")
        Log.i(TAG, "│   Screen 3:  96x16 BTID=\$100 (Side)")
        Log.i(TAG, "│   Screen 4:  96x16 BTID=\$100 (Side/Rear)")
        val matchedScreen = when {
            this.screenConfig.width == 64 && this.screenConfig.height == 16 ->
                "Panel uji BX-5U1 64x16 (bukan layar bus 96x16 / 128x32)"
            this.screenConfig.width == 128 && this.screenConfig.height == 32 -> "Screen 1 (Front 128x32)"
            this.screenConfig.width == 96 && this.screenConfig.height == 16 -> "Screen 2/3/4 (96x16) — bisa Indoor/Side/Rear"
            else -> "UNKNOWN — tidak cocok dengan TJBX.txt"
        }
        Log.w(TAG, "│ ⚠ Kemungkinan screen: $matchedScreen")
        Log.i(TAG, "└─────────────────────────────────────────────────")
        emitStatus("Config: ${this.screenConfig.width}x${this.screenConfig.height} " +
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
        val result = serialPortManager.connect(portName, baudRate)
        if (result.isFailure) {
            Log.e(TAG, "Serial connect FAILED: ${result.exceptionOrNull()?.message}")
            return result
        }
        Log.i(TAG, "Serial port connected OK")

        // Post-connect: Unlock + Ping (sekali saja, berdasarkan log TJBX.exe real)
        val builder = frameBuilder ?: return result

        emitStatus("Unlocking program...")
        Log.d(TAG, "Sending ProgramLock(UNLOCK)...")
        // Hasil UNLOCK hanya dicatat. TJBX.exe tidak menggagalkan koneksi karena ini;
        // Ping di bawah yang menentukan apakah controller benar-benar menjawab.
        sendCommand(builder, Bx5Commands.buildProgramLock(locked = false)).onFailure {
            Log.w(TAG, "⚠ ProgramLock(UNLOCK) failed (ignored): ${it.message}")
        }
        delay(interCommandDelayMs)

        emitStatus("Pinging controller...")
        Log.d(TAG, "Sending Ping...")
        val pingResult = ping()
        pingResult.fold(
            onSuccess = { info ->
                emitStatus("Ping OK: ${info.controllerType}")
                Log.i(TAG, "┌── PING RESULT ──")
                Log.i(TAG, "│ controllerType=${info.controllerType}")
                Log.i(TAG, "│ firmwareVersion=${info.firmwareVersion}")
                Log.i(TAG, "│ screenSize=${info.screenWidth}x${info.screenHeight}")
                Log.i(TAG, "│ colorType=${info.colorType}  brightness=${info.brightness}")
                Log.i(TAG, "│ isOn=${info.isOn}  baudRate=${info.baudRate}")
                Log.i(TAG, "└──────────────────")
            },
            onFailure = {
                emitStatus("Ping warning: ${it.message}")
                Log.e(TAG, "Ping failed: ${it.message}")
            },
        )
        // Bx5ProtocolException = controller menjawab tetapi isinya NACK / CRC / tidak terduga,
        // jadi masih hidup: cukup peringatan. Selain itu (timeout, I/O) = tidak ada controller.
        pingResult.exceptionOrNull()?.takeIf { it !is Bx5ProtocolException }?.let { cause ->
            // Port serial terbuka belum berarti controller ada. Tutup port supaya tidak bocor,
            // dan laporkan gagal agar UI tidak menampilkan Connected.
            emitError("Controller tidak menjawab Ping: ${cause.message}")
            frameBuilder?.resetSequence()
            frameBuilder = null
            serialPortManager.disconnect()
            return Result.failure(
                Bx5ProtocolException(
                    "Controller tidak menjawab Ping (${cause.message}). " +
                        "Periksa port, baud rate, dan alamat controller.",
                ),
            )
        }
        delay(interCommandDelayMs)

        return Result.success(Unit)
    }

    override suspend fun ping(): Result<PingResult> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))

        val address = builder.destinationAddress()
        return try {
            val response = exchange(builder, Bx5Commands.buildPing())

            response.fold(
                onSuccess = { data ->
                    val stripped = Bx5ResponseParser.stripWrapper(data)
                    val unescaped = Bx5ByteUtils.unescape(stripped)
                    val parsed = Bx5ResponseParser.parseResponse(unescaped)
                    emitStatus("RX Ping · ${describe(parsed)} · ${data.size} B")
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
        val opened = serialPortManager.connect(portName, baudRate)
        if (opened.isFailure) {
            Log.e(TAG, "Serial connect FAILED: ${opened.exceptionOrNull()?.message}")
            return opened
        }
        frameBuilder = Bx5FrameBuilder.createDefault(
            screens.firstOrNull()?.controllerAddress ?: Bx5ScreenConfig().controllerAddress,
        )
        probeScreens(screens, onScreenProbed)
        if (onlineScreens.isEmpty()) {
            emitError("Tidak ada screen yang menjawab Ping")
            frameBuilder = null
            serialPortManager.disconnect()
            return Result.failure(
                Bx5ProtocolException(
                    "Tidak ada screen yang menjawab Ping. Periksa port, baud rate, dan alamat.",
                ),
            )
        }
        val summary = onlineScreens.joinToString { "alamat ${it.controllerAddress}" }
        emitStatus("Terhubung: $summary")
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
            emitStatus(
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

    override suspend fun sendText(payload: RunningTextPayload): Result<Unit> {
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
            emitStatus("Unlock screen ${screen.controllerAddress}...")
            sendCommand(builder, Bx5Commands.buildProgramLock(locked = false)).onFailure {
                Log.w(TAG, "⚠ ProgramLock(UNLOCK) addr=${screen.controllerAddress} failed (ignored): ${it.message}")
            }
            delay(interCommandDelayMs)
            val result = sendTextToCurrent(payload)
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
            emitStatus("Dilewati (BTID tidak cocok): ${skipped.joinToString()}")
        }
        return Result.success(Unit)
    }

    private suspend fun sendTextToCurrent(payload: RunningTextPayload): Result<Unit> {
        val builder = frameBuilder
            ?: return Result.failure(IllegalStateException("Not connected"))

        return try {
            // ── DEBUG: Log payload detail ──
            Log.i(TAG, "┌─────────────────────────────────────────────────")
            Log.i(TAG, "│ SEND TEXT — START")
            Log.i(TAG, "│ Indoor  enabled=${payload.indoor.enabled}" +
                "  static=\"${payload.indoor.staticText}\"" +
                "  dynamic=\"${payload.indoor.dynamicText}\"" +
                "  color=${payload.indoor.staticColor}")
            Log.i(TAG, "│ Side    enabled=${payload.side.enabled}" +
                "  static=\"${payload.side.staticText}\"" +
                "  dynamic=\"${payload.side.dynamicText}\"" +
                "  color=${payload.side.staticColor}")
            Log.i(TAG, "│ Front   enabled=${payload.frontRear.enabled}" +
                "  static=\"${payload.frontRear.staticText}\"" +
                "  dynamic=\"${payload.frontRear.dynamicText}\"" +
                "  color=${payload.frontRear.staticColor}")
            Log.i(TAG, "│ Screen: ${screenConfig.width}x${screenConfig.height}" +
                "  colorType=${screenConfig.colorType}" +
                "  fontSize=${screenConfig.fontSize}" +
                "  addr=${screenConfig.controllerAddress}")
            Log.i(TAG, "└─────────────────────────────────────────────────")

            // BTID diisi per screen di kartu config, bukan dari tabel TjbxScreens.
            val screenId = screenConfig.controllerAddress
            val btid = screenConfig.btid.trim()
            if (TjbxScreens.section(payload, btid) == null) {
                Log.w(TAG, "Screen $screenId BTID '$btid' tidak dikenal, dilewati")
                return Result.failure(NoMatchingText())
            }
            Log.i(TAG, "Screen $screenId listens to $btid; other prefixes are ignored")
            emitStatus("Screen $screenId hanya menerima $btid")
            val areas = Bx5TextSegments.fromPayload(
                payload = payload,
                btid = btid,
                screenWidth = screenConfig.width,
                fontSize = screenConfig.fontSize,
                scrollSpeed = screenConfig.scrollSpeed,
                measureTextWidth = Bx5BitmapRenderer::measureCaptionWidth,
            )
            Log.i(TAG, "TextCaptionAreas generated: ${areas.size} area(s)")
            areas.forEachIndexed { i, area ->
                Log.d(TAG, "  Area[$i]: text=\"${area.text}\"" +
                    "  color=0x${"%08X".format(area.textColor)}" +
                    "  fontSize=${area.fontSize}" +
                    "  scrollSpeed=${area.scrollSpeed}" +
                    "  displayMode=${area.displayMode}")
            }
            if (areas.isEmpty()) {
                Log.w(TAG, "Screen $screenId ($btid) has no matching text; panel left unchanged")
                return Result.failure(NoMatchingText())
            }

            // 1 area (teks tunggal) atau 2 area (statis kiri + berjalan kanan), seperti TJBX
            Log.d(TAG, "Generating program file for ${areas.size} area(s)...")
            val programFile = Bx5ProgramFile.generateProgramFile(
                areas = areas,
                screenWidth = screenConfig.width,
                screenHeight = screenConfig.height,
                colorType = screenConfig.colorType,
                measureTextWidth = Bx5BitmapRenderer::measureCaptionWidth,
            )
            Log.i(TAG, "┌── PROGRAM FILE ──")
            Log.i(TAG, "│ fileName=${programFile.fileName}")
            Log.i(TAG, "│ dataSize=${programFile.data.size} bytes")
            Log.i(TAG, "│ bitmapSize=${programFile.bitmapWidth}x${programFile.bitmapHeight}")
            Log.i(TAG, "│ first 64 bytes: ${programFile.data.take(64).joinToString(" ") { "%02X".format(it) }}")
            Log.i(TAG, "└──────────────────")
            emitStatus("Program file: ${programFile.fileName} (${programFile.data.size} B)" +
                "  bitmap=${programFile.bitmapWidth}x${programFile.bitmapHeight}")

            // Execute WriteProgram flow (sesuai log TJBX.exe real)
            // Flow: SFT → RDB → GMV → SWF → WFB → EFT
            // ProgramLock(UNLOCK) dipanggil di sendText, sekali per screen yang online
            Log.i(TAG, "Starting transfer flow: SFT → RDB → GMV → SWF → WFB → EFT")
            transferProgramFile(builder, programFile)
                .onFailure {
                    Log.e(TAG, "transferProgramFile FAILED: ${it.message}", it)
                    return Result.failure(it)
                }

            emitStatus("Write program success! file=${programFile.fileName} ${programFile.data.size} B")
            Log.i(TAG, "✅ SEND TEXT — COMPLETE")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "SendText EXCEPTION: ${e.message}", e)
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
            serialPortManager.disconnect()
            delay(100)

            // Connect with new baud rate
            val connectResult = serialPortManager.connect(portName, baud)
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
            serialPortManager.controller.drainIncoming()
            val result = serialPortManager.sendAndReceive(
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
        serialPortManager.disconnect()

        val report = results.toString()
        Log.i(TAG, "BAUD RATE SWEEP COMPLETE:\n$report")
        return Pair(workingBaudRate, report)
    }

    /**
     * Diagnostic: coba ping dengan berbagai format frame untuk cari mana yang direspon controller.
     * Juga coba broadcast address dan tanpa wrapper.
     */
    suspend fun diagnosticPing(): String {
        val results = StringBuilder()
        results.appendLine("╔══════════════════════════════════════")
        results.appendLine("║ DIAGNOSTIC PING — Testing all formats")
        results.appendLine("╚══════════════════════════════════════")
        Log.i(TAG, results.toString())
        emitStatus("🔍 Starting diagnostic ping...")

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
            TestConfig("addr=${screenConfig.controllerAddress} (config)", screenConfig.controllerAddress),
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
            emitStatus(line)

            // Send and wait 2 seconds
            val result = serialPortManager.sendAndReceive(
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
                    emitStatus(msg)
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
        emitStatus("▶ Passive listen: waiting 2s for any stray data...")
        serialPortManager.controller.drainIncoming()
        val stray = kotlinx.coroutines.withTimeoutOrNull(2000) {
            serialPortManager.controller.receiveChunk()
        }
        if (stray != null) {
            val msg = "⚡ Passive: received ${stray.size}B = " +
                stray.joinToString(" ") { "%02X".format(it) }
            Log.w(TAG, msg)
            results.appendLine(msg)
            emitStatus(msg)
        } else {
            val msg = "⬛ Passive: nothing received (RX line may be dead)"
            Log.w(TAG, msg)
            results.appendLine(msg)
            emitStatus(msg)
        }

        val summary = results.toString()
        Log.i(TAG, "DIAGNOSTIC COMPLETE:\n$summary")
        emitStatus("Diagnostic complete — check log")
        return summary
    }

    override suspend fun disconnect() {
        Log.i(TAG, "DISCONNECT — saving program to flash...")
        val targets = onlineScreens.ifEmpty {
            frameBuilder?.let { listOf(screenConfig) }.orEmpty()
        }
        for (screen in targets) {
            val builder = Bx5FrameBuilder.createDefault(screen.controllerAddress)
            frameBuilder = builder
            emitStatus("Saving program to flash · alamat ${screen.controllerAddress}...")
            sendCommand(builder, Bx5Commands.buildProgramLock(locked = true))
        }

        frameBuilder?.resetSequence()
        frameBuilder = null
        onlineScreens = emptyList()
        serialPortManager.disconnect()
        Log.i(TAG, "DISCONNECT — done")
    }

    private class NoMatchingText : Exception()

    override val logFlow: SharedFlow<LogEntry> = serialPortManager.logFlow

    // -------------------------------------------------------------------------
    // Private Helper Methods
    // -------------------------------------------------------------------------

    private suspend fun exchange(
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
        Log.d(TAG, "  frame   (${frame.size} B): ${frame.take(80).joinToString(" ") { "%02X".format(it) }}" +
            if (frame.size > 80) " …(${frame.size - 80} more)" else "")
        emitStatus("TX $name · seq=$seq · ${frame.size} B")

        val startMs = System.currentTimeMillis()
        val result = serialPortManager.sendAndReceive(
            data = frame,
            timeoutMs = commandTimeoutMs,
            isComplete = Bx5ResponseParser::isCompleteFrame,
            hasFrameStart = Bx5ResponseParser::hasFrameStart,
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        result.fold(
            onSuccess = { data ->
                Log.d(TAG, "  RX OK (${data.size} B) in ${elapsedMs}ms: " +
                    data.take(80).joinToString(" ") { "%02X".format(it) } +
                    if (data.size > 80) " …" else "")
            },
            onFailure = { e ->
                Log.w(TAG, "  RX FAIL in ${elapsedMs}ms: ${e.message}")
            },
        )
        return result
    }

    private fun describe(parsed: ParsedResponse): String = when (parsed) {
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

    private suspend fun sendCommand(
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
                        unescaped.take(60).joinToString(" ") { "%02X".format(it) } +
                        if (unescaped.size > 60) " …" else "")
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
        val transferStartMs = System.currentTimeMillis()

        Log.i(TAG, "╔═══════════════════════════════════════════════")
        Log.i(TAG, "║ TRANSFER PROGRAM FILE")
        Log.i(TAG, "║ file=$fileName  size=$fileLen B  blockSize=$fileBlockSize")
        Log.i(TAG, "║ blocks needed: ${(fileLen + fileBlockSize - 1) / fileBlockSize}")
        Log.i(TAG, "╚═══════════════════════════════════════════════")

        // Step 1: SFT — StartFileTransf (no data, just initiates session)
        Log.i(TAG, "▶ Step 1/6: SFT (StartFileTransf)")
        emitStatus("SFT: StartFileTransf")
        sendCommand(
            builder,
            Bx5Commands.buildStartFileTransf(),
        ).onFailure {
            Log.e(TAG, "✗ SFT FAILED: ${it.message}")
            return Result.failure(it)
        }
        Log.i(TAG, "✓ SFT OK")
        delay(interCommandDelayMs)

        // Step 2: SRD — StartReadDir (check existing files)
        Log.i(TAG, "▶ Step 2/6: SRD (StartReadDir) fileType=PROGRAM dirSize=5")
        emitStatus("SRD: StartReadDir")
        val rdbResult = sendCommand(builder, Bx5Commands.buildStartReadDir())
        rdbResult.fold(
            onSuccess = { Log.i(TAG, "✓ SRD OK: ${describe(it)}") },
            onFailure = { Log.w(TAG, "⚠ SRD failed: ${it.message}") },
        )
        // C# BxScreen.WriteProgram: SRD tanpa balasan -> throw. NACK tetap hanya peringatan.
        rdbResult.exceptionOrNull()?.takeIf { it.isNoResponse() }?.let {
            Log.e(TAG, "✗ SRD no response — transfer dibatalkan")
            return Result.failure(it)
        }
        delay(interCommandDelayMs)

        // Step 2b: RDB — ReadDirBlock sampai LastBlockFlag = 1 (C# BxScreen.WriteProgram)
        var dirOffset = 0
        for (i in 0 until MAX_DIR_BLOCKS) {
            Log.i(TAG, "▶ Step 2b: RDB (ReadDirBlock) dirOffset=$dirOffset")
            emitStatus("RDB: ReadDirBlock offset=$dirOffset")
            val block = sendCommand(builder, Bx5Commands.buildReadDirBlock(dirOffset))
                .getOrElse {
                    // C#: Deserialize array kosong -> exception -> WriteProgram batal.
                    if (it.isNoResponse()) {
                        Log.e(TAG, "✗ RDB no response — transfer dibatalkan")
                        return Result.failure(it)
                    }
                    Log.w(TAG, "⚠ RDB failed (ignored): ${it.message}")
                    null
                }
            delay(interCommandDelayMs)
            if (block !is ParsedResponse.DirBlock) break
            Log.i(TAG, "✓ RDB OK: files=${block.files} last=${block.lastBlock}")
            if (block.lastBlock) break
            dirOffset = block.dirOffset
        }

        // Step 3: GMV — GetMemVolume
        Log.i(TAG, "▶ Step 3/6: GMV (GetMemVolume)")
        emitStatus("GMV: GetMemVolume")
        val memResult = getMemoryVolume(builder)
        memResult.fold(
            onSuccess = { memVolume ->
                Log.i(TAG, "✓ GMV OK: total=${memVolume.totalBytes} B  available=${memVolume.availableBytes} B  needed=$fileLen B")
                emitStatus("GMV: avail=${memVolume.availableBytes} B, need=$fileLen B")
                if (memVolume.availableBytes < fileLen) {
                    Log.e(TAG, "✗ MEMORY NOT ENOUGH! need=$fileLen avail=${memVolume.availableBytes}")
                    return Result.failure(
                        Bx5ProtocolException(
                            "MEM not enough: need $fileLen bytes, " +
                            "available ${memVolume.availableBytes}",
                        ),
                    )
                }
            },
            onFailure = {
                // C#: GMV tanpa balasan -> Deserialize gagal -> WriteProgram batal.
                if (it.isNoResponse()) {
                    Log.e(TAG, "✗ GMV no response — transfer dibatalkan")
                    emitStatus("GMV: no response — aborting")
                    return Result.failure(it)
                }
                Log.w(TAG, "⚠ GMV failed (continuing): ${it.message}")
                emitStatus("GMV: Warning — could not check memory, continuing...")
            },
        )
        delay(interCommandDelayMs)

        // Step 4: SWF — StartWriteFile (fileName 4B + fileType + fileLen + overwrite + CRC-32)
        // C# BxProgramFile.CRC = 4 byte terakhir file. CRC-32 ulang atas seluruh file
        // (termasuk CRC-nya sendiri) selalu 0 → controller NACK FILE_DOWNLOAD di blok terakhir.
        val fileCrc = fileData.copyOfRange(fileLen - CRC32_SIZE, fileLen)
        Log.i(TAG, "▶ Step 4/6: SWF (StartWriteFile) file=$fileName len=$fileLen crc=${fileCrc.joinToString("") { "%02X".format(it) }}")
        emitStatus("SWF: StartWriteFile file=$fileName len=$fileLen")
        sendCommand(
            builder,
            Bx5Commands.buildStartWriteFile(
                fileName = fileName,
                fileType = 0,
                fileLen = fileLen,
                overwrite = 1,
                crc = fileCrc,
            ),
        ).onFailure {
            Log.e(TAG, "✗ SWF FAILED: ${it.message}")
            return Result.failure(it)
        }
        Log.i(TAG, "✓ SWF OK")
        delay(interCommandDelayMs)

        // Step 5: WFB — WriteFileBlock (loop)
        Log.i(TAG, "▶ Step 5/6: WFB (WriteFileBlock) — sending $fileLen bytes in ${fileBlockSize}B blocks")
        var offset = 0
        var blockNum = 0
        val totalBlocks = (fileLen + fileBlockSize - 1) / fileBlockSize
        while (offset < fileLen) {
            val remaining = fileLen - offset
            val blockSize = minOf(remaining, fileBlockSize)
            val blockData = fileData.copyOfRange(offset, offset + blockSize)

            blockNum++
            Log.d(TAG, "  WFB block $blockNum/$totalBlocks: offset=$offset size=$blockSize" +
                "  first8=[${blockData.take(8).joinToString(" ") { "%02X".format(it) }}]")
            if (blockNum == 1 || blockNum == totalBlocks) {
                emitStatus("WFB: block $blockNum/$totalBlocks offset=$offset size=$blockSize")
            }

            val isLastBlock = (offset + blockSize >= fileLen)
            sendCommand(
                builder,
                Bx5Commands.buildWriteFileBlock(
                    fileName = fileName,
                    lastBlockFlag = if (isLastBlock) 1 else 0,
                    fileOffset = offset,
                    data = blockData,
                ),
            ).onFailure {
                    Log.e(TAG, "✗ WFB block $blockNum FAILED at offset=$offset: ${it.message}")
                    return Result.failure(it)
                }

            offset += blockSize
            delay(interCommandDelayMs)
        }
        Log.i(TAG, "✓ WFB complete: $blockNum blocks written, $offset bytes total")

        // Step 6: EFT — EndFileTransf
        Log.i(TAG, "▶ Step 6/6: EFT (EndFileTransf)")
        emitStatus("EFT: EndFileTransf")
        sendCommand(builder, Bx5Commands.buildEndFileTransf())
            .onFailure {
                Log.e(TAG, "✗ EFT FAILED: ${it.message}")
                return Result.failure(it)
            }
        Log.i(TAG, "✓ EFT OK")

        val elapsedMs = System.currentTimeMillis() - transferStartMs
        Log.i(TAG, "═══ TRANSFER COMPLETE in ${elapsedMs}ms ═══")
        emitStatus("Transfer complete: $fileName ($fileLen B) in ${elapsedMs}ms")
        return Result.success(Unit)
    }

    private fun emitStatus(message: String) {
        serialPortManager.emitStatus(message)
    }

    private fun emitError(message: String) {
        serialPortManager.emitError(message)
    }

    /**
     * Ping returns a baud code, not the numeric rate.
     * 0x01 = 9600, 0x02 = 57600. A value already above 255 is left as-is.
     */
    private fun decodeBaudRate(code: Int): Int = when (code) {
        1 -> 9600
        2 -> DEFAULT_BAUD_RATE
        else -> code
    }

    companion object {
        private const val TAG = "Bx5Debug"

        /** Default BX-5 baud rate */
        const val DEFAULT_BAUD_RATE = 57600

        /** Program file diakhiri CRC-32 (4 byte LE), lihat Bx5ProgramFile.build. */
        private const val CRC32_SIZE = 4

        /** Batas aman loop ReadDirBlock bila controller tidak pernah kirim LastBlockFlag. */
        private const val MAX_DIR_BLOCKS = 32
    }
}

/**
 * Exception for BX-5 protocol errors.
 */
class Bx5ProtocolException(message: String) : Exception(message)

/**
 * True bila controller tidak membalas sama sekali (timeout), setara `Send()` C# yang
 * mengembalikan array kosong. NACK / CRC error adalah [Bx5ProtocolException] dan
 * berarti controller masih menjawab.
 */
internal fun Throwable.isNoResponse(): Boolean = this is java.util.concurrent.TimeoutException
