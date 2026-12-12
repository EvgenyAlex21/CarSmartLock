package com.novadrive

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.data.source.starline.StarLineDevice
import com.novadrive.data.source.starline.StarLineHttpApiClient
import com.novadrive.data.source.starline.StarLineState
import com.novadrive.data.source.starline.StarLineCommand
import com.novadrive.data.source.starline.StarLineControl
import com.novadrive.data.source.starline.StarLineObservedActionCatalog
import com.novadrive.data.source.tenet.TenetIovFeatureCatalog
import com.novadrive.data.source.tenet.TenetAccountApiClient
import com.novadrive.data.source.tenet.TenetAccountApiException
import com.novadrive.data.source.tenet.TenetIovEvidence
import com.novadrive.data.history.StarLineHistoryDiff
import com.novadrive.data.history.VehicleHistoryEvent
import com.novadrive.data.history.VehicleHistoryStore
import com.novadrive.security.AndroidSecretVault
import com.novadrive.ui.StarLineSetupDialog
import com.novadrive.ui.TenetAccountSetupDialog
import com.novadrive.ui.VehicleMapView
import com.novadrive.ui.TenetT7Visualization
import com.novadrive.ui.formatSimBalance
import com.novadrive.ui.theme.NovaDriveTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NovaDriveTheme { NovaDriveApp() } }
    }
}

