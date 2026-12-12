package com.novadrive.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.novadrive.data.source.starline.StarLineDevice
import com.novadrive.data.source.starline.StarLineHttpApiClient
import com.novadrive.data.source.starline.StarLineState
import com.novadrive.data.source.starline.StarLineControl
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarLineSetupDialog(api: StarLineHttpApiClient, onDismiss: () -> Unit, onConnected: (StarLineDevice, StarLineState) -> Unit, onDisconnected: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    var appId by remember(api) { mutableStateOf(api.savedAppId().orEmpty()) }
    var appSecret by remember(api) { mutableStateOf(api.savedAppSecret().orEmpty()) }
    var login by remember(api) { mutableStateOf(api.savedLogin().orEmpty()) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var loadingExisting by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf("Введи реквизиты разработчика и данные StarLine ID.") }
    var selectedDeviceId by remember { mutableStateOf<String?>(null) }
    var selectedState by remember { mutableStateOf<StarLineState?>(null) }
    var controlsLoading by remember { mutableStateOf(false) }
    var controlsError by remember { mutableStateOf<String?>(null) }
    val availableControls = remember { mutableStateListOf<StarLineControl>() }
    val devices = remember { mutableStateListOf<StarLineDevice>() }

    fun loadSelected(deviceId: String) {
        scope.launch {
            busy = true
            error = null
            try {
                api.saveSelectedDeviceId(deviceId)
                selectedDeviceId = deviceId
                availableControls.clear()
                controlsError = null
                selectedState = api.loadState(deviceId)
                devices.firstOrNull { it.id == deviceId }?.let { device ->
                    selectedState?.let { state -> onConnected(device, state) }
                }
                info = "Получено реальное состояние устройства через StarLine Open API."
            } catch (failure: Exception) {
                error = failure.message ?: "Не удалось получить состояние устройства."
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            if (api.restoreSession()) {
                val found = api.loadDevices()
                devices.clear()
                devices.addAll(found)
                val savedId = api.savedDeviceId()
                val initial = found.firstOrNull { it.id == savedId } ?: found.firstOrNull()
                if (initial != null) {
                    selectedDeviceId = initial.id
                    selectedState = api.loadState(initial.id)
                    onConnected(initial, selectedState!!)
                    info = "Сохранённая сессия восстановлена."
                } else {
                    info = "Сессия восстановлена, но устройства не найдены."
                }
            }
        } catch (failure: Exception) {
            error = failure.message ?: "Не удалось восстановить сессию StarLine."
        } finally {
            loadingExisting = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Подключение StarLine", fontWeight = FontWeight.Bold)
                Text("Личная интеграция через Open API", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (loadingExisting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Проверяем сохранённую сессию…", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Text("Реквизиты приложения", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = appId,
                    onValueChange = { appId = it },
                    label = { Text("App ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = appSecret,
                    onValueChange = { appSecret = it },
                    label = { Text("App Secret") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("StarLine ID", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = login,
                    onValueChange = { login = it },
                    label = { Text("Email или телефон") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Пароль StarLine ID") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Пароль используется только для входа и не сохраняется. App ID, Secret и токены хранятся в зашифрованном виде через Android Keystore. При неизменных реквизитах приложение повторно использует SLID token, чтобы не запрашивать авторизацию без необходимости.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            error = null
                            selectedState = null
                            try {
                                api.authenticate(appId, appSecret, login, password)
                                password = ""
                                val found = api.loadDevices()
                                devices.clear()
                                devices.addAll(found)
                                val savedId = api.savedDeviceId()
                                val initial = found.firstOrNull { it.id == savedId } ?: found.firstOrNull()
                                if (initial != null) {
                                    selectedDeviceId = initial.id
                                    selectedState = api.loadState(initial.id)
                                    api.saveSelectedDeviceId(initial.id)
                                    onConnected(initial, selectedState!!)
                                    info = "StarLine подключён. Получено состояние устройства."
                                } else {
                                    info = "Авторизация выполнена, но список устройств пуст. Проверь доступ к устройству в StarLine Online."
                                }
                            } catch (failure: Exception) {
                                error = failure.message ?: "Ошибка подключения к StarLine."
                            } finally {
                                password = ""
                                busy = false
                            }
                        }
                    },
                    enabled = !busy && !loadingExisting && appId.isNotBlank() && appSecret.isNotBlank() && login.isNotBlank() &&
                        (password.isNotBlank() || api.canReuseSlidToken(appId, appSecret, login)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (api.canReuseSlidToken(appId, appSecret, login)) "Обновить подключение" else "Авторизоваться и найти устройства")
                }

                if (devices.isNotEmpty()) {
                    Text("Устройства аккаунта", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                    devices.forEach { device ->
                        Card(
                            onClick = { loadSelected(device.id) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedDeviceId == device.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(device.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        buildString {
                                            append(device.model ?: "StarLine")
                                            device.statusCode?.let { append(" · код состояния $it") }
                                            if (device.statusCode == null && device.isOnline == null) append(" · статус не передан API")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    device.activityAtEpochSeconds?.let { timestamp ->
                                        Text("Активность: ${formatTimestamp(timestamp)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (selectedDeviceId == device.id) {
                                    androidx.compose.material3.Icon(Icons.Outlined.CheckCircle, contentDescription = "Выбрано", tint = MaterialTheme.colorScheme.primary)
                                } else {
                                    TextButton(onClick = { loadSelected(device.id) }) { Text("Выбрать") }
                                }
                            }
                        }
                    }
                }

                selectedState?.let { state ->
                    Text("Состояние выбранного устройства", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            StateLine("Ответ Open API", "Получен")
                            StateLine("Связь с устройством", state.isOnline?.let { if (it) "На связи" else "Нет связи" } ?: "Отдельный флаг не передан API")
                            StateLine("Последнее обновление", state.updatedAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Последняя активность", state.activityAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Дата регистрации устройства", state.registrationDateEpochSeconds?.let(::formatTimestamp))
                            StateLine("Дата регистрации common", state.commonRegistrationDateEpochSeconds?.let(::formatTimestamp))
                            StateLine("Обновление состояния", state.stateUpdatedAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Обновление координат", state.positionUpdatedAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Обновление OBD", state.obdUpdatedAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Код состояния API", state.dataStatusCode?.toString())
                            StateLine("Категория", state.category)
                            StateLine("Режим SLM", state.slmMode?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Тип батареи", state.batteryType)
                            StateLine("Охрана", state.isArmed?.let { if (it) "Включена" else "Выключена" })
                            StateLine("Тревога", state.alarmTriggered?.let { if (it) "Активна" else "Нет активной тревоги" })
                            StateLine("Двигатель", state.engineRunning?.let { if (it) "Работает" else "Не работает" })
                            StateLine("Зажигание", state.ignitionOn?.let { if (it) "Включено" else "Выключено" })
                            StateLine("Автозапуск", state.remoteStartActive?.let { if (it) "Активен" else "Не активен" })
                            StateLine("Таймер автозапуска · raw", state.remoteStartTimerRaw?.toString())
                            StateLine("Плановое пробуждение автозапуска", state.remoteStartWakeupAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Возможности автозапуска", state.remoteStartCapabilities?.let { caps ->
                                listOfNotNull(
                                    caps.battery?.let { "battery=$it" },
                                    caps.schedule?.let { "cron=$it" },
                                    caps.period?.let { "period=$it" },
                                    caps.temperature?.let { "temp=$it" }
                                ).joinToString(" · ")
                            })
                            StateLine("Ожидание авторизации охраны", state.armAuthWait?.let { if (it) "Ожидает" else "Нет" })
                            StateLine("Постановка при движении", state.armMovingPb?.let { if (it) "Активна" else "Нет" })
                            StateLine("Температура двигателя", state.engineTemperatureCelsius?.let { "%.1f °C".format(it) })
                            StateLine("Температура салона", state.cabinTemperatureCelsius?.let { "%.1f °C".format(it) })
                            StateLine("Температура воздуха отопителя · raw", state.heaterAirTemperatureRaw?.toString())
                            StateLine("Температура жидкости отопителя · raw", state.heaterLiquidTemperatureRaw?.toString())
                            StateLine("Температура маяка · raw", state.mayakTemperatureRaw?.toString())
                            StateLine("Сброс моточасов", state.motorHoursResetAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Напряжение АКБ", state.batteryVoltage?.let { "%.2f В".format(it) })
                            StateLine("Процент батареи", state.electricStatus?.batteryPercent?.let { "%.0f%%".format(it) })
                            StateLine("Зарядка", state.electricStatus?.isCharging?.let { if (it) "Идёт" else "Не идёт" })
                            StateLine("Предупреждение о низком напряжении", state.systemExtraState?.lowVoltageWarning?.let { if (it) "Есть" else "Нет" })
                            StateLine("GSM · уровень", state.gsmSignalLevel?.toString())
                            StateLine("GPS · уровень", state.gpsSignalLevel?.toString())
                            StateLine("Спутники GPS", state.gpsSatellites?.toString())
                            StateLine("Пробег OBD", state.mileageKm?.let { "%.0f км".format(it) })
                            StateLine("Моточасы", state.motorHours?.let { "%.1f ч".format(it) })
                            StateLine("Обороты двигателя", state.engineRpm?.let { "$it об/мин" })
                            StateLine("Топливо", state.fuelPercent?.let { "%.0f%%".format(it) })
                            StateLine("Запас хода", state.rangeKm?.let { "%.0f км".format(it) })
                            StateLine("Последнее обновление топлива", state.fuelUpdatedAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Последнее обновление пробега", state.mileageUpdatedAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Таймер автозапуска · raw", state.remoteStartTimerRaw?.toString())
                            StateLine("Таймер Webasto · raw", state.webastoTimerRaw?.toString())
                            StateLine("Таймер видеорегистратора · raw", state.dvrTimerRaw?.toString())
                            StateLine("Таймер парковки · raw", state.parkingPayTimerRaw?.toString())
                            StateLine("position.s · raw", state.positionSpeedRaw?.toString())
                            StateLine("position.r · raw", state.positionRRaw?.toString())
                            StateLine("fuel_converted · raw", state.fuelConvertedRaw?.toString())
                            StateLine("battery_wt · raw", state.electricStatus?.batteryWtRaw?.toString())
                            StateLine("Явное значение топлива, литры", state.fuelLitres?.let { "%.1f л".format(it) })
                            StateLine("Баланс SIM", state.simBalance?.let { balance -> balance.value?.let { "%.2f ${balance.currency.orEmpty()}" } })
                            StateLine("Оператор SIM", state.simBalance?.operator)
                            StateLine("Страна SIM", state.simBalance?.country)
                            StateLine("Низкий баланс SIM", state.simBalance?.extraLowBalance?.let { if (it) "Да" else "Нет" })
                            StateLine("SIM тарифное предложение", state.simBalance?.hasTariffOffer?.let { if (it) "Есть" else "Нет" })
                            StateLine("SIM slot", state.simBalance?.slot?.toString())
                            StateLine("SIM MCC", state.simBalance?.mcc?.toString())
                            StateLine("Срок тарифа SIM", state.simBalance?.optionExpiresAtEpochSeconds?.let(::formatTimestamp))
                            StateLine("Прошивка", state.firmwareVersion)
                            StateLine("Модель", state.deviceTypeName)
                            StateLine("GPS", if (state.latitude != null && state.longitude != null) "Координаты получены" else null)
                            StateLine("Датчик добавочного типа отключён", state.additionalSensorBypassed?.let { if (it) "Да" else "Нет" })
                            StateLine("Свободные руки", state.handsFreeMode?.let { if (it) "Включены" else "Выключены" })
                            StateLine("Сервисный режим Valet", state.valetMode?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Webasto", state.webastoActive?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Видеорегистратор", state.dvrActive?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Smart Comfort", state.smartComfortActive?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Антиограбление / hijack", state.hijackMode?.let { if (it) "Включено" else "Выключено" })
                            StateLine("High lock · hlock", state.highLockMode?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Neutral", state.neutralGear?.let { if (it) "Да" else "Нет" })
                            StateLine("Общий выход", state.outputActive?.let { if (it) "Активен" else "Не активен" })
                            StateLine("Реле", state.relayActive?.let { if (it) "Активно" else "Не активно" })
                            StateLine("Stay home", state.stayHomeMode?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Superuser", state.superuserMode?.let { if (it) "Включён" else "Выключен" })
                            StateLine("Парковка · auto extend", state.parkingPayAutoExtend?.toString())
                            StateLine("Парковка · auto stop", state.parkingPayAutoStop?.toString())
                            StateLine("Парковка · city", state.parkingPayCity?.toString())
                            StateLine("Парковка · indicator", state.parkingPayIndicator?.toString())
                            StateLine("Выход 1", state.generalOutput1)
                            StateLine("Выход 2", state.generalOutput2)
                            StateLine("Выход 3", state.generalOutput3)
                            StateLine("Выход 4", state.generalOutput4)
                            state.alarmFlags?.let { flags ->
                                Text("Флаги датчиков", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                                listOf(
                                    "Двери" to flags.door,
                                    "Капот" to flags.hood,
                                    "Багажник" to flags.trunk,
                                    "Удар · высокий уровень" to flags.shockHigh,
                                    "Удар · низкий уровень" to flags.shockLow,
                                    "Наклон" to flags.tilt,
                                    "Попытка угона" to flags.hijack,
                                    "H-brake flag" to flags.hbrakeFlag,
                                    "P-brake flag" to flags.pbrakeFlag,
                                    "Дополнительный вход · высокий" to flags.additionalHigh,
                                    "Дополнительный вход · низкий" to flags.additionalLow,
                                    "Движение" to flags.moving
                                ).forEach { (label, active) -> StateLine(label, active?.let { if (it) "Сработал" else "Нет" }) }
                            }
                            Text(
                                if (state.isCachedResponse) "Показаны последние данные из локального кэша. Запрос состояния выполняется не чаще одного раза в 3 минуты для соблюдения лимитов StarLine."
                                else "Состояние получено через Open API. Для команды используем отдельную проверку поддержки и подтверждение выполнения.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val schema = api.lastSanitizedResponseSchema()
                            if (!schema.isNullOrBlank()) {
                                context.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText("NovaDrive StarLine schema", schema))
                                Toast.makeText(context, "Безопасная структура ответа скопирована", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = !api.lastSanitizedResponseSchema().isNullOrBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Скопировать безопасную структуру ответа")
                    }
                    Text(
                        "Диагностика содержит названия полей и типы значений; токены, координаты, VIN и идентификаторы не копируются.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }


                if (selectedDeviceId != null) {
                    OutlinedButton(
                        onClick = {
                            selectedDeviceId?.let { id ->
                                scope.launch {
                                    controlsLoading = true
                                    controlsError = null
                                    try {
                                        val found = api.loadControls(id)
                                        availableControls.clear()
                                        availableControls.addAll(found)
                                        info = if (found.isEmpty()) "API вернул пустой список кнопок управления для этого устройства." else "Получен список возможностей устройства. Команды всё ещё заблокированы."
                                    } catch (failure: Exception) {
                                        controlsError = failure.message ?: "Не удалось получить список кнопок управления."
                                    } finally {
                                        controlsLoading = false
                                    }
                                }
                            }
                        },
                        enabled = !busy && !controlsLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (controlsLoading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else androidx.compose.material3.Icon(Icons.Outlined.Tune, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Проверить доступные возможности")
                    }
                    if (availableControls.isNotEmpty()) {
                        Text("Функции, заявленные для устройства", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                availableControls.forEach { control ->
                                    StateLine(control.title, control.key)
                                }
                            }
                        }
                    }
                    controlsError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Text(
                        "Это только список возможностей из API, а не проверка фактического исполнения. Ни одна команда не отправляется.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedDeviceId != null) {
                    OutlinedButton(
                        onClick = { selectedDeviceId?.let(::loadSelected) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Обновить состояние")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Outlined.Refresh, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (api.savedLogin() != null) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                api.forgetCredentials()
                                devices.clear()
                                selectedDeviceId = null
                                selectedState = null
                                appSecret = ""
                                password = ""
                                info = "StarLine отключён. Сохранённые реквизиты удалены с этого устройства."
                                onDisconnected()
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Отключить и забыть StarLine", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}


private fun formatTimestamp(epochSeconds: Long): String = runCatching {
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochSecond(epochSeconds))
}.getOrDefault("Время неизвестно")

@Composable
private fun StateLine(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value ?: "Нет данных", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}
