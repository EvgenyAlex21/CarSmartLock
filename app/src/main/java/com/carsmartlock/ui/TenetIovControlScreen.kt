package com.carsmartlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carsmartlock.data.model.VehicleCommand
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.model.SourcedValue
import com.carsmartlock.data.model.preferNewestTelemetryValue
import com.carsmartlock.data.source.starline.StarLineState
import com.carsmartlock.data.source.tenet.TenetConnector
import com.carsmartlock.data.source.tenet.TenetIovAction
import com.carsmartlock.data.source.tenet.OnePressHeatingSettings
import com.carsmartlock.data.source.tenet.OnePressCoolingSettings
import com.carsmartlock.data.source.tenet.IovClimateLevel
import java.time.Instant

/** Includes two front seats and the two rear outboard seats, with heat and ventilation. */
private val TENET_CLIMATE_OPTION_KEYS = setOf(
    "driver_seat", "passenger_seat", "rear_left_seat", "rear_right_seat",
    "steering_wheel", "windshield", "rear_glass",
    "driver_ventilation", "passenger_ventilation", "rear_left_ventilation", "rear_right_ventilation",
    "temperature_and_runtime"
)
val TENET_CLIMATE_OPTION_COUNT: Int get() = TENET_CLIMATE_OPTION_KEYS.size

private fun <T> freshTenetObservation(value: SourcedValue<T>?, nowEpochSeconds: Long): SourcedValue<T>? =
    value?.takeIf {
        !it.isStale && it.observedAt.epochSecond in (nowEpochSeconds - 300)..(nowEpochSeconds + 30)
    }

private data class TenetUiVehicleFlags(
    val engineRunning: Boolean?,
    val securityArmed: Boolean?,
    val doorsLocked: Boolean?,
    val anyDoorOpen: Boolean?,
    val hoodOpen: Boolean?,
    val trunkOpen: Boolean?
)

private fun resolveTenetUiVehicleFlags(
    snapshot: VehicleSnapshot?,
    starLineState: StarLineState?
): TenetUiVehicleFlags {
    val now = Instant.now().epochSecond
    // Engine, alarm and arming flags come from the StarLine state payload.
    // Do not let a newer common/telemetry timestamp make an older state look fresh.
    val starLineObservedEpoch = starLineState?.stateUpdatedAtEpochSeconds
        ?.takeIf { it in (now - 300)..(now + 30) }
    val starLineObservedAt = starLineObservedEpoch?.let(Instant::ofEpochSecond)
    // Never use a stale StarLine cache as a live TENET mirror. A missing or old
    // observation must leave the field unknown instead of guessing its state.
    val freshStarLine = starLineState.takeIf { starLineObservedAt != null }
    val starLineEngine = when {
        freshStarLine?.remoteStartActive == true || freshStarLine?.engineRunning == true -> true
        freshStarLine?.engineRunning == false && freshStarLine.remoteStartActive != true -> false
        else -> null
    }
    return TenetUiVehicleFlags(
        engineRunning = preferNewestTelemetryValue(freshTenetObservation(snapshot?.engineRunning, now), starLineEngine, starLineObservedAt),
        securityArmed = preferNewestTelemetryValue(freshTenetObservation(snapshot?.securityArmed, now), freshStarLine?.isArmed, starLineObservedAt),
        // StarLine's armed flag is not equivalent to physical door-lock state;
        // don't infer locked doors from an armed alarm.
        doorsLocked = preferNewestTelemetryValue(freshTenetObservation(snapshot?.doorsLocked, now), null, starLineObservedAt),
        anyDoorOpen = preferNewestTelemetryValue(freshTenetObservation(snapshot?.anyDoorOpen, now), freshStarLine?.anyDoorOpen, starLineObservedAt),
        hoodOpen = preferNewestTelemetryValue(freshTenetObservation(snapshot?.hoodOpen, now), freshStarLine?.hoodOpen, starLineObservedAt),
        trunkOpen = preferNewestTelemetryValue(freshTenetObservation(snapshot?.trunkOpen, now), freshStarLine?.trunkOpen, starLineObservedAt)
    )
}

