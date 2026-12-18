package com.tije.led.poc.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mascill.bx.model.Bx5ScreenConfig
import com.mascill.bx.model.CaptionFontStyle
import com.mascill.bx.model.DisplayTarget
import com.mascill.bx.model.PingResult
import com.tije.led.poc.domain.model.AdapterType
import com.tije.led.poc.domain.model.TjbxScreens
import com.tije.led.poc.ui.component.BaudRateDropdown
import com.tije.led.poc.ui.component.GenericDropdown
import com.tije.led.poc.ui.component.PortDropdown
import com.tije.led.poc.viewmodel.ConnectionStatus
import com.tije.led.poc.viewmodel.MainUiState

@Composable
fun ConfigScreen(
    uiState: MainUiState,
    onAdapterTypeChange: (AdapterType) -> Unit,
    onPortSelected: (String) -> Unit,
    onBaudRateSelected: (Int) -> Unit,
    onRefreshPorts: () -> Unit,
    onBx5ScreenChange: (Int, Bx5ScreenConfig) -> Unit,
    onAddBx5Screen: () -> Unit,
    onRemoveBx5Screen: (Int) -> Unit,
    onResetBx5Screens: () -> Unit,
    onPingAllScreens: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPing: () -> Unit,
    onDiagnosticPing: () -> Unit,
    onDiagnosticBaudRateSweep: () -> Unit,
    onScreenOn: () -> Unit,
    onScreenOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isConnected = uiState.connectionStatus == ConnectionStatus.CONNECTED
    val isConnecting = uiState.connectionStatus == ConnectionStatus.CONNECTING

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Adapter Section
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(
                    text = "Adapter",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(12.dp))

                GenericDropdown(
                    label = "Protocol Type",
                    selectedValue = uiState.adapterType,
                    values = AdapterType.entries,
                    onValueSelected = onAdapterTypeChange,
                    valueLabel = { it.label },
                    enabled = !isConnected && !isConnecting,
                )
            }
        }

        // Serial Port Section
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(
                    text = "Serial Port",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(12.dp))

                PortDropdown(
                    selectedPort = uiState.selectedPort,
                    availablePorts = uiState.availablePorts,
                    onPortSelected = onPortSelected,
                    onRefresh = onRefreshPorts,
                    enabled = !isConnected && !isConnecting,
                )

                Spacer(modifier = Modifier.height(12.dp))

                BaudRateDropdown(
                    selectedBaudRate = uiState.baudRate,
                    onBaudRateSelected = onBaudRateSelected,
                    enabled = !isConnected && !isConnecting,
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Baud Rate Info Banner
                BaudRateInfoBanner(
                    adapterType = uiState.adapterType,
                    currentBaudRate = uiState.baudRate,
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Connect / Disconnect buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onConnect,
                        enabled = !isConnected && !isConnecting && uiState.selectedPort.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isConnecting) "Connecting..." else "🔌 CONNECT")
                    }

                    OutlinedButton(
                        onClick = onDisconnect,
                        enabled = isConnected,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("❌ DISCONNECT")
                    }
                }
            }
        }

        // BX-5 Config Section (only show when BX-5 adapter selected)
        if (uiState.adapterType == AdapterType.BX_5) {
            Bx5ConfigSection(
                uiState = uiState,
                onScreenChange = onBx5ScreenChange,
                onAddScreen = onAddBx5Screen,
                onRemoveScreen = onRemoveBx5Screen,
                onResetScreens = onResetBx5Screens,
                onPingAllScreens = onPingAllScreens,
            )
        }

        // Quick Actions (BX-5 only)
        if (uiState.adapterType == AdapterType.BX_5) {
            val topIndex = uiState.bx5Screens.indexOfFirst { it.online }
            val topScreen = uiState.bx5Screens.getOrNull(topIndex)
            QuickActionsSection(
                isConnected = isConnected,
                isPinging = uiState.isPinging,
                hasPort = uiState.selectedPort.isNotBlank(),
                pingAddress = uiState.bx5SessionAddress,
                pingScreenLabel = uiState.bx5SessionAddress?.let { address ->
                    val index = uiState.bx5Screens.indexOfFirst { it.controllerAddress == address }
                    if (index < 0) {
                        null
                    } else {
                        val screen = uiState.bx5Screens[index]
                        "Screen ${index + 1} · ${screen.btid}"
                    }
                },
                pingTopAddress = topScreen?.controllerAddress,
                pingTopLabel = topScreen?.let {
                    "Screen ${topIndex + 1} · ${it.btid}, alamat ${it.controllerAddress}"
                },
                onPing = onPing,
                onDiagnosticPing = onDiagnosticPing,
                onDiagnosticBaudRateSweep = onDiagnosticBaudRateSweep,
                onScreenOn = onScreenOn,
                onScreenOff = onScreenOff,
            )

            // Ping Result Card (show after successful ping)
            uiState.lastPingResult?.let { pingResult ->
                val pingBtid = uiState.bx5Screens.firstOrNull {
                    it.controllerAddress == pingResult.controllerAddress
                }?.btid
                PingResultCard(
                    pingResult = pingResult,
                    appBaudRate = uiState.baudRate,
                    btid = pingBtid,
                )
            }
        }
    }
}

