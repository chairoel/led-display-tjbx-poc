package com.tije.led.poc.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.tije.led.poc.ui.component.StatusBar
import com.tije.led.poc.ui.screen.ConfigScreen
import com.tije.led.poc.ui.screen.LogScreen
import com.tije.led.poc.ui.screen.SendTextScreen
import com.tije.led.poc.viewmodel.MainViewModel

enum class Screen(
    val title: String,
    val icon: ImageVector,
) {
    SEND_TEXT("Send Text", Icons.AutoMirrored.Filled.Send),
    CONFIG("Config", Icons.Default.Settings),
    LOG("Log", Icons.AutoMirrored.Filled.List),
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedScreen by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                Screen.entries.forEachIndexed { index, screen ->
                    NavigationBarItem(
                        selected = selectedScreen == index,
                        onClick = { selectedScreen = index },
                        icon = {
                            Icon(
                                imageVector = screen.icon,
                                contentDescription = screen.title,
                            )
                        },
                        label = { Text(screen.title) },
                    )
                }
            }
        },
    ) { paddingValues ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Status Bar (persistent di semua screen)
                StatusBar(
                    connectionStatus = uiState.connectionStatus,
                    portName = uiState.selectedPort,
                    baudRate = uiState.baudRate,
                    adapterName = when (uiState.adapterType) {
                        com.tije.led.poc.domain.model.AdapterType.SIMPLE_TEXT -> "Simple Text"
                        com.tije.led.poc.domain.model.AdapterType.BX_5 -> "BX-5"
                    },
                    errorMessage = uiState.connectionError,
                )

                // Screen content
                when (Screen.entries[selectedScreen]) {
                    Screen.SEND_TEXT -> SendTextScreen(
                        uiState = uiState,
                        onIndoorStaticChange = viewModel::setIndoorStatic,
                        onIndoorDynamicChange = viewModel::setIndoorDynamic,
                        onIndoorStaticColorChange = viewModel::setIndoorStaticColor,
                        onIndoorDynamicColorChange = viewModel::setIndoorDynamicColor,
                        onIndoorEnabledChange = viewModel::setIndoorEnabled,
                        onSideStaticChange = viewModel::setSideStatic,
                        onSideDynamicChange = viewModel::setSideDynamic,
                        onSideStaticColorChange = viewModel::setSideStaticColor,
                        onSideDynamicColorChange = viewModel::setSideDynamicColor,
                        onSideEnabledChange = viewModel::setSideEnabled,
                        onFrontStaticChange = viewModel::setFrontStatic,
                        onFrontDynamicChange = viewModel::setFrontDynamic,
                        onFrontStaticColorChange = viewModel::setFrontStaticColor,
                        onFrontDynamicColorChange = viewModel::setFrontDynamicColor,
                        onFrontEnabledChange = viewModel::setFrontEnabled,
                        onSendClick = viewModel::sendText,
                        onLoadPreset = viewModel::loadSamplePreset,
                    )

                    Screen.CONFIG -> ConfigScreen(
                        uiState = uiState,
                        onAdapterTypeChange = viewModel::setAdapterType,
                        onPortSelected = viewModel::setSelectedPort,
                        onBaudRateSelected = viewModel::setBaudRate,
                        onRefreshPorts = viewModel::refreshPorts,
                        onBx5ScreenChange = viewModel::updateBx5Screen,
                        onAddBx5Screen = viewModel::addBx5Screen,
                        onRemoveBx5Screen = viewModel::removeBx5Screen,
                        onResetBx5Screens = viewModel::resetBx5Screens,
                        onPingAllScreens = viewModel::pingAllScreens,
                        onConnect = viewModel::connect,
                        onDisconnect = viewModel::disconnect,
                        onPing = viewModel::ping,
                        onDiagnosticPing = viewModel::diagnosticPing,
                        onDiagnosticBaudRateSweep = viewModel::diagnosticBaudRateSweep,
                        onScreenOn = viewModel::screenOn,
                        onScreenOff = viewModel::screenOff,
                    )

                    Screen.LOG -> LogScreen(
                        logEntries = uiState.filteredLogs,
                        filter = uiState.logFilter,
                        onFilterChange = viewModel::setLogFilter,
                        onClear = viewModel::clearLogs,
                    )
                }
            }
        }
    }
}
