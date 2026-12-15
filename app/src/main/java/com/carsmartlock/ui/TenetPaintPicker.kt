package com.carsmartlock.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Палитра зависит от выбранной модели; недоступные для неё цвета не показываются. */
@Composable
fun TenetPaintPicker(
    modelCode: String?,
    selectedId: String,
    enabled: Boolean = true,
    onSelect: (String) -> Unit
) {
    val paints = TenetCatalog.paintsFor(modelCode)
    val selected = TenetCatalog.paintOrDefault(selectedId, modelCode)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Цвет кузова: ${selected.label}", fontSize = 14.sp)
        paints.chunked(5).forEach { paintRow ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                paintRow.forEach { paint ->
                    val isSelected = paint.id == selected.id
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(paint.swatch)
                            .border(
                                BorderStroke(
                                    if (isSelected) 3.dp else 1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else Color(0x66808080)
                                ),
                                CircleShape
                            )
                            .semantics { contentDescription = paint.label }
                            .clickable(enabled = enabled) { onSelect(paint.id) }
                    )
                }
            }
        }
    }
}
