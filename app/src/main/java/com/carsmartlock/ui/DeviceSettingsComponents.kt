package com.carsmartlock.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carsmartlock.data.source.starline.StarLineSettingValue
import com.carsmartlock.data.source.starline.StarLineSettingsPresentation

/** Смысловой «тон» статуса: определяет цвет индикатора и иконки. */
internal enum class SettingTone { OK, EDITABLE, READ_ONLY, MISSING }

@Composable
internal fun SettingTone.color(): Color = when (this) {
    SettingTone.OK -> MaterialTheme.colorScheme.primary
    SettingTone.EDITABLE -> MaterialTheme.colorScheme.secondary
    SettingTone.READ_ONLY -> MaterialTheme.colorScheme.tertiary
    SettingTone.MISSING -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
}

internal fun toneForStatus(text: String): SettingTone {
    val t = text.trim().lowercase()
    return when {
        t.startsWith("нет") || t.startsWith("не ") || t.contains("не передан") || t.contains("не получ") ||
            t.contains("ожидает") || t.contains("проверяются") -> SettingTone.MISSING
        t.contains("редактор") -> SettingTone.EDITABLE
        t.contains("только") || t.contains("запись ограничена") -> SettingTone.READ_ONLY
        else -> SettingTone.OK
    }
}

internal fun pluralRu(n: Int, one: String, few: String, many: String): String {
    val m100 = n % 100
    val m10 = n % 10
    val word = when {
        m100 in 11..14 -> many
        m10 == 1 -> one
        m10 in 2..4 -> few
        else -> many
    }
    return "$n $word"
}

internal fun groupIcon(title: String): ImageVector = when (title) {
    "Запуск двигателя" -> Icons.Outlined.PowerSettingsNew
    "Режимы автозапуска" -> Icons.Outlined.Schedule
    "Настройка экстренного выключения режима охраны" -> Icons.Outlined.Shield
    "Телематика" -> Icons.Outlined.SignalCellularAlt
    "Настройка датчиков" -> Icons.Outlined.Sensors
    "Настройка герконов" -> Icons.Outlined.MeetingRoom
    else -> Icons.Outlined.Settings
}

/** Делает «сырые» английские названия полей API понятнее. Остальные названия не трогает. */
internal fun prettySettingTitle(raw: String): String = when (raw.trim().lowercase()) {
    "is exists" -> "Функция есть на устройстве"
    "period" -> "Период"
    "battery start min" -> "Напряжение запуска, мин."
    "battery start max" -> "Напряжение запуска, макс."
    else -> raw
}

internal data class SettingsFieldUi(val title: String, val value: String, val editable: Boolean)

internal data class SettingsSearchHit(val title: String, val source: String, val value: String)

internal fun List<StarLineSettingValue>.toFieldUi(limit: Int = 60): List<SettingsFieldUi> = take(limit).map { setting ->
    val p = StarLineSettingsPresentation.present(setting)
    SettingsFieldUi(
        title = prettySettingTitle(p.title),
        value = p.value,
        editable = p.editorState == "Есть типизированный редактор"
    )
}

// ───────────────────────── Верхняя часть экрана ─────────────────────────

@Composable
internal fun SettingsSearchField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Поиск по настройкам") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
        trailingIcon = {
            if (value.isNotBlank()) {
                IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, contentDescription = "Очистить") }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
internal fun SettingsLoadingBar() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        )
        Text("Обновляем параметры устройства", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SettingsErrorCard(message: String) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.error.copy(alpha = 0.12f)).padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Outlined.Info, null, tint = cs.error, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(message, fontSize = 13.sp, lineHeight = 18.sp, color = cs.error)
    }
}

