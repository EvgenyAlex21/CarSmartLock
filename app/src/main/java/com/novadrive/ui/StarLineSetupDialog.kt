package com.novadrive.ui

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.novadrive.data.source.starline.StarLineDevice
import com.novadrive.data.source.starline.StarLineHttpApiClient
import com.novadrive.data.source.starline.StarLineState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarLineSetupDialog(api: StarLineHttpApiClient, onDismiss: () -> Unit, onConnected: (StarLineDevice, StarLineState) -> Unit, onDisconnected: () -> Unit) {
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
    val devices = remember { mutableStateListOf<StarLineDevice>() }

    fun loadSelected(deviceId: String) {
        scope.launch {
            busy = true
            error = null
            try {
                api.saveSelectedDeviceId(deviceId)
                selectedDeviceId = deviceId
                selectedState = api.loadState(deviceId)
                devices.firstOrNull { it.id == deviceId }?.let { device ->
                    selectedState?.let { state -> onConnected(device, state) }
                }
                info = "Получено реальное состояние устройства через StarLine Open API."
            } catch (failure: Exception) {
                error = "Не удалось обновить состояние автомобиля. Проверь подключение StarLine и попробуй ещё раз."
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
            error = "Не удалось восстановить подключение StarLine. Проверь интернет и повтори вход."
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
                                error = when {
                                    failure.message.orEmpty().contains("captcha", ignoreCase = true) || failure.message.orEmpty().contains("challenge", ignoreCase = true) ->
                                        "StarLine запросил дополнительное подтверждение входа. Заверши его в официальном приложении и попробуй снова."
                                    failure.message.orEmpty().contains("401") || failure.message.orEmpty().contains("unauthorized", ignoreCase = true) ->
                                        "StarLine не подтвердил авторизацию. Проверь логин и пароль."
                                    failure.message.orEmpty().contains("429") ->
                                        "Слишком много запросов к StarLine. Попробуй позже."
                                    else -> "Не удалось подключиться к StarLine. Проверь интернет и реквизиты."
                                }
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
                                            device.isOnline?.let { append(if (it) " · на связи" else " · нет связи") }
                                            if (device.isShared) append(" · общий доступ · просмотр")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (device.isShared && device.accessRoles.isNotEmpty()) {
                                        Text("Роли API: ${device.accessRoles.joinToString()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    device.activityAtEpochSeconds?.let(::formatEpochTimestamp)?.let { timestamp ->
                                        Text("Активность: $timestamp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Text("Состояние автомобиля", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            StateLine("Охрана", state.isArmed?.let { if (it) "Включена" else "Выключена" })
                            StateLine("Двигатель", state.engineRunning?.let { if (it) "Работает" else "Не работает" })
                            StateLine("Двери", state.anyDoorOpen?.let { if (it) "Есть открытые" else "Закрыты" })
                            StateLine("Капот и багажник", when {
                                state.hoodOpen == true || state.trunkOpen == true -> "Открыты"
                                state.hoodOpen == false && state.trunkOpen == false -> "Закрыты"
                                else -> null
                            })
                            state.updatedAtEpochSeconds?.let { StateLine("Обновлено", formatEpochTimestamp(it)) }
                            if (state.alarmTriggered == true) {
                                Text(
                                    "StarLine сообщает о тревоге. Проверь автомобиль.",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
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


@Composable
private fun StateLine(label: String, value: String?) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value ?: "Нет данных",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}
