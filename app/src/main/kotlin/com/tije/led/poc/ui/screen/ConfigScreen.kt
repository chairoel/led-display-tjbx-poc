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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tije.led.poc.domain.adapter.PingResult
import com.tije.led.poc.domain.model.AdapterType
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
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPing: () -> Unit,
    onDiagnosticPing: () -> Unit,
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
            Bx5ConfigSection(uiState = uiState)
        }

        // Quick Actions (BX-5 only)
        if (uiState.adapterType == AdapterType.BX_5) {
            QuickActionsSection(
                isConnected = isConnected,
                isPinging = uiState.isPinging,
                onPing = onPing,
                onDiagnosticPing = onDiagnosticPing,
                onScreenOn = onScreenOn,
                onScreenOff = onScreenOff,
            )

            // Ping Result Card (show after successful ping)
            uiState.lastPingResult?.let { pingResult ->
                PingResultCard(
                    pingResult = pingResult,
                    appBaudRate = uiState.baudRate,
                )
            }
        }
    }
}

@Composable
private fun Bx5ConfigSection(
    uiState: MainUiState,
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
                text = "BX-5 Screen Config",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Configuration will be available in Phase 3",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Current: ${uiState.bx5Config.width}×${uiState.bx5Config.height} px, " +
                    "Font ${uiState.bx5Config.fontSize}px, " +
                    "ColorType ${uiState.bx5Config.colorType}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuickActionsSection(
    isConnected: Boolean,
    isPinging: Boolean,
    onPing: () -> Unit,
    onDiagnosticPing: () -> Unit,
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
                            modifier = Modifier.width(16.dp).height(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("🔍 PING")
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
                        modifier = Modifier.width(16.dp).height(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("🔬 DIAGNOSTIC (try all formats)")
            }
        }
    }
}

/**
 * Info banner yang menampilkan baud rate yang direkomendasikan
 * dan warning jika user menggunakan baud rate non-standard.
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

            // Warning jika baud rate non-standard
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

            // Tabel referensi (selalu tampil, compact)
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
 * Card yang menampilkan hasil ping ke LED controller.
 * Termasuk perbandingan baud rate antara app dan controller.
 */
@Composable
private fun PingResultCard(
    pingResult: PingResult,
    appBaudRate: Int,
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
            Text(
                text = if (pingResult.isConnected) "📡 Controller Info" else "❌ Ping Failed",
                style = MaterialTheme.typography.titleSmall,
                color = if (pingResult.isConnected) {
                    Color(0xFF4CAF50)
                } else {
                    Color(0xFFF44336)
                },
            )
            Spacer(Modifier.height(8.dp))

            if (pingResult.isConnected) {
                // Info grid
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
