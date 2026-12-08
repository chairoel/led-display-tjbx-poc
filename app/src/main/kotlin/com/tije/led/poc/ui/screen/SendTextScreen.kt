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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DataArray
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tije.led.poc.domain.model.SampleDataPresets
import com.tije.led.poc.domain.model.SamplePreset
import com.tije.led.poc.ui.component.SectionInput
import com.tije.led.poc.viewmodel.ConnectionStatus
import com.tije.led.poc.viewmodel.MainUiState
import com.tije.led.poc.viewmodel.SendResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SendTextScreen(
    uiState: MainUiState,
    onIndoorStaticChange: (String) -> Unit,
    onIndoorDynamicChange: (String) -> Unit,
    onIndoorStaticColorChange: (com.tije.led.poc.domain.model.TextColor) -> Unit,
    onIndoorDynamicColorChange: (com.tije.led.poc.domain.model.TextColor) -> Unit,
    onIndoorEnabledChange: (Boolean) -> Unit,
    onSideStaticChange: (String) -> Unit,
    onSideDynamicChange: (String) -> Unit,
    onSideStaticColorChange: (com.tije.led.poc.domain.model.TextColor) -> Unit,
    onSideDynamicColorChange: (com.tije.led.poc.domain.model.TextColor) -> Unit,
    onSideEnabledChange: (Boolean) -> Unit,
    onFrontStaticChange: (String) -> Unit,
    onFrontDynamicChange: (String) -> Unit,
    onFrontStaticColorChange: (com.tije.led.poc.domain.model.TextColor) -> Unit,
    onFrontDynamicColorChange: (com.tije.led.poc.domain.model.TextColor) -> Unit,
    onFrontEnabledChange: (Boolean) -> Unit,
    onSendClick: () -> Unit,
    onLoadPreset: (SamplePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Sample Data Preset Button
        SampleDataButton(onLoadPreset = onLoadPreset)

        // Indoor Section
        SectionInput(
            title = "Indoor",
            prefix = "\$000",
            enabled = uiState.indoorEnabled,
            onEnabledChange = onIndoorEnabledChange,
            staticText = uiState.indoorStatic,
            onStaticTextChange = onIndoorStaticChange,
            staticColor = uiState.indoorStaticColor,
            onStaticColorChange = onIndoorStaticColorChange,
            dynamicText = uiState.indoorDynamic,
            onDynamicTextChange = onIndoorDynamicChange,
            dynamicColor = uiState.indoorDynamicColor,
            onDynamicColorChange = onIndoorDynamicColorChange,
        )

        // Side Section
        SectionInput(
            title = "Side",
            prefix = "\$100",
            enabled = uiState.sideEnabled,
            onEnabledChange = onSideEnabledChange,
            staticText = uiState.sideStatic,
            onStaticTextChange = onSideStaticChange,
            staticColor = uiState.sideStaticColor,
            onStaticColorChange = onSideStaticColorChange,
            dynamicText = uiState.sideDynamic,
            onDynamicTextChange = onSideDynamicChange,
            dynamicColor = uiState.sideDynamicColor,
            onDynamicColorChange = onSideDynamicColorChange,
        )

        // Front/Rear Section
        SectionInput(
            title = "Front/Rear",
            prefix = "\$200",
            enabled = uiState.frontEnabled,
            onEnabledChange = onFrontEnabledChange,
            staticText = uiState.frontStatic,
            onStaticTextChange = onFrontStaticChange,
            staticColor = uiState.frontStaticColor,
            onStaticColorChange = onFrontStaticColorChange,
            dynamicText = uiState.frontDynamic,
            onDynamicTextChange = onFrontDynamicChange,
            dynamicColor = uiState.frontDynamicColor,
            onDynamicColorChange = onFrontDynamicColorChange,
        )

        // Send Button
        Button(
            onClick = onSendClick,
            enabled = uiState.canSend && !uiState.isSending,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            if (uiState.isSending) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.padding(horizontal = 8.dp))
                Text("KIRIM KE DISPLAY")
            }
        }

        if (!uiState.canSend) {
            Text(
                text = if (uiState.connectionStatus == ConnectionStatus.CONNECTED) {
                    "Aktifkan minimal satu bagian dan isi teks. Tombol kirim aktif setelah preview terisi."
                } else {
                    "Hubungkan serial port dulu di tab Config, lalu kirim."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Preview Panel
        PreviewPanel(preview = uiState.buildPreview())

        // Last Send Result
        uiState.lastSendResult?.let { result ->
            SendResultCard(result = result)
        }
    }
}

@Composable
private fun PreviewPanel(
    preview: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = "Preview",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = preview.ifBlank { "(empty)" },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = if (preview.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

@Composable
private fun SendResultCard(
    result: SendResult,
    modifier: Modifier = Modifier,
) {
    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val timeString = timeFormat.format(Date(result.timestamp))

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (result.success) "✅" else "❌",
        )
        Text(
            text = "${result.message} at $timeString",
            style = MaterialTheme.typography.bodySmall,
            color = if (result.success) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
        )
    }
}

/**
 * Dropdown button untuk memilih sample data preset.
 * Mengisi form dengan data contoh real dari skenario bus Transjakarta.
 */
@Composable
private fun SampleDataButton(
    onLoadPreset: (SamplePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPresetMenu by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { showPresetMenu = true },
        modifier = modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Default.DataArray, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("📋 Isi Sample Data")

        DropdownMenu(
            expanded = showPresetMenu,
            onDismissRequest = { showPresetMenu = false },
        ) {
            SampleDataPresets.ALL.forEach { preset ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = preset.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        onLoadPreset(preset)
                        showPresetMenu = false
                    },
                )
            }
        }
    }
}
