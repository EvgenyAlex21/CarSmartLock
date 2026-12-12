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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.data.source.starline.StarLineObdReport
import com.novadrive.data.source.starline.StarLineSimBalance
import com.novadrive.data.source.starline.StarLineSimSlot
import com.novadrive.data.source.starline.StarLineSimTariffCatalog
import com.novadrive.data.source.starline.StarLineTariffOption
import com.novadrive.data.source.starline.StarLinePushConfig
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
            item { AdvancedEmpty("Нет отчёта OBD", "Нажми «Запросить». NovaDrive обойдёт локальный трёхчасовой кэш и запросит текущий снимок параметров и DTC у StarLine. Это не запускает диагностическую сессию ЭБУ напрямую.") }
        } else {
            item {
                AdvancedDataCard("ПАРАМЕТРЫ ЭБУ", listOf(
                    "Уровень топлива" to report.fuel?.let { formatMetric(it.value, it.unit) },
                    "Пробег OBD" to report.mileage?.let { formatMetric(it.value, it.unit) },
                    "Счётчик ошибок в параметрах" to report.errorCount?.toString(),
                    "Обновление счётчика ошибок" to report.errorCountUpdatedAtEpochSeconds?.let(::formatAdvancedTime),
                    "Ответ API получен" to formatAdvancedTime(report.fetchedAtEpochSeconds),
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
                            else -> "В последнем полученном списке StarLine нет DTC-кодов. Это снимок сервера, а не мгновенная проверка всех ЭБУ: сам блок опрашивает ошибки во время поездки. Полная диагностика всех блоков автомобиля этим не подтверждается."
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
                "Как обновляются DTC: по разъяснению техподдержки StarLine, блок опрашивает коды ошибок во время поездки, когда движение определяется по GPS/ГЛОНАСС. Кнопка «Запросить» обходит локальный кэш NovaDrive и перечитывает серверный снимок, но не запускает диагностику ЭБУ немедленно. Полученные ошибки могут оставаться в списке до следующего ответа ЭБУ без ошибок. Чтобы беречь лимит API, ручные запросы ограничены интервалом 90 секунд. NovaDrive не очищает коды и не запускает сервисные диагностические процедуры.",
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
    var exportMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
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
                val speedSamples = points.mapNotNull { it.speedValue }
                val maxSpeed = speedSamples.maxOrNull()
                val stopPoints = points.filter { it.nodeType == "STOP" }
                AdvancedDataCard("ОТЧЁТ ПО ТРЕКУ", listOf(
                    "GPS-точек" to track.points.size.toString(),
                    "Остановок StarLine" to stopPoints.size.toString(),
                    "Начало периода" to formatAdvancedTime(track.beginEpochSeconds),
                    "Конец периода" to formatAdvancedTime(track.endEpochSeconds),
                    "Длина маршрута" to track.distanceKm?.let { "${"%.2f".format(it)} км" },
                    "Длительность" to track.durationSeconds?.let(::formatDuration),
                    "Максимальная скорость (как передал StarLine)" to maxSpeed?.let { value ->
                        "${"%.0f".format(value)}${points.firstNotNullOfOrNull { it.speedUnit }?.let { " $it" }.orEmpty()}"
                    },
                    "Получено" to formatAdvancedTime(track.fetchedAtEpochSeconds)
                ))
            }
            if (stopPoints.isNotEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("ОСТАНОВКИ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            stopPoints.forEachIndexed { index, stop ->
                                Text(
                                    buildString {
                                        append("${index + 1}. ")
                                        append(stop.timestampEpochSeconds?.let(::formatAdvancedTime) ?: "Время не передано")
                                        stop.waitingTimeRaw?.let { append(" · waiting_time=$it") }
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("waiting_time показан как исходное значение StarLine; единица не выводится без подтверждения.", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (points.size >= 2) {
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("МАРШРУТ НА КАРТЕ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            StarLineTrackMapView(points = points, selectedIndex = safeIndex, modifier = Modifier.fillMaxWidth())
                            Text("Офлайн-схема GPS-трека", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(
                                onClick = {
                                    fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""
                                    val rows = buildString {
                                        appendLine("latitude,longitude,timestamp_iso,direction_deg,speed_raw,speed_unit,node_type,waiting_time_raw")
                                        points.forEach { point ->
                                            append(listOf(
                                                point.latitude.toString(), point.longitude.toString(),
                                                point.timestampEpochSeconds?.let { Instant.ofEpochSecond(it).toString() }.orEmpty(),
                                                point.directionDegrees?.toString().orEmpty(), point.speedValue?.toString().orEmpty(),
                                                point.speedUnit.orEmpty(), point.nodeType.orEmpty(), point.waitingTimeRaw?.toString().orEmpty()
                                            ).joinToString(",") { csv(it) })
                                            append('\n')
                                        }
                                    }
                                    clipboard.setText(AnnotatedString(rows))
                                    exportMessage = "CSV с ${points.size} GPS-точками скопирован. Неизвестные единицы сохранены как исходные значения."
                                },
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                            ) { Text("Скопировать GPS-трек в CSV") }
                            exportMessage?.let { Text(it, fontSize = 10.sp, color = MaterialTheme.colorScheme.primary) }
                            TrackPolyline(points = points, selectedIndex = safeIndex, modifier = Modifier.fillMaxWidth().height(170.dp))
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
    simSlots: List<StarLineSimSlot>,
    balance: StarLineSimBalance?,
    tariffCatalog: StarLineSimTariffCatalog?,
    tariffsLoading: Boolean,
    tariffConnectBusy: Boolean,
    tariffConnectMessage: String?,
    onLoadTariffs: () -> Unit,
    onConnectTariff: (Int, String, String) -> Unit,
    onRequestBalance: (Int) -> Unit,
    loading: Boolean,
    simSaving: Boolean,
    readOnly: Boolean = false,
    simSaveMessage: String?,
    onSaveSimSlots: (List<StarLineSimSlot>, String?) -> Unit,
    onBack: () -> Unit
) {
    var editedSlots by remember(simSlots) { mutableStateOf(simSlots) }
    var editedPhoneNumber by remember(phoneNumber) { mutableStateOf(phoneNumber.orEmpty()) }
    var confirmSaveSlots by remember { mutableStateOf(false) }
    var pendingTariffSlot by remember { mutableIntStateOf(0) }
    var pendingTariffPhone by remember { mutableStateOf("") }
    var pendingTariff by remember { mutableStateOf<StarLineTariffOption?>(null) }
    val simNumbersChanged = editedSlots != simSlots || editedPhoneNumber.trim() != phoneNumber.orEmpty().trim()
    val sim1Available = simSlots.any { it.slot == 1 } || !phoneNumber.isNullOrBlank()
    val sim2Available = simSlots.any { it.slot == 2 } || tariffCatalog?.supportedSlots?.any { it.slot == 2 } == true || balance?.slot == 2
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { AdvancedHeader("SIM-карты и связь", deviceName ?: "StarLine", onBack) }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Информация SIM доступна для чтения; редактирование номеров и запросы командой отключены.") }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("ОСНОВНОЙ НОМЕР УСТРОЙСТВА", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = editedPhoneNumber,
                        onValueChange = { editedPhoneNumber = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Номер телефона") },
                        supportingText = { Text("Поле tel профиля StarLine; не путать с отдельными слотами sim_info.") },
                        singleLine = true,
                        enabled = !simSaving && !readOnly
                    )
                }
            }
        }
        if (simSlots.isNotEmpty()) {
            items(simSlots) { slot ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("SIM${slot.slot}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        val editedNumber = editedSlots.firstOrNull { it.slot == slot.slot }?.phoneNumber.orEmpty()
                        OutlinedTextField(
                            value = editedNumber,
                            onValueChange = { value -> editedSlots = editedSlots.map { if (it.slot == slot.slot) it.copy(phoneNumber = value) else it } },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Номер SIM${slot.slot}") },
                            supportingText = { Text("Значение из sim_info; сохранение отправит обновлённый профиль устройства") },
                            singleLine = true,
                            enabled = !simSaving && !readOnly
                        )
                        OutlinedButton(onClick = { onRequestBalance(slot.slot) }, enabled = !loading && !readOnly, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Text(if (loading) "Запрос…" else "Запросить баланс SIM${slot.slot}", fontSize = 11.sp)
                        }
                    }
                }
            }
        } else {
            item { AdvancedEmpty("Слоты SIM не переданы", "Профиль StarLine не вернул sim_info. NovaDrive не добавляет вымышленные SIM-слоты; доступен только основной номер устройства.") }
        }
        item {
            Button(onClick = { confirmSaveSlots = true }, enabled = simNumbersChanged && !simSaving && !readOnly, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text(if (simSaving) "Сохраняем…" else "Сохранить номера и телефон")
            }
            if (!simSaveMessage.isNullOrBlank()) Text(simSaveMessage, fontSize = 10.sp, color = if (simSaveMessage.contains("проверен", true) || simSaveMessage.contains("сохранены", true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
        item {
            AdvancedDataCard("ПОСЛЕДНИЙ ОТВЕТ ПО БАЛАНСУ", listOf(
                "Оператор" to balance?.operator,
                "Баланс" to balance?.value?.let { value -> "${"%.2f".format(value)} ${balance.currency.orEmpty()}".trim() },
                "Статус" to balance?.state,
                "Слот" to balance?.slot?.toString(),
                "Обновлено" to balance?.updatedAtEpochSeconds?.let(::formatAdvancedTime)
            ))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onRequestBalance(1) }, enabled = !loading && !readOnly && sim1Available, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Баланс SIM1", fontSize = 11.sp) }
                OutlinedButton(onClick = { onRequestBalance(2) }, enabled = !loading && !readOnly && sim2Available, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Баланс SIM2", fontSize = 11.sp) }
            }
        }
        item {
            OutlinedButton(onClick = onLoadTariffs, enabled = !tariffsLoading, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text(if (tariffsLoading) "Загружаем тарифы…" else "Обновить тарифы и предложения")
            }
        }
        tariffCatalog?.let { catalog ->
            item { Text("АКТИВНЫЕ ТАРИФЫ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            if (catalog.active.isEmpty()) item { AdvancedEmpty("Активные тарифы не переданы", "StarLine не вернул текущие тарифы или они не подключены.") }
            items(catalog.active) { tariff ->
                AdvancedDataCard(tariff.name ?: "Активный тариф", listOf(
                    "Описание" to tariff.description,
                    "Стоимость" to tariff.price?.let { "$it" },
                    "Действует с" to tariff.startsAtEpochSeconds?.let(::formatAdvancedTime),
                    "Действует до" to tariff.endsAtEpochSeconds?.let(::formatAdvancedTime)
                ))
            }
            item { Text("ДОСТУПНЫЕ ПРЕДЛОЖЕНИЯ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            catalog.supportedSlots.forEach { slot ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("SIM${slot.slot}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (slot.connectionMethods.isNotEmpty()) {
                            Text("Способы подключения: ${slot.connectionMethods.joinToString()}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (slot.tariffs.isEmpty()) item { AdvancedEmpty("Нет предложений", "Для этого слота предложения не получены.") }
                items(slot.tariffs) { tariff ->
                    val number = editedSlots.firstOrNull { it.slot == slot.slot }?.phoneNumber.orEmpty().trim()
                    val canConnect = !readOnly && !tariffConnectBusy && !simSaving &&
                        !tariff.id.isNullOrBlank() && tariff.price != null && tariff.price >= 0 && number.isNotBlank()
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(tariff.name ?: "Тариф", fontWeight = FontWeight.SemiBold)
                            tariff.description?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text("Стоимость по данным StarLine: ${tariff.price?.toString() ?: "не передана"}", fontSize = 12.sp)
                            Text("ID предложения: ${tariff.id ?: "не передан"}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (number.isBlank()) {
                                Text("Для подключения нужен номер SIM${slot.slot}, сохранённый в sim_info.", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                            }
                            if (tariff.price == null) {
                                Text("StarLine не передал цену. Подключение заблокировано, пока стоимость не будет известна.", fontSize = 10.sp, color = MaterialTheme.colorScheme.error)
                            }
                            Button(
                                onClick = {
                                    pendingTariffSlot = slot.slot
                                    pendingTariffPhone = number
                                    pendingTariff = tariff
                                },
                                enabled = canConnect,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(if (tariffConnectBusy) "Запрос выполняется…" else "Подключить тариф") }
                        }
                    }
                }
            }
            tariffConnectMessage?.let { message ->
                item { AdvancedMessage(message, isError = message.startsWith("Ошибка", true) || message.contains("отклонил", true)) }
            }
            item { Text("Подключение отправляется в StarLine API только после отдельного подтверждения. Запрос может изменить условия обслуживания или привести к списанию средств у оператора. Цена отображается в исходной единице API: валюта не предполагается автоматически.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item {
            if (!sim2Available) AdvancedMessage("Второй слот SIM2 не подтверждён ответом устройства. Запрос баланса SIM2 отключён, чтобы не отправлять запрос для отсутствующей SIM.", isError = false)
        }
        item {
            AdvancedMessage(
                "Основной номер сохраняется в поле tel, номера SIM1/SIM2 — в sim_info. Баланс запрашивается отдельно командой getbalance с номером подтверждённого слота. Подключение тарифа доступно только после подтверждения выбранного предложения; переключение активного SIM-слота пока не реализовано.",
                isError = false
            )
        }
    }
    pendingTariff?.let { selected ->
        AlertDialog(
            onDismissRequest = { pendingTariff = null },
            title = { Text("Подключить тариф SIM$pendingTariffSlot?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(selected.name ?: "Тариф StarLine")
                    Text("Номер SIM: $pendingTariffPhone")
                    Text("Стоимость по данным StarLine: ${selected.price ?: "неизвестна"}")
                    Text("Подключение может повлечь изменение условий обслуживания или списание средств. Подтверди подключение только после проверки тарифа у оператора.")
                    Text("После отправки NovaDrive не повторяет запрос автоматически, даже если сеть оборвётся.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val tariffId = selected.id
                        if (!tariffId.isNullOrBlank() && pendingTariffSlot in 1..2 && pendingTariffPhone.isNotBlank()) {
                            onConnectTariff(pendingTariffSlot, pendingTariffPhone, tariffId)
                        }
                        pendingTariff = null
                    },
                    enabled = !tariffConnectBusy
                ) { Text("Подтвердить подключение") }
            },
            dismissButton = { TextButton(onClick = { pendingTariff = null }) { Text("Отмена") } }
        )
    }
    if (confirmSaveSlots) {
        AlertDialog(
            onDismissRequest = { confirmSaveSlots = false },
            title = { Text("Сохранить номера SIM-карт?") },
            text = { Text("NovaDrive обновит основной номер tel и существующие номера SIM через профиль StarLine, затем перечитает их. Пустое поле tel не используется для удаления существующего номера.") },
            confirmButton = { Button(onClick = { confirmSaveSlots = false; onSaveSimSlots(editedSlots, editedPhoneNumber) }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { confirmSaveSlots = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun StarLinePushNotificationsScreen(
    deviceName: String?,
    config: StarLinePushConfig?,
    loading: Boolean,
    saving: Boolean,
    readOnly: Boolean = false,
    error: String?,
    onRefresh: () -> Unit,
    onSave: (StarLinePushConfig) -> Unit,
    onBack: () -> Unit
) {
    var draft by remember(config) { mutableStateOf(config ?: StarLinePushConfig()) }
    var confirmSave by remember { mutableStateOf(false) }
    val dirty = config != null && draft != config

    @Composable
    fun toggleRow(title: String, value: Boolean?, update: (Boolean) -> StarLinePushConfig) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp)
                if (value == null) Text("Параметр не передан сервером", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = value == true, onCheckedChange = { draft = update(it) }, enabled = !loading && !saving && !readOnly && config != null && value != null)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { AdvancedHeader("Push-уведомления StarLine", deviceName ?: "Серверные категории", onBack) }
        if (readOnly) item { AdvancedReadOnlyInfo("Устройство предоставлено через общий доступ. Серверные категории можно просматривать, но изменение прав уведомлений недоступно.") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh, enabled = !loading && !saving, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text(if (loading) "Загрузка…" else "Обновить") }
                Button(onClick = { confirmSave = true }, enabled = dirty && !loading && !saving && !readOnly, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text(if (saving) "Сохраняем…" else "Сохранить") }
            }
        }
        if (!error.isNullOrBlank()) item { AdvancedMessage(error, isError = true) }
        if (config == null && !loading) item { AdvancedEmpty("Нет серверной конфигурации", "Нажми «Обновить». Если сервер StarLine не отдаёт push_cfg для выбранного устройства, NovaDrive покажет причину ошибки и не подменит серверные настройки локальными переключателями.") }
        if (config != null) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("СОБЫТИЯ ОХРАНЫ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        toggleRow("Тревога", draft.alarm) { draft.copy(alarm = it) }
                        toggleRow("Выключение антиограбления", draft.antiHijackOff) { draft.copy(antiHijackOff = it) }
                        toggleRow("Включение антиограбления", draft.antiHijackOn) { draft.copy(antiHijackOn = it) }
                        toggleRow("Снятие с охраны", draft.disarm) { draft.copy(disarm = it) }
                        toggleRow("Постановка на охрану", draft.arm) { draft.copy(arm = it) }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("ДВИГАТЕЛЬ И ДОПОЛНИТЕЛЬНЫЕ КАНАЛЫ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        toggleRow("Низкий баланс SIM", draft.lowBalance) { draft.copy(lowBalance = it) }
                        toggleRow("Общие уведомления", draft.general) { draft.copy(general = it) }
                        toggleRow("Выключение двигателя", draft.engineOff) { draft.copy(engineOff = it) }
                        toggleRow("Запуск двигателя", draft.engineStart) { draft.copy(engineStart = it) }
                        toggleRow("Выключение дополнительного канала", draft.extraChannelOff) { draft.copy(extraChannelOff = it) }
                        toggleRow("Включение дополнительного канала", draft.extraChannelOn) { draft.copy(extraChannelOn = it) }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("СЕРВИСНЫЕ УВЕДОМЛЕНИЯ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        toggleRow("Умные напоминания", draft.smartReminders) { draft.copy(smartReminders = it) }
                        toggleRow("Контроль канала связи", draft.communication) { draft.copy(communication = it) }
                        toggleRow("Оплата парковки", draft.parking) { draft.copy(parking = it) }
                        toggleRow("Напоминания", draft.reminders) { draft.copy(reminders = it) }
                        toggleRow("Геометки", draft.geofences) { draft.copy(geofences = it) }
                        toggleRow("Датчики/герконы", draft.reed) { draft.copy(reed = it) }
                    }
                }
            }
        }
        item { Text("Это настройки push_cfg на стороне StarLine, а не локальные каналы Android. Состояние после сохранения перечитывается с сервера.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("Сохранить push-настройки StarLine?") },
            text = { Text("Изменятся серверные категории уведомлений выбранного устройства. Продолжить?") },
            confirmButton = { Button(onClick = { confirmSave = false; onSave(draft) }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { confirmSave = false }) { Text("Отмена") } }
        )
    }
}

private fun StarLineTariffOption.codeSafeLabel(): String = id ?: "не передан"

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
        "Скорость" to point.speedValue?.let { value ->
            "${"%.0f".format(value)}${point.speedUnit?.let { " $it" }.orEmpty()}"
        },
        "Индекс скорости (raw)" to point.speedIndex?.toString(),
        "Тип точки" to point.nodeType,
        "Ожидание (waiting_time, raw)" to point.waitingTimeRaw?.toString(),
        "Метка" to when { point.nodeType == "STOP" -> "Остановка"; isStart -> "Начало маршрута"; isEnd -> "Конец маршрута"; else -> "В пути" }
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
fun AdvancedReadOnlyInfo(message: String) {
    AdvancedMessage(message, isError = false)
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
