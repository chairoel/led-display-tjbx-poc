package com.tije.led.poc.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tije.led.poc.viewmodel.ConnectionStatus

@Composable
fun StatusBar(
    connectionStatus: ConnectionStatus,
    portName: String,
    baudRate: Int,
    adapterName: String,
    errorMessage: String,
    modifier: Modifier = Modifier,
) {
    val (statusColor, statusText) = when (connectionStatus) {
        ConnectionStatus.DISCONNECTED -> Color(0xFFF44336) to "Disconnected"
        ConnectionStatus.CONNECTING -> Color(0xFFFFC107) to "Connecting to $portName..."
        ConnectionStatus.CONNECTED -> Color(0xFF4CAF50) to "Connected — $portName @ $baudRate ($adapterName)"
        ConnectionStatus.ERROR -> Color(0xFFF44336) to "Error: $errorMessage"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Status indicator dot
            Spacer(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
