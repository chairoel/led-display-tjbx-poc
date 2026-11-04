package com.tije.led.poc.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tije.led.poc.domain.model.TextColor

@Composable
fun SectionInput(
    title: String,
    prefix: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    staticText: String,
    onStaticTextChange: (String) -> Unit,
    staticColor: TextColor,
    onStaticColorChange: (TextColor) -> Unit,
    dynamicText: String,
    onDynamicTextChange: (String) -> Unit,
    dynamicColor: TextColor,
    onDynamicColorChange: (TextColor) -> Unit,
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
            // Header with title and enable checkbox
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$title ($prefix)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Enable",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Checkbox(
                        checked = enabled,
                        onCheckedChange = onEnabledChange,
                    )
                }
            }

            if (enabled) {
                Spacer(modifier = Modifier.height(12.dp))

                // Static text
                Text(
                    text = "Static Text",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = staticText,
                    onValueChange = onStaticTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("e.g., 1K|") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(4.dp))
                ColorPicker(
                    selectedColor = staticColor,
                    onColorSelected = onStaticColorChange,
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Dynamic text
                Text(
                    text = "Dynamic Text",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = dynamicText,
                    onValueChange = onDynamicTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("e.g., Menuju Blok M") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(4.dp))
                ColorPicker(
                    selectedColor = dynamicColor,
                    onColorSelected = onDynamicColorChange,
                )
            }
        }
    }
}
