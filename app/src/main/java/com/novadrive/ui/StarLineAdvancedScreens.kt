package com.novadrive.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.data.source.starline.StarLineObdReport
import com.novadrive.data.source.starline.StarLineSimBalance
import com.novadrive.data.source.starline.StarLineState
import com.novadrive.data.source.starline.StarLineTrack
import com.novadrive.data.source.starline.StarLineTrackPoint
import com.novadrive.security.AndroidSecretVault
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun StarLineObdScreen(
    report: StarLineObdReport?,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { AdvancedHeader("OBD и ошибки DTC", "Данные ЭБУ, если они передаются через CAN/OBD", onBack) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    report?.fetchedAtEpochSeconds?.let { "Обновлено: ${formatAdvancedTime(it)}" } ?: "OBD-данные ещё не загружены",
                    modifier = Modifier.weight(1f),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onRefresh, enabled = !loading) {
                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (loading) "Загрузка…" else "Запросить")
                }
            }
        }
        if (!error.isNullOrBlank()) item { AdvancedMessage(error, isError = true) }
        if (report == null) {
            item { AdvancedEmpty("Нет отчёта OBD", "Нажми «Запросить». NovaDrive выполнит отдельные чтения OBD-параметров и списка ошибок. Автоматический опрос не запускается.") }
        } else {
            item {
                AdvancedDataCard("ПАРАМЕТРЫ ЭБУ", listOf(
                    "Уровень топлива" to report.fuel?.let { formatMetric(it.value, it.unit) },
                    "Пробег OBD" to report.mileage?.let { formatMetric(it.value, it.unit) },
                    "Счётчик ошибок в параметрах" to report.errorCount?.toString(),
                    "Обновление топлива" to report.fuel?.updatedAtEpochSeconds?.let(::formatAdvancedTime),
                    "Обновление пробега" to report.mileage?.updatedAtEpochSeconds?.let(::formatAdvancedTime),
                    "Минимальная версия прошивки" to report.minimumFirmwareVersion
                ))
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("КОДЫ НЕИСПРАВНОСТЕЙ", modifier = Modifier.weight(1f), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("${report.errors.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (report.errors.isEmpty()) {
                item {
                    AdvancedMessage(
                        when {
                            !report.errorListAvailable -> report.errorsError ?: "Список DTC не получен. Это не означает, что ошибок нет."
                            report.errorCount != null && report.errorCount > 0 -> "Счётчик OBD сообщает ${report.errorCount} ошибк(и), но отдельный список кодов пуст."
                            else -> "В полученном списке StarLine нет DTC-кодов. Полная диагностика всех блоков автомобиля этим не подтверждается."
                        },
                        isError = !report.errorListAvailable || (report.errorCount ?: 0) > 0
                    )
                }
            } else {
                items(report.errors) { dtc ->
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(dtc.code ?: "DTC без кода", modifier = Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                dtc.warningLevel?.let { Text("Уровень $it", fontSize = 10.sp, color = MaterialTheme.colorScheme.error) }
                            }
                            Text(dtc.descriptionRu ?: dtc.descriptionEn ?: "Описание не предоставлено StarLine", fontSize = 12.sp)
                            dtc.descriptionEn?.takeIf { !dtc.descriptionRu.isNullOrBlank() }?.let {
                                Text(it, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            dtc.occurredAtEpochSeconds?.let { Text("Время: ${formatAdvancedTime(it)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
            if (!report.paramsError.isNullOrBlank()) item { AdvancedMessage("Параметры OBD: ${report.paramsError}", isError = true) }
            if (!report.errorsError.isNullOrBlank()) item { AdvancedMessage("Список DTC: ${report.errorsError}", isError = true) }
        }
        item {
            AdvancedMessage(
                "Важно: StarLine может обновлять OBD с задержкой и отдаёт только поддерживаемые автомобилем параметры. NovaDrive не очищает коды и не запускает сервисные диагностические процедуры.",
                isError = false
            )
        }
    }
}

@Composable
fun StarLineTrackReplayScreen(
    track: StarLineTrack?,
    loading: Boolean,
    error: String?,
    onLoadDay: (LocalDate) -> Unit,
    onBack: () -> Unit
) {
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPointIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(track?.fetchedAtEpochSeconds, track?.points?.size) { selectedPointIndex = 0 }
    val points = track?.points.orEmpty()
    val safeIndex = selectedPointIndex.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val selected = points.getOrNull(safeIndex)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { AdvancedHeader("Маршруты", "Загрузка и покадровый просмотр GPS-трека StarLine", onBack) }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("ВЫБРАТЬ ДЕНЬ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it; validation = null },
                        label = { Text("Дата, ГГГГ-ММ-ДД") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    validation?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                    Button(
                        onClick = {
                            val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                            when {
                                date == null -> validation = "Введи дату в формате ГГГГ-ММ-ДД."
                                date.isAfter(LocalDate.now()) -> validation = "Нельзя запросить будущий день."
                                date.isBefore(LocalDate.now().minusDays(90)) -> validation = "Для одного запроса доступен период не старше 90 дней."
                                else -> { validation = null; onLoadDay(date) }
                            }
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text(if (loading) "Загружаем маршрут…" else "Загрузить маршрут за день") }
                    Text("Запрашивается максимум 24 часа за один вызов API. Загрузка выполняется только по нажатию.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!error.isNullOrBlank()) item { AdvancedMessage(error, isError = true) }
        if (track != null) {
            item {
                AdvancedDataCard("ОТЧЁТ ПО ТРЕКУ", listOf(
                    "GPS-точек" to track.points.size.toString(),
                    "Начало периода" to formatAdvancedTime(track.beginEpochSeconds),
                    "Конец периода" to formatAdvancedTime(track.endEpochSeconds),
                    "Длина маршрута" to track.distanceKm?.let { "${"%.2f".format(it)} км" },
                    "Длительность" to track.durationSeconds?.let(::formatDuration),
                    "Получено" to formatAdvancedTime(track.fetchedAtEpochSeconds)
                ))
            }
            if (points.size >= 2) {
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("СХЕМА МАРШРУТА", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            TrackPolyline(points = points, selectedIndex = safeIndex, modifier = Modifier.fillMaxWidth().height(220.dp))
                            Text("Положение ${safeIndex + 1} из ${points.size}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Slider(
                                value = safeIndex.toFloat(),
                                onValueChange = { selectedPointIndex = it.toInt().coerceIn(0, points.lastIndex) },
                                valueRange = 0f..points.lastIndex.toFloat()
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = { selectedPointIndex = 0 }, enabled = safeIndex > 0) { Text("В начало") }
                                TextButton(onClick = { selectedPointIndex = points.lastIndex }, enabled = safeIndex < points.lastIndex) { Text("В конец") }
                            }
                            selected?.let { TrackPointDetails(it, safeIndex == 0, safeIndex == points.lastIndex) }
                        }
                    }
                }
            } else {
                item { AdvancedEmpty("Точки маршрута не распознаны", "Запрос завершился, но ответ StarLine не содержит координат в известных форматах. Я не буду рисовать фиктивный маршрут. Нужен обезличенный пример ответа A97, чтобы расширить сопоставление.") }
            }
        } else {
            item { AdvancedEmpty("Маршрут ещё не загружен", "Выбери дату и запроси GPS-трек. После загрузки появится линия движения и ползунок воспроизведения по точкам.") }
        }
    }
}

@Composable
fun SimManagementOverviewScreen(
    deviceName: String?,
    phoneNumber: String?,
    balance: StarLineSimBalance?,
    onRequestBalance: () -> Unit,
    loading: Boolean,
    onBack: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { AdvancedHeader("SIM-карта и связь", deviceName ?: "StarLine", onBack) }
        item {
            AdvancedDataCard("ДАННЫЕ SIM, ПОЛУЧЕННЫЕ ОТ API", listOf(
                "Номер" to phoneNumber,
                "Оператор" to balance?.operator,
                "Баланс" to balance?.value?.let { value -> "${"%.2f".format(value)} ${balance.currency.orEmpty()}".trim() },
                "Статус баланса" to balance?.state,
                "Номер слота" to balance?.slot?.toString(),
                "Последнее обновление" to balance?.updatedAtEpochSeconds?.let(::formatAdvancedTime)
            ))
        }
        item {
            Button(onClick = onRequestBalance, enabled = !loading, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Outlined.SimCard, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(if (loading) "Запрос отправляется…" else "Запросить баланс SIM")
            }
        }
        item {
            AdvancedMessage(
                "Текущий API-ответ содержит один общий номер телефона и один объект баланса. NovaDrive пока не получил достоверное сопоставление SIM1/SIM2, отдельное переключение слотов или тарифные команды. Поэтому второй слот не отображается как подтверждённый и не предлагается к изменению.",
                isError = false
            )
        }
    }
}

@Composable
fun DeviceAccessCodesScreen(
    vault: AndroidSecretVault,
    deviceId: String?,
    onBack: () -> Unit
) {
    val hasDevice = !deviceId.isNullOrBlank()
    val suffix = remember(deviceId) { digestKey(deviceId.orEmpty()).take(20) }
    val serviceKey = "novadrive.device_codes.$suffix.service"
    val emergencyKey = "novadrive.device_codes.$suffix.emergency"
    // Secrets deliberately use remember(), not rememberSaveable(): do not put
    // raw access codes into Android's saved-instance-state Bundle.
    var serviceCode by remember(suffix) { mutableStateOf(if (hasDevice) vault.get(serviceKey).orEmpty() else "") }
    var emergencyCode by remember(suffix) { mutableStateOf(if (hasDevice) vault.get(emergencyKey).orEmpty() else "") }
    var serviceVisible by remember { mutableStateOf(false) }
    var emergencyVisible by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { AdvancedHeader("Коды доступа", "Локальное защищённое хранилище NovaDrive", onBack) }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("СЕРВИСНЫЙ КОД", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    OutlinedTextField(
                        value = serviceCode,
                        onValueChange = { serviceCode = it; savedMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Сервисный код") },
                        singleLine = true,
                        visualTransformation = if (serviceVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        enabled = hasDevice,
                        trailingIcon = { IconButton(onClick = { serviceVisible = !serviceVisible }, enabled = hasDevice) { Icon(if (serviceVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Показать или скрыть") } }
                    )
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("ЭКСТРЕННЫЙ КОД", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    OutlinedTextField(
                        value = emergencyCode,
                        onValueChange = { emergencyCode = it; savedMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Экстренный код") },
                        singleLine = true,
                        visualTransformation = if (emergencyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        enabled = hasDevice,
                        trailingIcon = { IconButton(onClick = { emergencyVisible = !emergencyVisible }, enabled = hasDevice) { Icon(if (emergencyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Показать или скрыть") } }
                    )
                }
            }
        }
        item {
            Button(
                onClick = {
                    if (serviceCode.isBlank()) vault.remove(serviceKey) else vault.put(serviceKey, serviceCode.trim())
                    if (emergencyCode.isBlank()) vault.remove(emergencyKey) else vault.put(emergencyKey, emergencyCode.trim())
                    serviceVisible = false
                    emergencyVisible = false
                    savedMessage = "Коды сохранены в зашифрованном локальном хранилище."
                },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), enabled = hasDevice
            ) { Text("Сохранить коды") }
            savedMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp) }
        }
        item {
            OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), enabled = hasDevice) {
                Text("Удалить сохранённые коды")
            }
        }
        item {
            AdvancedMessage(
                if (hasDevice) "Коды хранятся только на этом телефоне с шифрованием Android Keystore. Они не отправляются в StarLine API, не синхронизируются с облаком и не включаются в диагностические логи. Не передавай их другим людям."
                else "Сначала подключи StarLine и выбери устройство. Это нужно, чтобы сохранить коды отдельно для правильного блока.",
                isError = !hasDevice
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить локальные коды?") },
            text = { Text("Будут удалены только сохранённые в NovaDrive значения для выбранного устройства. Данные в самом блоке StarLine не изменятся.") },
            confirmButton = {
                TextButton(onClick = {
                    vault.remove(serviceKey)
                    vault.remove(emergencyKey)
                    serviceCode = ""
                    emergencyCode = ""
                    savedMessage = "Локальные коды удалены."
                    confirmDelete = false
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun TrackPolyline(points: List<StarLineTrackPoint>, selectedIndex: Int, modifier: Modifier = Modifier) {
    val strokeColor = MaterialTheme.colorScheme.primary
    val markerColor = MaterialTheme.colorScheme.tertiary
    val startColor = MaterialTheme.colorScheme.secondary
    val selectedColor = MaterialTheme.colorScheme.error
    Canvas(modifier = modifier) {
        if (points.isEmpty()) return@Canvas
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.000001)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.000001)
        val inset = 18f
        val usableWidth = (size.width - inset * 2).coerceAtLeast(1f)
        val usableHeight = (size.height - inset * 2).coerceAtLeast(1f)
        fun toOffset(point: StarLineTrackPoint): Offset {
            val x = inset + ((point.longitude - minLon) / lonSpan).toFloat() * usableWidth
            val y = size.height - inset - ((point.latitude - minLat) / latSpan).toFloat() * usableHeight
            return Offset(x, y)
        }
        val path = Path()
        points.forEachIndexed { index, point ->
            val offset = toOffset(point)
            if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
        }
        drawPath(path, strokeColor, style = Stroke(width = 5f))
        drawCircle(startColor, radius = 8f, center = toOffset(points.first()))
        drawCircle(markerColor, radius = 9f, center = toOffset(points.last()))
        points.getOrNull(selectedIndex)?.let { drawCircle(selectedColor, radius = 11f, center = toOffset(it)) }
    }
}

@Composable
private fun TrackPointDetails(point: StarLineTrackPoint, isStart: Boolean, isEnd: Boolean) {
    AdvancedDataCard("ТЕКУЩАЯ GPS-ТОЧКА", listOf(
        "Широта" to "${"%.6f".format(point.latitude)}",
        "Долгота" to "${"%.6f".format(point.longitude)}",
        "Время" to point.timestampEpochSeconds?.let(::formatAdvancedTime),
        "Направление" to point.directionDegrees?.let { "${"%.0f".format(it)}°" },
        "Метка" to when { isStart -> "Начало маршрута"; isEnd -> "Конец маршрута"; else -> "В пути" }
    ))
}

@Composable
private fun AdvancedHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Назад") }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun AdvancedDataCard(title: String, rows: List<Pair<String, String?>>) {
    Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(label, modifier = Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value ?: "Нет данных", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun AdvancedMessage(message: String, isError: Boolean) {
    Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text(
            message,
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AdvancedEmpty(title: String, description: String) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.Map, null, modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(description, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatMetric(value: Double?, unit: String?): String? = value?.let {
    val number = if (it % 1.0 == 0.0) it.toLong().toString() else "%.1f".format(it)
    if (unit.isNullOrBlank()) number else "$number $unit"
}

private fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) "${hours} ч ${minutes} мин" else "${minutes} мин"
}

private fun formatAdvancedTime(epochSeconds: Long): String = runCatching {
    Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
}.getOrDefault("время неизвестно")

private fun digestKey(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it) }
