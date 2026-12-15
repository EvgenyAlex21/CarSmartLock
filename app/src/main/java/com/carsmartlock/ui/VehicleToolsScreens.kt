package com.carsmartlock.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.carsmartlock.data.local.LocalNotificationCategory
import com.carsmartlock.data.local.ReminderMetric
import com.carsmartlock.data.local.VehicleGeofence
import com.carsmartlock.data.local.VehicleReminder
import com.carsmartlock.data.local.LocalVehicleProfile
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.source.starline.StarLineRemoteStartSettings
import com.carsmartlock.data.source.starline.StarLineRemoteStartTimer
import com.carsmartlock.data.source.starline.StarLineSensorSettings
import com.carsmartlock.data.source.starline.StarLineSmartComfortOption
import com.carsmartlock.data.source.starline.isClimateActuatorSetting
import com.carsmartlock.data.source.starline.countedStarLineComfortOptionCount
import com.carsmartlock.data.source.starline.StarLinePushConfig
import com.carsmartlock.data.source.starline.StarLineSettingsPresentation
import com.carsmartlock.data.source.tenet.TenetConnector
import com.carsmartlock.data.source.tenet.TenetIovAction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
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
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.uuuu") }
    var target by rememberSaveable { mutableStateOf(LocalDate.now().plusMonths(1).format(DateTimeFormatter.ofPattern("dd.MM.uuuu"))) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val initialPickerDate = runCatching { LocalDate.parse(target, dateFormatter) }.getOrDefault(LocalDate.now())
    val reminderDatePickerState = key(target) {
        rememberDatePickerState(initialSelectedDateMillis = initialPickerDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    }
    var earlyThreshold by rememberSaveable { mutableStateOf("") }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }
    AutoClearTransientMessage(validation) { validation = null }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val editingReminder = reminders.firstOrNull { it.id == editingId }

    fun openEditor(reminder: VehicleReminder?) {
        editingId = reminder?.id
        title = reminder?.title.orEmpty()
        comment = reminder?.comment.orEmpty()
        metric = reminder?.metric ?: ReminderMetric.DATE
        target = if (metric == ReminderMetric.DATE) {
            reminder?.target?.let { stored -> runCatching { LocalDate.parse(stored).format(dateFormatter) }.getOrDefault(stored) }
                ?: LocalDate.now().plusMonths(1).format(dateFormatter)
        } else reminder?.target.orEmpty()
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
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SettingsCardTitle("ТЕКУЩИЕ ПОКАЗАНИЯ")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Пробег", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(currentMileageKm?.let { "${it.toLong()} км" } ?: "Нет данных", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Моточасы", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(currentMotorHours?.let { "${it.toInt()} ч" } ?: "Нет данных", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(reminder.title, modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(reminder.metric.titleForUi().uppercase(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                Text(reminder.targetLabel(), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                            }
                            val (statusText, statusColor) = when {
                                reminder.archived -> "АРХИВ" to MaterialTheme.colorScheme.onSurfaceVariant
                                reminder.id in dueIds -> "СРОК" to MaterialTheme.colorScheme.error
                                reminder.notified -> "ВЫПОЛНЕНО" to MaterialTheme.colorScheme.primary
                                reminder.earlyNotified -> "РАННЕЕ УВЕДОМЛЕНИЕ" to MaterialTheme.colorScheme.tertiary
                                else -> "АКТИВНО" to MaterialTheme.colorScheme.primary
                            }
                            Text(statusText, fontSize = 11.sp, lineHeight = 12.sp, color = statusColor, fontWeight = FontWeight.Bold)
                        }
                        if (reminder.comment.isNotBlank()) {
                            Text(reminder.comment, modifier = Modifier.fillMaxWidth(), fontSize = 14.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (reminder.earlyThreshold.toDoubleOrNull()?.let { it > 0 } == true) {
                            val suffix = when (reminder.metric) {
                                ReminderMetric.DATE -> "дн. заранее"
                                ReminderMetric.MILEAGE -> "км заранее"
                                ReminderMetric.MOTOR_HOURS -> "ч заранее"
                            }
                            Text("Предупредить за ${reminder.earlyThreshold} $suffix", fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { openEditor(reminder) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)) { Text("Изменить", fontSize = 12.sp) }
                            TextButton(onClick = { onArchive(reminder.id, !reminder.archived) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)) { Text(if (reminder.archived) "Вернуть" else "В архив", fontSize = 12.sp) }
                            TextButton(onClick = { onDelete(reminder.id) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)) { Text("Удалить", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
        item { Text("Напоминания и ранние предупреждения хранятся на телефоне. Даты проверяются локально, а пробег, моточасы и геозоны — при новых данных автомобиля и периодической фоновой задаче WorkManager (примерно раз в 30 минут при доступной сети). Это не точный будильник и не непрерывный опрос.", fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }

    if (editorOpen) {
        Dialog(
            onDismissRequest = { editorOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 520.dp).heightIn(max = 680.dp),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(if (editingReminder == null) "Новое напоминание" else "Изменить напоминание", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Настрой событие и способ, которым CarSmartLock напомнит о нём.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(title, { title = it; validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(comment, { comment = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Комментарий") }, minLines = 2)
                    SettingsCardTitle("НАПОМИНАТЬ ПО")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ReminderMetric.entries.forEach { option ->
                            val selected = metric == option
                            val buttonLabel = when (option) {
                                ReminderMetric.DATE -> "Дата"
                                ReminderMetric.MILEAGE -> "Пробег"
                                ReminderMetric.MOTOR_HOURS -> "Моточасы"
                            }
                            if (selected) {
                                Button(
                                    onClick = { }, modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 11.dp)
                                ) { Text(buttonLabel, fontSize = 12.sp, maxLines = 1) }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        metric = option
                                        target = when (option) {
                                            ReminderMetric.DATE -> LocalDate.now().plusMonths(1).format(dateFormatter)
                                            ReminderMetric.MILEAGE -> currentMileageKm?.let { (it + 1000).toLong().toString() } ?: ""
                                            ReminderMetric.MOTOR_HOURS -> currentMotorHours?.let { (it + 50).toInt().toString() } ?: ""
                                        }
                                        earlyThreshold = ""
                                        validation = null
                                    }, modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 11.dp)
                                ) { Text(buttonLabel, fontSize = 12.sp, maxLines = 1) }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = if (metric == ReminderMetric.DATE) it.take(10) else it; validation = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(metric.inputLabel()) },
                        placeholder = { Text(metric.placeholder()) },
                        singleLine = true,
                        trailingIcon = if (metric == ReminderMetric.DATE) {
                            { IconButton(onClick = { showDatePicker = true }) { Icon(Icons.Outlined.Event, contentDescription = "Календарь") } }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = if (metric == ReminderMetric.DATE) KeyboardType.Text else KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = earlyThreshold,
                        onValueChange = { earlyThreshold = it; validation = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Предупредить заранее") },
                        placeholder = { Text(when (metric) { ReminderMetric.DATE -> "Например, 7 дней"; ReminderMetric.MILEAGE -> "Например, 500 км"; ReminderMetric.MOTOR_HOURS -> "Например, 20 часов" }) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Text("Поле необязательное. Единица измерения зависит от выбранного типа напоминания.", fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    validation?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { editorOpen = false }) { Text("Отмена") }
                        Spacer(Modifier.width(6.dp))
                        Button(onClick = {
                            val parsedDate = if (metric == ReminderMetric.DATE) runCatching { LocalDate.parse(target.trim(), dateFormatter) }.getOrNull() else null
                            val normalizedTarget = parsedDate?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: target.trim().replace(',', '.')
                            val earlyNormalized = earlyThreshold.trim().replace(',', '.')
                            val valid = when (metric) {
                                ReminderMetric.DATE -> parsedDate != null
                                ReminderMetric.MILEAGE, ReminderMetric.MOTOR_HOURS -> normalizedTarget.toDoubleOrNull()?.let { it > 0 } == true
                            }
                            val earlyValid = earlyNormalized.isBlank() || when (metric) {
                                ReminderMetric.DATE -> earlyNormalized.toIntOrNull()?.let { it > 0 } == true
                                ReminderMetric.MILEAGE, ReminderMetric.MOTOR_HOURS -> earlyNormalized.toDoubleOrNull()?.let { it > 0 } == true
                            }
                            when {
                                title.isBlank() -> validation = "Укажи название напоминания."
                                !valid -> validation = "Проверь значение. Для даты используй ДД.ММ.ГГГГ."
                                !earlyValid -> validation = "Раннее предупреждение должно быть положительным числом."
                                else -> {
                                    val old = editingReminder
                                    onAdd(VehicleReminder(
                                        id = old?.id ?: java.util.UUID.randomUUID().toString(),
                                        title = title.trim(), comment = comment.trim(), metric = metric, target = normalizedTarget,
                                        notified = old?.notified == true && old.metric == metric && old.target == normalizedTarget,
                                        createdAtEpochSeconds = old?.createdAtEpochSeconds ?: System.currentTimeMillis() / 1000L,
                                        earlyThreshold = earlyNormalized,
                                        earlyNotified = old?.earlyNotified == true && old.earlyThreshold == earlyNormalized,
                                        archived = old?.archived ?: false
                                    ))
                                    editorOpen = false
                                }
                            }
                        }) { Text(if (editingReminder == null) "Создать" else "Сохранить") }
                    }
                }
            }
        }
    }
    if (showDatePicker && editorOpen && metric == ReminderMetric.DATE) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    reminderDatePickerState.selectedDateMillis?.let { millis ->
                        target = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().format(dateFormatter)
                        validation = null
                    }
                    showDatePicker = false
                }) { Text("Выбрать") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Отмена") } }
        ) { DatePicker(state = reminderDatePickerState) }
    }

}

@Composable
fun VehicleProfileEditorScreen(
    profile: LocalVehicleProfile?,
    hasSelectedDevice: Boolean,
    saving: Boolean,
    readOnly: Boolean = false,
    saveMessage: String?,
    tenetPaintId: String = "",
    onTenetPaintChange: (String) -> Unit = {},
    onSave: (LocalVehicleProfile) -> Unit,
    onBack: () -> Unit
) {
    var tankText by rememberSaveable(profile?.fuelTankLitres) { mutableStateOf(profile?.fuelTankLitres?.takeIf { it > 0 }?.toString().orEmpty()) }
    var vehicleName by rememberSaveable(profile?.vehicleName) { mutableStateOf(profile?.vehicleName.orEmpty()) }
    var plate by rememberSaveable(profile?.registrationPlate) { mutableStateOf(profile?.registrationPlate.orEmpty()) }
    var vin by rememberSaveable(profile?.vin) { mutableStateOf(profile?.vin.orEmpty()) }
    var driveLayout by rememberSaveable(profile?.driveLayout) { mutableStateOf(com.carsmartlock.data.local.normalizeDriveLayout(profile?.driveLayout)) }
    var bodyType by rememberSaveable(profile?.bodyType) { mutableStateOf(profile?.bodyType.orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AutoClearTransientMessage(error) { error = null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Данные автомобиля", "Профиль, идентификаторы и параметры бака", onBack) }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Профиль доступен для просмотра, редактирование отключено.") }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(27.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(vehicleName.ifBlank { "Мой автомобиль" }, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(if (hasSelectedDevice) "Профиль StarLine подключён" else "StarLine не подключён", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    SettingsCardTitle("ИДЕНТИФИКАЦИЯ")
                    OutlinedTextField(
                        vehicleName, { vehicleName = it; error = null }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Название автомобиля") }, placeholder = { Text("Например, Мой автомобиль") },
                        singleLine = true, enabled = !readOnly && !saving
                    )
                    OutlinedTextField(
                        plate, { plate = it.uppercase(); error = null }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Государственный номер") }, placeholder = { Text("А000АА 000") },
                        supportingText = { Text("Введи номер вручную или используй значение, если его передал StarLine.") },
                        singleLine = true, enabled = !readOnly && !saving
                    )
                    OutlinedTextField(
                        vin, { vin = it.filterNot(Char::isWhitespace).uppercase().take(17); error = null },
                        modifier = Modifier.fillMaxWidth(), label = { Text("VIN") },
                        placeholder = { Text("17 символов") },
                        supportingText = {
                            val decoded = VinDecoder.decode(vin)
                            Text(
                                decoded?.let { info ->
                                    "По VIN: " + listOfNotNull(info.manufacturer, info.modelYear?.let { "$it г." }).joinToString(", ")
                                } ?: "17 латинских букв и цифр; символы I, O и Q не используются."
                            )
                        },
                        singleLine = true, enabled = !readOnly && !saving
                    )
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsCardTitle("ВИД НА ГЛАВНОМ ЭКРАНЕ")
                    val isTenet = isTenetBodyKey(bodyType)
                    val tenetModel = tenetModelFromBodyKey(bodyType) ?: tenetModelCodeFromGarageDescription(vehicleName) ?: "T7"
                    Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.Center) {
                        if (isTenet) {
                            TenetVehicleArtwork(
                                modelCode = tenetModel,
                                paintId = tenetPaintId,
                                modifier = Modifier.size(170.dp, 112.dp),
                                fallbackBodyType = TenetCatalog.bodyTypeFor(tenetModel)
                            )
                        } else {
                            GenericVehicleSilhouette(
                                bodyType = VehicleBodyType.fromKey(bodyType) ?: inferAutomaticBodyType(vehicleName),
                                modifier = Modifier.size(150.dp, 112.dp)
                            )
                        }
                    }
                    Text("Тип кузова", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    val bodyOptions = buildList {
                        add(BODY_TYPE_AUTO to "Авто")
                        VehicleBodyType.entries.forEach { add(it.key to it.label) }
                        add(BODY_TYPE_TENET to "TENET")
                    }.sortedBy { (_, label) ->
                        (if (label == "TENET") "тенет" else label).lowercase(java.util.Locale.ROOT)
                    }
                    val bodySelectedKey = if (isTenetBodyKey(bodyType)) BODY_TYPE_TENET else bodyType
                    bodyOptions.chunked(2).forEach { rowItems ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { (key, label) ->
                                if (bodySelectedKey == key) {
                                    Button(onClick = { bodyType = key }, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) { Text(label, fontSize = 13.sp) }
                                } else {
                                    OutlinedButton(onClick = { bodyType = key }, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) { Text(label, fontSize = 13.sp) }
                                }
                            }
                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (isTenet) {
                        Text("Модель TENET", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        TenetCatalog.models.chunked(3).forEach { modelRow ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                modelRow.forEach { model ->
                                    val key = if (model == "T7") BODY_TYPE_TENET else "${BODY_TYPE_TENET}_${model.lowercase()}"
                                    val selectedModel = tenetModel == model
                                    val onChoose = {
                                        bodyType = key
                                        val allowed = TenetCatalog.allowedDriveLayouts(model)
                                        if (driveLayout !in allowed) driveLayout = TenetCatalog.defaultDriveLayout(model)
                                    }
                                    if (selectedModel) {
                                        Button(onClick = onChoose, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) { Text(model, fontSize = 13.sp) }
                                    } else {
                                        OutlinedButton(onClick = onChoose, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) { Text(model, fontSize = 13.sp) }
                                    }
                                }
                                repeat(3 - modelRow.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        TenetPaintPicker(modelCode = tenetModel, selectedId = tenetPaintId, enabled = !readOnly && !saving, onSelect = onTenetPaintChange)
                    }
                    Text("«Авто» определяет кузов по явным подсказкам в названии модели. VIN используется для производителя и модельного года, но не содержит универсального кода типа кузова. Если тип не удалось определить, выбирается легковой силуэт — ошибочный тип «Автобус» не подставляется из устаревшей категории StarLine.", fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsCardTitle("ТОПЛИВНЫЙ БАК")
                    val tenetSelected = isTenetBodyKey(bodyType)
                    val tenetModel = tenetModelFromBodyKey(bodyType) ?: tenetModelCodeFromGarageDescription(vehicleName) ?: "T7"
                    val driveOptions = if (tenetSelected) TenetCatalog.allowedDriveLayouts(tenetModel) else listOf("FWD", "RWD", "AWD")
                    val displayedDriveLayout = driveLayout.takeIf { it in driveOptions }
                        ?: if (tenetSelected) TenetCatalog.defaultDriveLayout(tenetModel) else "FWD"
                    if (!tenetSelected) {
                        OutlinedTextField(
                            tankText, { tankText = it.filter(Char::isDigit).take(3); error = null },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Объём бака, л") },
                            placeholder = { Text("Например, 55") },
                            supportingText = { Text("Укажи фактический объём по руководству или данным производителя. Без значения литры не рассчитываются.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true, enabled = !readOnly && !saving
                        )
                    }
                    Text("Привод", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        driveOptions.forEach { layout ->
                            val label = when (layout) {
                                "FWD" -> "Передний"
                                "RWD" -> "Задний"
                                else -> "Полный"
                            }
                            if (displayedDriveLayout == layout) {
                                Button(onClick = { driveLayout = layout }, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) { Text(label, fontSize = 12.sp) }
                            } else {
                                OutlinedButton(onClick = { driveLayout = layout }, enabled = !readOnly && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(vertical = 10.dp)) { Text(label, fontSize = 12.sp) }
                            }
                        }
                    }
                    if (tenetSelected) {
                        val capacity = TenetCatalog.tankCapacityLitres(tenetModel, displayedDriveLayout)
                        Text(
                            "Для TENET $tenetModel: ${capacity?.let { "$it л" } ?: "объём не определён"}. Значение берётся из характеристик модели и привода.",
                            fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("Параметры используются только в CarSmartLock для расчёта остатка топлива и не меняют настройки автомобиля или StarLine.", fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            if (!error.isNullOrBlank()) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            if (!saveMessage.isNullOrBlank()) Text(saveMessage, color = if (saveMessage.startsWith("Сохранено")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, fontSize = 13.sp)
            Button(
                onClick = {
                    val normalizedVin = vin.trim().uppercase()
                    when {
                        !hasSelectedDevice -> error = "Сначала подключи устройство StarLine."
                        normalizedVin.isNotEmpty() && (normalizedVin.length != 17 || normalizedVin.any { (it !in 'A'..'Z' && it !in '0'..'9') || it in "IOQ" }) -> error = "VIN должен содержать 17 символов и не включать I, O или Q."
                        !isTenetBodyKey(bodyType) && tankText.isNotEmpty() && (tankText.toIntOrNull() ?: 0) !in 10..300 -> error = "Объём бака должен быть от 10 до 300 л."
                        else -> {
                            val category = when (VehicleBodyType.fromKey(bodyType)) {
                                VehicleBodyType.TRUCK -> "Грузовой"
                                VehicleBodyType.BUS -> "Автобус"
                                null -> "Легковой"
                                else -> "Легковой"
                            }
                            val allowedDrives = if (isTenetBodyKey(bodyType)) TenetCatalog.allowedDriveLayouts(tenetModelFromBodyKey(bodyType) ?: tenetModelCodeFromGarageDescription(vehicleName) ?: "T7") else listOf("FWD", "RWD", "AWD")
                            val normalizedDrive = driveLayout.takeIf { it in allowedDrives } ?: allowedDrives.first()
                            val tankCapacity = if (isTenetBodyKey(bodyType)) 0 else tankText.toIntOrNull() ?: 0
                            onSave(LocalVehicleProfile(vehicleName.trim(), plate.trim().uppercase(), normalizedVin, category, normalizedDrive, bodyType, tankCapacity))
                        }
                    }
                },
                enabled = hasSelectedDevice && !saving && !readOnly,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp)
            ) {
                if (saving) {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (saving) "Сохраняем профиль…" else "Сохранить данные автомобиля")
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
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var radius by rememberSaveable { mutableStateOf("250") }
    var centerLatitude by rememberSaveable { mutableStateOf("") }
    var centerLongitude by rememberSaveable { mutableStateOf("") }
    var notifyEntry by rememberSaveable { mutableStateOf(true) }
    var notifyExit by rememberSaveable { mutableStateOf(true) }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }
    AutoClearTransientMessage(validation) { validation = null }
    val hasLocation = currentLatitude != null && currentLongitude != null
    val editingZone = geofences.firstOrNull { it.id == editingId }

    fun openEditor(zone: VehicleGeofence?) {
        editingId = zone?.id
        name = zone?.name.orEmpty()
        radius = (zone?.radiusMeters ?: 250).toString()
        centerLatitude = (zone?.latitude ?: currentLatitude)?.toString().orEmpty()
        centerLongitude = (zone?.longitude ?: currentLongitude)?.toString().orEmpty()
        notifyEntry = zone?.notifyOnEntry ?: true
        notifyExit = zone?.notifyOnExit ?: true
        validation = null
        editorOpen = true
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Геозоны", "До трёх зон вокруг сохранённых точек", onBack) }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Place, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Текущая позиция StarLine", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                    Text(if (hasLocation) "${"%.5f".format(currentLatitude)}, ${"%.5f".format(currentLongitude)}" else "Координаты пока не получены", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(currentPositionAt?.let { "GPS: ${formatTimestamp(it)}" } ?: "Обнови GPS автомобиля перед созданием геозоны.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Button(
                onClick = { openEditor(null) },
                enabled = geofences.size < 3 && hasLocation,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.Place, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (geofences.size >= 3) "Достигнут лимит 3 геозоны" else "Создать геозону по текущей позиции")
            }
        }
        if (geofences.isEmpty()) item {
            ToolsEmptyState("Геозоны не созданы", "Создай зону вокруг текущего местоположения автомобиля. CarSmartLock определит вход и выход при получении новых GPS-данных.")
        }
        items(geofences, key = { it.id }) { zone ->
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(zone.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Радиус ${zone.radiusMeters} м", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { openEditor(zone) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                            Text("Изменить", fontSize = 13.sp)
                        }
                        IconButton(onClick = { onDelete(zone.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, "Удалить геозону", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text("Центр: ${"%.5f".format(zone.latitude)}, ${"%.5f".format(zone.longitude)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Вход: ${if (zone.notifyOnEntry) "уведомлять" else "выкл."} · Выход: ${if (zone.notifyOnExit) "уведомлять" else "выкл."}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Статус: ${when (zone.lastInside) { true -> "автомобиль внутри"; false -> "автомобиль вне зоны"; null -> "ожидание следующего GPS-обновления" }}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Text("Это локальные геозоны CarSmartLock, не синхронизированные с облаком StarLine. Проверка выполняется при новых GPS-снимках и периодической фоновой задаче WorkManager примерно раз в 30 минут при доступной сети. Android может отложить такую задачу; мгновенное отслеживание в реальном времени не гарантируется.", fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (editorOpen) {
        AlertDialog(
            onDismissRequest = { editorOpen = false },
            title = { Text(if (editingZone == null) "Новая геозона" else "Редактировать геозону") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it; validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(value = centerLatitude, onValueChange = { centerLatitude = it; validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Широта центра") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = centerLongitude, onValueChange = { centerLongitude = it; validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Долгота центра") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = radius, onValueChange = { radius = it; validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Радиус, м (50–5000)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Уведомлять при входе", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = notifyEntry, onCheckedChange = { notifyEntry = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Уведомлять при выходе", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = notifyExit, onCheckedChange = { notifyExit = it })
                    }
                    validation?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val metres = radius.toIntOrNull()
                    val lat = centerLatitude.trim().replace(',', '.').toDoubleOrNull()
                    val lon = centerLongitude.trim().replace(',', '.').toDoubleOrNull()
                    when {
                        name.isBlank() -> validation = "Укажи название геозоны."
                        lat == null || lat !in -90.0..90.0 -> validation = "Широта должна быть от −90 до 90."
                        lon == null || lon !in -180.0..180.0 -> validation = "Долгота должна быть от −180 до 180."
                        metres == null || metres !in 50..5000 -> validation = "Радиус должен быть от 50 до 5000 метров."
                        else -> {
                            val updated = editingZone?.copy(
                                name = name.trim(), latitude = lat, longitude = lon,
                                radiusMeters = metres, notifyOnEntry = notifyEntry, notifyOnExit = notifyExit
                            ) ?: VehicleGeofence(
                                name = name.trim(), latitude = lat, longitude = lon,
                                radiusMeters = metres, notifyOnEntry = notifyEntry, notifyOnExit = notifyExit
                            )
                            onAdd(updated)
                            editorOpen = false
                        }
                    }
                }) { Text(if (editingZone == null) "Создать" else "Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editorOpen = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun NotificationSettingsScreen(
    starLineEnabled: Boolean,
    enabled: Map<LocalNotificationCategory, Boolean>,
    starLineConfig: StarLinePushConfig?,
    starLineDeviceName: String?,
    starLineLoading: Boolean,
    starLineSaving: Boolean,
    starLineReadOnly: Boolean,
    starLineError: String?,
    notificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRefreshStarLine: () -> Unit,
    onSaveStarLine: (StarLinePushConfig) -> Unit,
    onBack: () -> Unit,
    onToggle: (LocalNotificationCategory, Boolean) -> Unit
) {
    var pushDraft by remember(starLineConfig) { mutableStateOf(starLineConfig ?: StarLinePushConfig()) }
    var confirmPushSave by remember { mutableStateOf(false) }
    val pushAvailable = starLineEnabled && starLineConfig != null
    val pushDirty = pushAvailable && pushDraft != starLineConfig

    @Composable
    fun pushToggle(title: String, value: Boolean?, enabled: Boolean, update: (Boolean) -> StarLinePushConfig) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, modifier = Modifier.weight(1f), fontSize = 14.sp)
            Switch(
                checked = value == true,
                enabled = enabled,
                onCheckedChange = { checked -> pushDraft = update(checked) }
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ToolsHeader("Уведомления", if (starLineEnabled) "Локальные события и push-подписки StarLine" else "Локальные уведомления CarSmartLock", onBack) }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        SettingsCardTitle("РАЗРЕШЕНИЕ ANDROID")
                    }
                    Text(
                        if (notificationPermissionGranted) "Системное разрешение на уведомления включено."
                        else "Android блокирует показ уведомлений. Включи разрешение, чтобы получать события и напоминания.",
                        fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!notificationPermissionGranted) {
                        Button(onClick = onRequestNotificationPermission, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Text("Разрешить уведомления")
                        }
                    }
                }
            }
        }
        item {
            SettingsSectionLabel("Локальные уведомления CarSmartLock")
            Text("Фильтры локальных уведомлений, которые создаёт приложение при получении новых данных.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                    SettingsCardTitle("ОХРАНА")
                    LocalNotificationCategory.entries.filter { it in setOf(LocalNotificationCategory.ALARM, LocalNotificationCategory.ANTI_HIJACK_OFF, LocalNotificationCategory.ANTI_HIJACK_ON, LocalNotificationCategory.DISARM, LocalNotificationCategory.ARM) }.forEach { category ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(category.title, modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Switch(checked = enabled[category] ?: true, onCheckedChange = { onToggle(category, it) })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                    SettingsCardTitle("ДВИГАТЕЛЬ И ДОПОЛНИТЕЛЬНЫЕ КАНАЛЫ")
                    LocalNotificationCategory.entries.filter { it in setOf(LocalNotificationCategory.LOW_BALANCE, LocalNotificationCategory.GENERAL, LocalNotificationCategory.ENGINE_OFF, LocalNotificationCategory.ENGINE_START, LocalNotificationCategory.AUX_OFF, LocalNotificationCategory.AUX_ON) }.forEach { category ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(category.title, modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Switch(checked = enabled[category] ?: true, onCheckedChange = { onToggle(category, it) })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                    SettingsCardTitle("СЕРВИС И ПЛАНИРОВАНИЕ")
                    LocalNotificationCategory.entries.filter { it in setOf(LocalNotificationCategory.SMART_REMINDERS, LocalNotificationCategory.COMMUNICATION, LocalNotificationCategory.PARKING, LocalNotificationCategory.REMINDERS, LocalNotificationCategory.GEOFENCES, LocalNotificationCategory.REED) }.forEach { category ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(category.title, modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Switch(checked = enabled[category] ?: true, onCheckedChange = { onToggle(category, it) })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }
        if (starLineEnabled) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SettingsSectionLabel("Push StarLine")
                        Text(starLineDeviceName ?: "Устройство не подключено", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onRefreshStarLine, enabled = !starLineLoading && starLineDeviceName != null) {
                        Text(if (starLineLoading) "Загрузка…" else "Обновить")
                    }
                }
            }
            if (!starLineError.isNullOrBlank()) item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(starLineError, Modifier.padding(12.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            if (!pushAvailable) item { ToolsEmptyState("Push-настройки не загружены", "Подключи устройство StarLine и нажми «Обновить». Серверные категории появятся после ответа API.") }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                        SettingsCardTitle("СОБЫТИЯ ОХРАНЫ")
                        pushToggle("Тревога", pushDraft.alarm, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(alarm = it) }
                        pushToggle("Выключение антиограбления", pushDraft.antiHijackOff, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(antiHijackOff = it) }
                        pushToggle("Включение антиограбления", pushDraft.antiHijackOn, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(antiHijackOn = it) }
                        pushToggle("Снятие с охраны", pushDraft.disarm, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(disarm = it) }
                        pushToggle("Постановка на охрану", pushDraft.arm, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(arm = it) }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                        SettingsCardTitle("ДВИГАТЕЛЬ И ДОПОЛНИТЕЛЬНЫЕ КАНАЛЫ")
                        pushToggle("Низкий баланс SIM", pushDraft.lowBalance, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(lowBalance = it) }
                        pushToggle("Общие уведомления", pushDraft.general, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(general = it) }
                        pushToggle("Выключение двигателя", pushDraft.engineOff, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(engineOff = it) }
                        pushToggle("Запуск двигателя", pushDraft.engineStart, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(engineStart = it) }
                        pushToggle("Выключение дополнительного канала", pushDraft.extraChannelOff, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(extraChannelOff = it) }
                        pushToggle("Включение дополнительного канала", pushDraft.extraChannelOn, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(extraChannelOn = it) }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                        SettingsCardTitle("СЕРВИСНЫЕ УВЕДОМЛЕНИЯ")
                        pushToggle("Умные напоминания", pushDraft.smartReminders, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(smartReminders = it) }
                        pushToggle("Контроль канала связи", pushDraft.communication, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(communication = it) }
                        pushToggle("Оплата парковки", pushDraft.parking, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(parking = it) }
                        pushToggle("Напоминания", pushDraft.reminders, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(reminders = it) }
                        pushToggle("Геометки", pushDraft.geofences, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(geofences = it) }
                        pushToggle("Датчики/герконы", pushDraft.reed, pushAvailable && !starLineReadOnly && !starLineSaving) { pushDraft.copy(reed = it) }
                    }
                }
            }
            if (pushAvailable) item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (starLineReadOnly) Text("Устройство предоставлено через общий доступ: push-подписки доступны только для просмотра.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { confirmPushSave = true }, enabled = pushDirty && !starLineSaving && !starLineReadOnly, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text(if (starLineSaving) "Сохраняем…" else "Сохранить push-настройки")
                    }
                }
            }
            item { Text("Локальные переключатели управляют уведомлениями CarSmartLock. Push-переключатели отправляются на сервер StarLine и после сохранения перечитываются для подтверждения.", fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

    if (confirmPushSave) {
        AlertDialog(
            onDismissRequest = { confirmPushSave = false },
            title = { Text("Сохранить push-настройки?") },
            text = { Text("Будут изменены серверные категории уведомлений выбранного устройства. Продолжить?") },
            confirmButton = { Button(onClick = { confirmPushSave = false; onSaveStarLine(pushDraft) }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { confirmPushSave = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun AppPermissionsScreen(
    notificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Разрешения", "Системные доступы CarSmartLock", onBack) }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Уведомления", fontWeight = FontWeight.SemiBold)
                            Text("Напоминания, локальные события и уведомления приложения", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(if (notificationPermissionGranted) "Разрешение предоставлено" else "Разрешение не предоставлено", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (notificationPermissionGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    if (!notificationPermissionGranted) {
                        Button(onClick = onRequestNotificationPermission, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Запросить разрешение") }
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Другие разрешения не требуются", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("CarSmartLock получает телеметрию, координаты GPS и состояние автомобиля через API. Приложение не запрашивает доступ к геолокации телефона, контактам, звонкам, микрофону или файлам.", fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Открыть настройки приложения Android")
            }
        }
    }
}

@Composable
private fun ToolsHeader(title: String, subtitle: String, onBack: () -> Unit) {
    SettingsScreenHeader(title, subtitle, onBack)
}

@Composable
private fun ToolsEmptyState(title: String, description: String) {
    SettingsEmptyState(Icons.Outlined.Info, title, description)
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
    ReminderMetric.DATE -> "Дата (ДД.ММ.ГГГГ)"
    ReminderMetric.MILEAGE -> "Порог пробега, км"
    ReminderMetric.MOTOR_HOURS -> "Порог моточасов"
}

private fun ReminderMetric.placeholder(): String = when (this) {
    ReminderMetric.DATE -> "15.01.2027"
    ReminderMetric.MILEAGE -> "85000"
    ReminderMetric.MOTOR_HOURS -> "1200"
}

private fun VehicleReminder.targetLabel(): String = when (metric) {
    ReminderMetric.DATE -> runCatching { LocalDate.parse(target).format(DateTimeFormatter.ofPattern("dd.MM.uuuu")) }.getOrDefault(target)
    ReminderMetric.MILEAGE -> "$target км"
    ReminderMetric.MOTOR_HOURS -> "$target ч"
}

private fun formatTimestamp(epochSeconds: Long): String = runCatching {
    java.time.Instant.ofEpochSecond(epochSeconds).atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
}.getOrDefault("дата GPS неизвестна")

@Composable
fun DeviceSettingsOverviewScreen(
    deviceSettings: com.carsmartlock.data.source.starline.StarLineDeviceSettings?,
    state: com.carsmartlock.data.source.starline.StarLineState?,
    controlKeys: Set<String>,
    comfortOptions: List<String>,
    loading: Boolean,
    saving: Boolean,
    readOnly: Boolean = false,
    error: String?,
    onSaveRemoteStart: (StarLineRemoteStartSettings) -> Unit,
    onSaveSensors: (StarLineSensorSettings) -> Unit,
    onOpenSim: () -> Unit,
    onBack: () -> Unit
) {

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

    var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
    var expandedSettingsGroup by rememberSaveable { mutableStateOf("") }
    var expandedApiSection by rememberSaveable { mutableStateOf<String?>(null) }
    var typedEditorsExpanded by rememberSaveable { mutableStateOf(false) }
    val normalizedSearch = settingsSearchQuery.trim().lowercase()
    val matchingApiSettings = remember(deviceSettings?.values, normalizedSearch) {
        if (normalizedSearch.isBlank()) emptyList()
        else deviceSettings?.values.orEmpty().filter { setting ->
            setting.section.contains(normalizedSearch, ignoreCase = true) ||
                setting.key.contains(normalizedSearch, ignoreCase = true) ||
                setting.value.contains(normalizedSearch, ignoreCase = true)
        }.take(40)
    }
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
        "Настройка экстренного выключения режима охраны" -> "В официальном приложении есть отдельная группа. В подключённом публичном контракте нет подтверждённой структуры полей и writer-метода, поэтому CarSmartLock не отправляет произвольные значения."
        "Телематика" -> "Показываются только данные, полученные от StarLine. Для SIM/тарифов используется отдельный экран; сетевые, SMS и страховые параметры не изменяются без документированной схемы записи."
        "Настройка датчиков" -> if (deviceSettings?.sensorSettings != null) "Чувствительность ударных/наклонного датчиков можно сохранить через проверенный типизированный writer. Отключение датчиков на время автозапуска и подогревателя пока только отображается, если поля доступны." else "Данные датчиков не получены или не содержат редактируемых порогов."
        "Настройка герконов" -> if (state?.reedSensorCount != null && state.reedSensorCount > 0) "От сервера получено количество герконов: ${state.reedSensorCount}. Имена зон и параметры входов пока не представлены в типизированной модели." else "Количество и конфигурация герконов не переданы."
        else -> "Для неизвестных параметров не предусмотрена универсальная отправка JSON."
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ToolsHeader("Настройки автомобиля", "Параметры и редакторы StarLine", onBack) }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Настройки доступны только для просмотра.") }
        if (loading) item { SettingsLoadingBar() }
        if (!error.isNullOrBlank()) item { SettingsErrorCard(error) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSearchField(settingsSearchQuery) { settingsSearchQuery = it.take(80) }
                if (normalizedSearch.isNotBlank()) {
                    val matchingApiFields = deviceSettings?.values.orEmpty().count { setting ->
                        setting.section.contains(normalizedSearch, ignoreCase = true) ||
                            setting.key.contains(normalizedSearch, ignoreCase = true) ||
                            setting.value.contains(normalizedSearch, ignoreCase = true)
                    }
                    Text(
                        "Найдено: ${pluralRu(visibleOfficialMenuGroups.size, "раздел", "раздела", "разделов")} и ${pluralRu(matchingApiFields, "поле", "поля", "полей")} API",
                        modifier = Modifier.padding(start = 4.dp),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (normalizedSearch.isNotBlank()) item {
            if (matchingApiSettings.isNotEmpty()) {
                SettingsSearchResults(matchingApiSettings.map { setting ->
                    val p = StarLineSettingsPresentation.present(setting)
                    SettingsSearchHit(p.title, "${setting.section} · ${setting.key}", p.value)
                })
            } else {
                Text("Совпадений среди полученных параметров StarLine нет.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (normalizedSearch.isBlank()) item {
            val editableCount = deviceSettings?.values.orEmpty().count {
                StarLineSettingsPresentation.present(it).editorState == "Есть типизированный редактор"
            }
            SettingsSummaryCard(
                sectionCount = deviceSettings?.availableSections?.size ?: 0,
                fieldCount = deviceSettings?.values?.size ?: 0,
                editableCount = editableCount,
                hasData = deviceSettings != null
            )
        }
        if (normalizedSearch.isBlank()) item {
            val hasEditors = deviceSettings?.remoteStartSettings != null || deviceSettings?.sensorSettings != null
            SettingsGroupCard(
                icon = Icons.Outlined.Tune,
                title = "Редакторы настроек",
                status = if (hasEditors) "Автозапуск и чувствительность датчиков" else "Редакторы появятся после получения данных",
                tone = if (hasEditors) SettingTone.EDITABLE else SettingTone.MISSING,
                chips = emptyList(),
                expanded = typedEditorsExpanded,
                onToggle = { typedEditorsExpanded = !typedEditorsExpanded }
            ) {
                StarLineDeviceSettingsEditor(
                    remoteStart = deviceSettings?.remoteStartSettings,
                    sensors = deviceSettings?.sensorSettings,
                    saving = saving || readOnly,
                    readOnly = readOnly,
                    onSaveRemoteStart = onSaveRemoteStart,
                    onSaveSensors = onSaveSensors
                )
            }
        }
        item { SettingsSectionTitle("Разделы StarLine", "Нажмите на раздел, чтобы увидеть пункты и значения") }
        items(visibleOfficialMenuGroups, key = { it.first }) { (title, entries) ->
            val expanded = normalizedSearch.isNotBlank() || expandedSettingsGroup == title
            val returnedValues = settingsForGroup(title)
            val status = groupStatus(title)
            SettingsGroupCard(
                icon = groupIcon(title),
                title = title,
                status = status,
                tone = toneForStatus(status),
                chips = listOfNotNull(
                    entries.size.takeIf { it > 0 }?.let { pluralRu(it, "пункт", "пункта", "пунктов") },
                    returnedValues.size.takeIf { it > 0 }?.let { pluralRu(it, "поле API", "поля API", "полей API") }
                ),
                expanded = expanded,
                onToggle = { expandedSettingsGroup = if (expanded) "" else title }
            ) {
                if (entries.isNotEmpty()) {
                    SettingsEntriesList(entries.map { entry -> entry to entryStatus(title, entry) })
                }
                when (title) {
                    "Основные параметры" -> {
                        SettingsDataBlock("Состояние автомобиля", listOf(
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
                        val webastoFields = returnedValues.filter { it.section.contains("webasto", true) || it.section.contains("подогрев", true) }
                        if (webastoFields.isNotEmpty()) {
                            SettingsDataBlock("Предпусковой подогреватель", webastoFields.take(20).map {
                                val p = StarLineSettingsPresentation.present(it)
                                prettySettingTitle(p.title) to p.value
                            })
                        } else {
                            SettingsNote("Параметры предпускового подогревателя не получены от API.")
                        }
                    }
                    "Телематика" -> {
                        SettingsDataBlock("Связь", listOf(
                            "GSM" to state?.gsmSignalLevel?.toString(), "GPS" to state?.gpsSignalLevel?.toString(),
                            "Спутники" to state?.gpsSatellites?.toString(), "SIM/номер" to deviceSettings?.simPhoneNumber
                        ))
                        val monitoringFields = returnedValues.filter { it.section.contains("телемат", true) || it.section.contains("monitor", true) }
                        if (monitoringFields.isNotEmpty()) {
                            SettingsDataBlock("Мониторинг · только чтение", monitoringFields.take(20).map {
                                val p = StarLineSettingsPresentation.present(it)
                                prettySettingTitle(p.title) to p.value
                            })
                        } else if (deviceSettings?.monitoringSettings?.isNotEmpty() == true) {
                            SettingsDataBlock("Мониторинг · только чтение", deviceSettings.monitoringSettings.entries.take(20).map {
                                StarLineSettingsPresentation.humanize(it.key) to it.value
                            })
                        }
                        OutlinedButton(onClick = onOpenSim, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Text("Открыть SIM-карты и тарифы")
                        }
                    }
                    "Настройка экстренного выключения режима охраны" ->
                        SettingsNote("Редактирование недоступно: StarLine не передал подтверждённую схему записи.")
                    "Настройка датчиков" -> {
                        SettingsNote("Через редактор можно менять только доступные параметры чувствительности. Остальные параметры датчиков не изменяются без подтверждённой схемы.")
                        deviceSettings?.sensorSettings?.let { sensors ->
                            SettingsDataBlock("Текущая чувствительность", listOf(
                                "Предупредительный удар" to sensors.shockLight?.toString(),
                                "Тревожный удар" to sensors.shockHeavy?.toString(),
                                "Наклон" to sensors.tiltSensitivity?.toString()
                            ))
                        }
                    }
                    "Настройка герконов" ->
                        SettingsDataBlock("Герконы", listOf("Количество" to state?.reedSensorCount?.takeIf { it > 0 }?.toString()))
                }
                if (returnedValues.isNotEmpty()) {
                    SettingsFieldsBlock(groupKey = "group:$title", fields = returnedValues.toFieldUi())
                } else {
                    SettingsNote("StarLine API не вернул параметры этой группы.")
                }
            }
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
            item { SettingsSectionTitle("Другие параметры", "Значения, которые StarLine передал вне основных разделов") }
            items(settingGroups, key = { "api:" + it.first }) { (section, values) ->
                val expanded = normalizedSearch.isNotBlank() || expandedApiSection == section
                SettingsGroupCard(
                    icon = Icons.Outlined.Storage,
                    title = section,
                    status = "Данные получены от StarLine",
                    tone = SettingTone.OK,
                    chips = listOf(pluralRu(values.size, "значение", "значения", "значений")),
                    expanded = expanded,
                    onToggle = { expandedApiSection = if (expanded) null else section }
                ) {
                    SettingsFieldsBlock(groupKey = "api:$section", fields = values.toFieldUi(), initiallyExpanded = true)
                }
            }
        }
        if (normalizedSearch.isNotEmpty() && visibleOfficialMenuGroups.isEmpty() && settingGroups.isEmpty()) {
            item { Text("По запросу ничего не найдено среди групп и значений, полученных от StarLine.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item {
            SettingsNote("Показаны подтверждённые значения и все основные разделы StarLine. Изменения настроек включаются только по проверенному публичному контракту, неподдерживаемые параметры не отправляются.")
        }
    }
}

@Composable
fun SmartComfortOverviewScreen(
    state: com.carsmartlock.data.source.starline.StarLineState?,
    comfortOptions: List<StarLineSmartComfortOption>,
    onBack: () -> Unit,
    onSave: (List<StarLineSmartComfortOption>) -> Unit,
    onRefresh: () -> Unit = {},
    loading: Boolean,
    saving: Boolean,
    readOnly: Boolean = false,
    webastoAvailable: Boolean = false,
    webastoEnableAvailable: Boolean = webastoAvailable,
    webastoDisableAvailable: Boolean = webastoAvailable,
    onWebastoCommand: (com.carsmartlock.data.source.starline.StarLineCommand) -> Unit = {},
    error: String?,
    saveMessage: String? = null,
    tenetConnector: TenetConnector? = null,
    tenetSnapshot: VehicleSnapshot? = null,
    tenetClimateBusy: Boolean = false,
    climatePreferencesScope: String? = null,
    tenetClimateOwnsClimate: Boolean = false,
    tenetClimateBlockedReason: String? = null,
    onTenetClimatePlan: (List<TenetIovAction>) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    LaunchedEffect(Unit) { currentOnRefresh() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) currentOnRefresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var draft by remember(comfortOptions) { mutableStateOf(comfortOptions) }
    var confirmSave by remember { mutableStateOf(false) }
    val changed = comfortOptions.isNotEmpty() && draft != comfortOptions
    val rawStarLineClimateTemperature = draft.firstOrNull { it.id == "eng_climate_cfg" }
        ?.modifier?.value?.toFloat()?.takeIf { it.isFinite() }
    val starLineClimateTemperature = rawStarLineClimateTemperature?.let { value ->
        if (tenetConnector != null) value.coerceIn(16f, 32f) else value.takeIf { it in 16f..32f }
    }

    fun updateStarLineClimateTemperature(value: Float) {
        val rounded = value.toInt().coerceIn(16, 32)
        draft = draft.map { option ->
            if (option.id == "eng_climate_cfg" && option.modifier != null) {
                option.copy(modifier = option.modifier.copy(value = rounded))
            } else option
        }
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ToolsHeader("Умный комфорт", "Подогревы, вентиляция и климат автомобиля", onBack) }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Опции комфорта доступны только для просмотра.") }
        if (tenetClimateOwnsClimate) item {
            Text(
                "В объединённом режиме климатом управляет TENET IOV. Чтобы не запускать одни и те же подогревы двумя системами, ранее включённые автофункции StarLine можно только отключить. Общую уставку eng_climate_cfg можно синхронизировать через ползунок выше.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Text(
                "Переключатели сохраняют настройки Smart Comfort. Подогревы обычно включаются при запуске двигателя; при работающем двигателе изменения могут применяться сразу. Работа зависит от поддержки автомобиля и настройки CAN.",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!saveMessage.isNullOrBlank()) {
            item {
                Text(saveMessage, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            ToolsDataCard("ТЕКУЩИЕ ПАРАМЕТРЫ", listOf(
                "Температура салона" to state?.cabinTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Температура двигателя" to state?.engineTemperatureCelsius?.let { "${"%.1f".format(it)} °C" },
                "Настройки Smart Comfort" to comfortOptions.takeIf { it.isNotEmpty() }
                    ?.let { options -> if (options.any { it.enabled }) "Включены" else "Выключены" },
                "Статус Smart Comfort по телеметрии" to state?.smartComfortActive
                    ?.let { if (it) "Включен" else "Выключен" },
                "Предпусковой подогреватель" to state?.webastoActive?.let { if (it) "Включён" else "Выключен" }
            ))
        }
        item {
            Text(
                "API подтверждает настройки и общий статус Smart Comfort, но не показывает отдельно, работают ли подогревы сидений, руля и стёкол.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (webastoAvailable) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Предпусковой подогреватель (Webasto)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Это отдельный отопитель для предварительного прогрева автомобиля. Он не является подогревом сидений, руля или стёкол.", fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(when (state?.webastoActive) { true -> "Сейчас включён"; false -> "Сейчас выключен"; null -> "Состояние не получено" }, modifier = Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            when (state?.webastoActive) {
                                true -> if (webastoDisableAvailable) {
                                    OutlinedButton(onClick = { onWebastoCommand(com.carsmartlock.data.source.starline.StarLineCommand.WEBASTO_DISABLE) }, enabled = !saving && !readOnly, shape = RoundedCornerShape(12.dp)) { Text("Выключить") }
                                } else {
                                    Text("Команда выключения не объявлена этим блоком.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                false -> if (tenetClimateOwnsClimate) {
                                    Text("Запуск через StarLine отключён: климатом управляет TENET IOV.", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                } else if (webastoEnableAvailable) {
                                    Button(onClick = { onWebastoCommand(com.carsmartlock.data.source.starline.StarLineCommand.WEBASTO_ENABLE) }, enabled = !saving && !readOnly && state.isOnline != false, shape = RoundedCornerShape(12.dp)) { Text("Включить") }
                                } else {
                                    Text("Команда включения не объявлена этим блоком.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                null -> Text(
                                    if (tenetClimateOwnsClimate) "Состояние не подтверждено; второй источник климата заблокирован." else "Нет данных",
                                    fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val totalComfortOptions = comfortOptions.countedStarLineComfortOptionCount() + if (tenetConnector != null) TENET_CLIMATE_OPTION_COUNT else 0
                Text("Опции устройства ($totalComfortOptions шт.)", modifier = Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (loading) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
            }
        }
        if (!error.isNullOrBlank()) item { Text(error, fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
        if (comfortOptions.isEmpty()) {
            item { ToolsEmptyState("Нет списка опций", "StarLine API не вернул supported_comfort_options для выбранного устройства. Управление не отображается, пока нет списка и идентификаторов опций.") }
        } else {
            items(draft, key = { it.id }) { option ->
                val original = comfortOptions.firstOrNull { it.id == option.id }
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(option.name ?: option.id, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(option.group ?: "Функция автомобиля", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val isDuplicateClimateActuator = option.isClimateActuatorSetting()
                            Switch(
                                checked = option.enabled,
                                onCheckedChange = { enabled ->
                                    if (!tenetClimateOwnsClimate || !isDuplicateClimateActuator || !enabled) {
                                        draft = draft.map { if (it.id == option.id) it.copy(enabled = enabled) else it }
                                    }
                                },
                                enabled = !saving && !readOnly && (!tenetClimateOwnsClimate || !isDuplicateClimateActuator || option.enabled)
                            )
                        }
                        option.modifier?.let { modifier ->
                            if (modifier.min != null && modifier.max != null && modifier.max > modifier.min &&
                                (modifier.type.isNullOrBlank() || modifier.type in setOf("int", "integer", "number", "range", "slider"))) {
                                val sourceMinValue = modifier.min
                                val sourceMaxValue = modifier.max
                                val isSharedClimateTemperature = tenetConnector != null && option.id == "eng_climate_cfg"
                                val minValue = if (isSharedClimateTemperature) maxOf(sourceMinValue, 16) else sourceMinValue
                                val maxValue = if (isSharedClimateTemperature) minOf(sourceMaxValue, 32) else sourceMaxValue
                                val step = if (isSharedClimateTemperature) 1 else (modifier.step ?: 1).coerceAtLeast(1)
                                if (minValue < maxValue) {
                                    val value = (modifier.value ?: minValue).coerceIn(minValue, maxValue)
                                    Text("Значение: $value · диапазон $minValue–$maxValue · шаг $step", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        enabled = !saving && !readOnly && (!tenetClimateOwnsClimate || option.id == "eng_climate_cfg")
                                    )
                                } else {
                                    Text("Общий диапазон температуры StarLine и TENET не пересекается; синхронное управление недоступно.", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                                }
                                if (tenetConnector != null && option.id == "eng_climate_cfg") {
                                    Text(
                                        "Уставка StarLine. Ползунок TENET ниже синхронизирован с этим значением: изменение любого из двух обновляет второй. Для записи в StarLine нажми «Сохранить настройки комфорта».",
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else if (modifier.value != null || modifier.type != null) {
                                Text("Дополнительный параметр: ${modifier.value ?: "—"} · тип ${modifier.type ?: "не указан"}. Изменение отключено: формат не подтверждён.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (original == null) Text("Параметр не был в исходном каталоге. Сохранение отключено.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            item {
                Button(onClick = { confirmSave = true }, enabled = changed && !loading && !saving && !readOnly, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                    Text(if (saving) "Сохраняем…" else "Сохранить настройки комфорта")
                }
            }
        }
        if (tenetConnector != null) {
            item {
                Text(
                    "ФУНКЦИИ TENET IOV",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Text(
                    if (starLineClimateTemperature != null) {
                        "Ниже расположены штатные функции TENET. Уставка StarLine и температура TENET синхронизируются; изменение ползунка TENET обновляет значение StarLine выше."
                    } else {
                        "Ниже расположены штатные функции TENET. Уставка TENET хранится отдельно, пока StarLine не передаст подтверждённое значение eng_climate_cfg."
                    },
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                TenetIovClimateControls(
                    connector = tenetConnector,
                    snapshot = tenetSnapshot,
                    busy = tenetClimateBusy,
                    preferredTemperatureCelsius = starLineClimateTemperature,
                    onTemperatureChanged = ::updateStarLineClimateTemperature,
                    climatePreferencesScope = climatePreferencesScope,
                    actuationBlockedReason = tenetClimateBlockedReason,
                    onClimatePlan = onTenetClimatePlan
                )
            }
        }
    }
    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("Изменить настройки комфорта?") },
            text = { Text("CarSmartLock отправит настройки выбранных CAN-опций в StarLine и проверит ответ повторным чтением.") },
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
    AutoClearTransientMessage(validation) { validation = null }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SettingsCardTitle("АВТОЗАПУСК И ПОДОГРЕВ")
                if (remoteStart == null) {
                    Text("Настройки удалённого запуска не получены. Обнови сведения устройства.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Автоматические режимы разрешены", fontSize = 14.sp)
                            Text("Параметр enabled из settings v4", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = enabled == true, onCheckedChange = { enabled = it }, enabled = !saving && !readOnly && remoteStart.enabled != null)
                    }
                    OutlinedTextField(warmUp, { warmUp = it.filter(Char::isDigit).take(1); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Время работы двигателя: 1=10 мин, 2=20, 3=30, 4=без ограничения") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly && remoteStart.warmUp != null)
                    OutlinedTextField(period, { period = it.filter(Char::isDigit).take(2); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Периодический запуск, часы: 0 или 2–24") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly && remoteStart.periodStart != null)
                    OutlinedTextField(temperature, { temperature = it.filter { ch -> ch.isDigit() || ch == '-' }.take(4); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Порог температуры двигателя, °C: 0 или −27…−3") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !saving && !readOnly && remoteStart.tempStart != null)
                    OutlinedTextField(battery, { battery = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5); validation = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Порог АКБ, В: 0 или ${remoteStart.batteryStartMin ?: 11.7}–${remoteStart.batteryStartMax ?: 12.3}") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, enabled = !saving && !readOnly && remoteStart.batteryStart != null)
                    if (timersSpecified) {
                        SettingsCardTitle("РАСПИСАНИЕ")
                        timers.forEachIndexed { index, timer ->
                            var active by remember(timer, index) { mutableStateOf(timer.active) }
                            var hour by remember(timer, index) { mutableStateOf(timer.hour?.toString().orEmpty()) }
                            var minute by remember(timer, index) { mutableStateOf(timer.minute?.toString().orEmpty()) }
                            var weekdays by remember(timer, index) { mutableStateOf(timer.weekdays.joinToString(",")) }
                            Text("Таймер ${index + 1}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Активен", modifier = Modifier.weight(1f), fontSize = 13.sp)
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
                        if (timers.isEmpty()) Text("Все таймеры удалены. При сохранении будет отправлен пустой список — расписание будет очищено.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("Расписание не изменяется: сервер не передал массив времени, поэтому CarSmartLock не может безопасно добавлять или очищать таймеры.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    remoteStart.exists?.let { Text("Поддержка автозапуска по данным блока: ${if (it) "есть" else "нет"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    remoteStart.clockStart?.let { Text("clock_start (код StarLine, только чтение): $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    remoteStart.nextStart?.let { Text("next_start (значение API, только чтение): $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (!validation.isNullOrBlank()) Text(validation.orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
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
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = settingsCardBorder()) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsCardTitle("ЧУВСТВИТЕЛЬНОСТЬ ДАТЧИКОВ")
                if (sensorDraft == null) {
                    Text("Пороговые значения датчиков не получены из StarLine.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    @Composable
                    fun sensorSlider(title: String, current: Int?, update: (Int) -> Unit) {
                        if (current != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                Text(current.toString(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(value = current.toFloat(), onValueChange = { update(it.toInt().coerceIn(0, 14)) }, valueRange = 0f..14f, steps = 13, enabled = !saving && !readOnly)
                        } else Text("$title: не передано устройством", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        AlertDialog(onDismissRequest = { confirmSensors = false }, title = { Text("Сохранить чувствительность датчиков?") }, text = { Text("Изменятся реальные пороги датчиков охранной системы. После записи CarSmartLock проверит значения повторным чтением.") }, confirmButton = { Button(onClick = { confirmSensors = false; onSaveSensors(sensorDraft!!) }) { Text("Подтвердить") } }, dismissButton = { TextButton(onClick = { confirmSensors = false }) { Text("Отмена") } })
    }
}

@Composable
private fun ToolsDataCard(title: String, rows: List<Pair<String, String?>>) {
    SettingsCard(spacing = 4.dp) {
        SettingsCardTitle(title)
        rows.forEach { (label, value) -> SettingsInfoRow(label, value) }
    }
}
