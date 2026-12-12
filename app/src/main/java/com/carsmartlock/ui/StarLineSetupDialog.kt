package com.carsmartlock.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carsmartlock.data.source.starline.StarLineDevice
import com.carsmartlock.data.source.starline.StarLineHttpApiClient
import com.carsmartlock.data.source.starline.StarLineState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarLineSetupDialog(
    api: StarLineHttpApiClient,
    onDismiss: () -> Unit,
    onConnected: (StarLineDevice, StarLineState) -> Unit,
    onDisconnected: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var appId by remember(api) { mutableStateOf(api.savedAppId().orEmpty()) }
    var appSecret by remember(api) { mutableStateOf(api.savedAppSecret().orEmpty()) }
    var login by remember(api) { mutableStateOf(api.savedLogin().orEmpty()) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var loadingExisting by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    AutoClearTransientMessage(error) { error = null }
    var info by remember { mutableStateOf("Введи реквизиты разработчика и данные StarLine ID.") }
    var selectedDeviceId by remember { mutableStateOf<String?>(null) }
    var selectedState by remember { mutableStateOf<StarLineState?>(null) }
    val devices = remember { mutableStateListOf<StarLineDevice>() }
    val cs = MaterialTheme.colorScheme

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
                info = "Получено реальное состояние устройства через StarLine API."
            } catch (_: Exception) {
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
        } catch (_: Exception) {
            error = "Не удалось восстановить подключение StarLine. Проверь интернет и повтори вход."
        } finally {
            loadingExisting = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = cs.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingsIconBadge(Icons.Outlined.Security, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Подключение StarLine", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("Личная интеграция через Open API", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (loadingExisting) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = cs.surfaceVariant.copy(alpha = 0.45f)),
                        border = settingsCardBorder()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Проверяем сохранённую сессию…", fontSize = 13.sp, color = cs.onSurfaceVariant)
                        }
                    }
                }

                SettingsCard(padding = 14.dp, spacing = 10.dp) {
                    SettingsCardTitle("Реквизиты приложения")
                    OutlinedTextField(
                        value = appId,
                        onValueChange = { appId = it },
                        label = { Text("App ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = appSecret,
                        onValueChange = { appSecret = it },
                        label = { Text("App Secret") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                SettingsCard(padding = 14.dp, spacing = 10.dp) {
                    SettingsCardTitle("StarLine ID")
                    OutlinedTextField(
                        value = login,
                        onValueChange = { login = it },
                        label = { Text("Email или телефон") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль StarLine ID") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    )
                    Text(
                        "Пароль используется только для входа и не сохраняется. App ID, Secret и токены хранятся в зашифрованном виде через Android Keystore.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = cs.onSurfaceVariant
                    )
                }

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
                                    failure.message.orEmpty().contains("captcha", ignoreCase = true) ||
                                        failure.message.orEmpty().contains("challenge", ignoreCase = true) ->
                                        "StarLine запросил дополнительное подтверждение входа. Заверши его в официальном приложении и попробуй снова."
                                    failure.message.orEmpty().contains("401") ||
                                        failure.message.orEmpty().contains("unauthorized", ignoreCase = true) ->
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
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            Modifier.size(18.dp),
                            color = cs.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (api.canReuseSlidToken(appId, appSecret, login)) {
                            "Обновить подключение"
                        } else {
                            "Авторизоваться и найти устройства"
                        },
                        fontSize = 14.sp
                    )
                }

                if (devices.isNotEmpty()) {
                    Text("Устройства аккаунта", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    devices.forEach { device ->
                        val selected = selectedDeviceId == device.id
                        Card(
                            onClick = { loadSelected(device.id) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) cs.primaryContainer else cs.surface
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (selected) cs.primary.copy(alpha = 0.45f) else cs.outline.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsIconBadge(
                                    Icons.Outlined.Security,
                                    tint = if (selected) cs.primary else cs.onSurfaceVariant,
                                    size = 40.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(device.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Text(
                                        buildString {
                                            append(device.model ?: "StarLine")
                                            device.isOnline?.let { append(if (it) " · на связи" else " · нет связи") }
                                            if (device.isShared) append(" · общий доступ · просмотр")
                                        },
                                        fontSize = 12.sp,
                                        color = cs.onSurfaceVariant
                                    )
                                    if (device.isShared && device.accessRoles.isNotEmpty()) {
                                        Text(
                                            "Роли API: ${device.accessRoles.joinToString()}",
                                            fontSize = 11.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    device.activityAtEpochSeconds?.let(::formatEpochTimestamp)?.let { timestamp ->
                                        Text("Активность: $timestamp", fontSize = 11.sp, color = cs.onSurfaceVariant)
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = "Выбрано",
                                        tint = cs.primary
                                    )
                                } else {
                                    TextButton(onClick = { loadSelected(device.id) }) {
                                        Text("Выбрать")
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.surfaceVariant.copy(alpha = 0.4f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(info, fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant)
                }

                error?.let { SettingsErrorCard(it) }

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
                    ) {
                        Text("Отключить и забыть StarLine", color = cs.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}