private enum class RootTab(val label: String, val icon: ImageVector) {
    CAR("Авто", Icons.Outlined.DirectionsCar),
    CONTROL("Управление", Icons.Outlined.Tune),
    SECURITY("Охрана", Icons.Outlined.Shield),
    HISTORY("История", Icons.Outlined.History),
    PROFILE("Профиль", Icons.Outlined.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NovaDriveApp() {
    var selectedTab by rememberSaveable { mutableStateOf(RootTab.CAR) }
    var tenetSetupVisible by rememberSaveable { mutableStateOf(false) }
    var tenetAccountAuthenticated by rememberSaveable { mutableStateOf(false) }
    var tenetAccountUserId by rememberSaveable { mutableStateOf<Long?>(null) }
    var tenetAccountBusy by rememberSaveable { mutableStateOf(false) }
    var tenetAccountMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var tenetAccountGarageCount by rememberSaveable { mutableStateOf<Int?>(null) }
    var starLineSetupVisible by rememberSaveable { mutableStateOf(false) }
    var starLineDevice by remember { mutableStateOf<StarLineDevice?>(null) }
    var starLineState by remember { mutableStateOf<StarLineState?>(null) }
    var starLineRefreshing by remember { mutableStateOf(false) }
    var starLineError by remember { mutableStateOf<String?>(null) }
    var starLineControls by remember { mutableStateOf<List<StarLineControl>>(emptyList()) }
    var starLineControlsLoading by remember { mutableStateOf(false) }
    var starLineControlsError by remember { mutableStateOf<String?>(null) }
    var pendingSecurityCommand by remember { mutableStateOf<StarLineCommand?>(null) }
    var securityCommandBusy by remember { mutableStateOf(false) }
    var securityCommandMessage by remember { mutableStateOf<String?>(null) }
    val appContext = LocalContext.current.applicationContext
    val secretVault = remember(appContext) { AndroidSecretVault(appContext) }
    val starLineApi = remember(secretVault) { StarLineHttpApiClient(secretVault) }
    val tenetAccountApi = remember(secretVault) { TenetAccountApiClient(secretVault) }
    val historyStore = remember(appContext) { VehicleHistoryStore(appContext) }
    var historyEvents by remember(historyStore) { mutableStateOf(historyStore.readAll()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(tenetAccountApi) {
        try {
            val restored = tenetAccountApi.restoreSession()
            tenetAccountAuthenticated = restored.authenticated
            tenetAccountUserId = restored.userId
            if (restored.authenticated) {
                // Do not repeatedly hit the garage endpoint at every cold start when the
                // service may be returning 503. The user can retry it explicitly in the dialog.
                tenetAccountGarageCount = null
                tenetAccountMessage = "Сессия аккаунта TENET сохранена${restored.userId?.let { " · ID $it" }.orEmpty()}. Проверку списка автомобилей можно повторить вручную без повторного ввода пароля. IOV-сессия NovaDrive пока не создана."
            }
        } catch (_: Exception) {
            tenetAccountAuthenticated = false
            tenetAccountUserId = null
        }
    }

    fun connectTenetAccount(login: String, passwordChars: CharArray, vin: String) {
        if (tenetAccountBusy) {
            passwordChars.fill('\u0000')
            return
        }
        tenetAccountBusy = true
        tenetAccountMessage = "Входим в TENET и проверяем автомобиль в гараже…"
        scope.launch {
            try {
                val result = tenetAccountApi.loginAndFindVehicle(login, passwordChars, vin)
                tenetAccountAuthenticated = result.authenticated
                tenetAccountUserId = result.userId
                tenetAccountGarageCount = result.vehicleCount
                tenetAccountMessage = buildString {
                    append(result.message)
                    result.matchedVehicle?.let { vehicle ->
                        append("\nАвтомобиль: ")
                        append(vehicle.description.ifBlank { "TENET" })
                        vehicle.carId?.let { append(" · ID ").append(it) }
                    }
                }
                snackbarHostState.showSnackbar(
                    if (result.matchedVehicle != null) "Аккаунт TENET авторизован, VIN найден в гараже."
                    else "Результат авторизации TENET получен. Проверь сообщение подключения."
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Do not discard a previously stored session just because a re-login failed.
                val restored = runCatching { tenetAccountApi.restoreSession() }.getOrNull()
                tenetAccountAuthenticated = restored?.authenticated == true
                tenetAccountUserId = restored?.userId
                tenetAccountMessage = failure.message ?: "Не удалось выполнить вход в TENET."
                snackbarHostState.showSnackbar(tenetAccountMessage ?: "Ошибка TENET.")
            } finally {
                passwordChars.fill('\u0000')
                tenetAccountBusy = false
            }
        }
    }

    fun retryTenetGarageCheck() {
        if (tenetAccountBusy || !tenetAccountAuthenticated) return
        tenetAccountBusy = true
        tenetAccountMessage = "Повторно запрашиваем только список автомобилей TENET. Повторный вход и отправка пароля не выполняются…"
        scope.launch {
            try {
                val result = tenetAccountApi.retryGarageCheck()
                tenetAccountUserId = result.userId ?: tenetAccountUserId
                tenetAccountGarageCount = result.vehicleCount
                tenetAccountMessage = buildString {
                    append(result.message)
                    result.matchedVehicle?.let { vehicle ->
                        append("\nАвтомобиль: ")
                        append(vehicle.description.ifBlank { "TENET" })
                        vehicle.carId?.let { append(" · ID ").append(it) }
                    }
                }
                snackbarHostState.showSnackbar(
                    if (result.matchedVehicle != null) "VIN найден в гараже TENET."
                    else "Проверка гаража завершена. Проверь сообщение подключения."
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                tenetAccountGarageCount = null
                tenetAccountMessage = failure.message ?: "Не удалось повторно получить список автомобилей TENET."
                snackbarHostState.showSnackbar(tenetAccountMessage ?: "Ошибка проверки гаража.")
            } finally {
                tenetAccountBusy = false
            }
        }
    }

    fun disconnectTenetAccount() {
        if (tenetAccountBusy) return
        scope.launch {
            try {
                tenetAccountApi.logout()
                tenetAccountAuthenticated = false
                tenetAccountUserId = null
                tenetAccountGarageCount = null
                tenetAccountMessage = "Сессия аккаунта TENET удалена из NovaDrive."
            } catch (failure: Exception) {
                tenetAccountMessage = failure.message ?: "Не удалось очистить сессию TENET."
            }
        }
    }

    fun refreshStarLineControlLibrary(deviceId: String) {
        if (deviceId.isBlank()) return
        scope.launch {
            starLineControlsLoading = true
            starLineControls = emptyList()
            starLineControlsError = null
            try {
                starLineControls = starLineApi.loadControls(deviceId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLineControls = emptyList()
                starLineControlsError = failure.message ?: "Не удалось получить каталог команд StarLine."
            } finally {
                starLineControlsLoading = false
            }
        }
    }

    LaunchedEffect(starLineApi) {
        try {
            if (starLineApi.restoreSession()) {
                val devices = starLineApi.loadDevices()
                val savedId = starLineApi.savedDeviceId()
                val selected = devices.firstOrNull { it.id == savedId } ?: devices.firstOrNull()
                if (selected != null) {
                    val previous = starLineState.takeIf { starLineDevice?.id == selected.id }
                    val state = starLineApi.loadState(selected.id)
                    historyEvents = historyStore.append(StarLineHistoryDiff.between(previous, state, sourceLabel = selected.name))
                    starLineDevice = selected
                    starLineState = state
                    starLineApi.saveSelectedDeviceId(selected.id)
                    starLineError = null
                    refreshStarLineControlLibrary(selected.id)
                }
            }
        } catch (failure: Exception) {
            starLineError = failure.message ?: "Не удалось обновить StarLine."
        }
    }

    fun refreshStarLine() {
        scope.launch {
            starLineRefreshing = true
            starLineError = null
            try {
                val devices = starLineApi.loadDevices()
                val preferredId = starLineDevice?.id ?: starLineApi.savedDeviceId()
                val selected = devices.firstOrNull { it.id == preferredId } ?: devices.firstOrNull()
                if (selected == null) {
                    starLineDevice = null
                    starLineState = null
                    starLineControls = emptyList()
                    starLineControlsError = null
                    starLineError = "В аккаунте StarLine не найдено доступное устройство."
                } else {
                    val previous = starLineState.takeIf { starLineDevice?.id == selected.id }
                    val state = starLineApi.loadState(selected.id, forceFresh = true)
                    historyEvents = historyStore.append(StarLineHistoryDiff.between(previous, state, sourceLabel = selected.name))
                    starLineDevice = selected
                    starLineState = state
                    starLineApi.saveSelectedDeviceId(selected.id)
                    refreshStarLineControlLibrary(selected.id)
                }
            } catch (failure: Exception) {
                starLineError = failure.message ?: "Не удалось обновить StarLine."
            } finally {
                starLineRefreshing = false
            }
        }
    }

    fun notifyCommand() {
        scope.launch {
            snackbarHostState.showSnackbar("Эта функция будет доступна после официальной интеграции TENET IOV.")
        }
    }

    fun executeSecurityCommand(command: StarLineCommand) {
        if (securityCommandBusy) return
        val device = starLineDevice ?: return
        // Flip the busy flag synchronously, before launching the coroutine, so a
        // second UI event in the same frame cannot enqueue a duplicate request.
        securityCommandBusy = true
        securityCommandMessage = "Отправляем запрос StarLine и ожидаем подтверждение состояния…"
        scope.launch {
            try {
                val result = starLineApi.sendCommand(device.id, command)
                val updated = result.observedState
                if (updated != null) {
                    historyEvents = historyStore.append(StarLineHistoryDiff.between(starLineState, updated, sourceLabel = device.name))
                    starLineState = updated
                }
                securityCommandMessage = result.message
                if (result.confirmed) {
                    historyEvents = historyStore.append(
                        listOf(VehicleHistoryEvent(
                            id = "starline-command-${command.name}-${System.currentTimeMillis()}",
                            occurredAtEpochSeconds = Instant.now().epochSecond,
                            source = "StarLine · NovaDrive",
                            title = if (command == StarLineCommand.ARM) "Охрана включена" else "Охрана выключена",
                            detail = "Изменение подтверждено повторным чтением состояния A97."
                        ))
                    )
                    snackbarHostState.showSnackbar(result.message ?: "Команда подтверждена состоянием A97.")
                } else {
                    snackbarHostState.showSnackbar(result.message ?: "Результат команды пока не подтверждён.")
                }
            } catch (failure: Exception) {
                val message = failure.message ?: "Ошибка при отправке команды StarLine."
                securityCommandMessage = message
                snackbarHostState.showSnackbar(message)
            } finally {
                securityCommandBusy = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.systemBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(onNotifications = {
                scope.launch { snackbarHostState.showSnackbar("Уведомления появятся после подключения телематики") }
            })
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp
            ) {
                RootTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                RootTab.CAR -> HomeScreen(
                    onCommand = { notifyCommand() },
                    onConnections = { selectedTab = RootTab.PROFILE },
                    onRefresh = { refreshStarLine() },
                    refreshing = starLineRefreshing,
                    starLineConnected = starLineDevice != null,
                    starLineOnline = starLineState?.isOnline,
                    starLineState = starLineState,
                    starLineError = starLineError,
                    tenetAccountAuthenticated = tenetAccountAuthenticated,
                    tenetGarageCount = tenetAccountGarageCount
                )
                RootTab.CONTROL -> ControlScreen(
                    accountAuthenticated = tenetAccountAuthenticated,
                    garageCount = tenetAccountGarageCount,
                    onConnectAccount = { tenetSetupVisible = true }
                )
                RootTab.SECURITY -> SecurityScreen(
                    onConnect = { starLineSetupVisible = true },
                    device = starLineDevice,
                    state = starLineState,
                    onArm = { pendingSecurityCommand = StarLineCommand.ARM },
                    onDisarm = { pendingSecurityCommand = StarLineCommand.DISARM },
                    onRefresh = { refreshStarLine() },
                    refreshing = starLineRefreshing,
                    commandBusy = securityCommandBusy,
                    commandMessage = securityCommandMessage,
                    controls = starLineControls,
                    controlsLoading = starLineControlsLoading,
                    controlsError = starLineControlsError,
                    onLoadControls = { starLineDevice?.id?.let(::refreshStarLineControlLibrary) }
                )
                RootTab.HISTORY -> HistoryScreen(events = historyEvents, onClear = { historyStore.clear(); historyEvents = emptyList() })
                RootTab.PROFILE -> ProfileScreen(
                    onTenet = { tenetSetupVisible = true },
                    onStarLine = { starLineSetupVisible = true },
                    starLineDevice = starLineDevice,
                    tenetAccountAuthenticated = tenetAccountAuthenticated,
                    tenetAccountUserId = tenetAccountUserId,
                    tenetGarageCount = tenetAccountGarageCount
                )
            }
        }
    }

    if (starLineSetupVisible) {
        StarLineSetupDialog(
            api = starLineApi,
            onDismiss = { starLineSetupVisible = false },
            onConnected = { device, state ->
                val previous = starLineState.takeIf { starLineDevice?.id == device.id }
                val transitions = StarLineHistoryDiff.between(previous, state, sourceLabel = device.name)
                val events = if (starLineDevice?.id != device.id) {
                    transitions + VehicleHistoryEvent(
                        id = "starline-connected-${System.currentTimeMillis()}",
                        occurredAtEpochSeconds = Instant.now().epochSecond,
                        source = "NovaDrive",
                        title = "StarLine подключён",
                        detail = device.name
                    )
                } else transitions
                historyEvents = historyStore.append(events)
                starLineDevice = device
                starLineState = state
                starLineError = null
                refreshStarLineControlLibrary(device.id)
            },
            onDisconnected = {
                historyEvents = historyStore.append(
                    listOf(VehicleHistoryEvent(
                        id = "starline-disconnected-${System.currentTimeMillis()}",
                        occurredAtEpochSeconds = Instant.now().epochSecond,
                        source = "NovaDrive",
                        title = "StarLine отключён",
                        detail = "Локальная интеграция отключена в настройках NovaDrive"
                    ))
                )
                starLineDevice = null
                starLineState = null
                starLineControls = emptyList()
                starLineControlsError = null
                starLineError = null
            }
        )
    }

    pendingSecurityCommand?.let { requested ->
        val isArm = requested == StarLineCommand.ARM
        AlertDialog(
            onDismissRequest = { if (!securityCommandBusy) pendingSecurityCommand = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (isArm) "Поставить автомобиль на охрану?" else "Снять автомобиль с охраны?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isArm) "NovaDrive отправит действие постановки на охрану, объявленное каталогом команд твоего A97." else "NovaDrive отправит действие снятия с охраны, объявленное каталогом команд твоего A97.")
                    Text(
                        "После ответа API приложение повторно запросит состояние блока. Успех будет показан только после подтверждения нового состояния. При потере ответа команда автоматически повторно не отправляется.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (isArm && (starLineState?.isMoving == true || starLineState?.anyDoorOpen == true || starLineState?.hoodOpen == true || starLineState?.trunkOpen == true)) {
                        Text(
                            "Внимание: StarLine сообщает о движении или открытом элементе кузова. Перед постановкой на охрану проверь автомобиль.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSecurityCommand = null
                        executeSecurityCommand(requested)
                    },
                    enabled = !securityCommandBusy
                ) { Text("Отправить команду") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSecurityCommand = null }, enabled = !securityCommandBusy) { Text("Отмена") }
            }
        )
    }

    if (tenetSetupVisible) {
        TenetAccountSetupDialog(
            accountAuthenticated = tenetAccountAuthenticated,
            accountUserId = tenetAccountUserId,
            isBusy = tenetAccountBusy,
            statusMessage = tenetAccountMessage,
            onConnect = ::connectTenetAccount,
            onRetryGarage = ::retryTenetGarageCheck,
            onLogout = ::disconnectTenetAccount,
            onDismiss = { if (!tenetAccountBusy) tenetSetupVisible = false }
        )
    }
}

@Composable
private fun AppTopBar(onNotifications: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text("NOVA DRIVE", fontWeight = FontWeight.Black, fontSize = 15.sp, letterSpacing = 1.8.sp)
            Text("CONNECTED MOBILITY", fontSize = 8.sp, letterSpacing = 1.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onNotifications) {
            Icon(Icons.Outlined.NotificationsNone, contentDescription = "Уведомления", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun HomeScreen(
    onCommand: () -> Unit,
    onConnections: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    starLineConnected: Boolean,
    starLineOnline: Boolean?,
    starLineState: StarLineState?,
    starLineError: String?,
    tenetAccountAuthenticated: Boolean,
    tenetGarageCount: Int?
) {
    val context = LocalContext.current
    val updatedAtLabel = starLineState?.updatedAtEpochSeconds?.let { epoch ->
        runCatching {
            DateTimeFormatter.ofPattern("dd.MM · HH:mm")
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochSecond(epoch))
        }.getOrNull()
    }
    val activityLabel = starLineState?.let { state ->
        val epoch = state.updatedAtEpochSeconds ?: state.activityAtEpochSeconds
        epoch?.let {
            val ageSeconds = (Instant.now().epochSecond - it).coerceAtLeast(0)
            when {
                ageSeconds < 60 -> "данные обновлены менее минуты назад"
                ageSeconds < 3600 -> "данные обновлены ${ageSeconds / 60} мин. назад"
                else -> "последнее обновление ${DateTimeFormatter.ofPattern("dd.MM · HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(it))}"
            }
        } ?: "время обновления не предоставлено API"
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { VehicleHeroCard(onConnections = onConnections, starLineConnected = starLineConnected, starLineOnline = starLineOnline, state = starLineState, tenetAccountAuthenticated = tenetAccountAuthenticated) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConnectionPill(
                    label = "TENET / IOV",
                    value = when {
                        tenetAccountAuthenticated && tenetGarageCount != null -> "АККАУНТ · ${tenetGarageCount} АВТО · IOV SDK НЕТ"
                        tenetAccountAuthenticated -> "АККАУНТ ПОДКЛЮЧЁН · IOV SDK НЕТ"
                        else -> "АККАУНТ НЕ ПОДКЛЮЧЁН"
                    },
                    accent = if (tenetAccountAuthenticated) Color(0xFF72E6C2) else Color(0xFFFFC56B),
                    modifier = Modifier.weight(1f)
                )
                ConnectionPill(
                    label = "STARLINE",
                    value = when {
                        !starLineConnected -> "НЕ ПОДКЛЮЧЕНА"
                        starLineOnline == true -> "УСТРОЙСТВО НА СВЯЗИ"
                        starLineOnline == false -> "УСТРОЙСТВО OFFLINE"
                        starLineState?.isCachedResponse == true -> "ПОКАЗАН КЭШ · СВЯЗЬ НЕИЗВЕСТНА"
                        starLineState?.updatedAtEpochSeconds != null -> "API ОТВЕТ ПОЛУЧЕН"
                        else -> "ПОДКЛЮЧЕНО · НЕТ СНИМКА"
                    },
                    accent = if (starLineConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionHeader("СОСТОЯНИЕ АВТОМОБИЛЯ", when {
                        starLineState != null -> "Показаны только фактически полученные данные StarLine"
                        else -> "Данные появятся после подключения телематики"
                    })
                    if (updatedAtLabel != null) {
                        Text("Обновлено: $updatedAtLabel", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                    if (activityLabel != null) {
                        Text(activityLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                    if (starLineState?.isCachedResponse == true) {
                        Text("Ожидается следующий опрос сервера (интервал 3 минуты)", color = MaterialTheme.colorScheme.tertiary, fontSize = 10.sp)
                    }
                    starLineState?.dataStatusCode?.let { code ->
                        Text("Код состояния StarLine: $code", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                }
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !refreshing && starLineConnected,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (refreshing) {
                        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(5.dp))
                    Text("Обновить", fontSize = 11.sp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Пробег", starLineState?.mileageKm?.let { "%.0f".format(it) } ?: "—", "км", Icons.Outlined.Speed, Modifier.weight(1f))
                MetricCard("Запас хода", starLineState?.rangeKm?.let { "%.0f".format(it) } ?: "—", "км", Icons.Outlined.Route, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Топливо", starLineState?.fuelPercent?.let { "%.0f".format(it) } ?: "—", "%", Icons.Outlined.LocalGasStation, Modifier.weight(1f))
                MetricCard("Аккумулятор", starLineState?.batteryVoltage?.let { "%.2f".format(it) } ?: "—", "В", Icons.Outlined.BatteryChargingFull, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Двигатель", starLineState?.engineTemperatureCelsius?.let { "%.1f".format(it) } ?: "—", "°C", Icons.Outlined.Thermostat, Modifier.weight(1f))
                MetricCard("Салон", starLineState?.cabinTemperatureCelsius?.let { "%.1f".format(it) } ?: "—", "°C", Icons.Outlined.Air, Modifier.weight(1f))
            }
        }
        if (starLineState != null) {
            item { SectionHeader("ДОСТУП И БЕЗОПАСНОСТЬ", "Последнее известное состояние по данным StarLine") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusCard(
                        title = "Охрана",
                        value = starLineState.isArmed?.let { if (it) "Включена" else "Выключена" } ?: "Нет данных",
                        icon = Icons.Outlined.Shield,
                        accent = if (starLineState.isArmed == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    StatusCard(
                        title = "Двигатель",
                        value = starLineState.engineRunning?.let { if (it) "Работает" else "Не работает" } ?: "Нет данных",
                        icon = Icons.Outlined.PowerSettingsNew,
                        accent = if (starLineState.engineRunning == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusCard(
                        title = "Двери",
                        value = starLineState.anyDoorOpen?.let { if (it) "Есть открытые" else "Закрыты" } ?: "Нет данных",
                        icon = Icons.Outlined.Lock,
                        accent = if (starLineState.anyDoorOpen == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatusCard(
                        title = "Капот / багажник",
                        value = when {
                            starLineState.hoodOpen == true || starLineState.trunkOpen == true -> "Открыт"
                            starLineState.hoodOpen == false && starLineState.trunkOpen == false -> "Закрыты"
                            else -> "Нет данных"
                        },
                        icon = Icons.Outlined.DirectionsCar,
                        accent = if (starLineState.hoodOpen == true || starLineState.trunkOpen == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            val alarmFlags = starLineState.alarmFlags
            val flaggedSensors = listOfNotNull(
                alarmFlags?.shockHigh?.takeIf { it }?.let { "удар (высокий уровень)" },
                alarmFlags?.shockLow?.takeIf { it }?.let { "удар (низкий уровень)" },
                alarmFlags?.tilt?.takeIf { it }?.let { "наклон" },
                alarmFlags?.door?.takeIf { it }?.let { "дверь" },
                alarmFlags?.hood?.takeIf { it }?.let { "капот" },
                alarmFlags?.trunk?.takeIf { it }?.let { "багажник" },
                alarmFlags?.hijack?.takeIf { it }?.let { "антиограбление" },
                alarmFlags?.moving?.takeIf { it }?.let { "движение" },
                starLineState.systemExtraState?.lowVoltageWarning?.takeIf { it }?.let { "низкое напряжение АКБ" }
            )
            if (flaggedSensors.isNotEmpty()) {
                item { SensorFlagsCard(flaggedSensors) }
            }
            if (starLineState.latitude != null && starLineState.longitude != null &&
                starLineState.latitude in -90.0..90.0 && starLineState.longitude in -180.0..180.0
            ) {
                item {
                    LocationCard(
                        latitude = starLineState.latitude,
                        longitude = starLineState.longitude,
                        moving = starLineState.isMoving,
                        updatedAt = starLineState.positionUpdatedAtEpochSeconds,
                        onOpenMap = {
                            val lat = starLineState.latitude
                            val lon = starLineState.longitude
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(NovaDrive)")))
                            }.onFailure {
                                Toast.makeText(context, "Не найдено приложение для открытия карты", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
        if (starLineState != null && (starLineState.gpsSignalLevel != null || starLineState.gpsSatellites != null || starLineState.gsmSignalLevel != null || starLineState.simBalance != null)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("GPS · спутники", starLineState.gpsSatellites?.toString() ?: "—", "шт.", Icons.Outlined.SatelliteAlt, Modifier.weight(1f))
                    MetricCard("GSM · уровень", starLineState.gsmSignalLevel?.toString() ?: "—", "уровень", Icons.Outlined.SignalCellularAlt, Modifier.weight(1f))
                }
            }
            starLineState.simBalance?.let { balance ->
                item {
                    MetricCard("Баланс SIM", formatSimBalance(balance.value, balance.currency) ?: "—", "", Icons.Outlined.SimCard, Modifier.fillMaxWidth())
                }
            }
        }
        if (starLineState?.alarmTriggered == true) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(10.dp))
                        Text("StarLine сообщает о тревожном событии. Проверь автомобиль.", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
        }
        starLineError?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
            }
        }
        item { SectionHeader("БЫСТРЫЕ ДЕЙСТВИЯ", "Команды пока отключены до проверки контрактов производителей") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Запуск", Icons.Outlined.PowerSettingsNew, onCommand, Modifier.weight(1f))
                QuickAction("Замки", Icons.Outlined.Lock, onCommand, Modifier.weight(1f))
                QuickAction("Климат", Icons.Outlined.Thermostat, onCommand, Modifier.weight(1f))
            }
        }
        item { IntegrationBanner(onConnections) }
    }
}

@Composable
private fun VehicleHeroCard(
    onConnections: () -> Unit,
    starLineConnected: Boolean,
    starLineOnline: Boolean?,
    state: StarLineState?,
    tenetAccountAuthenticated: Boolean
) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1E3545), Color(0xFF14232F), Color(0xFF101923))))
            .padding(20.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("МОЙ АВТОМОБИЛЬ", color = Color(0xFFB2C7D2), fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Text("TENET T7", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
                Text("Единый центр управления", color = Color(0xFFB2C7D2), fontSize = 12.sp)
                Spacer(Modifier.height(13.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (starLineOnline == true) Color(0xFF72E6C2) else Color(0xFFFFC56B)))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        when {
                            starLineConnected && starLineOnline == true -> "StarLine на связи"
                            starLineConnected && starLineOnline == false -> "StarLine не на связи"
                            starLineConnected -> "Данные StarLine получены"
                            tenetAccountAuthenticated -> "Аккаунт TENET подключён · IOV ещё не подключён"
                            else -> "TENET активирован · NovaDrive не подключён"
                        },
                        color = Color(0xFFE0EAF0), fontSize = 10.sp
                    )
                }
                Spacer(Modifier.height(13.dp))
                OutlinedButton(
                    onClick = onConnections,
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, Color(0xFF74E7C3)),
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    Text("Подключения", color = Color(0xFFBDF5E4), fontSize = 11.sp)
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Outlined.ChevronRight, null, tint = Color(0xFFBDF5E4), modifier = Modifier.size(15.dp))
                }
            }
            TenetT7Visualization(
                driverDoorOpen = state?.driverDoorOpen,
                passengerDoorOpen = state?.frontPassengerDoorOpen,
                rearLeftDoorOpen = state?.rearLeftDoorOpen,
                rearRightDoorOpen = state?.rearRightDoorOpen,
                hoodOpen = state?.hoodOpen,
                trunkOpen = state?.trunkOpen,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun ConnectionPill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface).padding(horizontal = 11.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.width(7.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.6.sp)
            Text(value, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, color = MaterialTheme.colorScheme.onSurface)
        subtitle?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun MetricCard(title: String, value: String, unit: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (unit.isNotBlank()) {
                    Spacer(Modifier.width(5.dp))
                    Text(unit, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
            Text(value, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun SensorFlagsCard(flags: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text("Предупреждения в последнем ответе", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer)
            }
            Text(
                flags.joinToString(" · "),
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Text(
                "Это текущие флаги alarm_state и системные предупреждения, а не серверная история тревог.",
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.82f),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun LocationCard(
    latitude: Double,
    longitude: Double,
    moving: Boolean?,
    updatedAt: Long?,
    onOpenMap: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Route, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Местоположение", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    when (moving) {
                        true -> "Движется"
                        false -> "Стоит"
                        null -> "Статус неизвестен"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
            Text("Координаты получены от StarLine", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            VehicleMapView(latitude = latitude, longitude = longitude)
            updatedAt?.let { Text("GPS обновлён: ${formatUiTimestamp(it)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp) }
            OutlinedButton(onClick = onOpenMap, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                Icon(Icons.Outlined.Route, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Открыть в картах")
            }
        }
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
            Text("Неактивно", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun IntegrationBanner(onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f))
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("TENET работает в официальном приложении", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("NovaDrive пока не подключён к IOV SDK: команды отсюда не отправляются", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ControlScreen(
    accountAuthenticated: Boolean,
    garageCount: Int?,
    onConnectAccount: () -> Unit
) {
    var selectedFeature by remember { mutableStateOf<com.novadrive.data.source.tenet.TenetIovFeature?>(null) }
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var showConnectionInfo by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                "TENET IOV · УПРАВЛЕНИЕ",
                if (accountAuthenticated) {
                    "Аккаунт TENET авторизован${garageCount?.let { " · автомобилей в гараже: $it" }.orEmpty()}. Собственная IOV-сессия NovaDrive ещё не создана."
                } else {
                    "Официальное приложение TENET работает, но аккаунт ещё не подключён к NovaDrive."
                }
            )
        }
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, null, tint = Color(0xFFFFC56B), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(9.dp))
                        Text("Управление из NovaDrive не подключено", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Активация IOV в официальном TENET подтверждает работу автомобиля с приложением производителя, но не выдаёт NovaDrive собственную IOV-сессию. В этой версии SDK-адаптер не установлен, поэтому ни одна команда TENET отсюда не отправляется.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                    Button(
                        onClick = { showConnectionInfo = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        Text("Что нужно для подключения")
                    }
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(
                        if (accountAuthenticated) "Аккаунт TENET подключён" else "Подключи аккаунт TENET",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (accountAuthenticated) {
                            "Основная авторизация выполнена. Данные аккаунта хранятся на устройстве зашифрованно. Это ещё не телематическая IOV-сессия."
                        } else {
                            "Войди логином и паролем TENET прямо здесь. NovaDrive проверит список автомобилей и совпадение VIN. Пароль не сохраняется."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    OutlinedButton(onClick = onConnectAccount, modifier = Modifier.fillMaxWidth()) {
                        Text(if (accountAuthenticated) "Проверить аккаунт TENET" else "Войти в TENET")
                    }
                }
            }
        }
        item {
            SectionHeader("ПРОВЕРЕННЫЕ В ОФИЦИАЛЬНОМ TENET", "Нажатие покажет статус операции. Отправки команды пока нет.")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                TenetConfirmedTile(
                    "Запуск", "startEngine", Icons.Outlined.PowerSettingsNew,
                    Modifier.weight(1f), onClick = { pendingAction = "Запуск двигателя" }
                )
                TenetConfirmedTile(
                    "Двери", "lockDoors · unlockDoors", Icons.Outlined.Lock,
                    Modifier.weight(1f), onClick = { pendingAction = "Запирание и отпирание дверей" }
                )
                TenetConfirmedTile(
                    "Климат", "controlClimate", Icons.Outlined.Thermostat,
                    Modifier.weight(1f), onClick = { pendingAction = "Климат-контроль" }
                )
            }
        }
        item {
            SectionHeader("КАТАЛОГ IOV SDK", "Нажми на функцию, чтобы увидеть найденные методы и причину недоступности.")
        }
        items(TenetIovFeatureCatalog.features) { feature ->
            Card(
                onClick = { selectedFeature = feature },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(feature.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Подробнее", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                    Text(feature.sdkMethods.joinToString(" · "), color = MaterialTheme.colorScheme.tertiary, fontSize = 10.sp)
                    Text(
                        when (feature.evidence) {
                            TenetIovEvidence.CONFIRMED_BY_OWNER_IN_OFFICIAL_APP -> "Работает в официальном TENET · NovaDrive не подключён"
                            TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE -> "Метод найден в IOV SDK · на автомобиле не проверен"
                            TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED -> "Не проверено для комплектации и разрешений"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }
        item {
            Text(
                "Наличие метода в декомпиляции не доказывает, что конкретный автомобиль поддерживает команду. NovaDrive не использует встроенные сертификаты/ключи официального APK и не обращается к закрытым endpoint напрямую.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 3.dp, vertical = 5.dp)
            )
        }
    }

    selectedFeature?.let { feature ->
        AlertDialog(
            onDismissRequest = { selectedFeature = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(feature.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Методы IOV SDK:", fontWeight = FontWeight.SemiBold)
                    Text(feature.sdkMethods.joinToString("\n"), color = MaterialTheme.colorScheme.tertiary)
                    Text(
                        when (feature.evidence) {
                            TenetIovEvidence.CONFIRMED_BY_OWNER_IN_OFFICIAL_APP -> "Ты подтвердил работу этой функции в официальном приложении TENET. Это не означает, что NovaDrive может вызвать её самостоятельно."
                            TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE -> "Метод обнаружен в декомпиляции TENET 2.0.1. Поддержка конкретной комплектацией и доступность через разрешённый SDK не подтверждены."
                            TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED -> "Метод обнаружен, но поддержка комплектацией, региональные разрешения и параметры команды не проверены."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Сейчас команда не отправлена: IOV SDK-сессия NovaDrive отсутствует.",
                        color = Color(0xFFFFC56B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedFeature = null }) { Text("Понятно") }
            }
        )
    }

    pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(action) },
            text = {
                Text(
                    "Эта операция подтверждена в твоём официальном приложении TENET, но NovaDrive пока не имеет собственной IOV-сессии и подключённого разрешённого SDK. Нажатие не отправило команду автомобилю. Для реального управления нужен официальный SDK/доступ для стороннего клиента от TENET или поставщика телематики.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { pendingAction = null }) { Text("Закрыть") }
            }
        )
    }

    if (showConnectionInfo) {
        AlertDialog(
            onDismissRequest = { showConnectionInfo = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Подключение TENET IOV") },
            text = {
                Text(
                    "В декомпиляции TENET 2.0.1 обнаружен мост IovTelematics. Для его инициализации нужны VIN, IOV token, accountId, environmentKey и channelId (taskId — дополнительно). В проекте NovaDrive подготовлены контракты и точка подключения, но сам SDK/разрешение на использование сторонним приложением не предоставлены.\n\nЛогин и пароль от официального TENET не заменяют эти параметры. Не вводи их в NovaDrive и не передавай токены/сертификаты из APK.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showConnectionInfo = false }) { Text("Понятно") }
            }
        )
    }
}

@Composable
private fun TenetConfirmedTile(
    label: String,
    method: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(11.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(method, color = MaterialTheme.colorScheme.tertiary, fontSize = 9.sp, maxLines = 2)
            Text("Нажми: статус", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
        }
    }
}

@Composable
private fun SecurityScreen(
    onConnect: () -> Unit,
    device: StarLineDevice?,
    state: StarLineState?,
    onArm: () -> Unit,
    onDisarm: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
    commandBusy: Boolean,
    commandMessage: String?,
    controls: List<StarLineControl>,
    controlsLoading: Boolean,
    controlsError: String?,
    onLoadControls: () -> Unit
) {
    var showFullCommandCatalog by rememberSaveable(device?.id) { mutableStateOf(false) }
    var showObservedActionCatalog by rememberSaveable(device?.id) { mutableStateOf(false) }
    // Only device controls may enable commands. data.functions is a separate
    // API-capability list and must never be treated as the StarLine 2 command catalog.
    val advertisedCommandKeys = buildSet {
        addAll(device?.supportedControlTypes.orEmpty())
        controls.forEach { add(it.key) }
    }
    val armCommandAvailable = "arm_start" in advertisedCommandKeys || "arm" in advertisedCommandKeys
    val disarmCommandAvailable = "arm_stop" in advertisedCommandKeys || "arm" in advertisedCommandKeys

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionHeader("ОХРАНА STARLINE", "Дополнительный модуль — подключается по желанию")
                }
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = device != null && !refreshing && !commandBusy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    if (refreshing) {
                        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(5.dp))
                    Text("Обновить", fontSize = 10.sp)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(30.dp))
                    }
                    Text(if (device == null) "StarLine не подключён" else device.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (device == null) "После подключения A97 здесь появятся состояние охраны, тревоги, датчики и доступные команды."
                        else buildString {
                            append("Устройство найдено · данные получены через Open API")
                            device.statusCode?.let { append(" · код состояния API: $it") }
                            state?.updatedAtEpochSeconds?.let { append(" · обновлено ${formatUiTimestamp(it)}") }
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    if (device != null) {
                        FeatureRow(Icons.Outlined.Shield, "Охрана", state?.isArmed?.let { if (it) "Включена" else "Выключена" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Info, "Связь устройства", state?.isOnline?.let { if (it) "На связи" else "Нет связи" } ?: "API ответ получен; отдельный флаг связи не передан")
                        FeatureRow(Icons.Outlined.WarningAmber, "Тревога", state?.alarmTriggered?.let { if (it) "Есть активная тревога" else "Активной тревоги нет" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.PowerSettingsNew, "Автозапуск", state?.remoteStartActive?.let { if (it) "Активен" else "Не активен" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Info, "Ожидание подтверждения охраны", state?.armAuthWait?.let { if (it) "Ожидает" else "Нет" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.DirectionsCar, "Двери", state?.anyDoorOpen?.let { if (it) "Одна или несколько открыты" else "Закрыты" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.DirectionsCar, "Дверь водителя", state?.driverDoorOpen?.let { if (it) "Открыта" else "Закрыта" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.DirectionsCar, "Передняя пассажирская", state?.frontPassengerDoorOpen?.let { if (it) "Открыта" else "Закрыта" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.DirectionsCar, "Задняя левая", state?.rearLeftDoorOpen?.let { if (it) "Открыта" else "Закрыта" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.DirectionsCar, "Задняя правая", state?.rearRightDoorOpen?.let { if (it) "Открыта" else "Закрыта" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Lock, "Капот", state?.hoodOpen?.let { if (it) "Открыт" else "Закрыт" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Lock, "Багажник", state?.trunkOpen?.let { if (it) "Открыт" else "Закрыт" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Speed, "Движение", state?.isMoving?.let { if (it) "Автомобиль движется" else "Стоит" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Thermostat, "Температура двигателя", state?.engineTemperatureCelsius?.let { "%.1f °C".format(it) } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Air, "Температура салона", state?.cabinTemperatureCelsius?.let { "%.1f °C".format(it) } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.BatteryChargingFull, "Аккумулятор", state?.batteryVoltage?.let { "%.2f В".format(it) } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.SignalCellularAlt, "GSM", state?.gsmSignalLevel?.let { "Уровень ${it}" } ?: "Нет данных")
                        FeatureRow(
                            Icons.Outlined.SatelliteAlt,
                            "GPS",
                            listOfNotNull(
                                state?.gpsSatellites?.let { "$it спутников" },
                                state?.gpsSignalLevel?.let { "уровень $it" }
                            ).joinToString(" · ").ifBlank { "Нет данных" }
                        )
                        FeatureRow(Icons.Outlined.Speed, "Пробег", state?.mileageKm?.let { "%.0f км".format(it) } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.LocalGasStation, "Топливо", state?.fuelPercent?.let { "%.0f%%".format(it) } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Route, "Запас хода", state?.rangeKm?.let { "%.0f км".format(it) } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Speed, "Моточасы", state?.motorHours?.let { "%.1f ч".format(it) } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Speed, "Обороты двигателя", state?.engineRpm?.let { "$it об/мин" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Info, "H-brake flag", state?.hbrakeFlag?.let { it.toString() } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Info, "P-brake flag", state?.pbrakeFlag?.let { it.toString() } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.BatteryChargingFull, "Низкое напряжение", state?.systemExtraState?.lowVoltageWarning?.let { if (it) "Предупреждение" else "Нет предупреждения" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Settings, "Сервисный режим", state?.valetMode?.let { if (it) "Включён" else "Выключен" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Info, "Свободные руки", state?.handsFreeMode?.let { if (it) "Включены" else "Выключены" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Info, "Датчик удара отключён", state?.shockSensorBypassed?.let { if (it) "Да" else "Нет" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Info, "Датчик наклона отключён", state?.tiltSensorBypassed?.let { if (it) "Да" else "Нет" } ?: "Нет данных")
                        FeatureRow(Icons.Outlined.Settings, "Возможности автозапуска", state?.remoteStartCapabilities?.let { capabilities ->
                            listOfNotNull(
                                capabilities.battery?.takeIf { it }?.let { "по напряжению" },
                                capabilities.schedule?.takeIf { it }?.let { "по расписанию" },
                                capabilities.period?.takeIf { it }?.let { "периодический" },
                                capabilities.temperature?.takeIf { it }?.let { "по температуре" }
                            ).joinToString().ifBlank { "Нет подтверждённых режимов" }
                        } ?: "Нет данных")
                        state?.alarmFlags?.let { flags ->
                            SectionHeader("ФЛАГИ ДАТЧИКОВ И СОБЫТИЙ", "Последний блок alarm_state")
                            FeatureRow(Icons.Outlined.WarningAmber, "Двери / капот / багажник", listOfNotNull(
                                flags.door?.let { "двери: ${if (it) "срабатывание" else "нет"}" },
                                flags.hood?.let { "капот: ${if (it) "срабатывание" else "нет"}" },
                                flags.trunk?.let { "багажник: ${if (it) "срабатывание" else "нет"}" }
                            ).joinToString(" · ").ifBlank { "Нет данных" })
                            FeatureRow(Icons.Outlined.WarningAmber, "Удар / наклон", listOfNotNull(
                                flags.shockHigh?.let { "удар высокий: ${if (it) "да" else "нет"}" },
                                flags.shockLow?.let { "удар низкий: ${if (it) "да" else "нет"}" },
                                flags.tilt?.let { "наклон: ${if (it) "да" else "нет"}" }
                            ).joinToString(" · ").ifBlank { "Нет данных" })
                            FeatureRow(Icons.Outlined.Info, "Дополнительные флаги", listOfNotNull(
                                flags.hijack?.let { "антиограбление: ${if (it) "да" else "нет"}" },
                                flags.ignition?.let { "зажигание: ${if (it) "да" else "нет"}" },
                                flags.moving?.let { "движение: ${if (it) "да" else "нет"}" },
                                flags.additionalHigh?.let { "вход H: ${if (it) "да" else "нет"}" },
                                flags.additionalLow?.let { "вход L: ${if (it) "да" else "нет"}" }
                            ).joinToString(" · ").ifBlank { "Нет данных" })
                            flags.updatedAtEpochSeconds?.let { FeatureRow(Icons.Outlined.History, "Время alarm_state", formatUiTimestamp(it)) }
                        }
                        state?.simBalance?.let { balance -> FeatureRow(Icons.Outlined.SimCard, "Баланс SIM", formatSimBalance(balance.value, balance.currency) ?: "Нет данных") }
                        state?.firmwareVersion?.let { FeatureRow(Icons.Outlined.Memory, "Прошивка", it) }
                        FeatureRow(Icons.Outlined.Settings, "Возможности из ответа", "${state?.supportedFunctions?.size ?: 0} функций · ${state?.comfortOptions?.size ?: 0} comfort options · ${state?.reedSensorCount ?: 0} reed sensors")
                        state?.updatedAtEpochSeconds?.let { FeatureRow(Icons.Outlined.History, "Последнее обновление", formatUiTimestamp(it)) }
                    }
                    if (device != null && state?.isArmed != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text("УПРАВЛЕНИЕ ОХРАНОЙ", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onArm,
                                enabled = !commandBusy && !controlsLoading && state.isArmed == false && armCommandAvailable,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(13.dp)
                            ) {
                                Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Поставить", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = onDisarm,
                                enabled = !commandBusy && !controlsLoading && state.isArmed == true && disarmCommandAvailable,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(13.dp)
                            ) {
                                Icon(Icons.Outlined.LockOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Снять", fontSize = 11.sp)
                            }
                        }
                        if (controlsLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Проверяем каталог команд A97…", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else if (!armCommandAvailable || !disarmCommandAvailable) {
                            Text(
                                "ARM/DISARM пока недоступны: нужен список controls конкретного A97. data.functions — не каталог кнопок, поэтому NovaDrive не использует его для разрешения команд.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (commandBusy) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Ожидаем подтверждение от A97…", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        commandMessage?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Button(onClick = onConnect, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Text("Настроить StarLine")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Outlined.ChevronRight, null, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
        if (device != null) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("КАТАЛОГ КОМАНД A97", fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.8.sp)
                                Text("Список команд устройства + названия из ctrls_library", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                            }
                            OutlinedButton(
                                onClick = onLoadControls,
                                enabled = !controlsLoading && !commandBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (controlsLoading) {
                                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(13.dp))
                                }
                                Spacer(Modifier.width(5.dp))
                                Text("Обновить", fontSize = 10.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            MetricCard("Команды A97", controls.size.toString(), "device.info.controls", Icons.Outlined.Tune, Modifier.weight(1f))
                            MetricCard("Функции API", (state?.supportedFunctions?.size ?: 0).toString(), "data.functions", Icons.Outlined.Settings, Modifier.weight(1f))
                        }
                        Text(
                            "Это разные списки: controls устройства / ctrls_library показывают действия приложения StarLine, а data.functions — функциональные идентификаторы API. Их количество не обязано совпадать.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                        Text(
                            "В присланных трёх снимках StarLine 2: ${StarLineObservedActionCatalog.SCREENSHOT_ACTION_COUNT} уникальных действий. Ниже — сопоставление со списком, реально полученным от A97.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                        controlsError?.let {
                            Text("Каталог не загружен: $it", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                        }
                        if (controls.isNotEmpty()) {
                            TextButton(onClick = { showFullCommandCatalog = !showFullCommandCatalog }, contentPadding = PaddingValues(0.dp)) {
                                Text(if (showFullCommandCatalog) "Скрыть список команд" else "Показать все ${controls.size} команд")
                            }
                            if (showFullCommandCatalog) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                controls.forEach { control ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(control.title, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            Text(control.key, fontSize = 10.sp, color = MaterialTheme.colorScheme.tertiary)
                                        }
                                    }
                                }
                            }
                        } else if (!controlsLoading && controlsError == null) {
                            Text("Каталог ещё не загружен. Нажми «Обновить», чтобы получить реальные команды этого устройства.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        if (state?.supportedFunctions?.isNotEmpty() == true) {
                            Text("ID функций API", fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            Text(state.supportedFunctions.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 14.sp)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        val returnedControlKeys = buildSet {
                            addAll(device.supportedControlTypes)
                            controls.forEach { add(it.key) }
                        }
                        val matchedScreenshotActions = StarLineObservedActionCatalog.actions.count { action ->
                            action.apiAlias != null && action.apiAlias in returnedControlKeys
                        }
                        Text("СВЕРКА СО СПИСКОМ STARLINE 2", fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.8.sp)
                        Text(
                            "$matchedScreenshotActions из ${StarLineObservedActionCatalog.SCREENSHOT_ACTION_COUNT} действий имеют alias в текущем каталоге A97.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                        TextButton(onClick = { showObservedActionCatalog = !showObservedActionCatalog }, contentPadding = PaddingValues(0.dp)) {
                            Text(if (showObservedActionCatalog) "Скрыть сверку 24 действий" else "Показать сверку 24 действий")
                        }
                        if (showObservedActionCatalog) {
                            StarLineObservedActionCatalog.actions.forEach { action ->
                                val present = action.apiAlias?.let { it in returnedControlKeys } == true
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(action.title, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        Text(
                                            action.apiAlias ?: "API alias не установлен",
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                        action.note?.let {
                                            Text(it, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        when {
                                            present -> "В API"
                                            action.apiAlias == null -> "Проверить"
                                            controlsLoading -> "Загрузка"
                                            else -> "Нет в A97"
                                        },
                                        fontSize = 9.sp,
                                        color = if (present) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                "Справочник не отправляет команды. Запуск, тревога, подогревы и прочие действия будут подключаться отдельно после проверки параметров и безопасности.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        }
        if (device == null) {
            item {
                SectionHeader("ЧТО ПОЯВИТСЯ ПОСЛЕ ПОДКЛЮЧЕНИЯ")
                Spacer(Modifier.height(4.dp))
                FeatureRow(Icons.Outlined.Lock, "Охрана", "Постановка и снятие с охраны")
                FeatureRow(Icons.Outlined.WarningAmber, "Тревоги", "История срабатываний и причины")
                FeatureRow(Icons.Outlined.Thermostat, "Датчики", "Температура, удар и наклон — если поддерживаются")
                FeatureRow(Icons.Outlined.Route, "Местоположение", "GPS и история маршрутов при наличии GPS-модуля")
            }
        }
    }
}

private fun formatUiTimestamp(epochSeconds: Long): String {
    if (epochSeconds < 946_684_800L) return "Нет данных"
    return runCatching {
        DateTimeFormatter.ofPattern("dd.MM HH:mm:ss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(epochSeconds))
    }.getOrDefault("время неизвестно")
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
private fun HistoryScreen(events: List<VehicleHistoryEvent>, onClear: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionHeader("ИСТОРИЯ СОБЫТИЙ", "Локальные изменения, замеченные NovaDrive при обновлении данных")
                }
                if (events.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("Очистить") }
                }
            }
        }
        if (events.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(Modifier.size(58.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        }
                        Text("Пока нет событий", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Когда при обновлении изменится статус охраны, двигателя, дверей или датчиков StarLine, NovaDrive сохранит это изменение здесь.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    "Это локальная история наблюдаемых изменений, а не полный серверный архив тревог StarLine. Если приложение было закрыто между изменениями, некоторые переходы могут быть не замечены.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
            items(events, key = { it.id }) { event ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(if (event.title.contains("датчик", true) || event.title.contains("тревог", true)) MaterialTheme.colorScheme.error.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (event.title.contains("датчик", true) || event.title.contains("тревог", true)) Icons.Outlined.WarningAmber else Icons.Outlined.History,
                                null,
                                tint = if (event.title.contains("датчик", true) || event.title.contains("тревог", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(event.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(event.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text("${formatUiTimestamp(event.occurredAtEpochSeconds)} · ${event.source}", color = MaterialTheme.colorScheme.tertiary, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    onTenet: () -> Unit,
    onStarLine: () -> Unit,
    starLineDevice: StarLineDevice?,
    tenetAccountAuthenticated: Boolean,
    tenetAccountUserId: Long?,
    tenetGarageCount: Int?
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader("ПОДКЛЮЧЕНИЯ", "Каждая система авторизуется отдельно")
        }
        item {
            ConnectionCard(
                title = "TENET IOV",
                subtitle = "Штатная телематика автомобиля",
                status = when {
                    tenetAccountAuthenticated && tenetGarageCount != null -> "АККАУНТ ВОЙДЁН · ${tenetGarageCount} АВТО · IOV SDK НЕТ"
                    tenetAccountAuthenticated -> "АККАУНТ ВОЙДЁН · IOV SDK НЕ ПОДКЛЮЧЁН"
                    else -> "АККАУНТ TENET НЕ ПОДКЛЮЧЁН"
                },
                icon = Icons.Outlined.DirectionsCar,
                onClick = onTenet
            )
        }
        item {
            ConnectionCard(
                title = "StarLine Open API",
                subtitle = "Необязательный охранный комплекс A97",
                status = starLineDevice?.let { "Подключено · ${it.name}" } ?: "Не подключено",
                icon = Icons.Outlined.Security,
                onClick = onStarLine
            )
        }
        item { SectionHeader("ПРИЛОЖЕНИЕ") }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileOption(Icons.Outlined.Settings, "Настройки интерфейса", "В разработке")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ProfileOption(Icons.Outlined.Info, "О NovaDrive", "Версия 0.8.1 · TENET garage retry и IOV readiness")
                }
            }
        }
        item {
            Text(
                "NovaDrive не является официальным приложением TENET или StarLine. Подключение выполняется только через разрешённые интерфейсы производителей.",
                fontSize = 10.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ConnectionCard(title: String, subtitle: String, status: String, icon: ImageVector, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(status, fontSize = 10.sp, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProfileOption(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