@Composable
internal fun SettingsSummaryCard(sectionCount: Int, fieldCount: Int, editableCount: Int, hasData: Boolean) {
    val cs = MaterialTheme.colorScheme
    val fraction = if (fieldCount > 0) editableCount.toFloat() / fieldCount else 0f
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = cs.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                SummaryStat(sectionCount.toString(), "разделов API", Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(cs.outline.copy(alpha = 0.5f)))
                SummaryStat(fieldCount.toString(), "полей получено", Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(cs.outline.copy(alpha = 0.5f)))
                SummaryStat(editableCount.toString(), "можно изменить", Modifier.weight(1f), accent = cs.secondary)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = cs.secondary,
                    trackColor = cs.outline.copy(alpha = 0.4f)
                )
                Text(
                    when {
                        !hasData -> "Ждём данные от StarLine"
                        editableCount > 0 -> "Редакторы доступны для $editableCount из $fieldCount полей"
                        else -> "Все полученные поля доступны только для чтения"
                    },
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(value: String, label: String, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary) {
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = accent)
        Text(label, fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SettingsSectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 2.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
        if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ───────────────────────── Карточка группы ─────────────────────────

@Composable
internal fun SettingsGroupCard(
    icon: ImageVector,
    title: String,
    status: String,
    tone: SettingTone,
    chips: List<String>,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val toneColor = tone.color()
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "settingsChevron")
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = BorderStroke(1.dp, if (expanded) toneColor.copy(alpha = 0.4f) else cs.outline.copy(alpha = 0.35f))
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(toneColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = toneColor, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 5.dp).size(7.dp).clip(CircleShape).background(toneColor))
                    Spacer(Modifier.width(7.dp))
                    Text(status, fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant)
                }
                if (chips.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 3.dp)) {
                        chips.forEach { SettingsChip(it) }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Свернуть" else "Развернуть",
                tint = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp).size(22.dp).rotate(rotation)
            )
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))
                content()
            }
        }
    }
}

@Composable
internal fun SettingsChip(text: String) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ───────────────────────── Содержимое группы ─────────────────────────

/** Список пунктов официального меню StarLine со статусом под названием. */
@Composable
internal fun SettingsEntriesList(entries: List<Pair<String, String>>) {
    Column(Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, (title, status) ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
            val tone = toneForStatus(status)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(tone.color()))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, fontSize = 14.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text(status, fontSize = 12.sp, color = tone.color())
                }
            }
        }
    }
}

/** Блок «название — значение» на приглушённой подложке. */
@Composable
internal fun SettingsDataBlock(title: String, rows: List<Pair<String, String?>>) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant.copy(alpha = 0.45f)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
        rows.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(label, modifier = Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(
                    value ?: "—",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    color = if (value == null) cs.onSurfaceVariant.copy(alpha = 0.6f) else cs.onSurface
                )
            }
        }
    }
}

@Composable
internal fun SettingsNote(text: String) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cs.surfaceVariant.copy(alpha = 0.35f)).padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Outlined.Info, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant)
    }
}

/** Сворачиваемый список полей, которые вернул API. По умолчанию свёрнут, чтобы не перегружать экран. */
@Composable
internal fun SettingsFieldsBlock(groupKey: String, fields: List<SettingsFieldUi>, initiallyExpanded: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable(groupKey) { mutableStateOf(initiallyExpanded) }
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "fieldsChevron")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant.copy(alpha = 0.45f)).animateContentSize()
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Значения от StarLine", modifier = Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            SettingsChip(fields.size.toString())
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp).rotate(rotation))
        }
        if (open) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp)) {
                Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Edit, null, tint = cs.secondary, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("можно изменить", fontSize = 11.sp, color = cs.onSurfaceVariant)
                    Spacer(Modifier.width(14.dp))
                    Icon(Icons.Outlined.Lock, null, tint = cs.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("только чтение", fontSize = 11.sp, color = cs.onSurfaceVariant)
                }
                fields.forEachIndexed { index, field ->
                    if (index > 0) HorizontalDivider(color = cs.outline.copy(alpha = 0.22f))
                    SettingsFieldRow(field.title, field.value, field.editable)
                }
            }
        }
    }
}

@Composable
internal fun SettingsFieldRow(title: String, value: String, editable: Boolean, subtitle: String? = null) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (editable) Icons.Outlined.Edit else Icons.Outlined.Lock,
            contentDescription = if (editable) "Можно изменить" else "Только чтение",
            tint = if (editable) cs.secondary else cs.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurface)
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        SettingsValuePill(value)
    }
}

