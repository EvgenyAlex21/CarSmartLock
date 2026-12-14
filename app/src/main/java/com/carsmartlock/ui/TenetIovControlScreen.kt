package com.carsmartlock.ui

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
import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.sp
import com.carsmartlock.data.model.VehicleCommand
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.source.tenet.TenetConnector
import com.carsmartlock.data.source.tenet.TenetIovAction
import com.carsmartlock.data.source.tenet.OnePressHeatingSettings
import com.carsmartlock.data.source.tenet.OnePressCoolingSettings
import com.carsmartlock.data.source.tenet.IovClimateLevel

private val tenetBasicCommands = listOf(
    VehicleCommand.START_ENGINE,
    VehicleCommand.STOP_ENGINE,
    VehicleCommand.LOCK_DOORS,
    VehicleCommand.UNLOCK_DOORS,
    VehicleCommand.ARM_SECURITY,
    VehicleCommand.DISARM_SECURITY,
    VehicleCommand.OPEN_TRUNK,
    VehicleCommand.HORN_AND_LIGHTS
)


@Composable
fun TenetIovControlSection(
    connector: TenetConnector?,
    snapshot: VehicleSnapshot?,
    busy: Boolean,
    feedback: String?,
    onCommand: (VehicleCommand) -> Unit,
    onClimateAction: (TenetIovAction) -> Unit = {},
    onAcknowledgeUnresolved: () -> Unit = {},
    hiddenBasicCommands: Set<VehicleCommand> = emptySet(),
    includeClimateControls: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    var showManualReviewDialog by remember { mutableStateOf(false) }
    val supportedCommands = tenetBasicCommands.filter { command ->
        command !in hiddenBasicCommands && connector?.supports(command) == true
    }
    val bodyActions = listOf(
        TenetIovBodyAction("Открыть окна", TenetIovAction.OpenWindows),
        TenetIovBodyAction("Закрыть окна", TenetIovAction.CloseWindows, requiresConfirmation = false),
        TenetIovBodyAction("Проветривание", TenetIovAction.VentilateWindows, requiresConfirmation = false),
        TenetIovBodyAction("Разблокировать багажник", TenetIovAction.UnlockTrunkDoor),
        TenetIovBodyAction("Открыть электробагажник", TenetIovAction.OpenPowerTrunkDoor),
        TenetIovBodyAction("Закрыть электробагажник", TenetIovAction.ClosePowerTrunkDoor, requiresConfirmation = false),
        TenetIovBodyAction("Открыть электролюк", TenetIovAction.OpenSunroof(com.carsmartlock.data.source.tenet.SunroofKind.ELECTRIC)),
        TenetIovBodyAction("Закрыть электролюк", TenetIovAction.CloseSunroof(com.carsmartlock.data.source.tenet.SunroofKind.ELECTRIC), requiresConfirmation = false),
        TenetIovBodyAction("Открыть панорамную крышу", TenetIovAction.OpenSunroof(com.carsmartlock.data.source.tenet.SunroofKind.PANORAMIC)),
        TenetIovBodyAction("Закрыть панорамную крышу", TenetIovAction.CloseSunroof(com.carsmartlock.data.source.tenet.SunroofKind.PANORAMIC), requiresConfirmation = false),
        TenetIovBodyAction("Приподнять люк", TenetIovAction.TiltSunroof(com.carsmartlock.data.source.tenet.SunroofKind.PANORAMIC))
    ).filter { connector?.supports(it.action) == true }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Security, null, tint = colors.primary)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ШТАТНЫЕ КОМАНДЫ TENET IOV", fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.6.sp)
                    Text("Дополнительные функции автомобиля", color = colors.onSurfaceVariant, fontSize = 10.sp)
                }
                Text(
                    when {
                        connector?.isReady != true -> "Не активно"
                        snapshot?.securityArmed?.value == true -> "Под охраной"
                        snapshot?.securityArmed?.value == false -> "Охрана снята"
                        else -> "Нет статуса"
                    },
                    color = if (connector?.isReady == true) colors.primary else colors.tertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (connector?.isReady != true) {
                Text(
                    "IOV-сессия не активна. Команды не отправляются. Сначала активируй IOV для автомобиля в официальном приложении TENET.",
                    color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp
                )
                OfficialIovActivationGuide()
            } else {
                if (includeClimateControls) {
                    TenetClimateActionCard(
                        connector = connector,
                        snapshot = snapshot,
                        busy = busy,
                        onClimateAction = onClimateAction
                    )
                }
                if (supportedCommands.isNotEmpty()) {
                    Text("Двигатель, замки и охрана", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    supportedCommands.chunked(2).forEach { rowCommands ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowCommands.forEach { command ->
                                CommandButton(command, busy, Modifier.weight(1f), onCommand)
                            }
                            if (rowCommands.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (bodyActions.isNotEmpty()) {
                    if (supportedCommands.isNotEmpty()) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
                    Text("Окна, люк и багажник", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    bodyActions.chunked(2).forEach { rowActions ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowActions.forEach { action ->
                                TenetIovBodyActionButton(action, busy, Modifier.weight(1f), onClimateAction)
                            }
                            if (rowActions.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (supportedCommands.isEmpty() && bodyActions.isEmpty()) {
                    Text(
                        "Адаптер не подтвердил дополнительные команды для этого VIN. Кнопки не отображаются.",
                        color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp
                    )
                }
            }

            if (connector?.hasUnresolvedCommand == true) {
                OutlinedButton(onClick = { showManualReviewDialog = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Я проверил автомобиль вручную")
                }
            }
            if (showManualReviewDialog) {
                AlertDialog(
                    onDismissRequest = { showManualReviewDialog = false },
                    title = { Text("Подтвердить проверку") },
                    text = { Text("Продолжай только после фактической проверки автомобиля: не полагайся только на сообщение приложения. Это снимет блок повторной отправки команды, результат которой IOV не подтвердил автоматически.") },
                    confirmButton = {
                        Button(onClick = { showManualReviewDialog = false; onAcknowledgeUnresolved() }) { Text("Подтвердить проверку") }
                    },
                    dismissButton = { TextButton(onClick = { showManualReviewDialog = false }) { Text("Отмена") } }
                )
            }
            feedback?.let {
                Text(it, color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
fun TenetIovSecurityScreen(
    connector: TenetConnector?,
    snapshot: VehicleSnapshot?,
    busy: Boolean,
    feedback: String?,
    onCommand: (VehicleCommand) -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val ready = connector?.isReady == true
    val commands = listOf(
        VehicleCommand.LOCK_DOORS,
        VehicleCommand.UNLOCK_DOORS,
        VehicleCommand.ARM_SECURITY,
        VehicleCommand.DISARM_SECURITY
    ).filter { ready && connector?.supports(it) == true }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("ОХРАНА", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Состояние защиты, кузова и датчиков", color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, null, tint = colors.primary)
                        Spacer(Modifier.width(9.dp))
                        Text("Охрана автомобиля", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            when (snapshot?.securityArmed?.value) { true -> "Включена"; false -> "Выключена"; null -> "Нет данных" },
                            color = colors.onSurfaceVariant, fontSize = 11.sp
                        )
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                    SecurityStatusRow("Центральный замок", when (snapshot?.doorsLocked?.value) { true -> "Закрыт"; false -> "Открыт"; null -> "Нет данных" })
                    SecurityStatusRow("Двери", when (snapshot?.anyDoorOpen?.value) { true -> "Есть открытые"; false -> "Закрыты"; null -> "Нет данных" })
                    SecurityStatusRow("Капот", when (snapshot?.hoodOpen?.value) { true -> "Открыт"; false -> "Закрыт"; null -> "Нет данных" })
                    SecurityStatusRow("Багажник", when (snapshot?.trunkOpen?.value) { true -> "Открыт"; false -> "Закрыт"; null -> "Нет данных" })
                    if (!ready) {
                        Text("Для получения состояния и управления замками требуется активная IOV-сессия подтверждённого автомобиля.", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
                    } else if (commands.isEmpty()) {
                        Text("IOV не подтвердил команды охраны и замков для этого VIN. Управление недоступно.", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
                    } else {
                        commands.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                row.forEach { command -> CommandButton(command, busy, Modifier.weight(1f), onCommand) }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    feedback?.let { Text(it, color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp) }
                }
            }
        }
        item {
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Settings, null)
                Spacer(Modifier.width(8.dp))
                Text("Подключение TENET")
            }
        }
    }
}

@Composable
private fun SecurityStatusRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Text(value, fontWeight = FontWeight.Medium, fontSize = 12.sp)
    }
}

@Composable
fun TenetIovControlScreen(
    connector: TenetConnector?,
    snapshot: VehicleSnapshot?,
    busy: Boolean,
    feedback: String?,
    onCommand: (VehicleCommand) -> Unit,
    onClimateAction: (TenetIovAction) -> Unit = {},
    onAcknowledgeUnresolved: () -> Unit = {},
    iovDataConsentGranted: Boolean = false,
    climatePreferencesScope: String? = null,
    onGrantIovDataConsent: () -> Unit = {},
    onRevokeIovDataConsent: () -> Unit = {},
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenClimate: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val supportedCommands = tenetBasicCommands.filter { command -> connector?.supports(command) == true }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("УПРАВЛЕНИЕ", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Охрана, двигатель и функции автомобиля", color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        item {
            TenetIovDataConsentCard(
                granted = iovDataConsentGranted,
                onGrant = onGrantIovDataConsent,
                onRevoke = onRevokeIovDataConsent
            )
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.PowerSettingsNew, null, tint = colors.primary)
                        Spacer(Modifier.width(9.dp))
                        Text("Двигатель", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(if (snapshot?.engineRunning?.value == true) "Работает" else if (snapshot?.engineRunning?.value == false) "Остановлен" else "Нет данных", color = colors.onSurfaceVariant, fontSize = 11.sp)
                    }
                    val engineCommands = supportedCommands.filter { it == VehicleCommand.START_ENGINE || it == VehicleCommand.STOP_ENGINE }
                    if (engineCommands.isEmpty()) {
                        Text("Запуск и остановка не показываются: IOV-адаптер не подтвердил поддержку этих команд для выбранного автомобиля.", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            engineCommands.forEach { command ->
                                CommandButton(command, busy, Modifier.weight(1f), onCommand)
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, null, tint = colors.primary)
                        Spacer(Modifier.width(9.dp))
                        Text("Доступ и охрана", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            when (snapshot?.securityArmed?.value) {
                                true -> "Под охраной"
                                false -> "Снята"
                                null -> "Нет данных"
                            },
                            color = colors.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                    val accessCommands = supportedCommands.filter {
                        it == VehicleCommand.LOCK_DOORS || it == VehicleCommand.UNLOCK_DOORS ||
                            it == VehicleCommand.ARM_SECURITY || it == VehicleCommand.DISARM_SECURITY
                    }
                    if (accessCommands.isEmpty()) {
                        Text("Управление замками и охраной появится только после подтверждения реальных возможностей IOV для этого VIN.", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
                    } else {
                        accessCommands.chunked(2).forEach { rowCommands ->
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                rowCommands.forEach { command -> CommandButton(command, busy, Modifier.weight(1f), onCommand) }
                                if (rowCommands.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        val extraCommands = supportedCommands.filter {
            it == VehicleCommand.OPEN_TRUNK || it == VehicleCommand.HORN_AND_LIGHTS
        }
        if (extraCommands.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Быстрые действия", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            extraCommands.forEach { command -> CommandButton(command, busy, Modifier.weight(1f), onCommand) }
                        }
                    }
                }
            }
        }
        item {
            TenetBodyControlCard(connector, busy, onClimateAction)
        }
        item {
            TenetSmartComfortEntryCard(onClick = onOpenClimate)
        }
        if (feedback != null) {
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = colors.secondaryContainer)) {
                    Text(feedback, modifier = Modifier.padding(13.dp), color = colors.onSecondaryContainer, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
        if (connector == null || !connector.isReady) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("IOV ещё не подключён", fontWeight = FontWeight.SemiBold)
                        Text("Вход в аккаунт TENET сам по себе не создаёт телематическую сессию. Пока нет действующей IOV-сессии, кнопки команд не показываются.", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
                        OfficialIovActivationGuide()
                        OutlinedButton(onClick = onOpenAccount, modifier = Modifier.fillMaxWidth()) { Text("Подключение TENET") }
                    }
                }
            }
        } else if (supportedCommands.isEmpty()) {
            item {
                Text(
                    "IOV-сессия есть, но адаптер не подтвердил ни одной команды для этого автомобиля. Команды скрыты.",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
        if (connector?.hasUnresolvedCommand == true) {
            item {
                var showManualReviewDialog by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { showManualReviewDialog = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Я проверил автомобиль вручную")
                }
                if (showManualReviewDialog) {
                    AlertDialog(
                        onDismissRequest = { showManualReviewDialog = false },
                        title = { Text("Подтвердить проверку") },
                        text = { Text("Продолжай только после фактической проверки автомобиля. Это снимет блок повторной отправки команды, результат которой IOV не подтвердил автоматически.") },
                        confirmButton = {
                            Button(onClick = { showManualReviewDialog = false; onAcknowledgeUnresolved() }) { Text("Подтвердить проверку") }
                        },
                        dismissButton = { TextButton(onClick = { showManualReviewDialog = false }) { Text("Отмена") } }
                    )
                }
            }
        }
    }
}

@Composable
private fun TenetSmartComfortEntryCard(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Keep this entry card visually aligned with the StarLine climate card.
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Thermostat,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "УПРАВЛЕНИЕ КЛИМАТОМ",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        "Подогревы сидений, руля, стёкол и другие функции автомобиля (7 шт.)",
                        color = colors.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Thermostat, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("Настроить подогревы и климат", fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Outlined.ChevronRight, null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun TenetIovClimateScreen(
    connector: TenetConnector?,
    snapshot: VehicleSnapshot?,
    busy: Boolean,
    climatePreferencesScope: String? = null,
    feedback: String? = null,
    onClimateAction: (TenetIovAction) -> Unit,
    onBack: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                TextButton(onClick = onBack) { Text("← Назад") }
                Text("Умный комфорт", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Подогревы, вентиляция и климат автомобиля",
                    color = colors.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }
        item {
            Text(
                "Параметры следующей команды передаются в TENET IOV. Фактическое состояние функций подтверждается отдельно телематикой автомобиля.",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        item {
            TenetIovClimateControls(
                connector = connector,
                snapshot = snapshot,
                busy = busy,
                climatePreferencesScope = climatePreferencesScope,
                onClimateAction = onClimateAction
            )
        }
        feedback?.let { message ->
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.secondaryContainer)
                ) {
                    Text(
                        message,
                        modifier = Modifier.padding(13.dp),
                        color = colors.onSecondaryContainer,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OfficialIovActivationGuide() {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            "Официальная активация: в приложении TENET открой «Гараж» → карточку автомобиля → «Активировать IOV» и выполни инструкции на экране.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        TextButton(onClick = {
            runCatching { uriHandler.openUri("https://tenet.ru/owners/tenet-app/") }
        }) {
            Text("Инструкция TENET по активации IOV")
        }
    }
}

private data class TenetIovBodyAction(
    val title: String,
    val action: TenetIovAction,
    val requiresConfirmation: Boolean = true
)

@Composable
private fun TenetBodyControlCard(
    connector: TenetConnector?,
    busy: Boolean,
    onAction: (TenetIovAction) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val actions = listOf(
        TenetIovBodyAction("Открыть окна", TenetIovAction.OpenWindows),
        TenetIovBodyAction("Закрыть окна", TenetIovAction.CloseWindows, requiresConfirmation = false),
        TenetIovBodyAction("Проветривание", TenetIovAction.VentilateWindows, requiresConfirmation = false),
        TenetIovBodyAction("Разблокировать багажник", TenetIovAction.UnlockTrunkDoor),
        TenetIovBodyAction("Открыть электробагажник", TenetIovAction.OpenPowerTrunkDoor),
        TenetIovBodyAction("Закрыть электробагажник", TenetIovAction.ClosePowerTrunkDoor, requiresConfirmation = false),
        TenetIovBodyAction("Открыть электролюк", TenetIovAction.OpenSunroof(com.carsmartlock.data.source.tenet.SunroofKind.ELECTRIC)),
        TenetIovBodyAction("Закрыть электролюк", TenetIovAction.CloseSunroof(com.carsmartlock.data.source.tenet.SunroofKind.ELECTRIC), requiresConfirmation = false),
        TenetIovBodyAction("Открыть панорамную крышу", TenetIovAction.OpenSunroof(com.carsmartlock.data.source.tenet.SunroofKind.PANORAMIC)),
        TenetIovBodyAction("Закрыть панорамную крышу", TenetIovAction.CloseSunroof(com.carsmartlock.data.source.tenet.SunroofKind.PANORAMIC), requiresConfirmation = false),
        TenetIovBodyAction("Приподнять люк", TenetIovAction.TiltSunroof(com.carsmartlock.data.source.tenet.SunroofKind.PANORAMIC))
    )
    val available = actions.filter { connector?.supports(it.action) == true }
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Окна, люк и багажник", fontWeight = FontWeight.SemiBold)
            if (connector?.isReady != true) {
                Text("Для этих функций требуется активная IOV-сессия.", color = colors.onSurfaceVariant, fontSize = 11.sp)
            } else if (available.isEmpty()) {
                Text("Адаптер не подтвердил эти операции для выбранного VIN. Кнопки скрыты.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
            } else {
                available.chunked(2).forEach { rowActions ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowActions.forEach { action ->
                            TenetIovBodyActionButton(action, busy, Modifier.weight(1f), onAction)
                        }
                        if (rowActions.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TenetIovBodyActionButton(
    item: TenetIovBodyAction,
    busy: Boolean,
    modifier: Modifier,
    onAction: (TenetIovAction) -> Unit
) {
    var showConfirmation by remember(item.action) { mutableStateOf(false) }
    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!busy) showConfirmation = false },
            title = { Text("Подтвердить действие") },
            text = { Text("Команда «${item.title.lowercase()}» будет передана автомобилю, если IOV повторно подтвердит поддержку и безопасность операции.") },
            confirmButton = {
                Button(onClick = { showConfirmation = false; onAction(item.action) }, enabled = !busy) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { showConfirmation = false }, enabled = !busy) { Text("Отмена") } }
        )
    }
    OutlinedButton(
        onClick = { if (item.requiresConfirmation) showConfirmation = true else onAction(item.action) },
        enabled = !busy,
        modifier = modifier
    ) { Text(item.title) }
}

@Composable
fun TenetIovClimateControls(
    connector: TenetConnector?,
    snapshot: VehicleSnapshot? = null,
    busy: Boolean,
    preferredTemperatureCelsius: Float? = null,
    onTemperatureChanged: (Float) -> Unit = {},
    climatePreferencesScope: String? = null,
    actuationBlockedReason: String? = null,
    onClimateAction: (TenetIovAction) -> Unit
) {
    TenetClimateActionCard(
        connector = connector,
        snapshot = snapshot,
        busy = busy,
        preferredTemperatureCelsius = preferredTemperatureCelsius,
        onTemperatureChanged = onTemperatureChanged,
        climatePreferencesScope = climatePreferencesScope,
        actuationBlockedReason = actuationBlockedReason,
        onClimateAction = onClimateAction
    )
}

@Composable
private fun TenetClimateActionCard(
    connector: TenetConnector?,
    snapshot: VehicleSnapshot?,
    busy: Boolean,
    preferredTemperatureCelsius: Float? = null,
    onTemperatureChanged: (Float) -> Unit = {},
    climatePreferencesScope: String? = null,
    actuationBlockedReason: String? = null,
    onClimateAction: (TenetIovAction) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val appContext = LocalContext.current.applicationContext
    fun normalizedStorageIdentity(raw: String?): String = raw.orEmpty()
        .filter(Char::isLetterOrDigit)
        .take(40)
        .ifBlank { "unverified" }
    val storageIdentity = normalizedStorageIdentity(climatePreferencesScope ?: connector?.targetVin)
    val draftPreferences = remember(appContext, storageIdentity, connector?.targetVin) {
        val current = appContext.getSharedPreferences("carsmartlock_tenet_climate_draft_$storageIdentity", Context.MODE_PRIVATE)
        val legacyIdentities = listOf(normalizedStorageIdentity(connector?.targetVin), "unverified")
            .distinct()
            .filter { it != storageIdentity }
        val keys = listOf(
            "temperature_celsius", "duration_minutes", "steering_wheel", "windshield",
            "rear_glass", "driver_seat", "passenger_seat", "driver_ventilation", "passenger_ventilation"
        )
        val editor = current.edit()
        var migrated = false
        legacyIdentities.forEach { legacyIdentity ->
            val legacy = appContext.getSharedPreferences("carsmartlock_tenet_climate_draft_$legacyIdentity", Context.MODE_PRIVATE)
            keys.forEach { key ->
                if (!current.contains(key) && legacy.contains(key)) {
                    when (val value = legacy.all[key]) {
                        is Boolean -> editor.putBoolean(key, value)
                        is Float -> editor.putFloat(key, value)
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is String -> editor.putString(key, value)
                    }
                    migrated = true
                }
            }
        }
        if (migrated) editor.commit()
        current
    }
    val liveZoneSetpoints = listOfNotNull(
        snapshot?.driverSetTemperatureCelsius,
        snapshot?.passengerSetTemperatureCelsius
    ).filter { it.value.isFinite() && it.value in 16.0..32.0 }
    val liveSetpointConflict = liveZoneSetpoints.size > 1 &&
        kotlin.math.abs(liveZoneSetpoints[0].value - liveZoneSetpoints[1].value) > 0.5
    val liveSetpoint = liveZoneSetpoints.maxByOrNull { it.observedAt }
        ?.value?.toFloat()?.takeIf { it.isFinite() && it in 16f..32f }
    val storedTemperature = draftPreferences.getFloat("temperature_celsius", Float.NaN)
        .takeIf { it.isFinite() && it in 16f..32f }
    var temperature by remember(draftPreferences, liveSetpoint, preferredTemperatureCelsius, connector?.isReady) {
        val sharedSetpoint = preferredTemperatureCelsius
            ?.takeIf { it.isFinite() && it in 16f..32f }
        val initialTemperature = sharedSetpoint
            ?: if (connector?.isReady == true) {
                liveSetpoint ?: storedTemperature ?: 28f
            } else {
                storedTemperature ?: liveSetpoint ?: 28f
            }
        mutableStateOf(initialTemperature.coerceIn(16f, 32f))
    }
    var duration by remember(draftPreferences) {
        mutableStateOf(draftPreferences.getFloat("duration_minutes", 10f).coerceIn(5f, 30f))
    }
    val iovReady = connector?.isReady == true
    var steeringWheel by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("steering_wheel", false)) }
    var windshield by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("windshield", false)) }
    var rearGlass by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("rear_glass", false)) }
    var driverSeat by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("driver_seat", false)) }
    var passengerSeat by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("passenger_seat", false)) }
    var driverVentilation by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("driver_ventilation", false)) }
    var passengerVentilation by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("passenger_ventilation", false)) }

    LaunchedEffect(iovReady, draftPreferences) {
        if (!iovReady) {
            // Never keep preselected actuator commands queued while IOV access is absent.
            steeringWheel = false
            windshield = false
            rearGlass = false
            driverSeat = false
            passengerSeat = false
            driverVentilation = false
            passengerVentilation = false
            draftPreferences.edit()
                .putBoolean("steering_wheel", false)
                .putBoolean("windshield", false)
                .putBoolean("rear_glass", false)
                .putBoolean("driver_seat", false)
                .putBoolean("passenger_seat", false)
                .putBoolean("driver_ventilation", false)
                .putBoolean("passenger_ventilation", false)
                .commit()
        }
    }

    LaunchedEffect(preferredTemperatureCelsius, draftPreferences) {
        val mirrored = preferredTemperatureCelsius
            ?.takeIf { it.isFinite() && it in 16f..32f }
            ?: return@LaunchedEffect
        if (kotlin.math.abs(temperature - mirrored) > 0.001f) {
            temperature = mirrored
        }
        draftPreferences.edit().putFloat("temperature_celsius", mirrored).commit()
    }

    val displayedTemperature = preferredTemperatureCelsius
        ?.takeIf { it.isFinite() && it in 16f..32f }
        ?: temperature

    var draftSaveFailed by remember(draftPreferences) { mutableStateOf(false) }
    fun saveBooleanPreference(key: String, value: Boolean) {
        draftSaveFailed = !draftPreferences.edit().putBoolean(key, value).commit()
    }

    val heating = TenetIovAction.OnePressHeating(
        OnePressHeatingSettings(
            temperatureRaw = displayedTemperature.toDouble(),
            durationRaw = duration.toDouble(),
            autoConditioner = true,
            enableAirConditioner = null,
            enableSteeringWheelHeating = steeringWheel,
            enableWindshieldHeating = windshield,
            rearDefrost = rearGlass,
            driverSeatHeating = if (driverSeat) IovClimateLevel.COMMON else IovClimateLevel.OFF,
            passengerSeatHeating = if (passengerSeat) IovClimateLevel.COMMON else IovClimateLevel.OFF,
            leftSeatHeating = IovClimateLevel.OFF,
            rightSeatHeating = IovClimateLevel.OFF
        )
    )
    val cooling = TenetIovAction.OnePressCooling(
        OnePressCoolingSettings(
            temperatureRaw = displayedTemperature.toDouble(),
            durationRaw = duration.toDouble(),
            autoConditioner = true,
            enableAirConditioner = true,
            driverSeatVentilation = if (driverVentilation) IovClimateLevel.COMMON else IovClimateLevel.OFF,
            passengerSeatVentilation = if (passengerVentilation) IovClimateLevel.COMMON else IovClimateLevel.OFF,
            leftSeatVentilation = IovClimateLevel.OFF,
            rightSeatVentilation = IovClimateLevel.OFF
        )
    )
    val canEditDraft = iovReady && !busy
    val heatingSupported = iovReady && connector?.supports(heating) == true
    val coolingSupported = iovReady && connector?.supports(cooling) == true

    val currentParameters = listOf(
        "Температура в салоне" to snapshot?.cabinTemperatureCelsius?.let { "${it.value} °C" },
        "Температура двигателя" to snapshot?.engineTemperatureCelsius?.let { "${it.value} °C" },
        "Установка водителя" to snapshot?.driverSetTemperatureCelsius?.let { "${it.value} °C" },
        "Установка пассажира" to snapshot?.passengerSetTemperatureCelsius?.let { "${it.value} °C" }
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Текущие параметры", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                currentParameters.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f), color = colors.onSurfaceVariant, fontSize = 12.sp)
                        Text(value ?: "Нет данных", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }


        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Опции устройства (7 шт.)", modifier = Modifier.weight(1f), fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        ClimateOptionCard("Подогрев сиденья водителя", "Сиденья", driverSeat, canEditDraft) { value -> driverSeat = value; saveBooleanPreference("driver_seat", value) }
        ClimateOptionCard("Подогрев сиденья пассажира", "Сиденья", passengerSeat, canEditDraft) { value -> passengerSeat = value; saveBooleanPreference("passenger_seat", value) }
        ClimateOptionCard("Подогрев руля", "Руль", steeringWheel, canEditDraft) { value -> steeringWheel = value; saveBooleanPreference("steering_wheel", value) }
        ClimateOptionCard("Обогрев лобового стекла", "Стёкла", windshield, canEditDraft) { value -> windshield = value; saveBooleanPreference("windshield", value) }
        ClimateOptionCard("Обогрев заднего стекла", "Стёкла", rearGlass, canEditDraft) { value -> rearGlass = value; saveBooleanPreference("rear_glass", value) }

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Thermostat, null, tint = colors.primary)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Климат и время работы", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("Климат, подогревы и вентиляция", color = colors.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Температура", modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Text("${displayedTemperature.toInt()} °C", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                if (liveSetpointConflict) {
                    Text(
                        "TENET передал разные уставки водителя и пассажира. Показана последняя обновлённая; выбранное значение будет общей уставкой следующей команды.",
                        color = colors.tertiary,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
                Slider(
                    value = displayedTemperature,
                    onValueChange = { value ->
                        temperature = value
                        draftPreferences.edit().putFloat("temperature_celsius", value).apply()
                        onTemperatureChanged(value)
                    },
                    onValueChangeFinished = {
                        draftSaveFailed = !draftPreferences.edit().putFloat("temperature_celsius", temperature).commit()
                    },
                    valueRange = 16f..32f,
                    steps = 15,
                    enabled = canEditDraft
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Время работы", modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Text("${duration.toInt()} мин", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Slider(
                    value = duration,
                    onValueChange = { value ->
                        duration = value
                        draftPreferences.edit().putFloat("duration_minutes", value).apply()
                    },
                    onValueChangeFinished = {
                        draftSaveFailed = !draftPreferences.edit().putFloat("duration_minutes", duration).commit()
                    },
                    valueRange = 5f..30f,
                    steps = 4,
                    enabled = canEditDraft
                )
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                Text("Параметры следующей команды", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
                Text(
                    "Выбор сохраняется на этом устройстве отдельно для выбранного автомобиля. Переключатели задают состав следующей команды и не означают, что функция уже включена в автомобиле.",
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                if (draftSaveFailed) {
                    Text("Не удалось записать параметры в память устройства. Проверь свободное место и повтори изменение.", color = colors.error, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
        }

        ClimateOptionCard("Вентиляция сиденья водителя", "Сиденья", driverVentilation, canEditDraft) { value -> driverVentilation = value; saveBooleanPreference("driver_ventilation", value) }
        ClimateOptionCard("Вентиляция сиденья пассажира", "Сиденья", passengerVentilation, canEditDraft) { value -> passengerVentilation = value; saveBooleanPreference("passenger_ventilation", value) }

        val coolingSelected = driverVentilation || passengerVentilation
        val selectedActionSupported = if (coolingSelected) coolingSupported else heatingSupported
        Button(
            onClick = { onClimateAction(if (coolingSelected) cooling else heating) },
            enabled = selectedActionSupported && !busy && actuationBlockedReason == null,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(if (coolingSelected) Icons.Outlined.AcUnit else Icons.Outlined.Whatshot, null)
            Spacer(Modifier.width(7.dp))
            Text("Сохранить настройки комфорта")
        }
        if (connector?.isReady != true) {
            Text("IOV-сессия не активна. Ползунки и переключатели заблокированы; параметры можно менять и отправлять только после подтверждения IOV для этого автомобиля.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
        } else if (!heatingSupported && !coolingSupported) {
            Text("Адаптер не подтвердил подогрев или охлаждение с выбранными параметрами для этого VIN. Кнопка остаётся недоступной.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
        } else {
            Text("Доступность операции проверяется отдельно. После отправки приложение ждёт подтверждения IOV и не повторяет команду автоматически.", color = colors.onSurfaceVariant, fontSize = 10.sp, lineHeight = 14.sp)
        }
    }

}


@Composable
private fun ClimateOptionCard(
    title: String,
    category: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(category, fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
private fun ClimateToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 11.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun CommandButton(
    command: VehicleCommand,
    busy: Boolean,
    modifier: Modifier,
    onCommand: (VehicleCommand) -> Unit
) {
    var confirm by remember(command) { mutableStateOf(false) }
    val label = when (command) {
        VehicleCommand.START_ENGINE -> "Запустить"
        VehicleCommand.STOP_ENGINE -> "Остановить"
        VehicleCommand.LOCK_DOORS -> "Закрыть двери"
        VehicleCommand.UNLOCK_DOORS -> "Открыть двери"
        VehicleCommand.ARM_SECURITY -> "Включить охрану"
        VehicleCommand.DISARM_SECURITY -> "Снять с охраны"
        VehicleCommand.OPEN_TRUNK -> "Открыть багажник"
        VehicleCommand.HORN_AND_LIGHTS -> "Найти автомобиль"
        else -> command.name
    }
    val requiresConfirmation = command in setOf(
        VehicleCommand.START_ENGINE,
        VehicleCommand.STOP_ENGINE,
        VehicleCommand.UNLOCK_DOORS,
        VehicleCommand.DISARM_SECURITY,
        VehicleCommand.OPEN_TRUNK
    )

    if (requiresConfirmation && confirm) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirm = false },
            title = { Text("Подтвердить действие?") },
            text = { Text("Команда «$label» будет отправлена через TENET IOV только после повторной проверки состояния и возможностей автомобиля. Приложение не повторяет команду автоматически.") },
            confirmButton = {
                Button(onClick = { confirm = false; onCommand(command) }, enabled = !busy) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }, enabled = !busy) { Text("Отмена") } }
        )
    }

    val action: () -> Unit = {
        if (requiresConfirmation) confirm = true else onCommand(command)
    }
    if (command == VehicleCommand.START_ENGINE || command == VehicleCommand.STOP_ENGINE) {
        Button(onClick = action, enabled = !busy, modifier = modifier) {
            Icon(Icons.Outlined.PowerSettingsNew, null)
            Spacer(Modifier.width(6.dp))
            Text(label)
        }
    } else {
        OutlinedButton(onClick = action, enabled = !busy, modifier = modifier) {
            when (command) {
                VehicleCommand.LOCK_DOORS, VehicleCommand.ARM_SECURITY -> Icon(Icons.Outlined.Lock, null)
                VehicleCommand.UNLOCK_DOORS, VehicleCommand.DISARM_SECURITY -> Icon(Icons.Outlined.LockOpen, null)
                else -> Unit
            }
            Text(label)
        }
    }
}
