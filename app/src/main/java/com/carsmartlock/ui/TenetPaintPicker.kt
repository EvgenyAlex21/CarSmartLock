package com.carsmartlock.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Выбор цвета кузова TENET. Если для цвета нет собственного фото, показывает подсказку. */
@Composable
fun TenetPaintPicker(
    modelCode: String?,
    selectedId: String,
    enabled: Boolean = true,
    onSelect: (String) -> Unit
) {
    val context = LocalContext.current
    val selected = TenetCatalog.paintOrDefault(selectedId)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Цвет кузова: ${selected.label}", fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TenetCatalog.paints.forEach { paint ->
                val isSelected = paint.id == selected.id
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(paint.swatch)
                        .border(
                            BorderStroke(if (isSelected) 3.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color(0x66FFFFFF)),
                            CircleShape
                        )
                        .semantics { contentDescription = paint.label }
                        .clickable(enabled = enabled) { onSelect(paint.id) }
                )
            }
        }
        if (!TenetCatalog.hasPaintPhoto(context, modelCode, selected.id)) {
            Text(
                "Для этого цвета фото пока нет в приложении — показано фото по умолчанию.",
                fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
