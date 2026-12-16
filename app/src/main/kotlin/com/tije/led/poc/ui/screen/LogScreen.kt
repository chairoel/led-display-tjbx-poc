package com.tije.led.poc.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tije.led.poc.domain.model.LogEntry
import com.tije.led.poc.ui.theme.LogErrorColor
import com.tije.led.poc.ui.theme.LogRxColor
import com.tije.led.poc.ui.theme.LogTxColor

@Composable
fun LogScreen(
    logEntries: List<LogEntry>,
    filter: LogEntry.LogDirection?,
    onFilterChange: (LogEntry.LogDirection?) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    // Auto-scroll ke bottom saat ada entry baru
    LaunchedEffect(logEntries.size) {
        if (logEntries.isNotEmpty()) {
            listState.animateScrollToItem(logEntries.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        // Filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = filter == null,
                onClick = { onFilterChange(null) },
                label = { Text("All") },
            )
            FilterChip(
                selected = filter == LogEntry.LogDirection.TX,
                onClick = { onFilterChange(LogEntry.LogDirection.TX) },
                label = { Text("TX") },
            )
            FilterChip(
                selected = filter == LogEntry.LogDirection.RX,
                onClick = { onFilterChange(LogEntry.LogDirection.RX) },
                label = { Text("RX") },
            )
            FilterChip(
                selected = filter == LogEntry.LogDirection.STATUS,
                onClick = { onFilterChange(LogEntry.LogDirection.STATUS) },
                label = { Text("Status") },
            )

            Spacer(modifier = Modifier.weight(1f))

            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Clear logs",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Log list
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF1A1A1A),
            ),
        ) {
            if (logEntries.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "No log entries",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(logEntries, key = { it.id }) { entry ->
                        LogEntryItem(entry = entry)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Stats bar
        StatsBar(logEntries = logEntries)
    }
}

@Composable
private fun LogEntryItem(
    entry: LogEntry,
    modifier: Modifier = Modifier,
) {
    val (directionText, textColor) = when (entry.direction) {
        LogEntry.LogDirection.TX -> "TX " to LogTxColor
        LogEntry.LogDirection.RX -> "RX " to LogRxColor
        LogEntry.LogDirection.STATUS -> "✅ " to Color.White
        LogEntry.LogDirection.ERROR -> "❌ " to LogErrorColor
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = entry.formatTimestamp(),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color.Gray,
            )
            Text(
                text = " $directionText",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = textColor,
            )
            if (entry.message.isNotBlank()) {
                Text(
                    text = entry.message,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = textColor,
                )
            }
        }
        if (entry.rawData != null) {
            Text(
                text = entry.formatHex(),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = textColor,
            )
        }
    }
}

@Composable
private fun StatsBar(
    logEntries: List<LogEntry>,
    modifier: Modifier = Modifier,
) {
    val txCount = logEntries.count { it.direction == LogEntry.LogDirection.TX }
    val rxCount = logEntries.count { it.direction == LogEntry.LogDirection.RX }
    val errorCount = logEntries.count { it.direction == LogEntry.LogDirection.ERROR }
    val txBytes = logEntries
        .filter { it.direction == LogEntry.LogDirection.TX }
        .sumOf { it.rawData?.size ?: 0 }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Text(
                text = "TX: $txCount (${formatBytes(txBytes)})",
                style = MaterialTheme.typography.bodySmall,
                color = LogTxColor,
            )
            Text(
                text = "RX: $rxCount",
                style = MaterialTheme.typography.bodySmall,
                color = LogRxColor,
            )
            Text(
                text = "Errors: $errorCount",
                style = MaterialTheme.typography.bodySmall,
                color = if (errorCount > 0) LogErrorColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatBytes(bytes: Int): String {
    return when {
        bytes >= 1024 -> "%.1f KB".format(bytes / 1024f)
        else -> "$bytes B"
    }
}
