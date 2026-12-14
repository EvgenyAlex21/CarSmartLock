package com.carsmartlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Explicit, revocable opt-in for OEM telematics data processing. */
@Composable
fun TenetIovDataConsentCard(
    granted: Boolean,
    onGrant: () -> Unit,
    onRevoke: () -> Unit,
    compact: Boolean = false
) {
    var showGrantDialog by remember(granted) { mutableStateOf(false) }
    var showRevokeDialog by remember(granted) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current

    Card(
        shape = RoundedCornerShape(if (compact) 14.dp else 18.dp),
        colors = CardDefaults.cardColors(containerColor = if (compact) colors.surfaceContainerHigh else colors.surfaceContainerLow)
    ) {
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Icon(Icons.Outlined.Security, contentDescription = null, tint = if (granted) colors.primary else colors.tertiary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Согласие TENET IOV", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text(
                        if (granted) "Разрешение на телематику активно" else "Нужно для доступа к штатной телематике",
                        color = colors.onSurfaceVariant, fontSize = 10.sp, lineHeight = 14.sp
                    )
                }
                TextButton(onClick = { if (granted) showRevokeDialog = true else showGrantDialog = true }) {
                    Text(if (granted) "Отозвать" else "Дать согласие", fontSize = 11.sp)
                }
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (granted) {
                    Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = colors.primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Согласие TENET IOV активно", fontWeight = FontWeight.SemiBold)
                            Text("Телематика разрешена. Управление требует активной IOV-сессии.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                        TextButton(onClick = { showRevokeDialog = true }) { Text("Отозвать") }
                    }
                } else {
                    Text("Согласие на телематику TENET IOV", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Перед подключением ознакомься с составом данных. Без отдельного согласия CarSmartLock не будет запрашивать OEM-телематику или отправлять команды TENET.",
                        color = colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    Button(onClick = { showGrantDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Прочитать и дать согласие")
                    }
                }
            }
        }
    }

    if (showGrantDialog) {
        val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
        Dialog(onDismissRequest = { showGrantDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxDialogHeight),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainerHigh,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxDialogHeight)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Обработка данных автомобиля",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Для работы TENET IOV приложение будет получать через подключённый SDK VIN и доступные телематические сведения: состояние автомобиля, двери и замки, двигатель, местоположение (если его предоставляет автомобиль), пробег, топливо/запас хода, давление и температуру шин, климат и подогревы. При использовании удалённых команд SDK передаст выбранную команду и вернёт её результат.\n\n" +
                                "Доступные поля и функции зависят от автомобиля, VIN, аккаунта и прав. Согласие не гарантирует поддержку каждой функции. Согласие можно отозвать в этом приложении; после отзыва IOV-сессия будет закрыта и опрос телематики остановлен.\n\n" +
                                "Ссылка на уведомление Chery ниже относится к публичному Chery Cloud SDK. Применимость этого уведомления к конкретному российскому TENET IOV адаптеру должен подтвердить поставщик SDK. До публикации приложения также требуется отдельная актуальная политика конфиденциальности CarSmartLock.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        TextButton(onClick = {
                            runCatching { uriHandler.openUri("https://privacy.icvcs.com/sdk/chery/ivcs-20240508.html") }
                        }) { Text("Открыть уведомление Chery Cloud SDK") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showGrantDialog = false },
                            modifier = Modifier.weight(1f)
                        ) { Text("Не сейчас") }
                        Button(
                            onClick = { showGrantDialog = false; onGrant() },
                            modifier = Modifier.weight(1.35f)
                        ) { Text("Согласен") }
                    }
                }
            }
        }
    }

    if (showRevokeDialog) {
        AlertDialog(
            onDismissRequest = { showRevokeDialog = false },
            title = { Text("Отключить TENET IOV?") },
            text = { Text("Согласие будет отозвано, локальная IOV-сессия завершится, а запросы телематики и команды будут заблокированы. Данные аккаунта TENET для проверки гаража не удаляются.") },
            confirmButton = {
                Button(onClick = { showRevokeDialog = false; onRevoke() }) { Text("Отозвать согласие") }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeDialog = false }) { Text("Оставить включённым") }
            }
        )
    }
}