@Composable
private fun Bx5ConfigSection(
    uiState: MainUiState,
    onScreenChange: (Int, Bx5ScreenConfig) -> Unit,
    onAddScreen: () -> Unit,
    onRemoveScreen: (Int) -> Unit,
    onResetScreens: () -> Unit,
    onPingAllScreens: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editable = uiState.connectionStatus != ConnectionStatus.CONNECTED &&
            uiState.connectionStatus != ConnectionStatus.CONNECTING
    val screens = uiState.bx5Screens
    val canPing = uiState.connectionStatus == ConnectionStatus.CONNECTED && !uiState.isPinging

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "BX-5 Screen Config",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "CONNECT men-Ping setiap screen, satu alamat per perintah. " +
                        "Yang menjawab dipakai untuk kirim. Address Request, BTID, font, dan speed diisi manual. " +
                        "Width, height, color type, dan Address Response terisi dari Ping.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!editable) {
                Text(
                    text = "Ukuran, font (px), speed, dan Address Request terkunci selagi terhubung. " +
                            "Font style dan BTID hanya bisa diubah pada screen yang menjawab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = onPingAllScreens,
                enabled = canPing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (uiState.isPinging) {
                        "Pinging ${screens.size} screen..."
                    } else {
                        "PING SEMUA SCREEN (${screens.size}, satu per satu)"
                    },
                )
            }

            screens.forEachIndexed { index, screen ->
                val answeredOnly = editable || (
                    uiState.connectionStatus == ConnectionStatus.CONNECTED && screen.online
                    )
                ScreenConfigCard(
                    index = index,
                    screen = screen,
                    editable = editable,
                    fontStyleEnabled = answeredOnly,
                    btidEnabled = answeredOnly,
                    canRemove = editable && screens.size > TjbxScreens.MIN_SCREENS,
                    duplicateAddress = screens.count {
                        it.controllerAddress == screen.controllerAddress
                    } > 1,
                    onChange = { onScreenChange(index, it) },
                    onRemove = { onRemoveScreen(index) },
                )
            }

            OutlinedButton(
                onClick = onAddScreen,
                enabled = editable,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("+ TAMBAH SCREEN")
            }
            OutlinedButton(
                onClick = onResetScreens,
                enabled = editable && screens != TjbxScreens.screens(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("↺ RESET 4 SCREEN AWAL")
            }
        }
    }
}

