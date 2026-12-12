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
import com.novadrive.data.local.VehicleGeofence
import com.novadrive.data.local.VehicleReminder
import java.time.LocalDate

@Composable
fun RemindersScreen(
    reminders: List<VehicleReminder>,
    currentMileageKm: Double?,
    currentMotorHours: Double?,
    dueIds: Set<String>,
    onBack: () -> Unit,
    onAdd: (VehicleReminder) -> Unit,
    onDelete: (String) -> Unit
) {
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var comment by rememberSaveable { mutableStateOf("") }
    var metric by rememberSaveable { mutableStateOf(ReminderMetric.DATE) }
    var target by rememberSaveable { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ToolsHeader("Напоминания", "Сервисные и пользовательские напоминания", onBack) }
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
            Button(onClick = {
                title = ""
                comment = ""
                metric = ReminderMetric.DATE
                target = LocalDate.now().plusMonths(1).toString()
                validation = null
                editorOpen = true
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Outlined.Event, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Добавить напоминание")
            }
        }
        if (reminders.isEmpty()) {
            item { ToolsEmptyState("Пока нет напоминаний", "Добавь напоминание по дате, пробегу или моточасам.") }
        } else {
            items(reminders, key = { it.id }) { reminder ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(reminder.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(reminder.metric.titleForUi() + " · " + reminder.targetLabel(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            when {
                                reminder.id in dueIds -> Text("СРОК", color = MaterialTheme.colorScheme.error, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                reminder.notified -> Text("УВЕДОМЛЕНО", color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                else -> Text("АКТИВНО", color = MaterialTheme.colorScheme.tertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { onDelete(reminder.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Удалить напоминание", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (reminder.comment.isNotBlank()) Text(reminder.comment, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Text("Напоминания хранятся на этом устройстве. Сроки по пробегу и моточасам проверяются при получении новых данных автомобиля; дата проверяется при запуске и обновлении NovaDrive.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }

    if (editorOpen) {
        AlertDialog(
            onDismissRequest = { editorOpen = false },
            title = { Text("Новое напоминание") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it; validation = null }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Комментарий") }, minLines = 2)
                    Text("Уведомить", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReminderMetric.entries.forEach { option ->
                            TextButton(onClick = {
                                metric = option
                                target = when (option) {
                                    ReminderMetric.DATE -> LocalDate.now().plusMonths(1).toString()
                                    ReminderMetric.MILEAGE -> currentMileageKm?.let { (it + 1000).toLong().toString() } ?: ""
                                    ReminderMetric.MOTOR_HOURS -> currentMotorHours?.let { (it + 50).toInt().toString() } ?: ""
                                }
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
                    validation?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val normalized = target.trim().replace(',', '.')
                    val valid = when (metric) {
                        ReminderMetric.DATE -> runCatching { LocalDate.parse(normalized) }.isSuccess
                        ReminderMetric.MILEAGE -> normalized.toDoubleOrNull()?.let { it > 0 } == true
                        ReminderMetric.MOTOR_HOURS -> normalized.toDoubleOrNull()?.let { it > 0 } == true
                    }
                    when {
                        title.isBlank() -> validation = "Укажи название напоминания."
                        !valid -> validation = "Проверь значение. Для даты используй ГГГГ-ММ-ДД."
                        else -> {
                            onAdd(VehicleReminder(title = title.trim(), comment = comment.trim(), metric = metric, target = normalized))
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
        item { Text("Это локальные геозоны NovaDrive, не синхронизированные с облаком StarLine. Проверка выполняется по новым GPS-снимкам, полученным приложением; постоянный фоновый мониторинг при закрытом приложении пока не включён.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                "Движение" to when (state?.isMoving) { true -> "Движется"; false -> "Стоит"; null -> null },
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
    error: String?,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val remoteStart = state?.remoteStartCapabilities
    val sections = listOf(
        "Основные параметры" to listOfNotNull(
            "Охрана: ${state?.isArmed?.let { if (it) "включена" else "выключена" } ?: "нет данных"}",
            "Двери / капот / багажник: ${state?.anyDoorOpen?.let { if (it) "есть открытые элементы" else "закрыты" } ?: "нет данных"}"
        ),
        "Запуск двигателя" to listOf(
            if ("ign_start" in controlKeys || "ign" in controlKeys) "Управление запуском доступно по ign_start либо по capability ign; wire-команда всегда ign_start." else "Запуск не объявлен в каталоге устройства.",
            if ("ign_stop" in controlKeys || "ign" in controlKeys) "Управление остановкой доступно по ign_stop либо по capability ign; wire-команда всегда ign_stop." else "Остановка не объявлена в каталоге устройства.",
            if ("ign" in controlKeys) "A97 объявил ign как capability управления двигателем. NovaDrive не отправляет ign=1/0." else "Capability ign не передан устройством."
        ),
        "Режимы автозапуска" to listOfNotNull(
            remoteStart?.temperature?.takeIf { it }?.let { "По температуре двигателя" },
            remoteStart?.period?.takeIf { it }?.let { "Периодический запуск" },
            remoteStart?.battery?.takeIf { it }?.let { "По напряжению АКБ" },
            remoteStart?.schedule?.takeIf { it }?.let { "По расписанию" }
        ).ifEmpty { listOf("Параметры режимов не переданы API") },
        "Антиограбление и режимы" to listOf(
            "Антиограбление: ${state?.hijackMode?.let { if (it) "включено" else "выключено" } ?: "нет данных"}",
            "Сервисный режим: ${state?.valetMode?.let { if (it) "включён" else "выключен" } ?: "нет данных"}",
            "Свободные руки: ${state?.handsFreeMode?.let { if (it) "включены" else "выключены" } ?: "нет данных"}"
        ),
        "Телематика" to listOfNotNull(
            state?.gsmSignalLevel?.let { "Уровень GSM: $it" },
            state?.gpsSignalLevel?.let { "Уровень GPS: $it" },
            state?.gpsSatellites?.let { "GPS спутники: $it" },
            state?.batteryVoltage?.let { "АКБ: ${"%.2f".format(it)} В" },
            deviceSettings?.simPhoneNumber?.let { "SIM: $it" }
        ).ifEmpty { listOf("Нет телематических данных") },
        "Настройка датчиков" to listOf(
            "Статусы доступных датчиков отображаются на экране диагностики",
            "Изменение чувствительности и настроек отключено без подтверждённой команды"
        ),
        "Герконы и дополнительные зоны" to listOf("Передано герконов: ${state?.reedSensorCount ?: 0}"),
        "Умный комфорт" to if (comfortOptions.isNotEmpty()) comfortOptions else listOf("Опции комфорта не возвращены")
    )

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Настройки устройства", "Обзор параметров StarLine A97", onBack) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (deviceSettings == null) "Сведения устройства не загружены" else "Данные от ${formatTimestamp(deviceSettings.fetchedAtEpochSeconds)}", modifier = Modifier.weight(1f), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onRefresh, enabled = !loading) { Text(if (loading) "Загрузка…" else "Обновить") }
            }
        }
        if (!error.isNullOrBlank()) item { Text(error, fontSize = 11.sp, color = MaterialTheme.colorScheme.error) }
        items(sections) { (title, values) ->
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    values.forEach { value -> Text("• $value", fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        val settingGroups = deviceSettings?.values.orEmpty().groupBy { it.section }.toList()
        if (settingGroups.isNotEmpty()) {
            item { Text("ПАРАМЕТРЫ, ПЕРЕДАННЫЕ STARLINE API", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            items(settingGroups, key = { it.first }) { (section, values) ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(section.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        values.forEach { setting ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Text(setting.key.replace('.', ' ').replace('_', ' '), modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(10.dp))
                                Text(setting.value, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
        item { Text("Это обзор доступных значений. Запись настроек блока, расписаний, Webasto, датчиков и SIM будет включаться только после подтверждения схемы запроса и поддержки конкретным A97.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun SmartComfortOverviewScreen(
    state: com.novadrive.data.source.starline.StarLineState?,
    comfortOptions: List<String>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    loading: Boolean
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Умный комфорт", "Состояние и поддерживаемые опции", onBack) }
        item {
            ToolsDataCard("ТЕКУЩИЕ ПАРАМЕТРЫ", listOf(
                "Температура салона" to state?.cabinTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Температура двигателя" to state?.engineTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Режим умного комфорта" to state?.smartComfortActive?.let { if (it) "Активен" else "Не активен" },
                "Подогреватель" to state?.webastoActive?.let { if (it) "Включён" else "Выключен" }
            ))
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Опции, возвращённые этим устройством", modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onRefresh, enabled = !loading) { Text(if (loading) "Загрузка…" else "Обновить") }
            }
        }
        if (comfortOptions.isEmpty()) {
            item { ToolsEmptyState("Нет списка опций", "StarLine API пока не вернул поддерживаемые опции комфорта для этого устройства.") }
        } else {
            items(comfortOptions) { option ->
                Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(option, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Поддержка заявлена API · управление не подтверждено", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { Text("Экран пока работает в режиме чтения. NovaDrive не показывает активные переключатели подогрева сидений, руля, стёкол или вентиляции, пока не подтверждены параметры команды и фактическая поддержка оборудования автомобиля.", fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
