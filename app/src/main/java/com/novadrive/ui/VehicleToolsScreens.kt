package com.novadrive.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.data.local.LocalNotificationCategory
import com.novadrive.data.local.ReminderMetric
import com.novadrive.data.source.starline.StarLinePositionFreshness
import com.novadrive.data.local.VehicleGeofence
import com.novadrive.data.local.VehicleReminder
import com.novadrive.data.local.LocalVehicleProfile
import com.novadrive.data.source.starline.StarLineRemoteStartSettings
import com.novadrive.data.source.starline.StarLineRemoteStartTimer
import com.novadrive.data.source.starline.StarLineSensorSettings
import com.novadrive.data.source.starline.StarLineSmartComfortOption
import com.novadrive.data.source.starline.StarLineSettingsPresentation
import java.time.Instant
import java.time.LocalDate

@Composable
fun RemindersScreen(
    reminders: List<VehicleReminder>,
    currentMileageKm: Double?,
    currentMotorHours: Double?,
    dueIds: Set<String>,
    onBack: () -> Unit,
    onAdd: (VehicleReminder) -> Unit,
    onDelete: (String) -> Unit,
    onArchive: (String, Boolean) -> Unit
) {
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var comment by rememberSaveable { mutableStateOf("") }
    var metric by rememberSaveable { mutableStateOf(ReminderMetric.DATE) }
    var target by rememberSaveable { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    var earlyThreshold by rememberSaveable { mutableStateOf("") }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val editingReminder = reminders.firstOrNull { it.id == editingId }

    fun openEditor(reminder: VehicleReminder?) {
        editingId = reminder?.id
        title = reminder?.title.orEmpty()
        comment = reminder?.comment.orEmpty()
        metric = reminder?.metric ?: ReminderMetric.DATE
        target = reminder?.target ?: LocalDate.now().plusMonths(1).toString()
        earlyThreshold = reminder?.earlyThreshold.orEmpty()
        validation = null
        editorOpen = true
    }

    val visibleReminders = reminders.filter { it.archived == showArchived }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ToolsHeader("Напоминания", "По дате, пробегу и моточасам · с ранним предупреждением и архивом", onBack) }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("ТЕКУЩИЕ ПОКАЗАНИЯ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Пробег", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(currentMileageKm?.let { "${it.toLong()} км" } ?: "Нет данных", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Моточасы", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(currentMotorHours?.let { String.format("%.1f ч", it) } ?: "Нет данных", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!showArchived) {
                    Button(onClick = { openEditor(null) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Outlined.Event, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Добавить")
                    }
                }
                OutlinedButton(onClick = { showArchived = !showArchived }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Text(if (showArchived) "Активные (${reminders.count { !it.archived }})" else "Архив (${reminders.count { it.archived }})")
                }
            }
        }
        if (visibleReminders.isEmpty()) {
            item {
                ToolsEmptyState(
                    if (showArchived) "Архив пуст" else "Пока нет напоминаний",
                    if (showArchived) "Архивированные напоминания можно восстановить." else "Создай напоминание по дате, пробегу или моточасам. Можно настроить предупреждение заранее."
                )
            }
        } else {
            items(visibleReminders, key = { it.id }) { reminder ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(reminder.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(reminder.metric.titleForUi() + " · " + reminder.targetLabel(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            when {
                                reminder.archived -> Text("АРХИВ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                reminder.id in dueIds -> Text("СРОК", color = MaterialTheme.colorScheme.error, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                reminder.notified -> Text("ВЫПОЛНЕНО", color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                reminder.earlyNotified -> Text("ПРЕДУПРЕЖДЕНО", color = MaterialTheme.colorScheme.tertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                else -> Text("АКТИВНО", color = MaterialTheme.colorScheme.tertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (reminder.comment.isNotBlank()) Text(reminder.comment, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (reminder.earlyThreshold.toDoubleOrNull()?.let { it > 0 } == true) {
                            val suffix = when (reminder.metric) {
                                ReminderMetric.DATE -> "дн. заранее"
                                ReminderMetric.MILEAGE -> "км заранее"
                                ReminderMetric.MOTOR_HOURS -> "моточасов заранее"
                            }
                            Text("Раннее предупреждение: ${reminder.earlyThreshold} $suffix", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { openEditor(reminder) }) { Text("Изменить") }
                            TextButton(onClick = { onArchive(reminder.id, !reminder.archived) }) { Text(if (reminder.archived) "Восстановить" else "В архив") }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { onDelete(reminder.id) }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
        item { Text("Напоминания и ранние предупреждения хранятся на телефоне. Даты проверяются локально, а пробег, моточасы и геозоны — при новых данных автомобиля и периодической фоновой задаче WorkManager (примерно раз в 30 минут при доступной сети). Это не точный будильник и не непрерывный опрос.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }

    if (editorOpen) {
        AlertDialog(
            onDismissRequest = { editorOpen = false },
            title = { Text(if (editingReminder == null) "Новое напоминание" else "Изменить напоминание") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it; validation = null }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Комментарий") }, minLines = 2)
                    Text("Уведомить по", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReminderMetric.entries.forEach { option ->
                            TextButton(onClick = {
                                metric = option
                                target = when (option) {
                                    ReminderMetric.DATE -> LocalDate.now().plusMonths(1).toString()
                                    ReminderMetric.MILEAGE -> currentMileageKm?.let { (it + 1000).toLong().toString() } ?: ""
                                    ReminderMetric.MOTOR_HOURS -> currentMotorHours?.let { (it + 50).toInt().toString() } ?: ""
                                }
                                earlyThreshold = ""
                            }) {
                                Text(if (metric == option) "● ${option.shortTitle()}" else option.shortTitle(), fontSize = 10.sp, color = if (metric == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it; validation = null },
                        label = { Text(metric.inputLabel()) },
                        placeholder = { Text(metric.placeholder()) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (metric == ReminderMetric.DATE) KeyboardType.Text else KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = earlyThreshold,
                        onValueChange = { earlyThreshold = it; validation = null },
                        label = { Text("Предупредить заранее") },
                        placeholder = { Text(when (metric) { ReminderMetric.DATE -> "Например, 7 дней"; ReminderMetric.MILEAGE -> "Например, 500 км"; ReminderMetric.MOTOR_HOURS -> "Например, 20 часов" }) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Text("Поле необязательное. Единица измерения зависит от выбранного типа напоминания.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    validation?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val normalized = target.trim().replace(',', '.')
                    val earlyNormalized = earlyThreshold.trim().replace(',', '.')
                    val valid = when (metric) {
                        ReminderMetric.DATE -> runCatching { LocalDate.parse(normalized) }.isSuccess
                        ReminderMetric.MILEAGE -> normalized.toDoubleOrNull()?.let { it > 0 } == true
                        ReminderMetric.MOTOR_HOURS -> normalized.toDoubleOrNull()?.let { it > 0 } == true
                    }
                    val earlyValid = earlyNormalized.isBlank() || when (metric) {
                        ReminderMetric.DATE -> earlyNormalized.toIntOrNull()?.let { it > 0 } == true
                        ReminderMetric.MILEAGE, ReminderMetric.MOTOR_HOURS -> earlyNormalized.toDoubleOrNull()?.let { it > 0 } == true
                    }
                    when {
                        title.isBlank() -> validation = "Укажи название напоминания."
                        !valid -> validation = "Проверь значение. Для даты используй ГГГГ-ММ-ДД."
                        !earlyValid -> validation = "Раннее предупреждение должно быть положительным числом."
                        else -> {
                            val old = editingReminder
                            onAdd(VehicleReminder(
                                id = old?.id ?: java.util.UUID.randomUUID().toString(),
                                title = title.trim(), comment = comment.trim(), metric = metric, target = normalized,
                                notified = old?.notified == true && old.metric == metric && old.target == normalized,
                                createdAtEpochSeconds = old?.createdAtEpochSeconds ?: System.currentTimeMillis() / 1000L,
                                earlyThreshold = earlyNormalized,
                                earlyNotified = old?.earlyNotified == true && old.earlyThreshold == earlyNormalized,
                                archived = old?.archived ?: false
                            ))
                            editorOpen = false
                        }
                    }
                }) { Text(if (editingReminder == null) "Создать" else "Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editorOpen = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun VehicleProfileEditorScreen(
    profile: LocalVehicleProfile?,
    hasSelectedDevice: Boolean,
    saving: Boolean,
    readOnly: Boolean = false,
    saveMessage: String?,
    onSave: (LocalVehicleProfile) -> Unit,
    onBack: () -> Unit
) {
    var vehicleName by rememberSaveable(profile?.vehicleName) { mutableStateOf(profile?.vehicleName.orEmpty()) }
    var plate by rememberSaveable(profile?.registrationPlate) { mutableStateOf(profile?.registrationPlate.orEmpty()) }
    var vin by rememberSaveable(profile?.vin) { mutableStateOf(profile?.vin.orEmpty()) }
    var category by rememberSaveable(profile?.category) { mutableStateOf(profile?.category ?: "Легковой") }
    var driveLayout by rememberSaveable(profile?.driveLayout) { mutableStateOf(profile?.driveLayout ?: "2WD") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // Official StarLine 3.9.2692 CarType enum: UNKNOWN, CAR, TRUCK, BUS.
    val categories = listOf("Легковой", "Грузовой", "Автобус", "Неизвестно")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Мой автомобиль", "Данные профиля автомобиля", onBack) }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Профиль доступен для просмотра, редактирование отключено.") }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(vehicleName, { vehicleName = it; error = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Название автомобиля") }, singleLine = true, enabled = !readOnly && !saving)
                    OutlinedTextField(plate, { plate = it.uppercase(); error = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Государственный номер") }, singleLine = true, enabled = !readOnly && !saving)
                    OutlinedTextField(vin, { vin = it.uppercase(); error = null }, modifier = Modifier.fillMaxWidth(), label = { Text("VIN") }, supportingText = { Text("17 символов, без I, O и Q") }, singleLine = true, enabled = !readOnly && !saving)
                    Text("Категория транспортного средства", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    categories.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { category = item }, enabled = !readOnly && !saving) {
                                Text(if (category == item) "● $item" else item, color = if (category == item) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text("Привод и объём топливного бака", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("2WD" to "2WD · 51 л", "4WD" to "4WD · 57 л").forEach { (layout, label) ->
                            val selected = driveLayout == layout
                            if (selected) {
                                Button(onClick = { driveLayout = layout }, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                                    Text(label, fontSize = 11.sp)
                                }
                            } else {
                                OutlinedButton(onClick = { driveLayout = layout }, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                                    Text(label, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    Text("Выбор сохраняется в NovaDrive и используется для пересчёта топлива из процентов в литры. Он не меняет конфигурацию CAN или привод автомобиля.", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!error.isNullOrBlank()) Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    if (!saveMessage.isNullOrBlank()) Text(saveMessage, color = if (saveMessage.contains("обновлён", ignoreCase = true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    Button(
                        onClick = {
                            val normalizedVin = vin.trim().uppercase()
                            when {
                                !hasSelectedDevice -> error = "Сначала подключи устройство StarLine."
                                normalizedVin.isNotEmpty() && (normalizedVin.length != 17 || normalizedVin.any { !it.isLetterOrDigit() || it in "IOQ" }) -> error = "VIN должен содержать 17 символов и не включать I, O или Q."
                                else -> onSave(LocalVehicleProfile(vehicleName.trim(), plate.trim().uppercase(), normalizedVin, category, driveLayout))
                            }
                        },
                        enabled = hasSelectedDevice && !saving && !readOnly,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                    ) {
                        if (saving) {
                            androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (saving) "Сохраняем в StarLine…" else "Сохранить профиль")
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Важно", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Название, VIN, госномер и категория сохраняются через профиль StarLine (/info). Привод 2WD/4WD хранится локально в NovaDrive только для оценки объёма топлива: 51 л для 2WD и 57 л для 4WD.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun GeofencesScreen(
    geofences: List<VehicleGeofence>,
    currentLatitude: Double?,
    currentLongitude: Double?,
    currentPositionAt: Long?,
    onBack: () -> Unit,
    onAdd: (VehicleGeofence) -> Unit,
    onDelete: (String) -> Unit
) {
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var radius by rememberSaveable { mutableStateOf("250") }
    var notifyEntry by rememberSaveable { mutableStateOf(true) }
    var notifyExit by rememberSaveable { mutableStateOf(true) }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }
    val hasLocation = currentLatitude != null && currentLongitude != null

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Геозоны", "До трёх зон вокруг сохранённых точек", onBack) }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Place, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Текущая позиция StarLine", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Text(if (hasLocation) "${"%.5f".format(currentLatitude)}, ${"%.5f".format(currentLongitude)}" else "Координаты пока не получены", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(currentPositionAt?.let { "GPS: ${formatTimestamp(it)}" } ?: "Обнови GPS автомобиля перед созданием геозоны.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Button(
                onClick = { name = ""; radius = "250"; notifyEntry = true; notifyExit = true; validation = null; editorOpen = true },
                enabled = geofences.size < 3 && hasLocation,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.Place, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (geofences.size >= 3) "Достигнут лимит 3 геозоны" else "Создать геозону по текущей позиции")
            }
        }
        if (geofences.isEmpty()) item { ToolsEmptyState("Геозоны не созданы", "Создай зону вокруг текущего местоположения автомобиля. NovaDrive определит вход и выход при получении новых GPS-данных.") }
        items(geofences, key = { it.id }) { zone ->
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(zone.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Радиус ${zone.radiusMeters} м", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(zone.id) }) { Icon(Icons.Outlined.DeleteOutline, "Удалить геозону", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Text("Центр: ${"%.5f".format(zone.latitude)}, ${"%.5f".format(zone.longitude)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Вход: ${if (zone.notifyOnEntry) "уведомлять" else "выкл."} · Выход: ${if (zone.notifyOnExit) "уведомлять" else "выкл."}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Статус: ${when (zone.lastInside) { true -> "автомобиль внутри"; false -> "автомобиль вне зоны"; null -> "ожидание следующего GPS-обновления" }}", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item { Text("Это локальные геозоны NovaDrive, не синхронизированные с облаком StarLine. Проверка выполняется при новых GPS-снимках и периодической фоновой задаче WorkManager примерно раз в 30 минут при доступной сети. Android может отложить такую задачу; мгновенное отслеживание в реальном времени не гарантируется.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }

    if (editorOpen) {
        AlertDialog(
            onDismissRequest = { editorOpen = false },
            title = { Text("Новая геозона") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it; validation = null }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(value = radius, onValueChange = { radius = it; validation = null }, label = { Text("Радиус, м (50–5000)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Уведомлять при входе", modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Switch(checked = notifyEntry, onCheckedChange = { notifyEntry = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Уведомлять при выходе", modifier = Modifier.weight(1f), fontSize = 12.sp)
                        Switch(checked = notifyExit, onCheckedChange = { notifyExit = it })
                    }
                    validation?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val metres = radius.toIntOrNull()
                    when {
                        name.isBlank() -> validation = "Укажи название геозоны."
                        metres == null || metres !in 50..5000 -> validation = "Радиус должен быть от 50 до 5000 метров."
                        currentLatitude == null || currentLongitude == null -> validation = "Нет текущих координат StarLine."
                        else -> {
                            onAdd(VehicleGeofence(name = name.trim(), latitude = currentLatitude, longitude = currentLongitude, radiusMeters = metres, notifyOnEntry = notifyEntry, notifyOnExit = notifyExit))
                            editorOpen = false
                        }
                    }
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { editorOpen = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun NotificationSettingsScreen(
    enabled: Map<LocalNotificationCategory, Boolean>,
    onBack: () -> Unit,
    onToggle: (LocalNotificationCategory, Boolean) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ToolsHeader("Уведомления", "Локальные уведомления NovaDrive", onBack) }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("НАСТРОЙКИ УВЕДОМЛЕНИЙ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Выбери категории событий, которые NovaDrive будет показывать как локальные уведомления при получении новых данных.", fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(LocalNotificationCategory.entries.toList(), key = { it.key }) { category ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(category.title, modifier = Modifier.weight(1f), fontSize = 12.sp)
                Switch(checked = enabled[category] ?: true, onCheckedChange = { checked ->
                    onToggle(category, checked)
                    if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        (context as? Activity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7401)
                    }
                })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
        item { Text("Эти переключатели не меняют подписки push-уведомлений на сервере StarLine. В NovaDrive они фильтруют только локальные уведомления от напоминаний и геозон. Системное разрешение уведомлений Android также должно быть включено.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun ToolsHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Назад") }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToolsEmptyState(title: String, description: String) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(description, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun ReminderMetric.shortTitle(): String = when (this) {
    ReminderMetric.DATE -> "По дате"
    ReminderMetric.MILEAGE -> "По пробегу"
    ReminderMetric.MOTOR_HOURS -> "По моточасам"
}

private fun ReminderMetric.titleForUi(): String = when (this) {
    ReminderMetric.DATE -> "Дата"
    ReminderMetric.MILEAGE -> "Пробег"
    ReminderMetric.MOTOR_HOURS -> "Моточасы"
}

private fun ReminderMetric.inputLabel(): String = when (this) {
    ReminderMetric.DATE -> "Дата (ГГГГ-ММ-ДД)"
    ReminderMetric.MILEAGE -> "Порог пробега, км"
    ReminderMetric.MOTOR_HOURS -> "Порог моточасов"
}

private fun ReminderMetric.placeholder(): String = when (this) {
    ReminderMetric.DATE -> "2027-01-15"
    ReminderMetric.MILEAGE -> "85000"
    ReminderMetric.MOTOR_HOURS -> "1200"
}

private fun VehicleReminder.targetLabel(): String = when (metric) {
    ReminderMetric.DATE -> target
    ReminderMetric.MILEAGE -> "$target км"
    ReminderMetric.MOTOR_HOURS -> "$target ч"
}

private fun formatTimestamp(epochSeconds: Long): String = runCatching {
    java.time.Instant.ofEpochSecond(epochSeconds).atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
}.getOrDefault("дата GPS неизвестна")

@Composable
fun VehicleDiagnosticsScreen(
    deviceName: String?,
    state: com.novadrive.data.source.starline.StarLineState?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Диагностика", deviceName ?: "Сведения от StarLine A97", onBack) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Последнее состояние и датчики", modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onRefresh, enabled = !refreshing) { Text(if (refreshing) "Обновление…" else "Обновить") }
            }
        }
        item {
            ToolsDataCard("СВЯЗЬ И ТЕЛЕМАТИКА", listOf(
                "Связь с блоком" to when (state?.isOnline) { true -> "На связи"; false -> "Нет связи"; null -> "Неизвестно" },
                "Сигнал GSM" to state?.gsmSignalLevel?.let { "$it" },
                "Сигнал GPS" to state?.gpsSignalLevel?.let { "$it" },
                "Спутники" to state?.gpsSatellites?.toString(),
                "Последняя активность" to state?.activityAtEpochSeconds?.let(::formatTimestamp),
                "Обновление GPS" to state?.positionUpdatedAtEpochSeconds?.let(::formatTimestamp)
            ))
        }
        item {
            ToolsDataCard("ДВИГАТЕЛЬ И ПИТАНИЕ", listOf(
                "Двигатель" to when (state?.engineRunning) { true -> "Работает"; false -> "Остановлен"; null -> null },
                "Зажигание" to when (state?.ignitionOn) { true -> "Включено"; false -> "Выключено"; null -> null },
                "Обороты" to state?.engineRpm?.let { "$it об/мин" },
                "Температура двигателя" to state?.engineTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Температура салона" to state?.cabinTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Напряжение АКБ" to state?.batteryVoltage?.let { "${"%.2f".format(it)} В" },
                "Моточасы" to state?.motorHours?.let { "${"%.1f".format(it)} ч" },
                "Пробег" to state?.mileageKm?.let { "${it.toLong()} км" }
            ))
        }
        item {
            ToolsDataCard("ОХРАНА И КУЗОВ", listOf(
                "Охрана" to when (state?.isArmed) { true -> "Включена"; false -> "Выключена"; null -> null },
                "Тревога" to when (state?.alarmTriggered) { true -> "Есть сигнал тревоги"; false -> "Нет активного флага"; null -> null },
                "Движение" to state?.let {
                    when (StarLinePositionFreshness.currentMovement(it, Instant.now().epochSecond)) {
                        true -> "Движется"
                        false -> "Стоит"
                        null -> "Нет свежего GPS-статуса"
                    }
                },
                "Скорость GPS" to state?.positionSpeedRaw?.let { "${it.toInt()} км/ч" },
                "Двери" to when (state?.anyDoorOpen) { true -> "Открыты"; false -> "Закрыты"; null -> null },
                "Капот" to when (state?.hoodOpen) { true -> "Открыт"; false -> "Закрыт"; null -> null },
                "Багажник" to when (state?.trunkOpen) { true -> "Открыт"; false -> "Закрыт"; null -> null },
                "Антиограбление" to when (state?.hijackMode) { true -> "Включено"; false -> "Выключено"; null -> null },
                "Режим Valet" to when (state?.valetMode) { true -> "Включён"; false -> "Выключен"; null -> null },
                "Свободные руки" to when (state?.handsFreeMode) { true -> "Включены"; false -> "Выключены"; null -> null }
            ))
        }
        item {
            ToolsDataCard("ФЛАГИ ДАТЧИКОВ", listOf(
                "Удар · высокий уровень" to state?.alarmFlags?.shockHigh?.toUiState(),
                "Удар · низкий уровень" to state?.alarmFlags?.shockLow?.toUiState(),
                "Наклон" to state?.alarmFlags?.tilt?.toUiState(),
                "Дверь" to state?.alarmFlags?.door?.toUiState(),
                "Капот" to state?.alarmFlags?.hood?.toUiState(),
                "Багажник" to state?.alarmFlags?.trunk?.toUiState(),
                "Ручной тормоз" to state?.alarmFlags?.hbrakeFlag?.toUiState(),
                "Стояночный тормоз" to state?.alarmFlags?.pbrakeFlag?.toUiState()
            ))
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("КОДЫ НЕИСПРАВНОСТЕЙ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("В текущем подключённом наборе данных StarLine не получен список диагностических DTC-кодов ЭБУ. Поэтому NovaDrive не утверждает, что ошибок нет: здесь показаны только реальные поля телеметрии и датчиков, пришедшие от A97.", fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun DeviceSettingsOverviewScreen(
    deviceSettings: com.novadrive.data.source.starline.StarLineDeviceSettings?,
    state: com.novadrive.data.source.starline.StarLineState?,
    controlKeys: Set<String>,
    comfortOptions: List<String>,
    loading: Boolean,
    saving: Boolean,
    readOnly: Boolean = false,
    error: String?,
    onRefresh: () -> Unit,
    onSaveRemoteStart: (StarLineRemoteStartSettings) -> Unit,
    onSaveSensors: (StarLineSensorSettings) -> Unit,
    onOpenSim: () -> Unit,
    onBack: () -> Unit
) {
    // Hierarchy mirrors the visible StarLine 2 device-settings menu. Availability
    // is based on values/capabilities actually returned for the selected A97.
    val officialMenuGroups: List<Pair<String, List<String>>> = listOf(
        "Основные параметры" to listOf(
            "Управление световыми сигналами и сиреной", "Управление центральным замком",
            "Управление функциями комфорта по CAN", "Свободные руки", "Метка",
            "Антиограбление при пропадании метки или брелока", "Режимы работы", "Настройки АКБ",
            "Управление видеорегистратором"
        ),
        "Запуск двигателя" to listOf(
            "Общие параметры запуска", "Турботаймер", "Умный климат", "Предпусковой подогреватель"
        ),
        "Режимы автозапуска" to listOf(
            "Запуск по температуре двигателя", "Запуск по температуре салона",
            "Периодический запуск двигателя", "Запуск по напряжению аккумулятора",
            "Запуск двигателя по будильнику", "Запуск предпускового подогревателя по будильнику"
        ),
        "Настройка экстренного выключения режима охраны" to emptyList(),
        "Телематика" to listOf(
            "Настройки сети", "Настройки SIM1", "Настройки SIM2", "Телефоны",
            "Настройки мониторинга", "Настройки управления", "Настройки оповещения",
            "Дополнительные оповещения через SMS", "Страховая телематика",
            "Режим периодического выхода на связь (Маяк)"
        ),
        "Настройка датчиков" to listOf(
            "Основные настройки датчиков", "Отключение датчиков на время автозапуска",
            "Отключение датчиков на время работы предпускового подогревателя",
            "Дополнительные настройки датчиков"
        ),
        "Настройка герконов" to listOf("Настройки герконовых датчиков")
    )
    var settingsSearchQuery by rememberSaveable(deviceSettings?.fetchedAtEpochSeconds) { mutableStateOf("") }
    var expandedSettingsGroup by rememberSaveable { mutableStateOf("Основные параметры") }
    val normalizedSearch = settingsSearchQuery.trim().lowercase()
    val visibleOfficialMenuGroups = officialMenuGroups.mapNotNull { (title, entries) ->
        val titleMatches = normalizedSearch.isNotEmpty() && title.lowercase().contains(normalizedSearch)
        val filtered = entries.filter { entry ->
            normalizedSearch.isEmpty() || titleMatches || entry.lowercase().contains(normalizedSearch)
        }
        if (filtered.isEmpty() && normalizedSearch.isNotEmpty() && !titleMatches) null else title to filtered
    }

    val sectionAliasesByGroup = mapOf(
        "Основные параметры" to setOf("основные параметры", "general", "comfort", "battery", "hands_free", "video"),
        "Запуск двигателя" to setOf("remote_start", "запуск двигателя", "автозапуск", "webasto", "предпусковой подогреватель"),
        "Режимы автозапуска" to setOf("remote_start", "автозапуск", "режимы автозапуска"),
        "Телематика" to setOf("monitoring", "network", "sim", "телематика и мониторинг", "сеть", "sim и связь"),
        "Настройка экстренного выключения режима охраны" to setOf("anti_hijack", "hijack", "emergency_disarm"),
        "Настройка датчиков" to setOf("shock_sens", "sensors", "датчики удара", "датчики"),
        "Настройка герконов" to setOf("reed", "герконы", "reed_list")
    )

    fun settingsForGroup(title: String) = deviceSettings?.values.orEmpty().filter { setting ->
        val section = setting.section.trim().lowercase()
        sectionAliasesByGroup[title].orEmpty().any { alias -> section == alias || section.contains(alias) || alias.contains(section) }
    }.filter { setting ->
        normalizedSearch.isEmpty() || setting.section.lowercase().contains(normalizedSearch) ||
            setting.key.lowercase().contains(normalizedSearch) || setting.value.lowercase().contains(normalizedSearch)
    }

    fun hasRawSetting(vararg aliases: String): Boolean {
        val terms = aliases.map { it.lowercase() }
        return deviceSettings?.values.orEmpty().any { value ->
            val searchable = "${value.section} ${value.key}".lowercase()
            terms.any { term -> searchable.contains(term) }
        }
    }

    fun entryStatus(groupTitle: String, entry: String): String = when {
        entry.contains("комфорт", true) || entry.contains("климат", true) -> if (comfortOptions.isNotEmpty()) "Опции доступны" else "Нет списка CAN-опций"
        entry.contains("свободные руки", true) -> if (state?.handsFreeMode != null || hasRawSetting("hands_free")) "Состояние получено" else "Нет данных"
        entry.contains("метка", true) -> if (hasRawSetting("tag", "mark", "immobilizer")) "Поля получены" else "Нет данных API"
        entry.contains("антиограбление", true) -> if (state?.hijackMode != null || hasRawSetting("anti_hijack", "hijack")) "Состояние получено" else "Нет данных"
        entry.contains("акб", true) || entry.contains("аккумулятора", true) -> if (state?.batteryVoltage != null || hasRawSetting("battery")) "Данные получены" else "Нет данных"
        entry.contains("видеорегистратор", true) -> if (state?.dvrActive != null || hasRawSetting("dvr", "video")) "Состояние получено" else "Нет данных"
        entry.contains("общие параметры запуска", true) -> if (deviceSettings?.remoteStartSettings != null) "Редактор доступен" else "Нет параметров API"
        entry.contains("температуре двигателя", true) -> if (deviceSettings?.remoteStartSettings?.tempStart != null) "Редактор доступен" else "Нет параметра API"
        entry.contains("периодический", true) -> if (deviceSettings?.remoteStartSettings?.periodStart != null) "Редактор доступен" else "Нет параметра API"
        entry.contains("напряжению", true) -> if (deviceSettings?.remoteStartSettings?.batteryStart != null) "Редактор доступен" else "Нет параметра API"
        entry.contains("температуре салона", true) -> if (hasRawSetting("cabin_temp", "salon_temp", "interior_temp")) "Параметр получен" else "Не передано API"
        entry.contains("будильнику", true) -> if (hasRawSetting("clock_start", "alarm_start", "timer_start")) "Параметр получен" else "Не передано API"
        entry.contains("предпусковой подогреватель", true) -> if (deviceSettings?.webastoSettings?.isNotEmpty() == true || state?.webastoActive != null) "Данные получены" else "Нет данных"
        entry.contains("настройки управления", true) -> if (hasRawSetting("control", "management")) "Поля получены" else "Нет данных API"
        entry.contains("sms", true) -> if (hasRawSetting("sms")) "Поля получены" else "Нет данных API"
        entry.contains("страховая", true) -> if (hasRawSetting("insurance", "insurance_telematics")) "Поля получены" else "Нет данных API"
        entry.contains("маяк", true) -> if (hasRawSetting("beacon", "mayak", "periodic")) "Поля получены" else "Нет данных API"
        entry.contains("отключение датчиков", true) -> if (hasRawSetting("sensor", "bypass", "ignore")) "Параметр получен" else "Не передано API"
        entry.contains("дополнительные настройки датчиков", true) -> if (hasRawSetting("add_sens", "extra_sensor", "sensor_extra")) "Параметры получены" else "Не передано API"
        entry.contains("турботаймер", true) -> if (deviceSettings?.webastoSettings?.keys?.any { it.contains("turbo", true) } == true || hasRawSetting("turbo_timer", "turbotimer")) "Параметр получен" else "Нет данных API"
        entry.contains("геркон", true) -> if (state?.reedSensorCount != null && state.reedSensorCount > 0) "${state.reedSensorCount} датч." else "Нет данных"
        entry.contains("датчик", true) -> if (deviceSettings?.sensorSettings != null) "Редактор доступен" else if (state?.alarmFlags != null) "Только состояния" else "Нет данных"
        entry.contains("sim1", true) -> if (deviceSettings?.vehicleInfo?.simSlots?.any { it.slot == 1 } == true) "Данные SIM1" else "SIM1 не передана"
        entry.contains("sim2", true) -> if (deviceSettings?.vehicleInfo?.simSlots?.any { it.slot == 2 } == true) "Данные SIM2" else "SIM2 не передана"
        entry.equals("Телефоны", true) -> if (deviceSettings?.vehicleInfo?.phoneNumber != null) "Основной номер получен" else "Нет списка номеров"
        entry.contains("сети", true) || entry.contains("мониторинг", true) -> if (hasRawSetting("network", "monitoring", "apn")) "Поля получены" else "Нет данных API"
        entry.contains("центральным замком", true) -> if (hasRawSetting("central_lock", "door_lock", "lock_mode")) "Поля получены" else "Нет данных API"
        entry.contains("световыми", true) || entry.contains("сиреной", true) -> if (hasRawSetting("light", "siren", "sound", "signal")) "Поля получены" else "Нет данных API"
        else -> if (settingsForGroup(groupTitle).isNotEmpty()) "Поля группы получены" else "Нет подтверждённых данных"
    }

    fun groupStatus(title: String): String = when (title) {
        "Основные параметры" -> if (state != null || settingsForGroup(title).isNotEmpty()) "Состояния доступны · часть настроек только для чтения" else "Нет данных от устройства"
        "Запуск двигателя" -> if (deviceSettings?.remoteStartSettings != null || deviceSettings?.webastoSettings?.isNotEmpty() == true) "Параметры запуска получены" else if (controlKeys.any { it in setOf("ign_start", "ign_stop") }) "Команды есть · настройки не получены" else "Нет подтверждённых данных"
        "Режимы автозапуска" -> if (deviceSettings?.remoteStartSettings != null) "Есть редактор подтверждённых полей" else "Ожидает данных API"
        "Настройка экстренного выключения режима охраны" -> "Нет подтверждённой схемы публичного API"
        "Телематика" -> if (settingsForGroup(title).isNotEmpty() || state?.gsmSignalLevel != null || state?.gpsSignalLevel != null) "Данные доступны · запись ограничена" else "Нет данных от устройства"
        "Настройка датчиков" -> if (deviceSettings?.sensorSettings != null) "Редактор чувствительности доступен" else if (state?.alarmFlags != null) "Только состояния датчиков" else "Нет данных от устройства"
        "Настройка герконов" -> if (state?.reedSensorCount != null && state.reedSensorCount > 0) "Получено: ${state.reedSensorCount}" else "Конфигурация не передана"
        else -> "Проверяются поля выбранного устройства"
    }

    fun groupEvidence(title: String): String = when (title) {
        "Основные параметры" -> if (state != null) "Состояния охраны, дверей, капота, багажника, АКБ и некоторых режимов доступны для чтения. Конфигурационные поля редактируются только при наличии отдельного проверенного writer." else "Параметры ещё не получены."
        "Запуск двигателя" -> if (controlKeys.any { it in setOf("ign_start", "ign_stop") }) "Команды дистанционного запуска/остановки обнаружены. Ни один статус зажигания не подменяет команды запуска." else "Команды запуска и остановки не объявлены в каталоге выбранного устройства."
        "Режимы автозапуска" -> if (deviceSettings?.remoteStartSettings != null) "Подтверждённые поля remote_start доступны в редакторе. Сохранение выполняется с проверкой допустимых диапазонов и повторным чтением." else "Режимы отображаются, но параметры для редактирования не получены от API."
        "Настройка экстренного выключения режима охраны" -> "В официальном приложении есть отдельная группа. В подключённом публичном контракте нет подтверждённой структуры полей и writer-метода, поэтому NovaDrive не отправляет произвольные значения."
        "Телематика" -> "Показываются только данные, полученные от StarLine. Для SIM/тарифов используется отдельный экран; сетевые, SMS и страховые параметры не изменяются без документированной схемы записи."
        "Настройка датчиков" -> if (deviceSettings?.sensorSettings != null) "Чувствительность ударных/наклонного датчиков можно сохранить через проверенный типизированный writer. Отключение датчиков на время автозапуска и подогревателя пока только отображается, если поля доступны." else "Данные датчиков не получены или не содержат редактируемых порогов."
        "Настройка герконов" -> if (state?.reedSensorCount != null && state.reedSensorCount > 0) "От сервера получено количество герконов: ${state.reedSensorCount}. Имена зон и параметры входов пока не представлены в типизированной модели." else "Количество и конфигурация герконов не переданы."
        else -> "Для неизвестных параметров не предусмотрена универсальная отправка JSON."
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Настройки автомобиля", "Группы параметров StarLine A97", onBack) }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Настройки доступны только для просмотра.") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (deviceSettings == null) "Сведения устройства не загружены" else "Данные от ${formatTimestamp(deviceSettings.fetchedAtEpochSeconds)}", modifier = Modifier.weight(1f), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onRefresh, enabled = !loading) { Text(if (loading) "Загрузка…" else "Обновить") }
            }
        }
        if (!error.isNullOrBlank()) item { Text(error, fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
        item {
            OutlinedTextField(
                value = settingsSearchQuery,
                onValueChange = { settingsSearchQuery = it.take(80) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Поиск по настройкам") },
                singleLine = true,
                trailingIcon = { if (settingsSearchQuery.isNotBlank()) TextButton(onClick = { settingsSearchQuery = "" }) { Text("Очистить") } }
            )
        }
        item {
            val editableCount = deviceSettings?.values.orEmpty().count {
                StarLineSettingsPresentation.present(it).editorState == "Есть типизированный редактор"
            }
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("СОСТОЯНИЕ НАСТРОЕК", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Получено разделов: ${deviceSettings?.availableSections?.size ?: 0} · полей: ${deviceSettings?.values?.size ?: 0}", fontSize = 11.sp)
                    Text("Есть отдельные проверенные редакторы: автозапуск, чувствительность датчиков и поддерживаемые CAN-опции ($editableCount полей в снимке API).", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Остальные значения показаны для просмотра. NovaDrive не отправляет универсальные изменения неизвестных полей.", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Text("НАСТРОЙКИ STARLINE 2", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
        items(visibleOfficialMenuGroups, key = { it.first }) { (title, entries) ->
            val expanded = expandedSettingsGroup == title
            val returnedValues = settingsForGroup(title)
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(title.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(groupStatus(title), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { expandedSettingsGroup = if (expanded) "" else title }) { Text(if (expanded) "Свернуть" else "Открыть", fontSize = 10.sp) }
                    }
                    entries.forEach { entry ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("• $entry", modifier = Modifier.weight(1f), fontSize = 11.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(entryStatus(title, entry), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (expanded) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text(groupEvidence(title), fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when (title) {
                            "Основные параметры" -> {
                                ToolsDataCard("СОСТОЯНИЕ АВТОМОБИЛЯ", listOf(
                                    "Охрана" to state?.isArmed?.let { if (it) "Включена" else "Выключена" },
                                    "Двери" to state?.anyDoorOpen?.let { if (it) "Есть открытые" else "Закрыты" },
                                    "Капот" to state?.hoodOpen?.let { if (it) "Открыт" else "Закрыт" },
                                    "Багажник" to state?.trunkOpen?.let { if (it) "Открыт" else "Закрыт" },
                                    "Свободные руки" to state?.handsFreeMode?.let { if (it) "Включены" else "Выключены" },
                                    "Антиограбление" to state?.hijackMode?.let { if (it) "Включено" else "Выключено" },
                                    "Сервисный режим" to state?.valetMode?.let { if (it) "Включён" else "Выключен" },
                                    "Видеорегистратор" to state?.dvrActive?.let { if (it) "Включён" else "Выключен" },
                                    "Напряжение АКБ" to state?.batteryVoltage?.let { "${String.format(java.util.Locale.US, "%.1f", it)} В" }
                                ))
                            }
                            "Запуск двигателя" -> {
                                Text("Автозапуск редактируется ниже только по полям, которые вернул выбранный блок. Параметры Webasto отображаются отдельно; запись доступна только после подтверждения формата конкретных полей.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val webastoFields = returnedValues.filter { it.section.contains("webasto", true) || it.section.contains("подогрев", true) }
                                if (webastoFields.isNotEmpty()) {
                                    ToolsDataCard("ПРЕДПУСКОВОЙ ПОДОГРЕВАТЕЛЬ · ДАННЫЕ API", webastoFields.take(20).map {
                                        StarLineSettingsPresentation.present(it).title to StarLineSettingsPresentation.present(it).value
                                    })
                                    Text("Webasto: значения получены, но для A97 не подтверждён полный типизированный контракт изменения этих полей. Они доступны только для просмотра.", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Text("Параметры Webasto не получены от API.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            "Режимы автозапуска" -> Text("Редактор типизированных параметров расположен ниже. Меняются только поля, которые A97 фактически вернул.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            "Телематика" -> {
                                ToolsDataCard("ТЕЛЕМАТИКА", listOf(
                                    "GSM" to state?.gsmSignalLevel?.toString(), "GPS" to state?.gpsSignalLevel?.toString(),
                                    "Спутники" to state?.gpsSatellites?.toString(), "SIM/номер" to deviceSettings?.simPhoneNumber
                                ))
                                val monitoringFields = returnedValues.filter { it.section.contains("телемат", true) || it.section.contains("monitor", true) }
                                if (monitoringFields.isNotEmpty()) {
                                    ToolsDataCard("НАСТРОЙКИ МОНИТОРИНГА · ТОЛЬКО ЧТЕНИЕ", monitoringFields.take(20).map {
                                        StarLineSettingsPresentation.present(it).title to StarLineSettingsPresentation.present(it).value
                                    })
                                } else if (deviceSettings?.monitoringSettings?.isNotEmpty() == true) {
                                    ToolsDataCard("НАСТРОЙКИ МОНИТОРИНГА · ТОЛЬКО ЧТЕНИЕ", deviceSettings.monitoringSettings.entries.take(20).map {
                                        StarLineSettingsPresentation.humanize(it.key) to it.value
                                    })
                                }
                                Text("Сетевые, SIM, SMS и страховые параметры не изменяются без точной схемы полей и подтверждённого writer для этой модели.", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedButton(onClick = onOpenSim, modifier = Modifier.fillMaxWidth()) { Text("Открыть SIM-карты и тарифы") }
                            }
                            "Настройка экстренного выключения режима охраны" -> Text("Параметры этой группы не доступны в подтверждённом публичном API-контракте NovaDrive. Их нельзя безопасно редактировать здесь.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            "Настройка датчиков" -> {
                                Text("Редактор ниже позволяет менять только три параметра чувствительности, которые поддерживаются типизированным запросом. Остальные параметры датчиков не изменяются без подтверждённой схемы.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                deviceSettings?.sensorSettings?.let { sensors ->
                                    ToolsDataCard("ТЕКУЩАЯ ЧУВСТВИТЕЛЬНОСТЬ", listOf(
                                        "Предупредительный удар" to sensors.shockLight?.toString(),
                                        "Тревожный удар" to sensors.shockHeavy?.toString(),
                                        "Наклон" to sensors.tiltSensitivity?.toString()
                                    ))
                                }
                            }
                            "Настройка герконов" -> ToolsDataCard("ГЕРКОНЫ", listOf("Количество" to state?.reedSensorCount?.takeIf { it > 0 }?.toString()))
                        }
                        if (returnedValues.isNotEmpty()) {
                            Text("ПОЛЯ, ПЕРЕДАННЫЕ STARLINE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            returnedValues.take(60).forEach { setting ->
                                val presentation = StarLineSettingsPresentation.present(setting)
                                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        Text(presentation.title, modifier = Modifier.weight(1f), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(8.dp))
                                        Text(presentation.value, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                    Text("${presentation.valueKind} · ${presentation.editorState}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            Text("StarLine API не вернул параметры этой группы. Значения по умолчанию не подставляются.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { Text("РЕДАКТОРЫ ПОДТВЕРЖДЁННЫХ НАСТРОЕК", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
        item {
            StarLineDeviceSettingsEditor(
                remoteStart = deviceSettings?.remoteStartSettings,
                sensors = deviceSettings?.sensorSettings,
                saving = saving || readOnly,
                readOnly = readOnly,
                onSaveRemoteStart = onSaveRemoteStart,
                onSaveSensors = onSaveSensors
            )
        }
        val settingGroups = deviceSettings?.values.orEmpty().groupBy { it.section }.filterNot { (section, _) ->
            val normalizedSection = section.trim().lowercase()
            sectionAliasesByGroup.values.flatten().any { alias -> normalizedSection == alias || normalizedSection.contains(alias) || alias.contains(normalizedSection) }
        }.mapNotNull { (section, values) ->
            val filtered = values.filter { setting ->
                normalizedSearch.isEmpty() || section.lowercase().contains(normalizedSearch) ||
                    setting.key.lowercase().contains(normalizedSearch) || setting.value.lowercase().contains(normalizedSearch)
            }
            if (filtered.isEmpty() && normalizedSearch.isNotEmpty()) null else section to filtered
        }
        if (settingGroups.isNotEmpty()) {
            item { Text("ПАРАМЕТРЫ, ПЕРЕДАННЫЕ STARLINE API", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            items(settingGroups, key = { it.first }) { (section, values) ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(section.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        values.forEach { setting ->
                            val presentation = StarLineSettingsPresentation.present(setting)
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                    Text(presentation.title, modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(10.dp))
                                    Text(presentation.value, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Text("${presentation.valueKind} · ${presentation.editorState}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if (normalizedSearch.isNotEmpty() && visibleOfficialMenuGroups.isEmpty() && settingGroups.isEmpty()) {
            item { Text("По запросу ничего не найдено среди групп и значений, полученных от StarLine.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item { Text("NovaDrive показывает подтверждённые значения и весь перечень основных разделов официального StarLine 2. Серверные изменения настроек будут включаться только по проверенному публичному контракту и при наличии соответствующего alias у выбранного A97. Неподдерживаемые параметры не отправляются наугад.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun SmartComfortOverviewScreen(
    state: com.novadrive.data.source.starline.StarLineState?,
    comfortOptions: List<StarLineSmartComfortOption>,
    onBack: () -> Unit,
    onSave: (List<StarLineSmartComfortOption>) -> Unit,
    loading: Boolean,
    saving: Boolean,
    readOnly: Boolean = false,
    webastoAvailable: Boolean = false,
    onWebastoCommand: (com.novadrive.data.source.starline.StarLineCommand) -> Unit = {},
    error: String?
) {
    var draft by remember(comfortOptions) { mutableStateOf(comfortOptions) }
    var confirmSave by remember { mutableStateOf(false) }
    val changed = comfortOptions.isNotEmpty() && draft != comfortOptions
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Умный комфорт", "Подогревы, вентиляция и климат автомобиля", onBack) }
        if (changed) {
            item {
                Button(onClick = { confirmSave = true }, enabled = !loading && !saving && !readOnly, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                    Text(if (saving) "Сохраняем настройки…" else "Применить изменения")
                }
            }
        }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Опции комфорта доступны только для просмотра.") }
        item {
            ToolsDataCard("ТЕКУЩИЕ ПАРАМЕТРЫ", listOf(
                "Температура салона" to state?.cabinTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Температура двигателя" to state?.engineTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Режим умного комфорта" to state?.smartComfortActive?.let { if (it) "Активен" else "Не активен" },
                "Предпусковой подогреватель" to state?.webastoActive?.let { if (it) "Включён" else "Выключен" }
            ))
        }
        if (webastoAvailable) {
            item {
                Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Предпусковой подогреватель (Webasto)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Это отдельный отопитель для предварительного прогрева автомобиля. Он не является подогревом сидений, руля или стёкол.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(when (state?.webastoActive) { true -> "Сейчас включён"; false -> "Сейчас выключен"; null -> "Состояние не получено" }, modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            when (state?.webastoActive) {
                                true -> OutlinedButton(onClick = { onWebastoCommand(com.novadrive.data.source.starline.StarLineCommand.WEBASTO_DISABLE) }, enabled = !saving && !readOnly, shape = RoundedCornerShape(12.dp)) { Text("Выключить") }
                                false -> Button(onClick = { onWebastoCommand(com.novadrive.data.source.starline.StarLineCommand.WEBASTO_ENABLE) }, enabled = !saving && !readOnly && state.isMoving == false && state.isOnline != false, shape = RoundedCornerShape(12.dp)) { Text("Включить") }
                                null -> Text("Нет данных", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Опции устройства (${comfortOptions.size} шт.)", modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (loading) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
            }
        }
        if (!error.isNullOrBlank()) item { Text(error, fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
        if (comfortOptions.isEmpty()) {
            item { ToolsEmptyState("Нет списка опций", "StarLine API не вернул supported_comfort_options для выбранного устройства. Управление не отображается, пока нет списка и идентификаторов опций.") }
        } else {
            items(draft, key = { it.id }) { option ->
                val original = comfortOptions.firstOrNull { it.id == option.id }
                Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(option.name ?: option.id, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(option.group ?: "Функция автомобиля", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = option.enabled,
                                onCheckedChange = { enabled -> draft = draft.map { if (it.id == option.id) it.copy(enabled = enabled) else it } },
                                enabled = !saving && !readOnly
                            )
                        }
                        option.modifier?.let { modifier ->
                            if (modifier.min != null && modifier.max != null && modifier.max > modifier.min &&
                                (modifier.type.isNullOrBlank() || modifier.type in setOf("int", "integer", "number", "range", "slider"))) {
                                val minValue = modifier.min
                                val maxValue = modifier.max
                                val value = (modifier.value ?: minValue).coerceIn(minValue, maxValue)
                                val step = (modifier.step ?: 1).coerceAtLeast(1)
                                Text("Значение: $value · диапазон $minValue–$maxValue · шаг $step", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = value.toFloat(),
                                    onValueChange = { next ->
                                        val snapped = (minValue + ((next.toInt() - minValue) / step) * step).coerceIn(minValue, maxValue)
                                        draft = draft.map { current ->
                                            if (current.id == option.id) current.copy(modifier = current.modifier?.copy(value = snapped)) else current
                                        }
                                    },
                                    valueRange = minValue.toFloat()..maxValue.toFloat(),
                                    steps = (((maxValue - minValue) / step) - 1).coerceAtLeast(0),
                                    enabled = !saving && !readOnly
                                )
                            } else if (modifier.value != null || modifier.type != null) {
                                Text("Дополнительный параметр: ${modifier.value ?: "—"} · тип ${modifier.type ?: "не указан"}. Изменение отключено: формат не подтверждён.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (original == null) Text("Параметр не был в исходном каталоге. Сохранение отключено.", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            item {
                Button(onClick = { confirmSave = true }, enabled = changed && !loading && !saving && !readOnly, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                    Text(if (saving) "Сохраняем…" else "Сохранить настройки комфорта")
                }
            }
        }
    }
    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("Изменить настройки комфорта?") },
            text = { Text("NovaDrive отправит настройки выбранных CAN-опций в StarLine и проверит ответ повторным чтением.") },
            confirmButton = { Button(onClick = { confirmSave = false; onSave(draft) }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { confirmSave = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun StarLineDeviceSettingsEditor(
    remoteStart: StarLineRemoteStartSettings?,
    sensors: StarLineSensorSettings?,
    saving: Boolean,
    readOnly: Boolean,
    onSaveRemoteStart: (StarLineRemoteStartSettings) -> Unit,
    onSaveSensors: (StarLineSensorSettings) -> Unit
) {
    var enabled by remember(remoteStart) { mutableStateOf(remoteStart?.enabled) }
    var warmUp by remember(remoteStart) { mutableStateOf(remoteStart?.warmUp?.toString().orEmpty()) }
    var period by remember(remoteStart) { mutableStateOf(remoteStart?.periodStart?.toString().orEmpty()) }
    var temperature by remember(remoteStart) { mutableStateOf(remoteStart?.tempStart?.toString().orEmpty()) }
    var battery by remember(remoteStart) { mutableStateOf(remoteStart?.batteryStart?.toString().orEmpty()) }
    var timers by remember(remoteStart) { mutableStateOf(remoteStart?.timers.orEmpty()) }
    var timersSpecified by remember(remoteStart) { mutableStateOf(remoteStart?.timersSpecified == true) }
    var sensorDraft by remember(sensors) { mutableStateOf(sensors) }
    var confirmRemoteStart by remember { mutableStateOf(false) }
    var confirmSensors by remember { mutableStateOf(false) }
    var validation by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("АВТОЗАПУСК И ПОДОГРЕВ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                if (remoteStart == null) {
                    Text("Настройки удалённого запуска не получены. Обнови сведения устройства.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Автоматические режимы разрешены", fontSize = 12.sp)
                            Text("Параметр enabled из settings v4", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = enabled == true, onCheckedChange = { enabled = it }, enabled = !saving && !readOnly && remoteStart.enabled != null)
                    }
                    OutlinedTextField(warmUp, { warmUp = it.filter(Char::isDigit).take(1); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Время работы двигателя: 1=10 мин, 2=20, 3=30, 4=без ограничения") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly && remoteStart.warmUp != null)
                    OutlinedTextField(period, { period = it.filter(Char::isDigit).take(2); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Периодический запуск, часы: 0 или 2–24") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly && remoteStart.periodStart != null)
                    OutlinedTextField(temperature, { temperature = it.filter { ch -> ch.isDigit() || ch == '-' }.take(4); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Порог температуры двигателя, °C: 0 или −27…−3") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly && remoteStart.tempStart != null)
                    OutlinedTextField(battery, { battery = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Порог АКБ, В: 0 или ${remoteStart.batteryStartMin ?: 11.7}–${remoteStart.batteryStartMax ?: 12.3}") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, enabled = !saving && !readOnly && remoteStart.batteryStart != null)
                    if (timersSpecified) {
                        Text("РАСПИСАНИЕ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        timers.forEachIndexed { index, timer ->
                            var active by remember(timer, index) { mutableStateOf(timer.active) }
                            var hour by remember(timer, index) { mutableStateOf(timer.hour?.toString().orEmpty()) }
                            var minute by remember(timer, index) { mutableStateOf(timer.minute?.toString().orEmpty()) }
                            var weekdays by remember(timer, index) { mutableStateOf(timer.weekdays.joinToString(",")) }
                            Text("Таймер ${index + 1}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Активен", modifier = Modifier.weight(1f), fontSize = 11.sp)
                                Switch(checked = active, onCheckedChange = { next ->
                                    active = next
                                    timers = timers.toMutableList().also { it[index] = it[index].copy(active = next) }
                                }, enabled = !saving && !readOnly)
                                TextButton(onClick = {
                                    timers = timers.filterIndexed { timerIndex, _ -> timerIndex != index }
                                    timersSpecified = true
                                }, enabled = !saving && !readOnly) { Text("Удалить") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(hour, { value ->
                                    hour = value.filter(Char::isDigit).take(2)
                                    val parsed = hour.toIntOrNull()?.takeIf { it in 0..23 }
                                    timers = timers.toMutableList().also { it[index] = it[index].copy(hour = parsed) }
                                }, modifier = Modifier.weight(1f), label = { Text("Часы") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly)
                                OutlinedTextField(minute, { value ->
                                    minute = value.filter(Char::isDigit).take(2)
                                    val parsed = minute.toIntOrNull()?.takeIf { it in 0..59 }
                                    timers = timers.toMutableList().also { it[index] = it[index].copy(minute = parsed) }
                                }, modifier = Modifier.weight(1f), label = { Text("Минуты") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly)
                            }
                            OutlinedTextField(weekdays, { value ->
                                weekdays = value.filter { it.isDigit() || it == ',' }.take(20)
                                val days = weekdays.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.distinct()
                                timers = timers.toMutableList().also { it[index] = it[index].copy(weekdays = days) }
                            }, modifier = Modifier.fillMaxWidth(), label = { Text("Дни недели: 1–7 через запятую") }, singleLine = true, enabled = !saving && !readOnly)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                        TextButton(
                            onClick = {
                                timers = timers + StarLineRemoteStartTimer(active = false, hour = null, minute = null, weekdays = emptyList())
                                timersSpecified = true
                            },
                            enabled = !saving && !readOnly,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Добавить таймер") }
                        if (timers.isEmpty()) Text("Все таймеры удалены. При сохранении будет отправлен пустой список — расписание будет очищено.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("Расписание не изменяется: сервер не передал массив timers, поэтому NovaDrive не может безопасно добавлять или очищать таймеры.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    remoteStart.exists?.let { Text("Поддержка автозапуска по данным блока: ${if (it) "есть" else "нет"}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    remoteStart.clockStart?.let { Text("clock_start (код StarLine, только чтение): $it", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    remoteStart.nextStart?.let { Text("next_start (значение API, только чтение): $it", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (!validation.isNullOrBlank()) Text(validation.orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 10.sp)
                    val draftWarmUp = warmUp.toIntOrNull() ?: remoteStart.warmUp
                    val draftPeriod = period.toIntOrNull() ?: remoteStart.periodStart
                    val draftTemperature = temperature.toIntOrNull() ?: remoteStart.tempStart
                    val draftBattery = battery.replace(',', '.').toDoubleOrNull() ?: remoteStart.batteryStart
                    val remoteStartDirty = enabled != remoteStart.enabled ||
                        draftWarmUp != remoteStart.warmUp || draftPeriod != remoteStart.periodStart ||
                        draftTemperature != remoteStart.tempStart || draftBattery != remoteStart.batteryStart ||
                        (timersSpecified && timers != remoteStart.timers)
                    Button(onClick = {
                        val warm = warmUp.toIntOrNull()
                        val per = period.toIntOrNull()
                        val temp = temperature.toIntOrNull()
                        val volt = battery.replace(',', '.').toDoubleOrNull()
                        val invalid = when {
                            remoteStart.warmUp != null && warmUp.isNotBlank() && warm !in 1..4 -> "Время работы двигателя должно быть 1, 2, 3 или 4."
                            remoteStart.periodStart != null && period.isNotBlank() && (per == null || (per != 0 && per !in 2..24)) -> "Периодический запуск должен быть выключен (0) или установлен от 2 до 24 часов."
                            remoteStart.tempStart != null && temperature.isNotBlank() && (temp == null || (temp != 0 && temp !in -27..-3)) -> "Порог температуры должен быть 0 (выключено) или от −27 до −3 °C."
                            remoteStart.batteryStart != null && battery.isNotBlank() && volt == null -> "Порог АКБ должен быть числом."
                            remoteStart.batteryStart != null && volt != null && volt != 0.0 && volt !in (remoteStart.batteryStartMin ?: 11.7)..(remoteStart.batteryStartMax ?: 12.3) -> "Порог АКБ должен быть 0 (выключено) или в диапазоне ${remoteStart.batteryStartMin ?: 11.7}–${remoteStart.batteryStartMax ?: 12.3} В."
                            timers.any { it.active && (it.hour == null || it.minute == null || it.weekdays.isEmpty()) } -> "Для каждого активного таймера укажи время и хотя бы один день недели."
                            else -> null
                        }
                        validation = invalid
                        if (invalid == null) confirmRemoteStart = true
                    }, enabled = !saving && !readOnly && remoteStartDirty && (remoteStart.enabled != null || remoteStart.warmUp != null || remoteStart.periodStart != null || remoteStart.tempStart != null || remoteStart.batteryStart != null || timersSpecified), modifier = Modifier.fillMaxWidth()) { Text("Сохранить автозапуск") }
                }
            }
        }
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ЧУВСТВИТЕЛЬНОСТЬ ДАТЧИКОВ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                if (sensorDraft == null) {
                    Text("Пороговые значения датчиков не получены из StarLine.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    @Composable
                    fun sensorSlider(title: String, current: Int?, update: (Int) -> Unit) {
                        if (current != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                Text(current.toString(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(value = current.toFloat(), onValueChange = { update(it.toInt().coerceIn(0, 14)) }, valueRange = 0f..14f, steps = 13, enabled = !saving && !readOnly)
                        } else Text("$title: не передано устройством", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    sensorSlider("Датчик удара — предупредительный", sensorDraft?.shockLight) { v -> sensorDraft = sensorDraft?.copy(shockLight = v) }
                    sensorSlider("Датчик удара — тревожный", sensorDraft?.shockHeavy) { v -> sensorDraft = sensorDraft?.copy(shockHeavy = v) }
                    sensorSlider("Датчик наклона", sensorDraft?.tiltSensitivity) { v -> sensorDraft = sensorDraft?.copy(tiltSensitivity = v) }
                    Button(onClick = { confirmSensors = true }, enabled = !saving && !readOnly && sensorDraft != sensors, modifier = Modifier.fillMaxWidth()) { Text("Сохранить чувствительность") }
                }
            }
        }
    }
    if (confirmRemoteStart && remoteStart != null) {
        val next = remoteStart.copy(
            enabled = enabled,
            warmUp = warmUp.toIntOrNull() ?: remoteStart.warmUp,
            periodStart = period.toIntOrNull() ?: remoteStart.periodStart,
            tempStart = temperature.toIntOrNull() ?: remoteStart.tempStart,
            batteryStart = battery.replace(',', '.').toDoubleOrNull() ?: remoteStart.batteryStart,
            timers = timers,
            timersSpecified = timersSpecified
        )
        AlertDialog(onDismissRequest = { confirmRemoteStart = false }, title = { Text("Сохранить настройки автозапуска?") }, text = { Text("Настройки будут отправлены на сервер StarLine и перечитаны. Это меняет реальные условия автоматического запуска двигателя.") }, confirmButton = { Button(onClick = { confirmRemoteStart = false; onSaveRemoteStart(next) }) { Text("Подтвердить") } }, dismissButton = { TextButton(onClick = { confirmRemoteStart = false }) { Text("Отмена") } })
    }
    if (confirmSensors && sensorDraft != null) {
        AlertDialog(onDismissRequest = { confirmSensors = false }, title = { Text("Сохранить чувствительность датчиков?") }, text = { Text("Изменятся реальные пороги датчиков охранной системы. После записи NovaDrive проверит значения повторным чтением.") }, confirmButton = { Button(onClick = { confirmSensors = false; onSaveSensors(sensorDraft!!) }) { Text("Подтвердить") } }, dismissButton = { TextButton(onClick = { confirmSensors = false }) { Text("Отмена") } })
    }
}

@Composable
private fun ToolsDataCard(title: String, rows: List<Pair<String, String?>>) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(label, modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value ?: "Нет данных", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

private fun Boolean?.toUiState(): String? = when (this) {
    true -> "Активен"
    false -> "Не активен"
    null -> null
}
