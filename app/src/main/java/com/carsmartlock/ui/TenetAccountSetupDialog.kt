package com.carsmartlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun TenetAccountSetupDialog(
    accountAuthenticated: Boolean,
    accountUserId: Long?,
    isBusy: Boolean,
    statusMessage: String?,
    onConnect: (login: String, password: CharArray, vin: String) -> Unit,
    onRetryGarage: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var vin by remember { mutableStateOf("") }
    var visibleStatusMessage by remember(statusMessage) { mutableStateOf(statusMessage) }
    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            delay(5_000L)
            visibleStatusMessage = null
        }
    }
    val statusIsWarning = visibleStatusMessage?.let { message ->
        listOf("недоступ", "ошиб", "не найден", "не удалось", "не прошла", "503", "сбой").any { marker ->
            message.contains(marker, ignoreCase = true)
        }
    } == true

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Подключение аккаунта TENET", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Первый этап — вход в официальный TENET Gateway и проверка, что твой VIN находится в гараже аккаунта. Это ещё не IOV-сессия и не включает команды автомобилю.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = login,
                    onValueChange = { login = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Логин TENET") },
                    singleLine = true,
                    enabled = !isBusy
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Пароль TENET") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    enabled = !isBusy
                )
                OutlinedTextField(
                    value = vin,
                    onValueChange = { vin = it.uppercase().filterNot(Char::isWhitespace).take(17) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("VIN автомобиля") },
                    singleLine = true,
                    enabled = !isBusy
                )
                if (accountAuthenticated) {
                    Text(
                        "Аккаунт авторизован${accountUserId?.let { " · ID $it" }.orEmpty()}",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                visibleStatusMessage?.let {
                    Text(
                        it,
                        color = when {
                            !accountAuthenticated -> MaterialTheme.colorScheme.onSurfaceVariant
                            statusIsWarning -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (accountAuthenticated) {
                    OutlinedButton(
                        onClick = onRetryGarage,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Повторить проверку гаража и диагностику")
                    }
                    Text(
                        "При HTTP 503 приложение дополнительно проверит доступность ClientInfo тем же токеном. Содержимое профиля не читается и не сохраняется; повторного входа нет.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    "Пароль не сохраняется. Токены аккаунта и VIN для повторной проверки хранятся зашифрованно через Android Keystore. VIN используется только для сверки с автомобилями в гараже.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Предупреждение о протоколе: опубликованный TENET Gateway описывает вход как HTTPS GET с логином и паролем в query-параметрах. CarSmartLock не включает HTTP-логирование, запрещает перенаправления и не кэширует запрос, но адрес запроса может попасть в журналы самого шлюза. Продолжай только если принимаешь этот риск.",
                    color = MaterialTheme.colorScheme.tertiary,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Важно: токен аккаунта TENET и отдельный токен IOV — разные данные. До создания собственной IOV-сессии CarSmartLock команды запуска, дверей и климата не отправляет.",
                    color = MaterialTheme.colorScheme.tertiary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val submittedPassword = password.toCharArray()
                    password = ""
                    onConnect(login.trim(), submittedPassword, vin.trim())
                },
                enabled = !isBusy && login.isNotBlank() && password.isNotEmpty() && VIN_PATTERN.matches(vin)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(end = 8.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Text(if (isBusy) "Подключаем…" else "Войти и проверить VIN")
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (accountAuthenticated) {
                    TextButton(onClick = onLogout, enabled = !isBusy) { Text("Отключить") }
                }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Закрыть") }
            }
        }
    )
}

private val VIN_PATTERN = Regex("[A-HJ-NPR-Z0-9]{17}")
