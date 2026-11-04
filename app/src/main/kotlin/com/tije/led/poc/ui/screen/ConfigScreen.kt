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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

        // Quick Actions (BX-5 only, placeholder for Phase 3)
        if (uiState.adapterType == AdapterType.BX_5) {
            QuickActionsSection(
                isConnected = isConnected,
                onPing = { /* TODO: Phase 3 */ },
                onScreenOn = { /* TODO: Phase 3 */ },
                onScreenOff = { /* TODO: Phase 3 */ },
            )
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
    onPing: () -> Unit,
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
                    enabled = isConnected,
                    modifier = Modifier.weight(1f),
                ) {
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
            Text(
                text = "Quick actions will be functional in Phase 3",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