private fun commandAlreadySatisfied(command: VehicleCommand, flags: TenetUiVehicleFlags): Boolean = when (command) {
    VehicleCommand.START_ENGINE -> flags.engineRunning == true
    VehicleCommand.STOP_ENGINE -> flags.engineRunning == false
    VehicleCommand.LOCK_DOORS -> flags.doorsLocked == true
    VehicleCommand.UNLOCK_DOORS -> flags.doorsLocked == false
    VehicleCommand.ARM_SECURITY -> flags.securityArmed == true
    VehicleCommand.DISARM_SECURITY -> flags.securityArmed == false
    VehicleCommand.OPEN_TRUNK -> flags.trunkOpen == true
    else -> false
}


@Composable
fun TenetIovControlSection(
    connector: TenetConnector?,
    snapshot: VehicleSnapshot?,
    busy: Boolean,
    feedback: String?,
    onCommand: (VehicleCommand) -> Unit,
    onClimateAction: (TenetIovAction) -> Unit = {},
    onClimatePlan: (List<TenetIovAction>) -> Unit = {},
    onAcknowledgeUnresolved: () -> Unit = {},
    hiddenBasicCommands: Set<VehicleCommand> = emptySet(),
    includeClimateControls: Boolean = true,
    sharedStarLineState: StarLineState? = null
) {
    val colors = MaterialTheme.colorScheme
    val iovReady = connector?.isReady == true
    val flags = resolveTenetUiVehicleFlags(snapshot, sharedStarLineState)
    val tenetEngineStateForCommands = freshTenetObservation(snapshot?.engineRunning, Instant.now().epochSecond)?.value
    var showManualReviewDialog by remember { mutableStateOf(false) }
    val bodyActions = tenetBodyActions()

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Security, null, tint = colors.primary)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ШТАТНЫЕ КОМАНДЫ TENET IOV", fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.6.sp)
                    Text("Дополнительные функции автомобиля", color = colors.onSurfaceVariant, fontSize = 10.sp)
                }
                Text(
                    when {
                        !iovReady -> "Не активно"
                        flags.securityArmed == true -> "Под охраной"
                        flags.securityArmed == false -> "Охрана снята"
                        else -> "Нет статуса"
                    },
                    color = if (iovReady) colors.primary else colors.tertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!iovReady) {
                Text(
                    "IOV-сессия не активна. Команды показаны для ознакомления, но заблокированы до подключения и подтверждения возможностей автомобиля.",
                    color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp
                )
            } else if (connector != null && !connector.isReady) {
                Text("IOV ещё не подтвердил активную сессию выбранного автомобиля. Команды заблокированы.", color = colors.onSurfaceVariant, fontSize = 11.sp)
            }

            if (includeClimateControls && iovReady) {
                TenetClimateActionCard(
                    connector = connector,
                    snapshot = snapshot,
                    busy = busy,
                    onClimatePlan = onClimatePlan
                )
            }

            val visibleTenetEngineCommands = listOf(
                VehicleCommand.START_ENGINE,
                VehicleCommand.STOP_ENGINE
            ).filterNot { it in hiddenBasicCommands }
            if (visibleTenetEngineCommands.isNotEmpty()) {
                Text("Двигатель", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Keep the original two-column slots when a duplicate TENET command
                    // is hidden because StarLine owns that action in combined mode.
                    listOf(
                        VehicleCommand.START_ENGINE,
                        VehicleCommand.STOP_ENGINE
                    ).forEach { command ->
                        if (command in hiddenBasicCommands) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val engineStateAllowsCommand = when (command) {
                                VehicleCommand.START_ENGINE -> tenetEngineStateForCommands == false
                                VehicleCommand.STOP_ENGINE -> tenetEngineStateForCommands == true
                                else -> false
                            }
                            val available = iovReady && connector?.supports(command) == true && engineStateAllowsCommand
                            val alreadySatisfied = when (command) {
                                VehicleCommand.START_ENGINE -> tenetEngineStateForCommands == true
                                VehicleCommand.STOP_ENGINE -> tenetEngineStateForCommands == false
                                else -> false
                            }
                            CommandButton(
                                command = command,
                                busy = busy,
                                modifier = Modifier.weight(1f),
                                onCommand = onCommand,
                                available = available,
                                alreadySatisfied = alreadySatisfied
                            )
                        }
                    }
                }
                if (iovReady && visibleTenetEngineCommands.any { connector?.supports(it) == true } && tenetEngineStateForCommands == null) {
                    Text(
                        "Состояние двигателя TENET ещё не подтверждено свежими данными. Команды запуска и остановки временно отключены.",
                        color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp
                    )
                }
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
            Text("Доступ и охрана", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                when (flags.securityArmed) {
                    true -> "Охрана включена"
                    false -> "Охрана снята"
                    null -> "Состояние охраны не получено"
                },
                color = colors.onSurfaceVariant, fontSize = 11.sp
            )
            listOf(
                VehicleCommand.LOCK_DOORS,
                VehicleCommand.UNLOCK_DOORS,
                VehicleCommand.ARM_SECURITY,
                VehicleCommand.DISARM_SECURITY
            ).chunked(2).forEach { rowCommands ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowCommands.forEach { command ->
                        if (command in hiddenBasicCommands) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            CommandButton(
                                command = command,
                                busy = busy,
                                modifier = Modifier.weight(1f),
                                onCommand = onCommand,
                                available = iovReady && connector?.supports(command) == true,
                                alreadySatisfied = commandAlreadySatisfied(command, flags)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
            val visibleTenetSearchCommands = listOf(VehicleCommand.HORN_AND_LIGHTS)
                .filterNot { it in hiddenBasicCommands }
            if (visibleTenetSearchCommands.isNotEmpty()) {
                Text("Поиск автомобиля", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleTenetSearchCommands.forEach { command ->
                        CommandButton(
                            command = command,
                            busy = busy,
                            modifier = Modifier.weight(1f),
                            onCommand = onCommand,
                            available = iovReady && connector?.supports(command) == true,
                            alreadySatisfied = commandAlreadySatisfied(command, flags)
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
            Text("Окна, люк и электробагажник", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Багажник: ${when (flags.trunkOpen) { true -> "Открыт"; false -> "Закрыт"; null -> "Нет данных" }}",
                color = colors.onSurfaceVariant,
                fontSize = 11.sp
            )
            bodyActions.chunked(2).forEach { rowActions ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowActions.forEach { action ->
                        val alreadySatisfied = when (action.action) {
                            TenetIovAction.OpenPowerTrunkDoor -> flags.trunkOpen == true
                            TenetIovAction.ClosePowerTrunkDoor -> flags.trunkOpen == false
                            else -> false
                        }
                        TenetIovBodyActionButton(
                            item = action,
                            busy = busy,
                            modifier = Modifier.weight(1f),
                            enabled = iovReady && connector?.supports(action.action) == true,
                            alreadySatisfied = alreadySatisfied,
                            onAction = onClimateAction
                        )
                    }
                    if (rowActions.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (iovReady && bodyActions.none { connector?.supports(it.action) == true }) {
                Text("Адаптер пока не подтвердил поддержку окон, люка или багажника для этого VIN. Кнопки останутся недоступными до подтверждения.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
            }

            if (hiddenBasicCommands.isNotEmpty()) {
                Text(
                    "Команды, доступные через оба источника, показаны только у одного провайдера. Уникальные функции TENET остаются доступны отдельно.",
                    color = colors.onSurfaceVariant, fontSize = 10.sp, lineHeight = 14.sp
                )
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
    val flags = resolveTenetUiVehicleFlags(snapshot, null)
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
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, null, tint = colors.primary)
                        Spacer(Modifier.width(9.dp))
                        Text("Охрана автомобиля", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(
                            when (flags.securityArmed) { true -> "Включена"; false -> "Выключена"; null -> "Нет данных" },
                            color = colors.onSurfaceVariant, fontSize = 11.sp
                        )
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                    SecurityStatusRow("Центральный замок", when (flags.doorsLocked) { true -> "Закрыт"; false -> "Открыт"; null -> "Нет данных" })
                    SecurityStatusRow("Тревога", when (snapshot?.alarmTriggered?.value) { true -> "СРАБОТАЛА"; false -> "Нет тревоги"; null -> "Нет данных" })
                    if (snapshot?.alarmTriggered?.value == true) {
                        Text("TENET IOV передал активный флаг тревоги. Событие также появится в истории после получения подтверждённого изменения состояния.", color = colors.error, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    SecurityStatusRow("Двери", when (flags.anyDoorOpen) { true -> "Есть открытые"; false -> "Закрыты"; null -> "Нет данных" })
                    SecurityStatusRow("Капот", when (flags.hoodOpen) { true -> "Открыт"; false -> "Закрыт"; null -> "Нет данных" })
                    SecurityStatusRow("Багажник", when (flags.trunkOpen) { true -> "Открыт"; false -> "Закрыт"; null -> "Нет данных" })
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
                    Text(
                        "Команды открытия дверей, центрального замка и постановки на охрану находятся во вкладке «Управление».",
                        color = colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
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
    val iovReady = connector?.isReady == true
    val flags = resolveTenetUiVehicleFlags(snapshot, null)
    val tenetEngineStateForCommands = freshTenetObservation(snapshot?.engineRunning, Instant.now().epochSecond)?.value
    val engineCommands = listOf(VehicleCommand.START_ENGINE, VehicleCommand.STOP_ENGINE)
    val accessCommands = listOf(
        VehicleCommand.LOCK_DOORS,
        VehicleCommand.UNLOCK_DOORS,
        VehicleCommand.ARM_SECURITY,
        VehicleCommand.DISARM_SECURITY
    )
    // Trunk operations are rendered once in the body-control card below.
    val quickCommands = listOf(VehicleCommand.HORN_AND_LIGHTS)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("УПРАВЛЕНИЕ", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Двигатель и функции автомобиля", color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.PowerSettingsNew, null, tint = colors.primary)
                        Spacer(Modifier.width(9.dp))
                        Text("Двигатель", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(
                            when (flags.engineRunning) { true -> "Работает"; false -> "Остановлен"; null -> "Нет данных" },
                            color = colors.onSurfaceVariant, fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        engineCommands.forEach { command ->
                            val engineStateAllowsCommand = when (command) {
                                VehicleCommand.START_ENGINE -> tenetEngineStateForCommands == false
                                VehicleCommand.STOP_ENGINE -> tenetEngineStateForCommands == true
                                else -> false
                            }
                            CommandButton(
                                command = command,
                                busy = busy,
                                modifier = Modifier.weight(1f),
                                onCommand = onCommand,
                                available = iovReady && connector?.supports(command) == true && engineStateAllowsCommand,
                                alreadySatisfied = when (command) {
                                    VehicleCommand.START_ENGINE -> tenetEngineStateForCommands == true
                                    VehicleCommand.STOP_ENGINE -> tenetEngineStateForCommands == false
                                    else -> false
                                }
                            )
                        }
                    }
                    if (!iovReady) {
                        Text("Запуск и остановка станут доступны после активации IOV. До этого кнопки не отправляют запросы.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
                    } else if (engineCommands.none { connector?.supports(it) == true }) {
                        Text("Адаптер не подтвердил команды двигателя для этого VIN. Кнопки остаются недоступными.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
                    } else if (tenetEngineStateForCommands == null) {
                        Text("Состояние двигателя TENET ещё не подтверждено свежими данными. Команды запуска и остановки временно отключены.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, null, tint = colors.primary)
                        Spacer(Modifier.width(9.dp))
                        Text("Доступ и охрана", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(
                            when (flags.securityArmed) { true -> "Под охраной"; false -> "Охрана снята"; null -> "Нет данных" },
                            color = colors.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                    }
                    Text(
                        "Центральный замок: ${when (flags.doorsLocked) { true -> "Закрыт"; false -> "Открыт"; null -> "Нет данных" }} · Двери: ${when (flags.anyDoorOpen) { true -> "Открыты"; false -> "Закрыты"; null -> "Нет данных" }}",
                        color = colors.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
                    accessCommands.chunked(2).forEach { rowCommands ->
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            rowCommands.forEach { command ->
                                CommandButton(
                                    command = command,
                                    busy = busy,
                                    modifier = Modifier.weight(1f),
                                    onCommand = onCommand,
                                    available = iovReady && connector?.supports(command) == true,
                                    alreadySatisfied = commandAlreadySatisfied(command, flags)
                                )
                            }
                        }
                    }
                    if (!iovReady) {
                        Text(
                            "Открытие дверей и управление охраной доступны после активации IOV и проверки поддержки для этого автомобиля.",
                            color = colors.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    } else if (accessCommands.none { connector?.supports(it) == true }) {
                        Text(
                            "Адаптер не подтвердил команды замков и охраны для этого VIN. Кнопки остаются недоступными.",
                            color = colors.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Поиск автомобиля", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        quickCommands.forEach { command ->
                            CommandButton(
                                command = command,
                                busy = busy,
                                modifier = Modifier.weight(1f),
                                onCommand = onCommand,
                                available = iovReady && connector?.supports(command) == true,
                                alreadySatisfied = commandAlreadySatisfied(command, flags)
                            )
                        }
                    }
                    if (!iovReady) {
                        Text("Действия будут доступны после подключения IOV и подтверждения поддержки для автомобиля.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
            }
        }
        item {
            TenetBodyControlCard(connector, snapshot, busy, onClimateAction)
        }
        item {
            TenetSmartComfortEntryCard(onClick = onOpenClimate)
        }
        item {
            TenetIovDataConsentCard(
                granted = iovDataConsentGranted,
                onGrant = onGrantIovDataConsent,
                onRevoke = onRevokeIovDataConsent
            )
        }
        if (feedback != null) {
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                    Text(feedback, modifier = Modifier.padding(13.dp), color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
        if (!iovReady) {
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("IOV ещё не подключён", fontWeight = FontWeight.SemiBold)
                        Text("Кнопки управления отображаются, но заблокированы. Вход в аккаунт TENET сам по себе не создаёт телематическую сессию.", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
                        OfficialIovActivationGuide()
                        OutlinedButton(onClick = onOpenAccount, modifier = Modifier.fillMaxWidth()) { Text("Подключение TENET") }
                    }
                }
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
                        dismissButton = { TextButton(onClick = { showManualReviewDialog = false }) { Text("Отмена") }
                        }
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
                        "Подогревы сидений, руля, стёкол и другие функции автомобиля (${TENET_CLIMATE_OPTION_COUNT} шт.)",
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
    onClimatePlan: (List<TenetIovAction>) -> Unit,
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
                onClimatePlan = onClimatePlan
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
        TextButton(
            onClick = { runCatching { uriHandler.openUri("https://tenet.ru/owners/tenet-app/") } },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Инструкция TENET по активации IOV",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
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
    snapshot: VehicleSnapshot?,
    busy: Boolean,
    onAction: (TenetIovAction) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val iovReady = connector?.isReady == true
    val actions = tenetBodyActions()
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Окна, люк и багажник", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Багажник: ${when (snapshot?.trunkOpen?.value) { true -> "Открыт"; false -> "Закрыт"; null -> "Нет данных" }}",
                color = colors.onSurfaceVariant,
                fontSize = 11.sp
            )
            actions.chunked(2).forEach { rowActions ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowActions.forEach { action ->
                        val alreadySatisfied = when (action.action) {
                            TenetIovAction.OpenPowerTrunkDoor -> snapshot?.trunkOpen?.value == true
                            TenetIovAction.ClosePowerTrunkDoor -> snapshot?.trunkOpen?.value == false
                            else -> false
                        }
                        TenetIovBodyActionButton(
                            item = action,
                            busy = busy,
                            modifier = Modifier.weight(1f),
                            enabled = iovReady && connector?.supports(action.action) == true,
                            alreadySatisfied = alreadySatisfied,
                            onAction = onAction
                        )
                    }
                    if (rowActions.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (!iovReady) {
                Text("Для выполнения команд требуется активная IOV-сессия. Кнопки станут доступны только после подтверждения поддержки автомобиля.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
            } else if (actions.none { connector?.supports(it.action) == true }) {
                Text("Адаптер не подтвердил эти операции для выбранного VIN. Кнопки остаются недоступными.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
    }
}

private fun tenetBodyActions(): List<TenetIovBodyAction> = listOf(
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

@Composable
private fun TenetIovBodyActionButton(
    item: TenetIovBodyAction,
    busy: Boolean,
    modifier: Modifier,
    enabled: Boolean,
    alreadySatisfied: Boolean = false,
    onAction: (TenetIovAction) -> Unit
) {
    var showConfirmation by remember(item.action) { mutableStateOf(false) }
    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!busy) showConfirmation = false },
            title = { Text("Подтвердить действие") },
            text = { Text("Команда «${item.title.lowercase()}» будет передана автомобилю, только если IOV повторно подтвердит поддержку и безопасность операции.") },
            confirmButton = {
                Button(onClick = { showConfirmation = false; onAction(item.action) }, enabled = !busy && enabled) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { showConfirmation = false }, enabled = !busy) { Text("Отмена") }
            }
        )
    }
    OutlinedButton(
        onClick = { if (item.requiresConfirmation) showConfirmation = true else onAction(item.action) },
        enabled = enabled && !busy && !alreadySatisfied,
        modifier = modifier.heightIn(min = 54.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                item.title,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                maxLines = 3,
                textAlign = TextAlign.Center
            )
            if (alreadySatisfied) {
                Text(
                    "Уже выполнено",
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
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
    onClimatePlan: (List<TenetIovAction>) -> Unit
) {
    TenetClimateActionCard(
        connector = connector,
        snapshot = snapshot,
        busy = busy,
        preferredTemperatureCelsius = preferredTemperatureCelsius,
        onTemperatureChanged = onTemperatureChanged,
        climatePreferencesScope = climatePreferencesScope,
        actuationBlockedReason = actuationBlockedReason,
        onClimatePlan = onClimatePlan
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
    onClimatePlan: (List<TenetIovAction>) -> Unit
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
            "rear_glass", "driver_seat", "passenger_seat", "rear_left_seat", "rear_right_seat",
            "driver_ventilation", "passenger_ventilation", "rear_left_ventilation", "rear_right_ventilation"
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
    var rearLeftSeat by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("rear_left_seat", false)) }
    var rearRightSeat by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("rear_right_seat", false)) }
    var driverVentilation by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("driver_ventilation", false)) }
    var passengerVentilation by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("passenger_ventilation", false)) }
    var rearLeftVentilation by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("rear_left_ventilation", false)) }
    var rearRightVentilation by remember(draftPreferences, iovReady) { mutableStateOf(iovReady && draftPreferences.getBoolean("rear_right_ventilation", false)) }

    LaunchedEffect(iovReady, draftPreferences) {
        if (!iovReady) {
            // Never keep preselected actuator commands queued while IOV access is absent.
            steeringWheel = false
            windshield = false
            rearGlass = false
            driverSeat = false
            passengerSeat = false
            rearLeftSeat = false
            rearRightSeat = false
            driverVentilation = false
            passengerVentilation = false
            rearLeftVentilation = false
            rearRightVentilation = false
            draftPreferences.edit()
                .putBoolean("steering_wheel", false)
                .putBoolean("windshield", false)
                .putBoolean("rear_glass", false)
                .putBoolean("driver_seat", false)
                .putBoolean("passenger_seat", false)
                .putBoolean("rear_left_seat", false)
                .putBoolean("rear_right_seat", false)
                .putBoolean("driver_ventilation", false)
                .putBoolean("passenger_ventilation", false)
                .putBoolean("rear_left_ventilation", false)
                .putBoolean("rear_right_ventilation", false)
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

    val climateSettings = com.carsmartlock.data.source.tenet.ClimateSettings(
        // This card always sends a climate setpoint + runtime; feature switches only
        // choose the accompanying seat/glass actuators. Do not turn the whole climate
        // system off merely because all optional heaters are unchecked.
        enabled = true,
        temperatureRaw = displayedTemperature.toDouble(),
        durationRaw = duration.toDouble(),
        autoConditioner = true,
        driverSeatHeating = if (driverSeat) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        passengerSeatHeating = if (passengerSeat) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        leftSeatHeating = if (rearLeftSeat) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        rightSeatHeating = if (rearRightSeat) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        driverSeatVentilation = if (driverVentilation) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        passengerSeatVentilation = if (passengerVentilation) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        leftSeatVentilation = if (rearLeftVentilation) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        rightSeatVentilation = if (rearRightVentilation) IovClimateLevel.COMMON else IovClimateLevel.OFF,
        windshieldHeating = windshield,
        rearDefrost = rearGlass
    )
    val climateAction = TenetIovAction.ControlClimate(climateSettings)
    val steeringAction = when {
        steeringWheel -> TenetIovAction.EnableSteeringWheelHeating
        snapshot?.steeringWheelHeating?.value == true -> TenetIovAction.DisableSteeringWheelHeating
        else -> null
    }
    val climateActions = buildList {
        add(climateAction)
        steeringAction?.let(::add)
    }
    val canEditDraft = iovReady && !busy
    val climateSupported = iovReady && connector?.supports(climateAction) == true
    val steeringSupported = steeringAction == null || (iovReady && connector?.supports(steeringAction) == true)
    val selectedActionsSupported = climateSupported && steeringSupported

    val currentParameters = listOf(
        "Температура в салоне" to snapshot?.cabinTemperatureCelsius?.let { "${it.value} °C" },
        "Температура двигателя" to snapshot?.engineTemperatureCelsius?.let { "${it.value} °C" },
        "Установка водителя" to snapshot?.driverSetTemperatureCelsius?.let { "${it.value} °C" },
        "Установка пассажира" to snapshot?.passengerSetTemperatureCelsius?.let { "${it.value} °C" }
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
        ) {
            Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            Text("Опции устройства (${TENET_CLIMATE_OPTION_COUNT} шт.)", modifier = Modifier.weight(1f), fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        ClimateOptionCard("Подогрев сиденья водителя", "Сиденья", driverSeat, canEditDraft) { value -> driverSeat = value; saveBooleanPreference("driver_seat", value) }
        ClimateOptionCard("Подогрев сиденья пассажира", "Сиденья", passengerSeat, canEditDraft) { value -> passengerSeat = value; saveBooleanPreference("passenger_seat", value) }
        ClimateOptionCard("Подогрев заднего левого сиденья", "Задние сиденья", rearLeftSeat, canEditDraft) { value -> rearLeftSeat = value; saveBooleanPreference("rear_left_seat", value) }
        ClimateOptionCard("Подогрев заднего правого сиденья", "Задние сиденья", rearRightSeat, canEditDraft) { value -> rearRightSeat = value; saveBooleanPreference("rear_right_seat", value) }
        ClimateOptionCard("Подогрев руля", "Руль", steeringWheel, canEditDraft) { value -> steeringWheel = value; saveBooleanPreference("steering_wheel", value) }
        ClimateOptionCard("Обогрев лобового стекла", "Стёкла", windshield, canEditDraft) { value -> windshield = value; saveBooleanPreference("windshield", value) }
        ClimateOptionCard("Обогрев заднего стекла", "Стёкла", rearGlass, canEditDraft) { value -> rearGlass = value; saveBooleanPreference("rear_glass", value) }

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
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
        ClimateOptionCard("Вентиляция заднего левого сиденья", "Задние сиденья", rearLeftVentilation, canEditDraft) { value -> rearLeftVentilation = value; saveBooleanPreference("rear_left_ventilation", value) }
        ClimateOptionCard("Вентиляция заднего правого сиденья", "Задние сиденья", rearRightVentilation, canEditDraft) { value -> rearRightVentilation = value; saveBooleanPreference("rear_right_ventilation", value) }

        Button(
            onClick = { onClimatePlan(climateActions) },
            enabled = selectedActionsSupported && !busy && actuationBlockedReason == null,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Сохранить настройки комфорта")
        }
        if (connector?.isReady != true) {
            Text("IOV-сессия не активна. Ползунки и переключатели заблокированы; параметры можно менять и отправлять только после подтверждения IOV для этого автомобиля.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
        } else if (!selectedActionsSupported) {
            Text("Адаптер не подтвердил все выбранные климатические операции для этого VIN. Ничего не отправлено.", color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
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
        colors = CardDefaults.cardColors(containerColor = colors.surface),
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
    onCommand: (VehicleCommand) -> Unit,
    available: Boolean = true,
    alreadySatisfied: Boolean = false
) {
    var confirm by remember(command) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val label = when (command) {
        VehicleCommand.START_ENGINE -> if (alreadySatisfied) "Двигатель уже работает" else "Запустить"
        VehicleCommand.STOP_ENGINE -> if (alreadySatisfied) "Двигатель остановлен" else "Остановить"
        VehicleCommand.LOCK_DOORS -> if (alreadySatisfied) "Двери закрыты" else "Закрыть двери"
        VehicleCommand.UNLOCK_DOORS -> if (alreadySatisfied) "Двери открыты" else "Открыть двери"
        VehicleCommand.ARM_SECURITY -> if (alreadySatisfied) "Охрана включена" else "Включить охрану"
        VehicleCommand.DISARM_SECURITY -> if (alreadySatisfied) "Охрана снята" else "Снять с охраны"
        VehicleCommand.OPEN_TRUNK -> if (alreadySatisfied) "Багажник открыт" else "Открыть багажник"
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
    val canExecute = available && !busy && !alreadySatisfied

    if (requiresConfirmation && confirm) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirm = false },
            title = { Text("Подтвердить действие?") },
            text = { Text("Команда «$label» будет отправлена через TENET IOV только после повторной проверки состояния и возможностей автомобиля. Приложение не повторяет команду автоматически.") },
            confirmButton = {
                Button(onClick = { confirm = false; onCommand(command) }, enabled = canExecute) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }, enabled = !busy) { Text("Отмена") }
            }
        )
    }

    val action: () -> Unit = {
        if (canExecute) {
            if (requiresConfirmation) confirm = true else onCommand(command)
        }
    }
    if (command == VehicleCommand.START_ENGINE || command == VehicleCommand.STOP_ENGINE) {
        Button(onClick = action, enabled = canExecute, modifier = modifier) {
            Icon(Icons.Outlined.PowerSettingsNew, null)
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                modifier = Modifier.weight(1f),
                fontSize = 11.sp,
                lineHeight = 12.sp,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        }
    } else {
        OutlinedButton(onClick = action, enabled = canExecute, modifier = modifier) {
            when (command) {
                VehicleCommand.LOCK_DOORS, VehicleCommand.ARM_SECURITY -> Icon(Icons.Outlined.Lock, null)
                VehicleCommand.UNLOCK_DOORS, VehicleCommand.DISARM_SECURITY -> Icon(Icons.Outlined.LockOpen, null)
                else -> Unit
            }
            Text(
                label,
                modifier = Modifier.weight(1f),
                fontSize = 11.sp,
                lineHeight = 12.sp,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        }
    }
}