@Composable
private fun ScreenConfigCard(
    index: Int,
    screen: Bx5ScreenConfig,
    editable: Boolean,
    fontStyleEnabled: Boolean,
    btidEnabled: Boolean,
    canRemove: Boolean,
    duplicateAddress: Boolean,
    onChange: (Bx5ScreenConfig) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = when {
        screen.online -> " · menjawab"
        screen.pingNote.startsWith("tidak") -> " · tidak menjawab"
        else -> ""
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (screen.online) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Screen ${index + 1}$status",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (duplicateAddress) {
                    Text(
                        text = "Address Request ${screen.controllerAddress} dipakai lebih dari satu screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (canRemove) {
                    OutlinedButton(onClick = onRemove) { Text("Hapus") }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GenericDropdown(
                    label = "BTID",
                    selectedValue = screen.btid,
                    values = Bx5ScreenConfig.KNOWN_BTIDS,
                    onValueSelected = { onChange(screen.copy(btid = it)) },
                    valueLabel = ::btidLabel,
                    enabled = btidEnabled,
                    modifier = Modifier.weight(1f),
                )
                GenericDropdown(
                    label = "Font Type",
                    selectedValue = screen.fontStyle,
                    values = Bx5ScreenConfig.FONT_STYLES,
                    onValueSelected = { onChange(screen.copy(fontStyle = it)) },
                    valueLabel = CaptionFontStyle::name,
                    enabled = fontStyleEnabled,
                    supportingText = "PT Sans",
                    modifier = Modifier.weight(1f),
                )
                BoundedNumberField(
                    label = "Address Request",
                    hint = "(1-4 untuk running text TJ saat ini)",
                    value = screen.controllerAddress,
                    enabled = editable,
                    onValid = { address ->
                        onChange(
                            if (address == screen.controllerAddress) {
                                screen
                            } else {
                                screen.copy(controllerAddress = address, responseAddress = null)
                            },
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BoundedNumberField(
                    label = "Font Size(px)",
                    hint = "(12 untuk running text TJ saat ini)",
                    value = screen.fontSize,
                    enabled = editable,
                    onValid = { onChange(screen.copy(fontSize = it)) },
                    modifier = Modifier.weight(1f),
                )
                GenericDropdown(
                    label = "Scroll speed",
                    selectedValue = screen.scrollSpeed,
                    values = Bx5ScreenConfig.SCROLL_SPEED.toList(),
                    onValueSelected = { onChange(screen.copy(scrollSpeed = it)) },
                    valueLabel = { it.toString() },
                    enabled = editable,
                    supportingText = "1–8 (1-4 untuk running text TJ saat ini)",
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GenericDropdown(
                    label = "Color type",
                    selectedValue = screen.colorType,
                    values = Bx5ScreenConfig.COLOR_TYPES,
                    onValueSelected = { onChange(screen.copy(colorType = it)) },
                    valueLabel = ::colorTypeLabel,
                    enabled = editable,
                    modifier = Modifier.weight(1f),
                )
                BoundedNumberField(
                    label = "Address Response",
                    value = screen.responseAddress,
                    enabled = false,
                    onValid = {},
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GenericDropdown(
                    label = "Width (px)",
                    selectedValue = screen.width,
                    values = Bx5ScreenConfig.WIDTHS,
                    onValueSelected = { onChange(screen.copy(width = it)) },
                    valueLabel = { it.toString() },
                    enabled = editable,
                    modifier = Modifier.weight(1f),
                )
                GenericDropdown(
                    label = "Height (px)",
                    selectedValue = screen.height,
                    values = Bx5ScreenConfig.HEIGHTS,
                    onValueSelected = { onChange(screen.copy(height = it)) },
                    valueLabel = { it.toString() },
                    enabled = editable,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = screen.pingNote.ifBlank { "Belum di-Ping" },
                style = MaterialTheme.typography.bodySmall,
                color = if (screen.pingNote.startsWith("tidak")) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

private fun btidLabel(btid: String): String = when (btid) {
    DisplayTarget.INDOOR.prefix -> "$btid · Indoor"
    DisplayTarget.SIDE.prefix -> "$btid · Side"
    DisplayTarget.FRONT_REAR.prefix -> "$btid · Front/Rear"
    else -> btid
}

private fun colorTypeLabel(colorType: Int): String = when (colorType) {
    1 -> "1 · Mono"
    2 -> "2 · Dual (RG)"
    3 -> "3 · Full (RGB565)"
    else -> "$colorType · Unknown"
}

/**
 * Numeric field. [hint] is the helper text under the field.
 * Text being typed may temporarily not be a number. A new value is forwarded
 * through [onValid] only when it is an integer, so the ViewModel config always
 * keeps the last valid value.
 */
@Composable
private fun BoundedNumberField(
    label: String,
    value: Int?,
    enabled: Boolean,
    onValid: (Int) -> Unit,
    hint: String? = null,
    modifier: Modifier = Modifier,
) {
    var text by remember(value) { mutableStateOf(value?.toString() ?: "—") }
    val parsed = Bx5ScreenConfig.parseInRange(text)
    val isInvalid = value != null && parsed == null

    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            val digits = input.filter { it.isDigit() }.take(5)
            text = digits
            Bx5ScreenConfig.parseInRange(digits)?.let(onValid)
        },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        isError = isInvalid,
        supportingText = if (hint == null && !isInvalid) {
            null
        } else {
            {
                val message = if (isInvalid) {
                    listOfNotNull(hint, "Dipakai: $value").joinToString(". ")
                } else {
                    hint.orEmpty()
                }
                Text(message)
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun QuickActionsSection(
    isConnected: Boolean,
    isPinging: Boolean,
    hasPort: Boolean,
    pingAddress: Int?,
    pingScreenLabel: String?,
    pingTopAddress: Int?,
    pingTopLabel: String?,
    onPing: () -> Unit,
    onDiagnosticPing: () -> Unit,
    onDiagnosticBaudRateSweep: () -> Unit,
    onScreenOn: () -> Unit,
    onScreenOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = "Quick Actions",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPing,
                    enabled = isConnected && !isPinging,
                    modifier = Modifier.weight(1f),
                ) {
                    if (isPinging) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .width(16.dp)
                                .height(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        when {
                            pingAddress == null -> "🔍 PING"
                            pingScreenLabel != null -> "🔍 PING $pingScreenLabel"
                            else -> "🔍 PING alamat $pingAddress"
                        },
                    )
                }
                OutlinedButton(
                    onClick = onScreenOn,
                    enabled = isConnected,
                ) {
                    Text("💡 ON")
                }
                OutlinedButton(
                    onClick = onScreenOff,
                    enabled = isConnected,
                ) {
                    Text("⬛ OFF")
                }
            }

            val currentTarget = when {
                pingAddress == null -> null
                pingScreenLabel != null -> "$pingScreenLabel, alamat $pingAddress"
                else -> "alamat $pingAddress"
            }
            Text(
                text = when {
                    currentTarget != null &&
                            pingTopAddress != null &&
                            pingAddress != pingTopAddress ->
                        "PING saat ini ke $currentTarget. " +
                                "Kartu paling atas yang menjawab adalah $pingTopLabel."

                    currentTarget != null ->
                        "PING memakai kartu paling atas yang menjawab: $currentTarget."

                    pingTopLabel != null ->
                        "PING memakai kartu paling atas yang menjawab: $pingTopLabel."

                    else ->
                        "PING memakai kartu paling atas yang menjawab."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onDiagnosticPing,
                enabled = isConnected && !isPinging,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color(0xFFFF9800),
                ),
            ) {
                if (isPinging) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .width(16.dp)
                            .height(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("🔬 DIAGNOSTIC (try all formats)")
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Baud Rate Sweep — doesn't require connection
            OutlinedButton(
                onClick = onDiagnosticBaudRateSweep,
                enabled = hasPort && !isPinging,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color(0xFF2196F3),
                ),
            ) {
                if (isPinging) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .width(16.dp)
                            .height(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("📡 BAUD RATE SWEEP (9600→115200)")
            }

            Text(
                text = "💡 Baud Rate Sweep tidak perlu CONNECT dulu — akan test semua baud rate otomatis",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * Banner that shows the recommended baud rate
 * and a warning when the selected baud rate is non-standard.
 */
@Composable
private fun BaudRateInfoBanner(
    adapterType: AdapterType,
    currentBaudRate: Int,
    modifier: Modifier = Modifier,
) {
    val isDefault = currentBaudRate == adapterType.defaultBaudRate

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isDefault) {
                Color(0xFF1B5E20).copy(alpha = 0.15f) // Green tint
            } else {
                Color(0xFFE65100).copy(alpha = 0.15f) // Orange/warning tint
            },
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isDefault) "ℹ️" else "⚠️",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isDefault) {
                        "Baud Rate Sesuai"
                    } else {
                        "Baud Rate Tidak Standar"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isDefault) {
                        Color(0xFF4CAF50)
                    } else {
                        Color(0xFFFF9800)
                    },
                )
            }

            Spacer(Modifier.height(4.dp))

            // Adapter-specific info
            when (adapterType) {
                AdapterType.SIMPLE_TEXT -> {
                    Text(
                        text = "Simple Text protocol ke LED controller menggunakan " +
                                "baud rate 2400 (standar OBU ↔ LED).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AdapterType.BX_5 -> {
                    Text(
                        text = "BX-5 protocol ke ONBON LED controller menggunakan " +
                                "baud rate 57600 (TJBX → LED hardware).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Warning when the baud rate is non-standard
            if (!isDefault) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "⚡ Baud rate saat ini ($currentBaudRate) berbeda dari " +
                            "standar ${adapterType.defaultBaudRate}. " +
                            "Pastikan controller display sudah di-set ke baud rate ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF9800),
                )
            }

            // Reference table (always shown, compact)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Referensi baud rate controller:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "• Simple Text (OBU → LED): 2400\n" +
                        "• BX-5 Binary (TJBX → ONBON): 57600",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Card that shows the ping result from the LED controller.
 * Includes a baud-rate comparison between the app and the controller.
 */
@Composable
private fun PingResultCard(
    pingResult: PingResult,
    appBaudRate: Int,
    btid: String? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (pingResult.isConnected) {
                Color(0xFF1B5E20).copy(alpha = 0.1f)
            } else {
                Color(0xFFB71C1C).copy(alpha = 0.1f)
            },
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            val target = buildString {
                if (pingResult.controllerAddress > 0) {
                    append(" · request ${pingResult.controllerAddress}")
                }
                if (!btid.isNullOrBlank()) {
                    append(" · $btid")
                }
            }
            Text(
                text = if (pingResult.isConnected) {
                    "📡 Controller Info$target"
                } else {
                    "❌ Ping Failed$target"
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (pingResult.isConnected) {
                    Color(0xFF4CAF50)
                } else {
                    Color(0xFFF44336)
                },
            )
            Spacer(Modifier.height(8.dp))

            if (pingResult.isConnected) {
                if (pingResult.controllerAddress > 0) {
                    InfoRow("Address Request", pingResult.controllerAddress.toString())
                }

                if (!btid.isNullOrBlank()) {
                    InfoRow("BTID", btidLabel(btid))
                }
                InfoRow(
                    "Address Response",
                    pingResult.responseAddress?.toString() ?: "—",
                )
                InfoRow("Type", pingResult.controllerType)
                InfoRow("Firmware", pingResult.firmwareVersion)
                InfoRow(
                    "Screen",
                    "${pingResult.screenWidth}×${pingResult.screenHeight} px",
                )
                InfoRow(
                    "Color",
                    when (pingResult.colorType) {
                        1 -> "Mono (Red)"
                        2 -> "Dual (RG)"
                        3 -> "Full Color (RGB565)"
                        else -> "Unknown (${pingResult.colorType})"
                    },
                )
                InfoRow("Brightness", "${pingResult.brightness}")
                InfoRow("Status", if (pingResult.isOn) "🟢 ON" else "⬛ OFF")

                // Baud rate comparison (only show if controller returns valid baud rate)
                if (pingResult.baudRate > 0) {
                    Spacer(Modifier.height(8.dp))
                    val baudMatch = pingResult.baudRate == appBaudRate
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (baudMatch) "✅" else "⚠️",
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (baudMatch) {
                                "Baud rate cocok: $appBaudRate"
                            } else {
                                "Baud rate TIDAK cocok! " +
                                        "Controller: ${pingResult.baudRate}, App: $appBaudRate"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (baudMatch) Color(0xFF4CAF50) else Color(0xFFF44336),
                        )
                    }
                }
            } else {
                Text(
                    text = pingResult.controllerType, // Contains error message
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}
