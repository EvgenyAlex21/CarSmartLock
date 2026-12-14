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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Security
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun TenetAccountSetupDialog(
    accountAuthenticated: Boolean,
    accountUserId: Long?,
    initialVin: String,
    isBusy: Boolean,
    statusMessage: String?,
    onOAuthLogin: (vin: String) -> Unit,
    onRetryGarage: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    var vin by remember(initialVin) { mutableStateOf(initialVin.uppercase().take(17)) }
    var visibleStatusMessage by remember(statusMessage) { mutableStateOf(statusMessage) }
    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            visibleStatusMessage = statusMessage
            delay(5_000L)
            if (visibleStatusMessage == statusMessage) visibleStatusMessage = null
        }
    }
    val vinValid = VIN_PATTERN.matches(vin)
    val statusIsWarning = visibleStatusMessage?.let { message ->
        listOf("недоступ", "ошиб", "не найден", "не удалось", "не прошла", "401", "403", "503", "отклонил")
            .any { marker -> message.contains(marker, ignoreCase = true) }
    } == true
    val cs = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        shape = RoundedCornerShape(28.dp),
        containerColor = cs.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingsIconBadge(Icons.Outlined.Security, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Подключение TENET", fontWeight = FontWeight.Bold)
                    Text("Официальная авторизация TENET ID", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Вход выполняется на официальной странице TENET ID, данные не передаются в CarSmartLock.",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = vin,
                    onValueChange = { vin = it.uppercase().filterNot(Char::isWhitespace).take(17) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("VIN автомобиля") },
                    singleLine = true,
                    enabled = !isBusy
                )
                if (!vinValid) {
                    Text(
                        "Введи VIN из 17 допустимых символов — приложение сверит его с автомобилями в аккаунте TENET.",
                        color = cs.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (accountAuthenticated) {
                    Text(
                        "Аккаунт TENET авторизован${accountUserId?.let { " · ID $it" }.orEmpty()}",
                        color = cs.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                visibleStatusMessage?.let { message ->
                    Text(
                        message,
                        color = when {
                            statusIsWarning -> cs.tertiary
                            accountAuthenticated -> cs.primary
                            else -> cs.onSurfaceVariant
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
                        Text("Повторить проверку гаража")
                    }
                }
                Text(
                    "Токен авторизации и VIN хранятся на устройстве в зашифрованном виде. Подключение аккаунта не активирует управление автомобилем и не создаёт IOV-сессию.",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onOAuthLogin(vin.trim()) },
                enabled = !isBusy && vinValid
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(end = 8.dp),
                        strokeWidth = 2.dp,
                        color = cs.onPrimary
                    )
                }
                Text(if (isBusy) "Подключаем…" else if (accountAuthenticated) "Войти в другой аккаунт" else "Войти через TENET ID")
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
