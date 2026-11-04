package com.tije.led.poc.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tije.led.poc.domain.model.TextColor
import com.tije.led.poc.ui.theme.LedGreen
import com.tije.led.poc.ui.theme.LedRed
import com.tije.led.poc.ui.theme.LedYellow

@Composable
fun ColorPicker(
    selectedColor: TextColor,
    onColorSelected: (TextColor) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextColor.entries.forEach { color ->
            val chipColor = when (color) {
                TextColor.YELLOW -> LedYellow
                TextColor.RED -> LedRed
                TextColor.GREEN -> LedGreen
            }

            FilterChip(
                selected = selectedColor == color,
                onClick = { onColorSelected(color) },
                label = { Text(color.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = chipColor,
                    selectedLabelColor = Color.Black,
                ),
            )
        }
    }
}