@Composable
internal fun SettingsValuePill(raw: String) {
    val cs = MaterialTheme.colorScheme
    val lower = raw.trim().lowercase()
    val isTrue = lower == "true" || lower == "включено"
    val isFalse = lower == "false" || lower == "выключено"
    val text = when {
        isTrue -> "Да"
        isFalse -> "Нет"
        else -> raw
    }
    val bg = when {
        isTrue -> cs.primary.copy(alpha = 0.16f)
        isFalse -> cs.onSurfaceVariant.copy(alpha = 0.14f)
        else -> cs.surface
    }
    val fg = when {
        isTrue -> cs.primary
        isFalse -> cs.onSurfaceVariant
        else -> cs.onSurface
    }
    Box(Modifier.widthIn(max = 170.dp).clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = fg, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────── Результаты поиска ─────────────────────────

@Composable
internal fun SettingsSearchResults(hits: List<SettingsSearchHit>) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Найденные поля", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            Spacer(Modifier.height(4.dp))
            hits.forEachIndexed { index, hit ->
                if (index > 0) HorizontalDivider(color = cs.outline.copy(alpha = 0.22f))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(prettySettingTitle(hit.title), fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurface)
                        Text(hit.source, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(10.dp))
                    SettingsValuePill(hit.value)
                }
            }
        }
    }
}


// ───────────────────── Общие элементы раздела «Профиль и настройки» ─────────────────────

private val acronymFixes = listOf(
    "api" to "API", "sim" to "SIM", "gps" to "GPS", "gsm" to "GSM", "obd" to "OBD", "dtc" to "DTC",
    "iov" to "IOV", "can" to "CAN", "sms" to "SMS", "vin" to "VIN", "starline" to "StarLine",
    "carsmartlock" to "CarSmartLock", "tenet" to "TENET", "push" to "Push"
)

/** «ОХРАНА И ДВИГАТЕЛЬ» → «Охрана и двигатель». Строки не в верхнем регистре не трогает. */
internal fun sentenceCase(raw: String): String {
    if (raw != raw.uppercase()) return raw
    var text = raw.lowercase().replaceFirstChar { it.uppercase() }
    acronymFixes.forEach { (from, to) -> text = text.replace(Regex("(?i)\\b$from\\b"), to) }
    return text
}

@Composable
internal fun settingsCardBorder(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

@Composable
internal fun SettingsScreenHeader(title: String, subtitle: String?, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Назад") }
        Spacer(Modifier.width(2.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Базовая карточка раздела: радиус 22, тонкая обводка, внутренние отступы 16. */
@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    spacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = settingsCardBorder()
    ) {
        Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

@Composable
internal fun SettingsCardTitle(text: String) {
    Text(sentenceCase(text), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun SettingsSectionLabel(text: String) {
    Text(
        sentenceCase(text),
        modifier = Modifier.padding(start = 2.dp, top = 8.dp),
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground
    )
}

@Composable
internal fun SettingsIconBadge(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
internal fun SettingsStatusPill(text: String, color: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(7.dp))
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
internal fun SettingsInfoRow(label: String, value: String?) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        val present = value?.takeIf { it.isNotBlank() }
        Text(
            present ?: "—",
            modifier = Modifier.widthIn(max = 200.dp),
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            color = if (present == null) cs.onSurfaceVariant.copy(alpha = 0.6f) else cs.onSurface
        )
    }
}

internal data class SettingsNavItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit
)

/** Группа переходов: одна карточка, строки разделены линиями. */
@Composable
internal fun SettingsNavGroup(items: List<SettingsNavItem>) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = settingsCardBorder()
    ) {
        Column(Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 72.dp), color = cs.outline.copy(alpha = 0.25f))
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = item.onClick).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsIconBadge(item.icon, size = 42.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        Text(item.subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
internal fun SettingsToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, enabled: Boolean = true) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, lineHeight = 19.sp, color = if (enabled) cs.onSurface else cs.onSurfaceVariant)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
internal fun SettingsEmptyState(icon: ImageVector, title: String, description: String) {
    SettingsCard(padding = 24.dp, spacing = 8.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsIconBadge(icon, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 52.dp)
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
            Text(description, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
