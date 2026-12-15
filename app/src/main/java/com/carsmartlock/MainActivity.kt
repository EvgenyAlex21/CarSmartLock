package com.carsmartlock

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CloudDownload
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Whatshot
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carsmartlock.data.source.starline.StarLineSimSlot
import com.carsmartlock.data.model.VehicleIntegrationMode
import com.carsmartlock.data.model.VehicleSnapshot
import com.carsmartlock.data.model.VehicleCommand
import com.carsmartlock.data.model.preferNewestTelemetryValue
import com.carsmartlock.data.local.VehicleIntegrationModeStore
import com.carsmartlock.data.source.tenet.TenetAccountApiClient
import com.carsmartlock.data.source.tenet.TenetOAuthClient
import com.carsmartlock.data.source.tenet.TenetIovSdkDiscovery
import com.carsmartlock.data.source.tenet.TenetIovSdkProviderLoader
import com.carsmartlock.data.source.tenet.TenetConnector
import com.carsmartlock.data.source.tenet.EncryptedTenetPendingCommandStore
import com.carsmartlock.data.source.tenet.TenetIovVehicleState
import com.carsmartlock.data.source.tenet.TenetIovAction
import com.carsmartlock.data.source.tenet.IovClimateLevel
import com.carsmartlock.data.source.tenet.TenetGarageCar
import com.carsmartlock.security.AppPinPolicy
import com.carsmartlock.data.source.starline.StarLineSmartComfortOption
import com.carsmartlock.data.source.starline.StarLineSensorSettings
import com.carsmartlock.data.source.starline.StarLineRemoteStartSettings
import com.carsmartlock.data.source.starline.StarLineDevice
import com.carsmartlock.data.source.starline.StarLineHttpApiClient
import com.carsmartlock.data.source.starline.StarLineState
import com.carsmartlock.data.source.starline.StarLineCommand
import com.carsmartlock.data.source.starline.StarLineCommandSafety
import com.carsmartlock.data.source.starline.StarLineCommandProtocol
import com.carsmartlock.data.source.starline.StarLinePositionFreshness
import com.carsmartlock.data.source.starline.isClimateActuatorSetting
import com.carsmartlock.data.source.starline.countedStarLineComfortOptionCount
import com.carsmartlock.data.source.starline.StarLineControl
import com.carsmartlock.ui.AutoClearTransientMessage
import com.carsmartlock.ui.TenetIovControlScreen
import com.carsmartlock.ui.TENET_CLIMATE_OPTION_COUNT
import com.carsmartlock.ui.TenetIovClimateScreen
import com.carsmartlock.ui.TenetIovSecurityScreen
import com.carsmartlock.ui.TenetIovDataConsentCard
import com.carsmartlock.ui.TenetIovControlSection
import com.carsmartlock.ui.RemindersScreen
import com.carsmartlock.ui.NotificationSettingsScreen
import com.carsmartlock.ui.GeofencesScreen
import com.carsmartlock.ui.DeviceSettingsOverviewScreen
import com.carsmartlock.ui.SettingsCard
import com.carsmartlock.ui.SettingsEmptyState
import com.carsmartlock.ui.SettingsErrorCard
import com.carsmartlock.ui.SettingsIconBadge
import com.carsmartlock.ui.SettingsInfoRow
import com.carsmartlock.ui.SettingsNavGroup
import com.carsmartlock.ui.SettingsNavItem
import com.carsmartlock.ui.SettingsNote
import com.carsmartlock.ui.SettingsScreenHeader
import com.carsmartlock.ui.SettingsSectionTitle
import com.carsmartlock.ui.SettingsStatusPill
import com.carsmartlock.ui.SettingsToggleRow
import com.carsmartlock.ui.SmartComfortOverviewScreen
import com.carsmartlock.ui.StarLineObdScreen
import com.carsmartlock.ui.StarLineTrackReplayScreen
import com.carsmartlock.ui.SimManagementOverviewScreen
import com.carsmartlock.ui.VehicleProfileEditorScreen
import com.carsmartlock.ui.AppPermissionsScreen
import com.carsmartlock.data.local.VehicleReminder
import com.carsmartlock.data.local.LocalVehicleProfile
import com.carsmartlock.data.local.VehicleGeofence
import com.carsmartlock.data.local.ReminderMetric
import com.carsmartlock.data.local.LocalVehicleNotificationManager
import com.carsmartlock.data.local.LocalVehicleFeaturesStore
import com.carsmartlock.data.local.LocalNotificationCategory
import com.carsmartlock.data.local.VehicleFeatureBackgroundMonitor
import com.carsmartlock.data.source.starline.StarLineDeviceSettings
import com.carsmartlock.data.source.starline.StarLineVehicleInfo
import com.carsmartlock.data.source.starline.StarLinePushConfig
import com.carsmartlock.data.source.starline.StarLineObdReport
import com.carsmartlock.data.source.starline.StarLineTrack
import com.carsmartlock.data.history.StarLineHistoryDiff
import com.carsmartlock.data.history.TenetIovHistoryDiff
import com.carsmartlock.data.history.VehicleHistoryEvent
import com.carsmartlock.data.history.VehicleHistoryStore
import com.carsmartlock.security.AndroidSecretVault
import com.carsmartlock.security.AppLockManager
import com.carsmartlock.ui.StarLineSetupDialog
import com.carsmartlock.ui.TenetAccountSetupDialog
import com.carsmartlock.ui.TenetOAuthWebViewDialog
import com.carsmartlock.ui.TenetVehicleOverviewScreen
import com.carsmartlock.ui.TenetTireGrid
import com.carsmartlock.ui.VehicleMapView
import com.carsmartlock.ui.TenetT7Visualization
import com.carsmartlock.ui.resolveVehicleVisualIdentity
import com.carsmartlock.ui.TenetCatalog
import com.carsmartlock.ui.shouldHighlightStartEngine
import com.carsmartlock.ui.shouldHighlightStopEngine
import com.carsmartlock.ui.shouldHighlightArmSecurity
import com.carsmartlock.ui.shouldHighlightDisarmSecurity
import com.carsmartlock.data.local.normalizeDriveLayout
import com.carsmartlock.ui.tenetDisplayNameFromGarageDescription
import com.carsmartlock.ui.tenetModelCodeFromGarageDescription
import com.carsmartlock.ui.vehicleHeroTitleLines
import com.carsmartlock.ui.formatSimBalance
import com.carsmartlock.ui.theme.CarSmartLockTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.security.MessageDigest

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CarSmartLockTheme { CarSmartLockApp() } }
    }
}

private enum class RootTab(val label: String, val icon: ImageVector) {
    CAR("Авто", Icons.Outlined.DirectionsCar),
    CONTROL("Управление", Icons.Outlined.Tune),
    SECURITY("Охрана", Icons.Outlined.Shield),
    HISTORY("История", Icons.Outlined.History),
    PROFILE("Профиль", Icons.Outlined.Person)
}

private enum class ProfileToolRoute { APP_SETTINGS, NOTIFICATION_CENTER, VEHICLE_PROFILE, REMINDERS, GEOFENCES, NOTIFICATIONS, PERMISSIONS, DEVICE_SETTINGS, SMART_COMFORT, TENET_SMART_COMFORT, OBD, TRACKS, SIM }

private const val AUTO_STATE_REFRESH_INTERVAL_MS = 20_000L
private const val AUTO_GPS_STALE_AFTER_SECONDS = 300L
private const val AUTO_GPS_REQUEST_INTERVAL_SECONDS = 600L
private const val AUTO_GPS_LAST_REQUEST_VAULT_PREFIX = "starline.auto_gps_last_request."
private const val AUTO_HISTORY_SYNC_INTERVAL_SECONDS = 300L
private const val AUTO_HISTORY_WINDOW_SECONDS = 7L * 24L * 60L * 60L
private const val AUTO_HISTORY_SYNC_ATTEMPT_VAULT_PREFIX = "starline.auto_history_last_attempt."
private const val LEGACY_AUTO_HISTORY_SYNC_VAULT_PREFIX = "starline.auto_history_last_sync."

private fun buildAutoGpsCooldownVaultKey(deviceId: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(deviceId.toByteArray(Charsets.UTF_8))
        .take(8)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    return AUTO_GPS_LAST_REQUEST_VAULT_PREFIX + digest
}

private fun buildAutoHistorySyncVaultKey(deviceId: String, prefix: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(deviceId.toByteArray(Charsets.UTF_8))
        .take(8)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    return prefix + digest
}

private enum class AppLockMode { SETUP, SETUP_BIOMETRIC, UNLOCK, MANAGE }

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarSmartLockApp() {
    val context = LocalContext.current.applicationContext
    val activity = LocalContext.current.findFragmentActivity()
    val vault = remember(context) { AndroidSecretVault(context) }
    val lockManager = remember(context, vault) { AppLockManager(context, vault) }
    var configured by remember(lockManager) { mutableStateOf(lockManager.isConfigured) }
    val restoredSession = remember(lockManager) {
        !lockManager.isConfigured || lockManager.restoreSessionWithinGrace()
    }
    var unlocked by remember(lockManager) { mutableStateOf(restoredSession) }
    var setupPinCreated by remember(lockManager) { mutableStateOf(false) }
    var biometricEnabled by remember(lockManager) { mutableStateOf(lockManager.biometricEnabled) }
    var biometricPromptToken by remember(lockManager) {
        mutableStateOf(if (lockManager.isConfigured && !restoredSession && lockManager.biometricEnabled) 1 else 0)
    }
    var lockoutUntil by remember(lockManager) { mutableStateOf(lockManager.lockoutUntilMillis) }
    var manageLock by remember { mutableStateOf(false) }
    var managePinVerified by remember { mutableStateOf(false) }
    var recoveryMessage by remember { mutableStateOf<String?>(null) }
    AutoClearTransientMessage(recoveryMessage) { recoveryMessage = null }
    val biometricAvailable = remember(activity) {
        activity?.let { host ->
            host.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) &&
                BiometricManager.from(host).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        } ?: false
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, configured) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {

                    if (configured) lockManager.recordBackgrounded(wasUnlocked = unlocked)
                }
                Lifecycle.Event.ON_START -> {
                    if (configured) {
                        val backgroundSession = lockManager.consumeBackgroundedSession()
                        if (backgroundSession != null) {
                            val elapsed = System.currentTimeMillis() - backgroundSession.atMillis
                            if (!backgroundSession.wasUnlocked || elapsed < 0L || elapsed >= AppLockManager.BACKGROUND_GRACE_MILLIS) {
                                unlocked = false
                                manageLock = false
                                managePinVerified = false
                                recoveryMessage = null
                                lockoutUntil = lockManager.lockoutUntilMillis
                                if (biometricEnabled && biometricAvailable) biometricPromptToken += 1
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun launchBiometric(onSuccess: () -> Unit, deviceCredentialOnly: Boolean = false) {
        val host = activity ?: run {
            recoveryMessage = "Не удалось открыть системную проверку на этом устройстве."
            Toast.makeText(context, recoveryMessage, Toast.LENGTH_LONG).show()
            return
        }
        if (!deviceCredentialOnly) {
            val hasFingerprint = host.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
            val availability = BiometricManager.from(host).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            if (!hasFingerprint || availability != BiometricManager.BIOMETRIC_SUCCESS) {
                recoveryMessage = "Отпечаток пальца недоступен. Войди по PIN-коду."
                return
            }
        }
        val prompt = BiometricPrompt(
            host,
            ContextCompat.getMainExecutor(host),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    recoveryMessage = null
                    onSuccess()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    recoveryMessage = if (deviceCredentialOnly) {
                        "Не удалось подтвердить владельца телефона. PIN не сброшен; можно повторить проверку или войти по PIN CarSmartLock."
                    } else {
                        "Отпечаток не подтверждён. Введи PIN-код для входа."
                    }
                }

                override fun onAuthenticationFailed() {
                    recoveryMessage = if (deviceCredentialOnly) {
                        "Отпечаток не распознан. Попробуй ещё раз."
                    } else {
                        "Отпечаток не распознан. Попробуй ещё раз или введи PIN-код."
                    }
                }
            }
        )
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (deviceCredentialOnly) "Подтверждение владельца телефона" else "Вход в CarSmartLock")
            .setSubtitle(if (deviceCredentialOnly) "Подтверди отпечаток или системный PIN телефона для сброса PIN CarSmartLock" else "Подтверди личность отпечатком пальца")
        if (deviceCredentialOnly) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
        } else {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            builder.setNegativeButtonText("Использовать PIN CarSmartLock")
        }
        runCatching { prompt.authenticate(builder.build()) }
            .onFailure {
                recoveryMessage = if (deviceCredentialOnly) {
                    "Системная проверка недоступна. PIN не сброшен."
                } else {
                    "Биометрия недоступна. Введи PIN-код."
                }
            }
    }

    if (!configured && !setupPinCreated) {
        AppLockScreen(
            mode = AppLockMode.SETUP,
            biometricEnabled = false,
            biometricAvailable = biometricAvailable,
            message = recoveryMessage,
            onPinAccepted = { pin ->
                lockManager.configurePin(pin)
                lockoutUntil = lockManager.lockoutUntilMillis
                setupPinCreated = true
                recoveryMessage = null
            },
            onBiometric = {},
            onDisableBiometric = {},
            onRecover = null,
            onCancel = null
        )
    } else if (!configured && setupPinCreated) {
        AppLockScreen(
            mode = AppLockMode.SETUP_BIOMETRIC,
            biometricEnabled = false,
            biometricAvailable = biometricAvailable,
            message = recoveryMessage,
            onPinAccepted = {},
            onBiometric = {
                launchBiometric(onSuccess = {
                    lockManager.setBiometricEnabled(true)
                    lockManager.clearBackgroundedAt()
                    biometricEnabled = true
                    configured = true
                    unlocked = true
                    setupPinCreated = false
                    recoveryMessage = null
                })
            },
            onDisableBiometric = {},
            onRecover = null,
            onCancel = {
                lockManager.clearBackgroundedAt()
                configured = true
                unlocked = true
                setupPinCreated = false
                recoveryMessage = null
            }
        )
    } else if (!unlocked) {
        AppLockScreen(
            mode = AppLockMode.UNLOCK,
            biometricEnabled = biometricEnabled,
            biometricAvailable = biometricAvailable,
            message = recoveryMessage,
            lockoutUntilMillis = lockoutUntil,
            biometricPromptToken = biometricPromptToken,
            onPinAccepted = { pin ->
                val accepted = lockManager.verifyPin(pin)
                lockoutUntil = lockManager.lockoutUntilMillis
                if (accepted) {
                    lockManager.clearBackgroundedAt()
                    unlocked = true
                    recoveryMessage = null
                } else {
                    recoveryMessage = if (lockoutUntil > System.currentTimeMillis()) null else "Неверный PIN-код"
                }
            },
            onBiometric = { launchBiometric(onSuccess = {
                lockManager.clearBackgroundedAt()
                unlocked = true
                manageLock = false
                recoveryMessage = null
            }) },
            onDisableBiometric = {
                lockManager.setBiometricEnabled(false)
                biometricEnabled = false
                recoveryMessage = "Вход по отпечатку отключён. PIN-код остаётся активным."
            },
            onRecover = {
                launchBiometric(onSuccess = {
                    lockManager.resetAfterDeviceCredential()
                    configured = false
                    unlocked = true
                    manageLock = false
                    biometricEnabled = false
                    recoveryMessage = "PIN сброшен. Создай новый PIN-код. Данные StarLine не затронуты."
                }, deviceCredentialOnly = true)
            },
            onCancel = null
        )
    } else {
        Box(Modifier.fillMaxSize()) {
            CarSmartLockMainApp(
                biometricEnabled = biometricEnabled,
                onManageAppLock = { manageLock = true; managePinVerified = false; recoveryMessage = null },
                onBiometricSettingChanged = { enabled ->
                    if (enabled) launchBiometric(onSuccess = {
                        lockManager.setBiometricEnabled(true)
                        biometricEnabled = true
                        recoveryMessage = "Вход по отпечатку включён."
                    }) else {
                        manageLock = true
                        managePinVerified = false
                        recoveryMessage = "Подтверди текущий PIN, затем отключи вход по отпечатку."
                    }
                }
            )
            if (manageLock) {
                AppLockScreen(
                    mode = AppLockMode.MANAGE,
                    biometricEnabled = biometricEnabled,
                    biometricAvailable = biometricAvailable,
                    message = recoveryMessage,
                    lockoutUntilMillis = lockoutUntil,
                    biometricPromptToken = biometricPromptToken,
                    onPinAccepted = { pin ->
                        if (!managePinVerified) {
                            val accepted = lockManager.verifyPin(pin)
                            lockoutUntil = lockManager.lockoutUntilMillis
                            if (accepted) {
                                managePinVerified = true
                                recoveryMessage = "Текущий PIN подтверждён. Теперь задай новый PIN ниже."
                            } else {
                                recoveryMessage = if (lockoutUntil > System.currentTimeMillis()) null else "Неверный PIN-код"
                            }
                        } else if (pin.matches(Regex("\\d{6}")) && AppPinPolicy.isValid(pin)) {
                            lockManager.configurePin(pin)
                            lockoutUntil = lockManager.lockoutUntilMillis
                            managePinVerified = false
                            manageLock = false
                            recoveryMessage = null
                        }
                    },
                    onBiometric = {},
                    onDisableBiometric = {
                        lockManager.setBiometricEnabled(false)
                        biometricEnabled = false
                        manageLock = false
                        managePinVerified = false
                        recoveryMessage = null
                    },
                    onRecover = null,
                    onCancel = { manageLock = false; managePinVerified = false; recoveryMessage = null }
                )
            }
        }
    }
}

@Composable
private fun AppLockScreen(
    mode: AppLockMode,
    biometricEnabled: Boolean,
    biometricAvailable: Boolean,
    message: String?,
    lockoutUntilMillis: Long = 0L,
    biometricPromptToken: Int = 0,
    onPinAccepted: (String) -> Unit,
    onBiometric: () -> Unit,
    onDisableBiometric: () -> Unit,
    onRecover: (() -> Unit)?,
    onCancel: (() -> Unit)?
) {
    var firstPin by remember(mode) { mutableStateOf("") }
    var secondPin by remember(mode) { mutableStateOf("") }
    var pin by remember(mode) { mutableStateOf("") }
    var step by rememberSaveable(mode) { mutableStateOf(0) }
    var localError by remember(mode) { mutableStateOf<String?>(null) }
    AutoClearTransientMessage(localError) { localError = null }
    var lastSubmittedPin by remember(mode) { mutableStateOf<String?>(null) }

    LaunchedEffect(message, mode) {
        if (mode == AppLockMode.MANAGE && message?.startsWith("Текущий PIN подтверждён") == true) step = 1
    }

    LaunchedEffect(mode, biometricEnabled, biometricAvailable, biometricPromptToken) {
        if (mode == AppLockMode.UNLOCK && biometricEnabled && biometricAvailable) {
            onBiometric()
        }
    }

    var clockNow by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockoutUntilMillis) {
        while (lockoutUntilMillis > System.currentTimeMillis()) {
            clockNow = System.currentTimeMillis()
            delay(250L)
        }
        clockNow = System.currentTimeMillis()
    }
    val lockoutRemainingMillis = (lockoutUntilMillis - clockNow).coerceAtLeast(0L)
    val lockoutActive = (mode == AppLockMode.UNLOCK || (mode == AppLockMode.MANAGE && step == 0)) && lockoutRemainingMillis > 0L
    val lockoutSeconds = ((lockoutRemainingMillis + 999L) / 1000L).toInt()
    val lockoutClock = "%02d:%02d".format(lockoutSeconds / 60, lockoutSeconds % 60)

    LaunchedEffect(pin, mode, step, lockoutActive) {
        if (!lockoutActive && pin.length == 6 && (mode == AppLockMode.UNLOCK || (mode == AppLockMode.MANAGE && step == 0))) {
            val submitted = pin
            lastSubmittedPin = submitted
            onPinAccepted(submitted)
            pin = ""
        }
    }

    val title = when (mode) {
        AppLockMode.SETUP -> "Защита CarSmartLock"
        AppLockMode.SETUP_BIOMETRIC -> "PIN-код сохранён"
        AppLockMode.UNLOCK -> "Добро пожаловать"
        AppLockMode.MANAGE -> "Защита приложения"
    }
    val subtitle = when (mode) {
        AppLockMode.SETUP -> "Создай PIN-код из 6 цифр. Он будет нужен только при входе в CarSmartLock."
        AppLockMode.SETUP_BIOMETRIC -> "PIN-код сохранён. Можно включить вход по отпечатку пальца."
        AppLockMode.UNLOCK -> "Введи PIN-код для входа в приложение"
        AppLockMode.MANAGE -> if (step == 0) "Подтверди текущий PIN-код." else "Создай новый PIN-код и повтори его."
    }
    androidx.activity.compose.BackHandler(enabled = mode != AppLockMode.UNLOCK && onCancel != null) { onCancel?.invoke() }

    val firstPinValid = firstPin.length == 6 && AppPinPolicy.isValid(firstPin)
    val secondPinValid = secondPin.length == 6 && firstPinValid && firstPin == secondPin
    val pinRejected = (
        message?.contains("Неверный PIN") == true || localError?.contains("PIN") == true
    ) && pin.length == 6 && pin == lastSubmittedPin

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp))
                Text(
                    title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                if (lockoutActive) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Вход временно заблокирован",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Text(
                                "Повторить через $lockoutClock",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Text(
                                "Три неверные попытки PIN-кода",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                if (mode == AppLockMode.SETUP) {
                    OutlinedTextField(
                        value = firstPin,
                        onValueChange = { firstPin = it.filter(Char::isDigit).take(6); localError = null },
                        label = { Text("Новый PIN-код") }, singleLine = true,
                        isError = firstPin.length == 6 && !firstPinValid,
                        trailingIcon = {
                            if (firstPin.length == 6) {
                                Icon(
                                    imageVector = if (firstPinValid) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel,
                                    contentDescription = if (firstPinValid) "PIN подходит" else "PIN не подходит",
                                    tint = if (firstPinValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = secondPin,
                        onValueChange = { secondPin = it.filter(Char::isDigit).take(6); localError = null },
                        label = { Text("Повтори PIN-код") }, singleLine = true,
                        isError = secondPin.length == 6 && !secondPinValid,
                        trailingIcon = {
                            if (secondPin.length == 6) {
                                Icon(
                                    imageVector = if (secondPinValid) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel,
                                    contentDescription = if (secondPinValid) "PIN-коды совпадают" else "PIN-коды не совпадают",
                                    tint = if (secondPinValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            when {
                                !firstPinValid -> localError = AppPinPolicy.validationError(firstPin) ?: "Проверь PIN-код."
                                secondPin.length != 6 -> localError = "Повтори все 6 цифр PIN-кода."
                                firstPin != secondPin -> localError = "PIN-коды не совпадают."
                                else -> onPinAccepted(firstPin)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        enabled = firstPinValid && secondPinValid
                    ) { Text("Сохранить PIN") }
                } else if (mode == AppLockMode.SETUP_BIOMETRIC) {
                    OutlinedButton(
                        onClick = onBiometric,
                        enabled = biometricAvailable,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (biometricAvailable) "Включить отпечаток" else "Отпечаток недоступен на этом устройстве")
                    }
                    TextButton(onClick = { onCancel?.invoke() }) {
                        Text("Продолжить без отпечатка")
                    }
                } else if (mode == AppLockMode.UNLOCK) {
                    if (biometricEnabled && biometricAvailable) {
                        OutlinedButton(
                            onClick = onBiometric,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Повторить вход по отпечатку") }
                    }
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter(Char::isDigit).take(6); localError = null },
                        label = { Text("PIN-код") }, singleLine = true,
                        enabled = !lockoutActive,
                        isError = pinRejected,
                        trailingIcon = {
                            if (pinRejected) Icon(Icons.Outlined.Cancel, contentDescription = "PIN неверный", tint = MaterialTheme.colorScheme.error)
                        },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (onRecover != null) {
                        TextButton(onClick = onRecover) { Text("Забыл PIN-код") }
                    }
                } else {
                    if (step == 0) {
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it.filter(Char::isDigit).take(6); localError = null },
                            label = { Text("Текущий PIN-код") }, singleLine = true,
                            enabled = !lockoutActive,
                            isError = pinRejected,
                            trailingIcon = {
                                if (pinRejected) Icon(Icons.Outlined.Cancel, contentDescription = "PIN неверный", tint = MaterialTheme.colorScheme.error)
                            },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = firstPin,
                            onValueChange = { firstPin = it.filter(Char::isDigit).take(6); localError = null },
                            label = { Text("Новый PIN-код") }, singleLine = true,
                            isError = firstPin.length == 6 && !firstPinValid,
                            trailingIcon = {
                                if (firstPin.length == 6) Icon(
                                    imageVector = if (firstPinValid) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel,
                                    contentDescription = if (firstPinValid) "PIN подходит" else "PIN не подходит",
                                    tint = if (firstPinValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = secondPin,
                            onValueChange = { secondPin = it.filter(Char::isDigit).take(6); localError = null },
                            label = { Text("Повтори новый PIN") }, singleLine = true,
                            isError = secondPin.length == 6 && !secondPinValid,
                            trailingIcon = {
                                if (secondPin.length == 6) Icon(
                                    imageVector = if (secondPinValid) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel,
                                    contentDescription = if (secondPinValid) "PIN-коды совпадают" else "PIN-коды не совпадают",
                                    tint = if (secondPinValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                when {
                                    !firstPinValid -> localError = AppPinPolicy.validationError(firstPin) ?: "Проверь новый PIN-код."
                                    secondPin.length != 6 -> localError = "Повтори новый PIN полностью."
                                    firstPin != secondPin -> localError = "Новые PIN-коды не совпадают."
                                    else -> onPinAccepted(firstPin)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            enabled = firstPinValid && secondPinValid
                        ) { Text("Сохранить новый PIN") }
                    }
                    if (biometricEnabled && step > 0) TextButton(onClick = onDisableBiometric) { Text("Отключить отпечаток") }
                }

                val visibleMessage = localError ?: message
                visibleMessage?.takeUnless { lockoutActive }?.let { text ->
                    val isInfo = text.startsWith("Текущий PIN подтверждён") ||
                        text.startsWith("PIN сброшен") ||
                        text.startsWith("Отпечаток включён")
                    Text(
                        text,
                        color = if (isInfo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        fontSize = 11.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (onCancel != null && mode != AppLockMode.SETUP_BIOMETRIC) {
                    TextButton(onClick = onCancel) { Text("Отмена") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarSmartLockMainApp(
    biometricEnabled: Boolean,
    onManageAppLock: () -> Unit,
    onBiometricSettingChanged: (Boolean) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(RootTab.CAR) }
    var profileToolRoute by rememberSaveable { mutableStateOf<ProfileToolRoute?>(null) }
    var profileToolParentRoute by rememberSaveable { mutableStateOf<ProfileToolRoute?>(null) }
    var starLineSetupVisible by rememberSaveable { mutableStateOf(false) }
    var tenetSetupVisible by rememberSaveable { mutableStateOf(false) }
    var showStarLineOnboarding by rememberSaveable { mutableStateOf(false) }
    var tenetAccountBusy by remember { mutableStateOf(false) }
    var tenetAccountAuthenticated by rememberSaveable { mutableStateOf(false) }
    var tenetAccountUserId by rememberSaveable { mutableStateOf<Long?>(null) }
    var tenetSavedVin by rememberSaveable { mutableStateOf("") }
    var tenetAccountStatusMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var tenetGarageVehicle by remember { mutableStateOf<TenetGarageCar?>(null) }
    var tenetGarageVehicleCount by rememberSaveable { mutableStateOf<Int?>(null) }
    var tenetGarageVerified by rememberSaveable { mutableStateOf(false) }
    var starLineDevice by remember { mutableStateOf<StarLineDevice?>(null) }
    var starLineState by remember { mutableStateOf<StarLineState?>(null) }
    var starLineRefreshing by remember { mutableStateOf(false) }
    var starLineError by remember { mutableStateOf<String?>(null) }
    var starLineRefreshMessage by remember { mutableStateOf<String?>(null) }
    var starLineLastRefreshAtEpochSeconds by remember { mutableStateOf<Long?>(null) }
    var starLineControls by remember { mutableStateOf<List<StarLineControl>>(emptyList()) }
    var starLineControlsDeviceId by remember { mutableStateOf<String?>(null) }
    var starLineControlsLoading by remember { mutableStateOf(false) }
    var starLineControlsError by remember { mutableStateOf<String?>(null) }
    var starLineDeviceSettings by remember { mutableStateOf<StarLineDeviceSettings?>(null) }
    var starLineSettingsDeviceId by remember { mutableStateOf<String?>(null) }
    var starLineComfortOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var starLineComfortDetails by remember { mutableStateOf<List<StarLineSmartComfortOption>>(emptyList()) }
    var starLineComfortDeviceId by remember { mutableStateOf<String?>(null) }
    var starLineComfortLoading by remember { mutableStateOf(false) }
    var starLineComfortError by remember { mutableStateOf<String?>(null) }
    var starLineComfortSavedMessage by remember { mutableStateOf<String?>(null) }
    var starLineSettingsLoading by remember { mutableStateOf(false) }
    var starLineSettingsSaving by remember { mutableStateOf(false) }
    var starLineSettingsError by remember { mutableStateOf<String?>(null) }
    var starLinePushConfig by remember { mutableStateOf<StarLinePushConfig?>(null) }
    var starLinePushDeviceId by remember { mutableStateOf<String?>(null) }
    var starLinePushLoading by remember { mutableStateOf(false) }
    var starLinePushSaving by remember { mutableStateOf(false) }
    var starLinePushError by remember { mutableStateOf<String?>(null) }
    var vehicleProfileSaving by remember { mutableStateOf(false) }
    var vehicleProfileSaveMessage by remember { mutableStateOf<String?>(null) }
    var starLineObdReport by remember { mutableStateOf<StarLineObdReport?>(null) }
    var starLineObdDeviceId by remember { mutableStateOf<String?>(null) }
    var starLineObdLoading by remember { mutableStateOf(false) }
    var starLineObdError by remember { mutableStateOf<String?>(null) }
    var starLineTrack by remember { mutableStateOf<StarLineTrack?>(null) }
    var starLineTrackDeviceId by remember { mutableStateOf<String?>(null) }
    var starLineTrackLoading by remember { mutableStateOf(false) }
    var starLineTrackError by remember { mutableStateOf<String?>(null) }
    var historyCloudLoading by remember { mutableStateOf(false) }
    var historyCloudError by remember { mutableStateOf<String?>(null) }
    var pendingSecurityCommand by remember { mutableStateOf<StarLineCommand?>(null) }
    var securityCommandBusy by remember { mutableStateOf(false) }
    var quickTelemetryCommandBusy by remember { mutableStateOf(false) }
    var securityCommandMessage by remember { mutableStateOf<String?>(null) }
    AutoClearTransientMessage(starLineError) { starLineError = null }
    AutoClearTransientMessage(starLineRefreshMessage) { starLineRefreshMessage = null }
    AutoClearTransientMessage(starLineControlsError) { starLineControlsError = null }
    AutoClearTransientMessage(starLineComfortError) { starLineComfortError = null }
    AutoClearTransientMessage(starLineComfortSavedMessage) { starLineComfortSavedMessage = null }
    AutoClearTransientMessage(starLineSettingsError) { starLineSettingsError = null }
    AutoClearTransientMessage(starLinePushError) { starLinePushError = null }
    AutoClearTransientMessage(vehicleProfileSaveMessage) { vehicleProfileSaveMessage = null }
    AutoClearTransientMessage(starLineObdError) { starLineObdError = null }
    AutoClearTransientMessage(starLineTrackError) { starLineTrackError = null }
    AutoClearTransientMessage(historyCloudError) { historyCloudError = null }
    AutoClearTransientMessage(securityCommandMessage) { securityCommandMessage = null }
    var engineRuntimeEndsAtEpochSeconds by rememberSaveable { mutableStateOf<Long?>(null) }
    var fuelDisplayInLitres by rememberSaveable { mutableStateOf(false) }
    var fuelTankCapacityLitres by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedTab, profileToolRoute) {
        starLineError = null
        starLineRefreshMessage = null
        starLineControlsError = null
        starLineComfortError = null
        starLineComfortSavedMessage = null
        starLineSettingsError = null
        starLinePushError = null
        vehicleProfileSaveMessage = null
        starLineObdError = null
        starLineTrackError = null
        historyCloudError = null
        securityCommandMessage = null
    }

    var engineStartUiConfirmed by rememberSaveable { mutableStateOf(false) }
    val appContext = LocalContext.current.applicationContext
    fun areNotificationsAllowed(): Boolean = NotificationManagerCompat.from(appContext).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    var notificationPermissionGranted by remember(appContext) { mutableStateOf(areNotificationsAllowed()) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationPermissionGranted = granted && NotificationManagerCompat.from(appContext).areNotificationsEnabled() }
    fun requestNotificationAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
    LaunchedEffect(appContext) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val permissionPrefs = appContext.getSharedPreferences("carsmartlock.permissions", android.content.Context.MODE_PRIVATE)
            if (!permissionPrefs.getBoolean("notifications_prompted_on_first_launch", false)) {
                permissionPrefs.edit().putBoolean("notifications_prompted_on_first_launch", true).apply()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val secretVault = remember(appContext) { AndroidSecretVault(appContext) }
    val integrationModeStore = remember(appContext) { VehicleIntegrationModeStore(appContext) }
    var integrationMode by remember(integrationModeStore) { mutableStateOf(integrationModeStore.read()) }
    fun changeIntegrationMode(mode: VehicleIntegrationMode) {
        integrationModeStore.save(mode)
        integrationMode = mode
        if (mode == VehicleIntegrationMode.TENET && profileToolRoute in setOf(
                ProfileToolRoute.VEHICLE_PROFILE,
                ProfileToolRoute.DEVICE_SETTINGS,
                ProfileToolRoute.SMART_COMFORT,
                ProfileToolRoute.OBD,
                ProfileToolRoute.TRACKS,
                ProfileToolRoute.SIM,
                ProfileToolRoute.REMINDERS,
                ProfileToolRoute.GEOFENCES
            )
        ) {
            profileToolRoute = null
            profileToolParentRoute = null
        }
        if (mode == VehicleIntegrationMode.TENET) starLineSetupVisible = false
        if (mode == VehicleIntegrationMode.STARLINE) tenetSetupVisible = false
    }
    val autoGpsCooldownVaultKey = remember(starLineDevice?.id) { starLineDevice?.id?.let(::buildAutoGpsCooldownVaultKey) }
    var lastAutomaticGpsRequestAtEpochSeconds by remember(secretVault, autoGpsCooldownVaultKey) {
        mutableStateOf(runCatching { autoGpsCooldownVaultKey?.let(secretVault::get)?.toLongOrNull() ?: 0L }.getOrDefault(0L))
    }
    val autoHistoryAttemptVaultKey = remember(starLineDevice?.id) {
        starLineDevice?.id?.let { buildAutoHistorySyncVaultKey(it, AUTO_HISTORY_SYNC_ATTEMPT_VAULT_PREFIX) }
    }
    val legacyAutoHistorySyncVaultKey = remember(starLineDevice?.id) {
        starLineDevice?.id?.let { buildAutoHistorySyncVaultKey(it, LEGACY_AUTO_HISTORY_SYNC_VAULT_PREFIX) }
    }
    var historyCloudLastAttemptAt by remember(secretVault, autoHistoryAttemptVaultKey, legacyAutoHistorySyncVaultKey) {
        mutableStateOf(runCatching {
            autoHistoryAttemptVaultKey?.let(secretVault::get)?.toLongOrNull()
                ?: legacyAutoHistorySyncVaultKey?.let(secretVault::get)?.toLongOrNull()
        }.getOrNull())
    }
    val starLineApi = remember(secretVault) { StarLineHttpApiClient(secretVault) }
    val tenetAccountApi = remember(secretVault) { TenetAccountApiClient(secretVault) }
    val tenetOAuthClient = remember(secretVault) { TenetOAuthClient(secretVault) }
    var tenetOAuthAuthUri by remember { mutableStateOf<Uri?>(null) }
    var tenetIovDataConsentGranted by remember(secretVault) {
        mutableStateOf(runCatching { secretVault.get("tenet_iov_data_consent_v1")?.startsWith("accepted_v1:") == true }.getOrDefault(false))
    }
    val tenetPendingCommandStore = remember(secretVault) { EncryptedTenetPendingCommandStore(secretVault) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val historyStore = remember(appContext) { VehicleHistoryStore(appContext) }
    val localFeaturesStore = remember(appContext) { LocalVehicleFeaturesStore(appContext) }
    var localReminders by remember(localFeaturesStore) { mutableStateOf(localFeaturesStore.reminders()) }
    var localGeofences by remember(localFeaturesStore) { mutableStateOf(localFeaturesStore.geofences()) }
    var localVehicleProfile by remember(localFeaturesStore) { mutableStateOf<LocalVehicleProfile?>(null) }
    var tenetPaintId by remember(localFeaturesStore) { mutableStateOf(localFeaturesStore.tenetPaintColor()) }
    val changeTenetPaint: (String) -> Unit = { id ->
        tenetPaintId = id
        runCatching { localFeaturesStore.saveTenetPaintColor(id) }
    }
    var localNotificationSettings by remember(localFeaturesStore) { mutableStateOf(LocalNotificationCategory.entries.associateWith(localFeaturesStore::notificationEnabled)) }
    var historyEvents by remember(historyStore) { mutableStateOf(historyStore.readAll()) }
    var historyResumeTick by remember { mutableStateOf(0) }
    DisposableEffect(lifecycleOwner, historyStore) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                historyEvents = historyStore.readAll()
                historyResumeTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tenetIovDiscovery by remember(appContext) { mutableStateOf<TenetIovSdkDiscovery?>(null) }
    var tenetIovSnapshot by remember(appContext) { mutableStateOf<VehicleSnapshot?>(null) }
    var tenetIovLastHistoryState by remember(appContext) { mutableStateOf<TenetIovVehicleState?>(null) }
    var tenetIovError by remember(appContext) { mutableStateOf<String?>(null) }
    var tenetIovRefreshing by remember(appContext) { mutableStateOf(false) }
    var tenetIovCommandBusy by remember { mutableStateOf(false) }
    var tenetIovCommandFeedback by remember { mutableStateOf<String?>(null) }
    val remoteVehicleOperationGuard = remember { AtomicBoolean(false) }
    val tenetExpectedVin = (tenetGarageVehicle?.vin ?: tenetSavedVin).trim().uppercase().takeIf { it.isNotBlank() }
    val starLineExpectedVin = starLineDevice?.vin?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
    val tenetClimatePreferencesScope = starLineDevice?.id ?: tenetExpectedVin ?: starLineExpectedVin ?: "combined_vehicle"
    val tenetVinMatchesStarLine = integrationMode != VehicleIntegrationMode.TENET_AND_STARLINE ||
        (starLineExpectedVin != null && tenetExpectedVin != null && tenetExpectedVin == starLineExpectedVin)
    val tenetConnector = remember(
        tenetIovDiscovery?.port,
        tenetAccountAuthenticated,
        tenetGarageVerified,
        tenetIovDataConsentGranted,
        tenetExpectedVin,
        tenetVinMatchesStarLine
    ) {
        TenetConnector(
            sdk = tenetIovDiscovery?.port,
            accountAndVehicleVerified = tenetAccountAuthenticated && tenetGarageVerified,
            userDataConsentGranted = tenetIovDataConsentGranted,
            expectedVin = tenetExpectedVin.takeIf { tenetVinMatchesStarLine },
            pendingCommandStore = tenetPendingCommandStore
        )
    }
    val starLineAdvertisedControlKeys: Set<String> = if (starLineDevice?.isShared == true) {
        emptySet()
    } else {
        (starLineDevice?.supportedControlTypes.orEmpty() + starLineControls.map { it.key }).toSet()
    }
    val starLineWebastoEnableSupported = StarLineCommandProtocol.supportsWebastoEnable(starLineAdvertisedControlKeys)
    val starLineWebastoDisableSupported = StarLineCommandProtocol.supportsWebastoDisable(starLineAdvertisedControlKeys)
    val starLineWebastoSupported = StarLineCommandProtocol.supportsWebasto(starLineAdvertisedControlKeys)
    val activeStarLineClimateOptions = starLineComfortDetails
        .takeIf { starLineComfortDeviceId == starLineDevice?.id }
        .orEmpty()
        .filter { it.isClimateActuatorSetting() && it.enabled }
    val tenetClimateControlProbe = TenetIovAction.ControlClimate(
        com.carsmartlock.data.source.tenet.ClimateSettings(
            enabled = true,
            temperatureRaw = 22.0,
            durationRaw = 10.0,
            autoConditioner = true,
            windshieldHeating = false,
            rearDefrost = false
        )
    )
    val tenetClimateOwnsClimate = integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE &&
        tenetConnector.isReady && tenetConnector.supports(tenetClimateControlProbe)
    val starLineClimateCatalogReady = starLineDevice?.id?.let { deviceId ->
        starLineComfortDeviceId == deviceId && starLineControlsDeviceId == deviceId &&
            !starLineComfortLoading && !starLineControlsLoading &&
            starLineComfortError.isNullOrBlank() && starLineControlsError.isNullOrBlank()
    } == true
    val tenetClimateBlockedReason = if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE && tenetConnector.isReady) {
        buildList {
            if (starLineWebastoSupported && starLineState?.webastoActive != false) {
                add(
                    if (starLineState?.webastoActive == true) {
                        "Предпусковой подогреватель StarLine включён. Сначала выключи его и дождись подтверждения выключения."
                    } else {
                        "Состояние Webasto StarLine не подтверждено. Обнови состояние; до этого команда TENET заблокирована."
                    }
                )
            }
            if (!starLineClimateCatalogReady) {
                add("Не удалось подтвердить актуальный каталог команд и Smart Comfort StarLine для выбранного устройства. Обнови данные StarLine; до подтверждения каталога климатические команды TENET заблокированы.")
            }
            if (starLineSettingsSaving || starLineSettingsLoading) {
                add("StarLine сейчас загружает или сохраняет настройки. Команды TENET временно заблокированы до завершения операции.")
            }
            if (activeStarLineClimateOptions.isNotEmpty()) {
                add(
                    "В StarLine ещё включены автоматические функции комфорта: ${activeStarLineClimateOptions.joinToString { it.name ?: it.id }}. Отключи их и сохрани настройки StarLine, чтобы передать управление этими подогревами TENET."
                )
            }
        }.takeIf { it.isNotEmpty() }?.joinToString("\n")
    } else null
    AutoClearTransientMessage(tenetIovCommandFeedback) { tenetIovCommandFeedback = null }

    fun notifyFromStateHistoryEvents(events: List<VehicleHistoryEvent>) {
        if (events.isEmpty()) return
        events.forEach { event ->
            val text = "${event.title} ${event.detail}".lowercase()
            if ("флаг сброшен" in text || "тревога сброшена" in text || "предупреждение tpms снято" in text) return@forEach
            val category = when {
                ("датчик" in text && ("флаг" in text || "сработ" in text)) ||
                    ("флаг" in text && listOf("антиограб", "hijack", "движен", "дополнительн", "удар", "наклон").any(text::contains)) ||
                    (listOf("тревог", "удар", "наклон", "паник", "взлом", "проник", "hijack", "tpms").any(text::contains) &&
                        ("датчик" in text || "флаг" in text || "тревог" in text || "паник" in text || "tpms" in text)) -> LocalNotificationCategory.ALARM
                "антиограб" in text && listOf("включ", "актив").any(text::contains) -> LocalNotificationCategory.ANTI_HIJACK_ON
                "антиограб" in text && listOf("выключ", "снят", "не актив").any(text::contains) -> LocalNotificationCategory.ANTI_HIJACK_OFF
                ("охран" in text || text.contains("arm")) && listOf("включ", "постав").any(text::contains) -> LocalNotificationCategory.ARM
                ("охран" in text || text.contains("disarm") || text.contains("снят")) && listOf("выключ", "снят").any(text::contains) -> LocalNotificationCategory.DISARM
                ("двигател" in text || "автозапуск" in text || "зажиган" in text) &&
                    listOf("работа", "запущ", "актив", "включен").any(text::contains) -> LocalNotificationCategory.ENGINE_START
                ("двигател" in text || "автозапуск" in text) &&
                    listOf("не работа", "останов", "выключ", "не актив").any(text::contains) -> LocalNotificationCategory.ENGINE_OFF
                listOf("двер", "капот", "багаж", "замок", "кузов").any(text::contains) -> LocalNotificationCategory.GENERAL
                "напряжен" in text || "аккумулятор" in text || "низк" in text -> LocalNotificationCategory.GENERAL
                else -> null
            } ?: return@forEach
            LocalVehicleNotificationManager.notify(
                appContext,
                localFeaturesStore,
                category,
                (event.id + event.occurredAtEpochSeconds).hashCode(),
                event.title,
                event.detail.ifBlank { event.source }
            )
        }
    }


    fun updateTenetIovSnapshot(state: TenetIovVehicleState) {
        if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE && !tenetVinMatchesStarLine) {
            tenetIovLastHistoryState = null
            tenetIovSnapshot = null
            tenetIovError = if (starLineExpectedVin == null || tenetExpectedVin == null) {
                "Для объединения телематики нужен подтверждённый VIN и в TENET, и в StarLine. Данные не объединены."
            } else {
                "VIN TENET и StarLine не совпадают. Данные не объединены."
            }
            return
        }
        val expectedVins = listOfNotNull(
            (tenetGarageVehicle?.vin ?: tenetSavedVin).trim().uppercase().takeIf { it.isNotBlank() },
            starLineDevice?.vin?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
                .takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE }
        ).distinct()
        val actualVin = state.vin?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        if (expectedVins.size > 1 || (actualVin != null && expectedVins.any { it != actualVin })) {
            tenetIovLastHistoryState = null
            tenetIovSnapshot = null
            tenetIovError = "VIN TENET и StarLine не совпадают либо IOV вернул другой автомобиль. Данные не объединены."
            return
        }
        val tenetHistorySource = if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
            "CarSmartLock · StarLine · TENET"
        } else {
            "CarSmartLock · TENET"
        }
        val tenetEvents = TenetIovHistoryDiff.between(
            tenetIovLastHistoryState,
            state,
            sourceLabel = tenetHistorySource
        )
        if (tenetEvents.isNotEmpty()) {
            historyEvents = historyStore.append(tenetEvents)
            notifyFromStateHistoryEvents(tenetEvents)
        }
        tenetIovLastHistoryState = state
        tenetIovSnapshot = state.toVehicleSnapshot()
        tenetIovError = null
    }

    fun refreshTenetIovAdapter() {
        if (!tenetIovDataConsentGranted) {
            tenetIovLastHistoryState = null
            tenetIovSnapshot = null
            tenetIovDiscovery = null
            tenetIovSnapshot = null
            tenetIovError = "Для проверки IOV сначала требуется отдельное согласие на обработку телематических данных."
            return
        }
        if (tenetIovRefreshing) return
        tenetIovRefreshing = true
        scope.launch {
            try {
                val discovery = withContext(Dispatchers.IO) {
                    TenetIovSdkProviderLoader.discover(appContext)
                }
                tenetIovDiscovery = discovery
                tenetIovError = discovery.diagnostic
                if (discovery.port?.isInitialized != true) tenetIovSnapshot = null
            } catch (failure: Exception) {
                tenetIovError = "Не удалось проверить IOV SDK: ${failure.javaClass.simpleName}."
            } finally {
                tenetIovRefreshing = false
            }
        }
    }


    fun grantTenetIovConsent() {
        try {
            secretVault.putDurable(
                "tenet_iov_data_consent_v1",
                "accepted_v1:${System.currentTimeMillis() / 1000L}"
            )
            tenetIovDataConsentGranted = true
            tenetIovError = "Согласие на обработку телематических данных сохранено. Проверяю разрешённый IOV SDK-адаптер."
            refreshTenetIovAdapter()
        } catch (_: Exception) {
            tenetIovDataConsentGranted = false
            tenetIovError = "Не удалось безопасно сохранить согласие. IOV не активирован."
        }
    }

    fun revokeTenetIovConsent() {
        val activePort = tenetIovDiscovery?.port
        tenetIovDataConsentGranted = false
        tenetIovDiscovery = null
        tenetIovSnapshot = null
        tenetIovError = "Согласие отозвано. Телематика и команды TENET IOV отключены."
        val revokedMarkerSaved = runCatching {
            secretVault.putDurable("tenet_iov_data_consent_v1", "revoked_v1")
        }.isSuccess
        if (!revokedMarkerSaved) {
            val keyRemoved = runCatching { secretVault.removeDurable("tenet_iov_data_consent_v1") }.isSuccess
            if (!keyRemoved) {
                tenetIovError = "IOV отключён в текущем сеансе, но сохранить отзыв согласия не удалось. Проверь защищённое хранилище перед повторным запуском приложения."
            }
        }
        scope.launch(Dispatchers.IO) {
            runCatching { activePort?.logout() }
        }
    }


    fun appendTenetIovHistory(title: String, detail: String, commandId: String?) {
        val eventId = "tenet-command-${commandId?.takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString()}"
        val sourceLabel = if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
            "CarSmartLock · StarLine · TENET"
        } else {
            "CarSmartLock · TENET"
        }
        historyEvents = historyStore.append(listOf(VehicleHistoryEvent(
            id = eventId,
            occurredAtEpochSeconds = java.time.Instant.now().epochSecond,
            source = sourceLabel,
            title = title,
            detail = detail
        )))
    }

    fun starLineRecentlyConfirmsTenetTarget(command: VehicleCommand): Boolean {
        if (integrationMode != VehicleIntegrationMode.TENET_AND_STARLINE) return false
        val state = starLineState ?: return false
        val now = Instant.now().epochSecond
        val observedAt = listOfNotNull(
            state.stateUpdatedAtEpochSeconds,
            state.commonUpdatedAtEpochSeconds
        ).maxOrNull() ?: return false
        if (now - observedAt !in 0..300) return false
        return when (command) {
            VehicleCommand.START_ENGINE -> state.engineRunning == true || state.remoteStartActive == true
            VehicleCommand.STOP_ENGINE -> state.engineRunning == false && state.remoteStartActive != true
            VehicleCommand.ARM_SECURITY -> state.isArmed == true
            VehicleCommand.DISARM_SECURITY -> state.isArmed == false
            VehicleCommand.OPEN_TRUNK -> state.trunkOpen == true
            else -> false
        }
    }

    fun starLineAlreadyConfirmsTenetAction(action: TenetIovAction): Boolean {
        if (integrationMode != VehicleIntegrationMode.TENET_AND_STARLINE) return false
        val state = starLineState ?: return false
        val now = Instant.now().epochSecond
        val observedAt = listOfNotNull(
            state.stateUpdatedAtEpochSeconds,
            state.commonUpdatedAtEpochSeconds
        ).maxOrNull() ?: return false
        if (now - observedAt !in 0..300) return false
        return when (action) {
            is TenetIovAction.StartEngine -> state.engineRunning == true || state.remoteStartActive == true
            TenetIovAction.StopEngine -> state.engineRunning == false && state.remoteStartActive != true
            TenetIovAction.EnableAntiTheft -> state.isArmed == true
            TenetIovAction.DisableAntiTheft -> state.isArmed == false
            TenetIovAction.OpenPowerTrunkDoor -> state.trunkOpen == true
            TenetIovAction.ClosePowerTrunkDoor -> state.trunkOpen == false
            else -> false
        }
    }

    fun tenetRecentlyConfirmsStarLineTarget(command: StarLineCommand): Boolean {
        if (integrationMode != VehicleIntegrationMode.TENET_AND_STARLINE ||
            !tenetConnector.isReady || !tenetVinMatchesStarLine
        ) return false
        val now = Instant.now().epochSecond
        fun fresh(value: com.carsmartlock.data.model.SourcedValue<Boolean>?): Boolean? =
            value?.takeIf {
                !it.isStale && it.observedAt.epochSecond in (now - 300)..(now + 30)
            }?.value
        return when (command) {
            StarLineCommand.START_ENGINE -> fresh(tenetIovSnapshot?.engineRunning) == true
            StarLineCommand.STOP_ENGINE -> {
                val starLineStillReportsRunning =
                    starLineState?.engineRunning == true ||
                        starLineState?.remoteStartActive == true ||
                        (starLineState?.engineRunning == null && starLineState?.remoteStartActive != true &&
                            (engineStartUiConfirmed || starLineDevice?.id?.let {
                                starLineApi.wasRemoteStartStartedByCarSmartLock(it)
                            } == true))
                fresh(tenetIovSnapshot?.engineRunning) == false && !starLineStillReportsRunning
            }
            StarLineCommand.ARM, StarLineCommand.ARM_QUIET -> fresh(tenetIovSnapshot?.securityArmed) == true
            StarLineCommand.DISARM, StarLineCommand.DISARM_QUIET -> fresh(tenetIovSnapshot?.securityArmed) == false
            else -> false
        }
    }

    fun processLocalVehicleFeatures(state: StarLineState?) {
        val activeReminders = localReminders.filterNot { it.archived }
        val earlyReminders = activeReminders.filter { reminder ->
            !reminder.notified && !reminder.earlyNotified &&
                !localFeaturesStore.isReminderDue(reminder, state?.mileageKm, state?.motorHours) &&
                localFeaturesStore.isReminderEarly(reminder, state?.mileageKm, state?.motorHours)
        }
        earlyReminders.forEach { reminder ->
            historyEvents = historyStore.append(listOf(VehicleHistoryEvent(
                id = "local-reminder-early-${reminder.id}",
                occurredAtEpochSeconds = Instant.now().epochSecond,
                source = "CarSmartLock",
                title = "Скоро срок: ${reminder.title}",
                detail = "Досрочное предупреждение для порога ${reminder.target}."
            )))
            val category = if (reminder.metric == ReminderMetric.DATE) LocalNotificationCategory.REMINDERS else LocalNotificationCategory.SMART_REMINDERS
            val disabled = !localFeaturesStore.notificationEnabled(category)
            val delivered = LocalVehicleNotificationManager.notify(
                appContext, localFeaturesStore, category,
                ("early-${reminder.id}").hashCode(), "Скоро срок обслуживания", reminder.title
            )
            if (disabled || delivered) localReminders = localFeaturesStore.markReminderEarlyNotified(reminder.id)
        }
        val dueReminders = activeReminders.filter { reminder ->
            !reminder.notified && localFeaturesStore.isReminderDue(reminder, state?.mileageKm, state?.motorHours)
        }
        dueReminders.forEach { reminder ->
            if (historyEvents.none { it.id == "local-reminder-${reminder.id}" }) {
                historyEvents = historyStore.append(listOf(VehicleHistoryEvent(
                    id = "local-reminder-${reminder.id}",
                    occurredAtEpochSeconds = Instant.now().epochSecond,
                    source = "CarSmartLock",
                    title = "Срок напоминания: ${reminder.title}",
                    detail = when (reminder.metric) {
                        ReminderMetric.DATE -> "Наступила дата ${reminder.target}."
                        ReminderMetric.MILEAGE -> "Достигнут порог пробега ${reminder.target} км."
                        ReminderMetric.MOTOR_HOURS -> "Достигнут порог моточасов ${reminder.target}."
                    }
                )))
            }
            val reminderCategory = if (reminder.metric == ReminderMetric.DATE) {
                LocalNotificationCategory.REMINDERS
            } else {
                LocalNotificationCategory.SMART_REMINDERS
            }
            val categoryDisabled = !localFeaturesStore.notificationEnabled(reminderCategory)
            val notificationDelivered = LocalVehicleNotificationManager.notify(
                appContext, localFeaturesStore, reminderCategory,
                reminder.id.hashCode(), "Напоминание автомобиля", reminder.title
            )

            if (categoryDisabled || notificationDelivered) {
                localReminders = localFeaturesStore.markReminderNotified(reminder.id)
            }
        }

        val lat = state?.latitude
        val lon = state?.longitude
        val positionAt = state?.positionUpdatedAtEpochSeconds
        if (lat != null && lon != null && positionAt != null) {
            val transitions = localFeaturesStore.evaluateGeofences(lat, lon, positionAt)
            transitions.forEach { transition ->
                val verb = if (transition.entered) "Вход" else "Выход"
                historyEvents = historyStore.append(listOf(VehicleHistoryEvent(
                    id = "geofence-${transition.geofenceId}-${transition.positionAtEpochSeconds}-${transition.entered}",
                    occurredAtEpochSeconds = transition.positionAtEpochSeconds,
                    source = "CarSmartLock",
                    title = "$verb: ${transition.geofenceName}",
                    detail = "Переход геозоны определён по новой GPS-точке StarLine."
                )))
                if (transition.shouldNotify) {
                    LocalVehicleNotificationManager.notify(
                        appContext, localFeaturesStore, LocalNotificationCategory.GEOFENCES,
                        (transition.geofenceId + transition.positionAtEpochSeconds).hashCode(),
                        "Геозона CarSmartLock", "$verb: ${transition.geofenceName}"
                    )
                }
            }
            localGeofences = localFeaturesStore.geofences()
        }
        if (dueReminders.isNotEmpty() || earlyReminders.isNotEmpty()) localReminders = localFeaturesStore.reminders()
    }


    suspend fun refreshStarLineStateAfterTenetConfirmation() {
        if (integrationMode != VehicleIntegrationMode.TENET_AND_STARLINE) return
        val selectedDevice = starLineDevice ?: return
        try {
            val updated = withContext(Dispatchers.IO) {
                starLineApi.loadState(selectedDevice.id, forceFresh = true)
            }
            if (starLineDevice?.id != selectedDevice.id) return
            val previous = starLineState.takeIf { starLineDevice?.id == selectedDevice.id }
            val events = StarLineHistoryDiff.between(
                previous,
                updated,
                sourceLabel = "CarSmartLock · StarLine"
            )
            historyEvents = historyStore.append(events)
            notifyFromStateHistoryEvents(events)
            starLineState = updated
            processLocalVehicleFeatures(updated)
            starLineApi.observeRemoteStartOwnershipFromState(selectedDevice.id, updated)
            engineStartUiConfirmed = updated.engineRunning == true || updated.remoteStartActive == true
            if (updated.engineRunning == false && updated.remoteStartActive != true) {
                engineRuntimeEndsAtEpochSeconds = null
            }
            starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }

    fun executeTenetIovCommand(command: VehicleCommand) {
        if (integrationMode == VehicleIntegrationMode.STARLINE) return
        if (tenetIovCommandBusy) return
        if (starLineRecentlyConfirmsTenetTarget(command)) {
            tenetIovCommandFeedback = "StarLine уже подтвердил это состояние автомобиля. Повторная команда TENET не отправлена."
            return
        }
        if (!tenetConnector.supports(command)) {
            tenetIovCommandFeedback = "TENET IOV не подтвердил поддержку этой команды. Ничего не отправлено."
            return
        }
        if (!remoteVehicleOperationGuard.compareAndSet(false, true)) {
            tenetIovCommandFeedback = "Уже выполняется другая команда автомобиля через StarLine или TENET. Дождись её результата."
            return
        }
        tenetIovCommandBusy = true
        tenetIovCommandFeedback = null
        scope.launch {
            var confirmedForSharedStateSync = false
            try {
                val result = withContext(Dispatchers.IO) { tenetConnector.execute(command) }
                when (result) {
                    is com.carsmartlock.data.model.CommandExecution.Accepted -> {
                        tenetIovCommandFeedback = if (result.confirmed) {
                            "Команда подтверждена состоянием автомобиля через TENET IOV."
                        } else {
                            "TENET IOV принял запрос, но итоговое состояние пока не подтверждено. Не отправляй команду повторно."
                        }
                        if (result.confirmed) {
                            confirmedForSharedStateSync = true
                            val title = when (command) {
                                VehicleCommand.START_ENGINE -> "Запуск двигателя"
                                VehicleCommand.STOP_ENGINE -> "Остановка двигателя"
                                VehicleCommand.LOCK_DOORS -> "Закрытие дверей"
                                VehicleCommand.UNLOCK_DOORS -> "Открытие дверей"
                                VehicleCommand.ARM_SECURITY -> "Охрана включена"
                                VehicleCommand.DISARM_SECURITY -> "Охрана выключена"
                                VehicleCommand.OPEN_TRUNK -> "Открытие багажника"
                                VehicleCommand.HORN_AND_LIGHTS -> "Звуковой сигнал и световая вспышка"
                                else -> "Команда автомобиля"
                            }
                            appendTenetIovHistory(title, "Команда подтверждена состоянием автомобиля через TENET IOV.", result.commandId)
                        }
                        try {
                            val freshState = withContext(Dispatchers.IO) {
                                tenetConnector.refreshIovState()
                            }
                            updateTenetIovSnapshot(freshState)
                        } catch (_: Exception) {
                        }
                        if (confirmedForSharedStateSync) {
                            refreshStarLineStateAfterTenetConfirmation()
                        }
                    }
                    is com.carsmartlock.data.model.CommandExecution.Rejected -> {
                        tenetIovCommandFeedback = result.reason
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                tenetIovCommandFeedback = failure.message?.take(180)
                    ?: "Не удалось выполнить команду TENET IOV. Проверь состояние автомобиля."
            } finally {
                tenetIovCommandBusy = false
                remoteVehicleOperationGuard.set(false)
            }
        }
    }

    fun executeTenetIovClimatePlan(actions: List<TenetIovAction>) {
        if (integrationMode == VehicleIntegrationMode.STARLINE || tenetIovCommandBusy) return
        if (actions.isEmpty()) {
            tenetIovCommandFeedback = "Не выбраны параметры климатической команды. Ничего не отправлено."
            return
        }
        if (!tenetConnector.isReady || actions.any { !tenetConnector.supports(it) }) {
            tenetIovCommandFeedback = "TENET IOV не подтвердил поддержку всех выбранных функций для этого VIN. Ничего не отправлено."
            return
        }
        if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
            val hasUnconfirmedWebasto = starLineWebastoSupported && starLineState?.webastoActive != false
            if (hasUnconfirmedWebasto || !starLineClimateCatalogReady || activeStarLineClimateOptions.isNotEmpty()) {
                tenetIovCommandFeedback = tenetClimateBlockedReason
                    ?: "Климат StarLine ещё не отключён или его состояние не подтверждено. Команда TENET не отправлена."
                return
            }
            if (starLineDevice?.isShared == true) {
                tenetIovCommandFeedback = "Сохранение общей уставки StarLine недоступно для устройства, полученного через общий доступ. Команда TENET не отправлена."
                return
            }
        }
        if (starLineSettingsSaving || starLineSettingsLoading) {
            tenetIovCommandFeedback = "StarLine сейчас загружает или сохраняет настройки. Дождись завершения перед отправкой команды TENET."
            return
        }
        if (!remoteVehicleOperationGuard.compareAndSet(false, true)) {
            tenetIovCommandFeedback = "Уже выполняется другая команда автомобиля через StarLine или TENET. Дождись её результата."
            return
        }

        tenetIovCommandBusy = true
        tenetIovCommandFeedback = null
        scope.launch {
            var starLineSaveStarted = false
            val confirmedActions = mutableListOf<TenetIovAction>()
            val commandIds = mutableListOf<String>()
            try {
                if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
                    val climateAction = actions.filterIsInstance<TenetIovAction.ControlClimate>().singleOrNull()
                        ?: throw IllegalStateException("В объединённом режиме не найден общий параметр ControlClimate. Команда не отправлена.")
                    val device = starLineDevice
                        ?: throw IllegalStateException("Не выбрано устройство StarLine. Общая температура не сохранена; команда TENET не отправлена.")
                    val currentOptions = starLineComfortDetails.takeIf {
                        starLineComfortDeviceId == device.id && starLineControlsDeviceId == device.id
                    } ?: throw IllegalStateException("Каталог Smart Comfort StarLine ещё не подтверждён. Команда TENET не отправлена.")
                    val temperatureOption = currentOptions.firstOrNull { it.id == "eng_climate_cfg" }
                        ?: throw IllegalStateException("StarLine не передал опцию общей температуры eng_climate_cfg. Синхронное сохранение невозможно; команда TENET не отправлена.")
                    val modifier = temperatureOption.modifier
                        ?: throw IllegalStateException("У StarLine отсутствует подтверждённый диапазон общей температуры. Команда TENET не отправлена.")
                    val targetTemperature = climateAction.settings.temperatureRaw.toInt()
                    val minimum = modifier.min ?: 16
                    val maximum = modifier.max ?: 32
                    if (targetTemperature !in maxOf(minimum, 16)..minOf(maximum, 32)) {
                        throw IllegalStateException("Общая температура $targetTemperature °C не входит в диапазон StarLine/TENET. Команда не отправлена.")
                    }
                    if (modifier.value != targetTemperature) {
                        val updatedOptions = currentOptions.map { option ->
                            if (option.id == "eng_climate_cfg" && option.modifier != null) {
                                option.copy(modifier = option.modifier.copy(value = targetTemperature))
                            } else option
                        }
                        starLineSettingsSaving = true
                        starLineSaveStarted = true
                        val saved = withContext(Dispatchers.IO) {
                            starLineApi.saveSmartComfortOptions(device.id, updatedOptions)
                        }
                        val verified = if (saved.any { it.id == "eng_climate_cfg" }) saved else {
                            withContext(Dispatchers.IO) { starLineApi.loadSmartComfortOptions(device.id) }
                        }
                        val verifiedTemperature = verified.firstOrNull { it.id == "eng_climate_cfg" }?.modifier?.value
                        if (verifiedTemperature != targetTemperature) {
                            throw IllegalStateException("StarLine не подтвердил сохранение общей температуры $targetTemperature °C. Команда TENET не отправлена.")
                        }
                        if (starLineDevice?.id != device.id) {
                            throw IllegalStateException("Выбранное устройство StarLine изменилось во время сохранения. Команда TENET отменена.")
                        }
                        starLineComfortDetails = verified
                        starLineComfortOptions = verified.mapNotNull { it.name }.distinct()
                        starLineComfortDeviceId = device.id
                        starLineComfortSavedMessage = "Общая температура $targetTemperature °C сохранена и подтверждена StarLine."
                        starLineComfortError = null
                        starLineSettingsError = null
                    }
                }

                for ((index, action) in actions.withIndex()) {
                    val result = withContext(Dispatchers.IO) { tenetConnector.executeAction(action) }
                    when (result) {
                        is com.carsmartlock.data.model.CommandExecution.Accepted -> {
                            if (!result.confirmed) {
                                tenetIovCommandFeedback = if (confirmedActions.isEmpty()) {
                                    "TENET IOV принял запрос, но состояние автомобиля пока не подтверждено. Остальные части команды не отправлены. Не повторяй запрос вручную до проверки состояния."
                                } else {
                                    "Часть настроек комфорта подтверждена, но следующая операция не подтверждена. Проверь фактическое состояние автомобиля перед повторной отправкой."
                                }
                                break
                            }
                            confirmedActions += action
                            result.commandId?.takeIf { it.isNotBlank() }?.let(commandIds::add)
                        }
                        is com.carsmartlock.data.model.CommandExecution.Rejected -> {
                            tenetIovCommandFeedback = if (confirmedActions.isEmpty()) {
                                result.reason
                            } else {
                                "Часть настроек комфорта уже подтверждена; следующая операция отклонена: ${result.reason}"
                            }
                            break
                        }
                    }
                }

                if (confirmedActions.size == actions.size) {
                    tenetIovCommandFeedback = "Настройки комфорта сохранены и подтверждены состоянием автомобиля через TENET IOV${if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) " и общей уставкой StarLine" else ""}."
                    appendTenetIovHistory(
                        "Настройки комфорта сохранены",
                        "Климат, температура, подогревы и вентиляция подтверждены TENET IOV.",
                        commandIds.joinToString("+").takeIf { it.isNotBlank() }
                    )
                }

                if (confirmedActions.isNotEmpty()) {
                    try {
                        val freshState = withContext(Dispatchers.IO) { tenetConnector.refreshIovState() }
                        updateTenetIovSnapshot(freshState)
                    } catch (_: Exception) {
                        tenetIovCommandFeedback = tenetIovCommandFeedback
                            ?: "Команды подтверждены, но повторное чтение состояния TENET временно недоступно."
                    }
                    if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
                        refreshStarLineStateAfterTenetConfirmation()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                tenetIovCommandFeedback = failure.message?.take(240)
                    ?: "Не удалось сохранить настройки комфорта. Команды не отправлены либо выполнены частично."
            } finally {
                if (starLineSaveStarted) starLineSettingsSaving = false
                tenetIovCommandBusy = false
                remoteVehicleOperationGuard.set(false)
            }
        }
    }

    fun executeTenetIovAction(action: TenetIovAction) {
        if (integrationMode == VehicleIntegrationMode.STARLINE || tenetIovCommandBusy) return
        if (starLineAlreadyConfirmsTenetAction(action)) {
            tenetIovCommandFeedback = "StarLine уже подтвердил это состояние автомобиля. Повторная команда TENET не отправлена."
            return
        }
        if (action is TenetIovAction.OnePressHeating || action is TenetIovAction.OnePressCooling || action is TenetIovAction.ControlClimate || action is TenetIovAction.ControlSeatsClimate) {
            if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE && tenetConnector.isReady) {
                val hasUnconfirmedWebasto = starLineWebastoSupported && starLineState?.webastoActive != false
                if (hasUnconfirmedWebasto || !starLineClimateCatalogReady || activeStarLineClimateOptions.isNotEmpty()) {
                    tenetIovCommandFeedback = tenetClimateBlockedReason
                        ?: "Климат StarLine ещё не отключён или его состояние не подтверждено. Команда TENET не отправлена."
                    return
                }
            }
            if (starLineSettingsSaving || starLineSettingsLoading) {
                tenetIovCommandFeedback = "Сейчас StarLine сохраняет настройки комфорта. Дождись завершения перед отправкой команды TENET."
                return
            }
        }
        if (!tenetConnector.supports(action)) {
            tenetIovCommandFeedback = "TENET IOV не подтвердил поддержку выбранных параметров. Ничего не отправлено."
            return
        }
        if (!remoteVehicleOperationGuard.compareAndSet(false, true)) {
            tenetIovCommandFeedback = "Уже выполняется другая команда автомобиля через StarLine или TENET. Дождись её результата."
            return
        }
        tenetIovCommandBusy = true
        tenetIovCommandFeedback = null
        scope.launch {
            var confirmedForSharedStateSync = false
            try {
                when (val result = withContext(Dispatchers.IO) { tenetConnector.executeAction(action) }) {
                    is com.carsmartlock.data.model.CommandExecution.Accepted -> {
                        tenetIovCommandFeedback = if (result.confirmed) {
                            "Климатическая команда подтверждена состоянием автомобиля через TENET IOV."
                        } else {
                            "TENET IOV принял климатическую команду, но итоговое состояние не подтверждено. Не отправляй её повторно."
                        }
                        if (result.confirmed) {
                            confirmedForSharedStateSync = true
                            val title = when (action) {
                                is TenetIovAction.StartEngine -> "Запуск двигателя"
                                TenetIovAction.StopEngine -> "Остановка двигателя"
                                TenetIovAction.LockDoors -> "Закрытие дверей"
                                TenetIovAction.UnlockDoors -> "Открытие дверей"
                                TenetIovAction.UnlockTrunkDoor, TenetIovAction.OpenPowerTrunkDoor -> "Открытие багажника"
                                TenetIovAction.ClosePowerTrunkDoor -> "Закрытие электробагажника"
                                TenetIovAction.OpenWindows -> "Открытие окон"
                                TenetIovAction.CloseWindows -> "Закрытие окон"
                                TenetIovAction.VentilateWindows -> "Проветривание салона"
                                is TenetIovAction.OpenSunroof -> "Открытие люка"
                                is TenetIovAction.CloseSunroof -> "Закрытие люка"
                                is TenetIovAction.TiltSunroof -> "Приподнимание люка"
                                is TenetIovAction.OnePressHeating, is TenetIovAction.OnePressCooling,
                                is TenetIovAction.ControlClimate, is TenetIovAction.ControlSeatsClimate -> "Настройка климата и подогревов"
                                else -> "Команда TENET IOV"
                            }
                            appendTenetIovHistory(title, "Команда подтверждена состоянием автомобиля через TENET IOV.", result.commandId)
                        }
                    }
                    is com.carsmartlock.data.model.CommandExecution.Rejected -> {
                        tenetIovCommandFeedback = result.reason
                    }
                }
                try {
                    val freshState = withContext(Dispatchers.IO) {
                        tenetConnector.refreshIovState()
                    }
                    updateTenetIovSnapshot(freshState)
                } catch (_: Exception) {
                }
                if (confirmedForSharedStateSync) {
                    refreshStarLineStateAfterTenetConfirmation()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                tenetIovCommandFeedback = failure.message?.take(180)
                    ?: "Не удалось выполнить климатическую команду TENET IOV."
            } finally {
                tenetIovCommandBusy = false
                remoteVehicleOperationGuard.set(false)
            }
        }
    }

    fun acknowledgeTenetIovCommandAfterManualReview() {
        val acknowledged = tenetConnector.acknowledgeUnresolvedAfterManualReview()
        tenetIovCommandFeedback = if (acknowledged) {
            "Ручная проверка подтверждена. Блок повторной отправки снят."
        } else {
            "Состояние IOV всё ещё показывает, что предыдущая команда не выполнена. Блокировка сохранена."
        }
    }

    LaunchedEffect(appContext, integrationMode, tenetIovDataConsentGranted) {
        if (integrationMode == VehicleIntegrationMode.STARLINE || !tenetIovDataConsentGranted) {
            val previousPort = tenetIovDiscovery?.port
            tenetIovDiscovery = null
            tenetIovSnapshot = null
            tenetIovError = if (integrationMode == VehicleIntegrationMode.STARLINE) {
                null
            } else {
                "Для подключения TENET IOV требуется отдельное согласие на обработку телематических данных."
            }
            if (previousPort != null) {
                scope.launch(Dispatchers.IO) { runCatching { previousPort.logout() } }
            }
        } else {
            refreshTenetIovAdapter()
        }
    }

    LaunchedEffect(integrationMode, tenetIovDataConsentGranted, tenetIovDiscovery?.port, tenetGarageVehicle?.vin, tenetSavedVin, starLineDevice?.vin) {
        val port = tenetIovDiscovery?.port
        if (integrationMode == VehicleIntegrationMode.STARLINE || !tenetIovDataConsentGranted) {
            tenetIovLastHistoryState = null
            tenetIovSnapshot = null
            return@LaunchedEffect
        }
        if (port == null || !tenetConnector.isReady) {
            tenetIovLastHistoryState = null
            tenetIovSnapshot = null
            if (port?.isInitialized == true && tenetExpectedVin.isNullOrBlank()) {
                tenetIovError = "Сначала выбери автомобиль и проверь его VIN в гараже TENET."
            } else if (port?.isInitialized == true && !tenetVinMatchesStarLine) {
                tenetIovError = "VIN TENET и StarLine не совпадают. Объединение телематики и команды IOV отключены."
            } else if (port?.isInitialized == true && port.activeVin?.equals(tenetExpectedVin, ignoreCase = true) != true) {
                tenetIovError = "VIN активной IOV-сессии не совпадает с выбранным автомобилем."
            }
            return@LaunchedEffect
        }
        val listener = runCatching {
            tenetConnector.listenToStateUpdates { state -> scope.launch { updateTenetIovSnapshot(state) } }
        }.getOrNull()
        try {
            while (true) {
                try {
                    val state = withContext(Dispatchers.IO) { tenetConnector.refreshIovState() }
                    updateTenetIovSnapshot(state)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    tenetIovError = "Не удалось обновить телематику TENET IOV: ${failure.javaClass.simpleName}."
                }
                delay(90_000L)
            }
        } finally {
            runCatching { listener?.close() }
        }
    }

    DisposableEffect(lifecycleOwner, appContext) {
        val permissionObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationPermissionGranted = areNotificationsAllowed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(permissionObserver)
        onDispose { lifecycleOwner.lifecycle.removeObserver(permissionObserver) }
    }


    LaunchedEffect(tenetAccountApi, integrationMode) {
        try {
            val session = tenetAccountApi.restoreSession()
            tenetAccountAuthenticated = session.authenticated
            tenetAccountUserId = session.userId
            if (session.authenticated) {
                tenetSavedVin = tenetAccountApi.savedVin().orEmpty()
                if (tenetSavedVin.isNotBlank() && integrationMode != VehicleIntegrationMode.STARLINE) {
                    try {
                        val result = tenetAccountApi.retryGarageCheck()
                        tenetGarageVehicle = result.matchedVehicle
                        tenetGarageVehicleCount = result.vehicleCount
                        tenetGarageVerified = result.matchedVehicle != null
                        tenetAccountStatusMessage = result.message
                    } catch (garageFailure: Exception) {
                        tenetGarageVehicle = null
                        tenetGarageVehicleCount = null
                        tenetGarageVerified = false
                        tenetAccountStatusMessage = garageFailure.message
                            ?: "Аккаунт TENET авторизован, но гараж пока не удалось проверить."
                    }
                } else if (tenetSavedVin.isNotBlank()) {
                    tenetGarageVehicle = null
                    tenetGarageVehicleCount = null
                    tenetGarageVerified = false
                    tenetAccountStatusMessage = "Аккаунт TENET авторизован. Проверка гаража выполняется только в режимах TENET."
                } else {
                    tenetGarageVehicle = null
                    tenetGarageVehicleCount = null
                    tenetGarageVerified = false
                    tenetAccountStatusMessage = "Аккаунт TENET авторизован. Для проверки гаража укажи VIN."
                }
            } else {
                tenetSavedVin = ""
                tenetGarageVehicle = null
                tenetGarageVehicleCount = null
                tenetGarageVerified = false
                tenetAccountStatusMessage = null
            }
        } catch (failure: Exception) {
            tenetAccountAuthenticated = false
            tenetGarageVehicle = null
            tenetGarageVehicleCount = null
            tenetGarageVerified = false
            tenetAccountStatusMessage = failure.message ?: "Не удалось восстановить сессию TENET ID."
        }
    }

    fun startTenetOAuthLogin(vin: String) {
        tenetAccountStatusMessage = null
        try {
            tenetOAuthAuthUri = tenetOAuthClient.beginAuthorization(vin)
        } catch (failure: Exception) {
            tenetAccountStatusMessage = failure.message ?: "Не удалось начать вход TENET ID."
        }
    }

    fun cancelTenetOAuthLogin() {
        tenetOAuthAuthUri = null
        tenetOAuthClient.cancelAuthorization()
    }

    fun completeTenetOAuthLogin(redirectUri: Uri) {
        tenetOAuthAuthUri = null
        tenetAccountBusy = true
        tenetAccountStatusMessage = "Завершаем вход TENET ID…"
        scope.launch {
            try {
                val tokens = tenetOAuthClient.completeAuthorization(redirectUri)
                val vinToCheck = tenetOAuthClient.consumePendingVin()?.takeIf { it.isNotBlank() }
                    ?: tenetSavedVin.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("VIN для проверки гаража не сохранён. Укажи VIN и начни вход заново.")
                val result = tenetAccountApi.completeOAuthLogin(tokens, vinToCheck)
                tenetAccountAuthenticated = result.authenticated
                tenetAccountUserId = result.userId
                tenetSavedVin = vinToCheck.trim().uppercase()
                tenetGarageVehicle = result.matchedVehicle
                tenetGarageVehicleCount = result.vehicleCount
                tenetGarageVerified = result.matchedVehicle != null
                tenetAccountStatusMessage = result.message
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                tenetAccountStatusMessage = failure.message ?: "Не удалось завершить вход TENET ID."
            } finally {
                tenetAccountBusy = false
            }
        }
    }

    fun retryTenetGarageCheck() {
        tenetAccountBusy = true
        tenetAccountStatusMessage = "Проверяем VIN в гараже TENET…"
        scope.launch {
            try {
                val result = tenetAccountApi.retryGarageCheck()
                tenetAccountAuthenticated = result.authenticated
                tenetAccountUserId = result.userId
                tenetGarageVehicle = result.matchedVehicle
                tenetGarageVehicleCount = result.vehicleCount
                tenetGarageVerified = result.matchedVehicle != null
                tenetAccountStatusMessage = result.message
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                tenetAccountStatusMessage = failure.message ?: "Не удалось проверить гараж TENET."
                tenetGarageVerified = false
            } finally {
                tenetAccountBusy = false
            }
        }
    }

    fun disconnectTenetAccount() {
        revokeTenetIovConsent()
        tenetOAuthClient.cancelAuthorization()
        tenetOAuthAuthUri = null
        tenetAccountBusy = true
        scope.launch {
            try {
                tenetAccountApi.logout()
                tenetAccountAuthenticated = false
                tenetAccountUserId = null
                tenetSavedVin = ""
                tenetGarageVehicle = null
                tenetGarageVehicleCount = null
                tenetGarageVerified = false
                tenetAccountStatusMessage = "Аккаунт TENET отключён на этом устройстве."
            } catch (failure: Exception) {
                tenetAccountStatusMessage = failure.message ?: "Не удалось отключить аккаунт TENET."
            } finally {
                tenetAccountBusy = false
            }
        }
    }


    suspend fun refreshStarLineControlLibraryNow(deviceId: String) {
        if (deviceId.isBlank()) return
        if (starLineControlsDeviceId != deviceId) {

            starLineControls = emptyList()
            starLineControlsDeviceId = null
        }
        if (starLineComfortDeviceId != deviceId) {
            starLineComfortDetails = emptyList()
            starLineComfortOptions = emptyList()
            starLineComfortDeviceId = null
        }

        starLineComfortLoading = true
        starLineComfortError = null
        starLineComfortSavedMessage = null
        try {
            starLineComfortDetails = starLineApi.loadSmartComfortOptions(deviceId)
            starLineComfortOptions = starLineComfortDetails.mapNotNull { it.name }.distinct()
            starLineComfortDeviceId = deviceId
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            starLineComfortError = failure.message ?: "Не удалось получить список Smart Comfort."
            if (starLineComfortDeviceId != deviceId) {
                starLineComfortDetails = emptyList()
                starLineComfortOptions = emptyList()
            }
        } finally {
            starLineComfortLoading = false
        }

        starLineControlsLoading = true
        starLineControlsError = null
        try {
            starLineControls = starLineApi.loadControls(deviceId)
            starLineControlsDeviceId = deviceId
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            starLineControlsError = failure.message ?: "Не удалось получить каталог команд StarLine."
            if (starLineControlsDeviceId != deviceId) starLineControls = emptyList()
        } finally {
            starLineControlsLoading = false
        }
    }

    fun refreshStarLineControlLibrary(deviceId: String) {
        if (deviceId.isBlank()) return
        scope.launch { refreshStarLineControlLibraryNow(deviceId) }
    }

    fun reloadLocalFeatureState() {
        localReminders = localFeaturesStore.reminders()
        localGeofences = localFeaturesStore.geofences()
        localNotificationSettings = LocalNotificationCategory.entries.associateWith(localFeaturesStore::notificationEnabled)
    }


    fun refreshStarLineHistoryAutomatically(deviceId: String) {
        if (integrationMode == VehicleIntegrationMode.TENET || deviceId.isBlank() || historyCloudLoading || starLineDevice?.id != deviceId) return
        val now = Instant.now().epochSecond
        val lastAttempt = historyCloudLastAttemptAt ?: 0L
        if (now - lastAttempt < AUTO_HISTORY_SYNC_INTERVAL_SECONDS) return
        val device = starLineDevice ?: return
        historyCloudLoading = true
        historyCloudError = null

        historyCloudLastAttemptAt = now
        autoHistoryAttemptVaultKey?.let { key -> runCatching { secretVault.put(key, now.toString()) } }
        scope.launch {
            try {
                val remote = starLineApi.loadEvents(
                    device.id,
                    now - AUTO_HISTORY_WINDOW_SECONDS,
                    now
                )
                val mapped = remote.map { event ->
                    val group = event.groupId?.toString() ?: "?"
                    val type = event.type?.toString() ?: "?"
                    VehicleHistoryEvent(
                        id = "starline-cloud-${device.id}-${event.occurredAtEpochSeconds}-$group-$type",
                        occurredAtEpochSeconds = event.occurredAtEpochSeconds,
                        source = "CarSmartLock · StarLine",
                        title = event.description ?: "Событие StarLine",
                        detail = "Код события: группа $group · тип $type"
                    )
                }
                if (starLineDevice?.id == device.id) {
                    historyEvents = historyStore.append(mapped)
                    historyCloudError = null
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                historyCloudError = failure.message ?: "Не удалось автоматически синхронизировать историю StarLine."
            } finally {
                historyCloudLoading = false
            }
        }
    }

    LaunchedEffect(localFeaturesStore) {
        reloadLocalFeatureState()
        processLocalVehicleFeatures(starLineState)
    }

    LaunchedEffect(localReminders, localGeofences, integrationMode) {
        VehicleFeatureBackgroundMonitor.schedule(appContext, localReminders, localGeofences, integrationMode)
    }

    LaunchedEffect(
        integrationMode, starLineDevice?.id, localVehicleProfile?.driveLayout, localVehicleProfile?.fuelTankLitres,
        localVehicleProfile?.bodyType, localVehicleProfile?.vehicleName, tenetGarageVehicle?.description
    ) {
        val profile = localVehicleProfile
        val garageDescription = tenetGarageVehicle?.description
        val identity = resolveVehicleVisualIdentity(integrationMode, garageDescription, profile)
        val modelCode = tenetModelCodeFromGarageDescription(garageDescription) ?: identity.tenetModelCode
        val isTenet = integrationMode != VehicleIntegrationMode.STARLINE ||
            com.carsmartlock.ui.isTenetBodyKey(profile?.bodyType) || modelCode != null
        fuelTankCapacityLitres = when {
            modelCode != null -> TenetCatalog.tankCapacityLitres(modelCode, profile?.driveLayout)
            isTenet -> null // Не подставляем бак T7, пока конкретная модель не определена.
            else -> profile?.fuelTankLitres?.takeIf { it in 10..300 }
        }
    }

    LaunchedEffect(starLineDevice?.id, starLineSettingsDeviceId, starLineDeviceSettings?.vehicleInfo, localFeaturesStore) {
        val device = starLineDevice
        val deviceId = device?.id
        val local = localFeaturesStore.vehicleProfile(deviceId)
        val cloud = starLineDeviceSettings?.takeIf { starLineSettingsDeviceId == deviceId }?.vehicleInfo
        if (deviceId == null) {
            localVehicleProfile = null
        } else {
            val merged = LocalVehicleProfile(
                vehicleName = local?.vehicleName?.takeIf { it.isNotBlank() } ?: cloud?.name?.takeIf { it.isNotBlank() } ?: device.name,
                registrationPlate = local?.registrationPlate?.takeIf { it.isNotBlank() }
                    ?: cloud?.registrationPlate?.takeIf { it.isNotBlank() }
                    ?: device.registrationPlate.orEmpty(),
                vin = local?.vin?.takeIf { it.isNotBlank() }
                    ?: cloud?.vin?.takeIf { it.isNotBlank() }
                    ?: device.vin.orEmpty(),
                category = local?.category ?: when ((cloud?.category ?: "").lowercase()) {
                    "truck", "грузовой" -> "Грузовой"
                    "bus", "автобус" -> "Автобус"
                    "unknown", "неизвестно" -> "Неизвестно"
                    else -> "Легковой"
                },
                driveLayout = local?.driveLayout ?: "FWD",
                bodyType = local?.bodyType.orEmpty()
            )
            localVehicleProfile = merged

            if (local == null ||
                (local.vin.isBlank() && merged.vin.isNotBlank()) ||
                (local.registrationPlate.isBlank() && merged.registrationPlate.isNotBlank()) ||
                (local.vehicleName.isBlank() && merged.vehicleName.isNotBlank())
            ) {
                runCatching { localFeaturesStore.saveVehicleProfile(deviceId, merged) }
            }
        }
    }

    LaunchedEffect(starLineApi, integrationMode) {
        if (integrationMode == VehicleIntegrationMode.TENET) {
            starLineDevice = null
            starLineState = null
            starLineRefreshing = false
            starLineError = null
            starLineRefreshMessage = null
            starLineLastRefreshAtEpochSeconds = null
            starLineControls = emptyList()
            starLineControlsDeviceId = null
            starLineControlsLoading = false
            starLineControlsError = null
            starLineDeviceSettings = null
            starLineSettingsDeviceId = null
            starLineSettingsLoading = false
            starLineSettingsSaving = false
            starLineSettingsError = null
            starLineComfortOptions = emptyList()
            starLineComfortDetails = emptyList()
            starLineComfortDeviceId = null
            starLineComfortLoading = false
            starLineComfortError = null
            starLineComfortSavedMessage = null
            starLinePushConfig = null
            starLinePushDeviceId = null
            starLinePushLoading = false
            starLinePushSaving = false
            starLinePushError = null
            starLineObdReport = null
            starLineObdDeviceId = null
            starLineObdLoading = false
            starLineObdError = null
            starLineTrack = null
            starLineTrackDeviceId = null
            starLineTrackLoading = false
            starLineTrackError = null
            engineStartUiConfirmed = false
            engineRuntimeEndsAtEpochSeconds = null
            pendingSecurityCommand = null
            securityCommandMessage = null
            historyCloudError = null
            return@LaunchedEffect
        }
        val onboardingPrefs = appContext.getSharedPreferences("carsmartlock.onboarding", android.content.Context.MODE_PRIVATE)
        try {
            val restored = starLineApi.restoreSession()
            if (restored) {
                val devices = starLineApi.loadDevices()
                val savedId = starLineApi.savedDeviceId()
                val selected = devices.firstOrNull { it.id == savedId } ?: devices.firstOrNull()
                if (selected != null) {
                    val previous = starLineState.takeIf { starLineDevice?.id == selected.id }
                    val state = starLineApi.loadState(selected.id, forceFresh = true)
                    val __stateDiffEvents = StarLineHistoryDiff.between(previous, state, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                    starLineDevice = selected
                    starLineState = state
                    processLocalVehicleFeatures(state)
                    starLineApi.observeRemoteStartOwnershipFromState(selected.id, state)
                    engineStartUiConfirmed = state.engineRunning == true || state.remoteStartActive == true
                    if (state.engineRunning == false && state.remoteStartActive != true) engineRuntimeEndsAtEpochSeconds = null
                    starLineApi.saveSelectedDeviceId(selected.id)
                    starLineError = null
                    starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
                    starLineRefreshMessage = "Состояние получено от StarLine."
                    refreshStarLineControlLibrary(selected.id)
                }
            } else if (starLineApi.savedLogin().isNullOrBlank() &&
                !onboardingPrefs.getBoolean("starline_choice_done", false)
            ) {
                showStarLineOnboarding = true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            starLineError = failure.message ?: "Не удалось обновить StarLine."
            starLineRefreshMessage = null
        }
    }

    LaunchedEffect(starLineDevice?.id, lifecycleOwner) {
        val deviceId = starLineDevice?.id ?: return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (starLineRefreshing || securityCommandBusy || quickTelemetryCommandBusy) {
                    delay(AUTO_STATE_REFRESH_INTERVAL_MS)
                    continue
                }
                val selected = starLineDevice?.takeIf { it.id == deviceId }
                if (selected == null) {
                    delay(AUTO_STATE_REFRESH_INTERVAL_MS)
                    continue
                }
                starLineRefreshing = true
                try {
                    val previous = starLineState
                    val fresh = starLineApi.loadState(deviceId, forceFresh = true)
                    if (starLineDevice?.id == deviceId) {
                        val __stateDiffEvents = StarLineHistoryDiff.between(previous, fresh, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                        starLineState = fresh
                        processLocalVehicleFeatures(fresh)
                        starLineApi.observeRemoteStartOwnershipFromState(deviceId, fresh)
                        if (fresh.engineRunning == true || fresh.remoteStartActive == true) {
                            engineStartUiConfirmed = true
                        } else if (fresh.engineRunning == false && fresh.remoteStartActive != true) {
                            engineStartUiConfirmed = false
                            engineRuntimeEndsAtEpochSeconds = null
                        }
                        starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
                        starLineError = null
                        starLineRefreshMessage = "Состояние автоматически обновлено."

                        val nowEpochSeconds = Instant.now().epochSecond
                        val positionAt = fresh.positionUpdatedAtEpochSeconds ?: 0L
                        val positionAge = if (positionAt > 0L) nowEpochSeconds - positionAt else Long.MAX_VALUE
                        val gpsIsStale = positionAge < 0L || positionAge > AUTO_GPS_STALE_AFTER_SECONDS
                        val gpsRequestCooldownPassed =
                            nowEpochSeconds - lastAutomaticGpsRequestAtEpochSeconds >= AUTO_GPS_REQUEST_INTERVAL_SECONDS
                        if (gpsIsStale && gpsRequestCooldownPassed && selected.isShared != true && fresh.isOnline != false) {

                            lastAutomaticGpsRequestAtEpochSeconds = nowEpochSeconds
                            autoGpsCooldownVaultKey?.let { key -> runCatching { secretVault.put(key, nowEpochSeconds.toString()) } }
                            quickTelemetryCommandBusy = true
                            starLineRefreshMessage = "Телеметрия обновлена. Запрашиваем свежую GPS-точку…"
                            try {
                                val gpsResult = starLineApi.sendCommand(deviceId, StarLineCommand.UPDATE_POSITION)
                                val gpsState = gpsResult.observedState
                                if (gpsState != null && starLineDevice?.id == deviceId) {
                                    val __stateDiffEvents = StarLineHistoryDiff.between(starLineState, gpsState, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                                    starLineState = gpsState
                                    processLocalVehicleFeatures(gpsState)
                                    starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
                                }
                                starLineRefreshMessage = when {
                                    gpsResult.confirmed -> "Состояние и GPS автоматически обновлены."
                                    gpsResult.accepted -> "Состояние обновлено. StarLine принял запрос GPS; ожидаем новую точку. Повторный запрос — не раньше чем через 30 минут."
                                    else -> "Состояние обновлено, но GPS-запрос не принят: ${gpsResult.message ?: "StarLine не подтвердил команду"}."
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (gpsFailure: Exception) {
                                starLineRefreshMessage = "Состояние обновлено, но GPS-запрос не выполнен: ${gpsFailure.message ?: "ошибка StarLine"}."
                            } finally {
                                quickTelemetryCommandBusy = false
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    starLineError = failure.message ?: "Не удалось автоматически обновить состояние StarLine."
                } finally {
                    starLineRefreshing = false
                }
                delay(AUTO_STATE_REFRESH_INTERVAL_MS)
            }
        }
    }

    LaunchedEffect(starLineDevice?.id, lifecycleOwner) {
        val deviceId = starLineDevice?.id ?: return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (!securityCommandBusy && !quickTelemetryCommandBusy && !historyCloudLoading) {
                    refreshStarLineHistoryAutomatically(deviceId)
                }
                delay(AUTO_HISTORY_SYNC_INTERVAL_SECONDS * 1_000L)
            }
        }
    }

    LaunchedEffect(selectedTab, integrationMode, starLineDevice?.id, historyResumeTick) {
        if (selectedTab == RootTab.HISTORY && integrationMode != VehicleIntegrationMode.TENET) {
            starLineDevice?.id?.let { deviceId -> refreshStarLineHistoryAutomatically(deviceId) }
        }
    }

    fun refreshStarLine() {
        scope.launch {
            starLineRefreshing = true
            starLineError = null
            starLineRefreshMessage = "Проверяем связь и запрашиваем актуальное состояние…"
            try {
                val devices = starLineApi.loadDevices()
                val preferredId = starLineDevice?.id ?: starLineApi.savedDeviceId()
                val selected = devices.firstOrNull { it.id == preferredId } ?: devices.firstOrNull()
                if (selected == null) {
                    starLineDevice = null
                    starLineState = null
                    engineStartUiConfirmed = false
                    engineRuntimeEndsAtEpochSeconds = null
                    starLineControls = emptyList()
                    starLineControlsDeviceId = null
                    starLineControlsError = null
                    starLineError = "В аккаунте StarLine не найдено доступное устройство."
                    starLineRefreshMessage = null
                } else {
                    val previous = starLineState.takeIf { starLineDevice?.id == selected.id }
                    val state = starLineApi.loadState(selected.id, forceFresh = true)
                    val __stateDiffEvents = StarLineHistoryDiff.between(previous, state, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                    starLineDevice = selected
                    starLineState = state
                    processLocalVehicleFeatures(state)
                    starLineApi.observeRemoteStartOwnershipFromState(selected.id, state)
                    engineStartUiConfirmed = state.engineRunning == true || state.remoteStartActive == true
                    if (state.engineRunning == false && state.remoteStartActive != true) engineRuntimeEndsAtEpochSeconds = null
                    starLineApi.saveSelectedDeviceId(selected.id)
                    starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
                    refreshStarLineControlLibraryNow(selected.id)
                    val stateText = if (previous == state) {
                        "Состояние автомобиля не изменилось."
                    } else {
                        "Состояние автомобиля обновлено."
                    }
                    val controlsText = when {
                        !starLineControlsError.isNullOrBlank() -> "Каталог команд не обновлён: ${starLineControlsError}"
                        starLineControls.isEmpty() -> "StarLine не вернул доступные команды."
                        else -> "Каталог команд обновлён: ${starLineControls.size} действий."
                    }
                    starLineRefreshMessage = "$stateText $controlsText"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLineError = failure.message ?: "Не удалось обновить StarLine."
                starLineRefreshMessage = null
            } finally {
                starLineRefreshing = false
            }
        }
    }

    fun refreshStarLineVehicleInfo(deviceId: String) {
        if (deviceId.isBlank()) return
        scope.launch {
            try {
                val cloud = starLineApi.loadVehicleInfo(deviceId)
                val local = localFeaturesStore.vehicleProfile(deviceId)
                val device = starLineDevice?.takeIf { it.id == deviceId }
                val merged = LocalVehicleProfile(
                    vehicleName = local?.vehicleName?.takeIf { it.isNotBlank() } ?: cloud?.name?.takeIf { it.isNotBlank() } ?: device?.name.orEmpty(),
                    registrationPlate = local?.registrationPlate?.takeIf { it.isNotBlank() } ?: cloud?.registrationPlate?.takeIf { it.isNotBlank() } ?: device?.registrationPlate.orEmpty(),
                    vin = local?.vin?.takeIf { it.isNotBlank() } ?: cloud?.vin?.takeIf { it.isNotBlank() } ?: device?.vin.orEmpty(),
                    category = local?.category ?: when ((cloud?.category ?: "").lowercase()) {
                        "truck", "грузовой" -> "Грузовой"
                        "bus", "автобус" -> "Автобус"
                        "unknown", "неизвестно" -> "Неизвестно"
                        else -> "Легковой"
                    },
                    driveLayout = local?.driveLayout ?: "FWD",
                bodyType = local?.bodyType.orEmpty()
                )
                val saved = localFeaturesStore.saveVehicleProfile(deviceId, merged)
                if (starLineDevice?.id == deviceId) localVehicleProfile = saved
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {

            }
        }
    }

    fun refreshStarLineDeviceProfile(deviceId: String) {
        if (deviceId.isBlank() || starLineSettingsLoading) return
        scope.launch {
            starLineSettingsLoading = true
            starLineSettingsError = null
            try {
                val settings = starLineApi.loadDeviceSettings(deviceId)
                starLineDeviceSettings = settings
                starLineSettingsDeviceId = deviceId
                runCatching {
                    val cloud = settings.vehicleInfo
                    val local = localFeaturesStore.vehicleProfile(deviceId)
                    val device = starLineDevice?.takeIf { it.id == deviceId }
                    val merged = LocalVehicleProfile(
                        vehicleName = local?.vehicleName?.takeIf { it.isNotBlank() } ?: cloud?.name?.takeIf { it.isNotBlank() } ?: device?.name.orEmpty(),
                        registrationPlate = local?.registrationPlate?.takeIf { it.isNotBlank() } ?: cloud?.registrationPlate?.takeIf { it.isNotBlank() } ?: device?.registrationPlate.orEmpty(),
                        vin = local?.vin?.takeIf { it.isNotBlank() } ?: cloud?.vin?.takeIf { it.isNotBlank() } ?: device?.vin.orEmpty(),
                        category = local?.category ?: when ((cloud?.category ?: "").lowercase()) {
                            "truck", "грузовой" -> "Грузовой"
                            "bus", "автобус" -> "Автобус"
                            "unknown", "неизвестно" -> "Неизвестно"
                            else -> "Легковой"
                        },
                        driveLayout = local?.driveLayout ?: "FWD",
                bodyType = local?.bodyType.orEmpty()
                    )
                    localVehicleProfile = merged
                    localFeaturesStore.saveVehicleProfile(deviceId, merged)
                }

                try {
                    starLineComfortDetails = starLineApi.loadSmartComfortOptions(deviceId)
                    starLineComfortOptions = starLineComfortDetails.mapNotNull { it.name }.distinct()
                    starLineComfortDeviceId = deviceId
                    starLineComfortError = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    starLineComfortDetails = emptyList()
                    starLineComfortOptions = emptyList()
                    starLineComfortDeviceId = deviceId
                    starLineComfortError = failure.message ?: "ошибка API"
                    starLineSettingsError = "Сведения устройства загружены, но перечень опций комфорта недоступен: ${failure.message ?: "ошибка API"}"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLineSettingsError = failure.message ?: "Не удалось загрузить сведения устройства StarLine."
            } finally {
                starLineSettingsLoading = false
            }
        }
    }

    fun saveStarLineRemoteStartSettings(deviceId: String, settings: StarLineRemoteStartSettings) {
        if (deviceId.isBlank() || starLineSettingsSaving || starLineSettingsLoading) return
        if (!remoteVehicleOperationGuard.compareAndSet(false, true)) {
            starLineSettingsError = "Сейчас выполняется команда автомобиля через StarLine или TENET. Повтори сохранение после её завершения."
            return
        }
        scope.launch {
            starLineSettingsSaving = true
            starLineSettingsError = null
            try {
                starLineApi.saveRemoteStartSettings(deviceId, settings)
                starLineDeviceSettings = starLineApi.loadDeviceSettings(deviceId)
                starLineSettingsDeviceId = deviceId
                starLineSettingsError = "Настройки автозапуска сохранены и проверены повторным чтением."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLineSettingsError = failure.message ?: "StarLine не подтвердил изменение настроек автозапуска."
            } finally {
                starLineSettingsSaving = false
                remoteVehicleOperationGuard.set(false)
            }
        }
    }

    fun saveStarLineSensorSettings(deviceId: String, settings: StarLineSensorSettings) {
        if (deviceId.isBlank() || starLineSettingsSaving || starLineSettingsLoading) return
        scope.launch {
            starLineSettingsSaving = true
            starLineSettingsError = null
            try {
                starLineApi.saveSensorSettings(deviceId, settings)
                starLineDeviceSettings = starLineApi.loadDeviceSettings(deviceId)
                starLineSettingsDeviceId = deviceId
                starLineSettingsError = "Чувствительность датчиков сохранена и проверена повторным чтением."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLineSettingsError = failure.message ?: "StarLine не подтвердил изменение чувствительности датчиков."
            } finally {
                starLineSettingsSaving = false
            }
        }
    }

    fun saveStarLineComfortOptions(deviceId: String, options: List<StarLineSmartComfortOption>) {
        if (deviceId.isBlank() || starLineSettingsSaving || starLineSettingsLoading) return
        val currentEnabledClimateIds = activeStarLineClimateOptions.mapTo(mutableSetOf()) { it.id }
        val attemptsToEnableDuplicateClimate = tenetClimateOwnsClimate && options.any { option ->
            option.isClimateActuatorSetting() && option.enabled && option.id !in currentEnabledClimateIds
        }
        if (attemptsToEnableDuplicateClimate) {
            starLineSettingsError = "Климат в объединённом режиме уже закреплён за TENET IOV. Нельзя повторно включить ту же автоматическую функцию в StarLine."
            return
        }
        if (!remoteVehicleOperationGuard.compareAndSet(false, true)) {
            starLineSettingsError = "Другая команда автомобиля сейчас выполняется через StarLine или TENET. Повтори сохранение после её завершения."
            return
        }
        scope.launch {
            starLineSettingsSaving = true
            starLineSettingsError = null
            try {
                starLineComfortDetails = starLineApi.saveSmartComfortOptions(deviceId, options)
                starLineComfortOptions = starLineComfortDetails.mapNotNull { it.name }.distinct()
                starLineComfortError = null
                starLineComfortSavedMessage = "Настройки Smart Comfort сохранены в StarLine и подтверждены повторным чтением API. Это подтверждает конфигурацию, но не фактический нагрев сидений, руля или стёкол."
                starLineSettingsError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLineComfortSavedMessage = null
                starLineSettingsError = failure.message ?: "StarLine не подтвердил изменение умного комфорта."
            } finally {
                starLineSettingsSaving = false
                remoteVehicleOperationGuard.set(false)
            }
        }
    }

    fun saveStarLineSimSlots(deviceId: String, slots: List<StarLineSimSlot>, phoneNumber: String?) {
        if (deviceId.isBlank() || vehicleProfileSaving) return
        scope.launch {
            vehicleProfileSaving = true
            vehicleProfileSaveMessage = null
            try {
                val current = starLineApi.loadVehicleInfo(deviceId)
                val normalizedPhone = phoneNumber?.trim().orEmpty()
                val requestedPhone = normalizedPhone.takeIf { it.isNotBlank() } ?: current.phoneNumber
                val saved = starLineApi.saveVehicleInfo(deviceId, current.copy(simSlots = slots, phoneNumber = requestedPhone))
                val requested = slots.associate { it.slot to it.phoneNumber.orEmpty().trim() }
                val received = saved.simSlots.associate { it.slot to it.phoneNumber.orEmpty().trim() }
                require(requested.all { (slot, number) -> received[slot] == number }) {
                    "StarLine принял изменение, но номера SIM не совпали при повторном чтении. Проверь их в официальном приложении."
                }
                require(requestedPhone == null || saved.phoneNumber?.trim() == requestedPhone.trim()) {
                    "Основной номер tel не совпал при повторном чтении. Проверь значение в официальном приложении."
                }
                starLineDeviceSettings = starLineApi.loadDeviceSettings(deviceId)
                starLineSettingsDeviceId = deviceId
                vehicleProfileSaveMessage = "Основной номер и номера SIM сохранены и проверены повторным чтением."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                vehicleProfileSaveMessage = failure.message ?: "Не удалось сохранить номера SIM-карт."
            } finally {
                vehicleProfileSaving = false
            }
        }
    }

    fun refreshStarLinePushConfig(deviceId: String) {
        if (deviceId.isBlank() || starLinePushLoading || starLinePushSaving) return
        scope.launch {
            starLinePushLoading = true
            starLinePushError = null
            try {
                starLinePushConfig = starLineApi.loadPushConfig(deviceId)
                starLinePushDeviceId = deviceId
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLinePushConfig = null
                starLinePushError = failure.message ?: "Не удалось получить серверные push-настройки StarLine."
            } finally {
                starLinePushLoading = false
            }
        }
    }

    fun saveStarLinePushConfig(deviceId: String, config: StarLinePushConfig) {
        if (deviceId.isBlank() || starLinePushSaving || starLinePushLoading) return
        scope.launch {
            starLinePushSaving = true
            starLinePushError = null
            try {
                val confirmed = starLineApi.savePushConfig(deviceId, config)
                starLinePushConfig = confirmed
                starLinePushDeviceId = deviceId
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLinePushError = failure.message ?: "StarLine не подтвердил сохранение push-настроек."
            } finally {
                starLinePushSaving = false
            }
        }
    }

    var lastBackPressedAtMs by rememberSaveable { mutableStateOf(0L) }
    val hostActivity = LocalContext.current as? ComponentActivity
    BackHandler(enabled = true) {
        val now = android.os.SystemClock.elapsedRealtime()
        when {
            profileToolRoute != null -> {
                if (profileToolParentRoute != null) {
                    profileToolRoute = profileToolParentRoute
                    profileToolParentRoute = null
                } else {
                    profileToolRoute = null
                    profileToolParentRoute = null
                }
                lastBackPressedAtMs = 0L
            }
            selectedTab != RootTab.CAR -> {
                selectedTab = RootTab.CAR
                lastBackPressedAtMs = 0L
            }
            now - lastBackPressedAtMs <= 2_000L -> hostActivity?.finish()
            else -> {
                lastBackPressedAtMs = now
                Toast.makeText(appContext, "Нажмите «Назад» ещё раз, чтобы выйти", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(profileToolRoute, selectedTab) {
        if (profileToolRoute == ProfileToolRoute.SMART_COMFORT && selectedTab == RootTab.PROFILE) {
            selectedTab = RootTab.CONTROL
        }
    }

    LaunchedEffect(starLineDevice?.id) {
        starLineDevice?.id?.let(::refreshStarLineVehicleInfo)
    }

    LaunchedEffect(profileToolRoute, starLineDevice?.id) {
        val id = starLineDevice?.id
        if (profileToolRoute == ProfileToolRoute.NOTIFICATIONS && !id.isNullOrBlank() && starLinePushDeviceId != id) {
            refreshStarLinePushConfig(id)
        }
    }

    LaunchedEffect(profileToolRoute, starLineDevice?.id, lifecycleOwner) {
        val id = starLineDevice?.id ?: return@LaunchedEffect
        if (profileToolRoute != ProfileToolRoute.SMART_COMFORT && profileToolRoute != ProfileToolRoute.DEVICE_SETTINGS) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val fetchedAt = starLineDeviceSettings?.fetchedAtEpochSeconds ?: 0L
                val isFreshForThisDevice = starLineSettingsDeviceId == id &&
                    fetchedAt > 0L && System.currentTimeMillis() / 1000L - fetchedAt < 600L
                if (!isFreshForThisDevice && !starLineSettingsLoading && !starLineSettingsSaving) {
                    refreshStarLineDeviceProfile(id)
                }

                delay(600_000L)
            }
        }
    }

    LaunchedEffect(selectedTab, starLineDevice?.id, starLineSettingsDeviceId) {
        val id = starLineDevice?.id ?: return@LaunchedEffect
        if (selectedTab == RootTab.SECURITY && starLineSettingsDeviceId != id &&
            !starLineSettingsLoading && !starLineSettingsSaving) {
            refreshStarLineDeviceProfile(id)
        }
    }

    fun refreshStarLineObd(deviceId: String) {
        if (deviceId.isBlank() || starLineObdLoading) return
        scope.launch {
            starLineObdLoading = true
            starLineObdError = null
            try {
                starLineObdReport = starLineApi.loadObdReport(deviceId, forceRefresh = true)
                starLineObdDeviceId = deviceId
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                starLineObdError = failure.message ?: "Не удалось загрузить OBD-данные StarLine."
            } finally {
                starLineObdLoading = false
            }
        }
    }

    fun refreshStarLineTrack(deviceId: String, date: LocalDate) {
        if (deviceId.isBlank() || starLineTrackLoading) return
        val zone = ZoneId.systemDefault()
        val begin = date.atStartOfDay(zone).toEpochSecond()
        val end = date.plusDays(1).atStartOfDay(zone).toEpochSecond() - 1L
        scope.launch {
            starLineTrackLoading = true
            starLineTrackError = null
            try {

                val loadedTrack = withTimeoutOrNull(23_000L) {
                    withContext(Dispatchers.IO) {
                        starLineApi.loadTrack(deviceId, begin, end)
                    }
                } ?: throw java.io.InterruptedIOException("Истекло общее время ожидания GPS-трека.")
                starLineTrack = loadedTrack
                starLineTrackDeviceId = deviceId
                if (loadedTrack.points.isEmpty()) {
                    starLineTrackError = "StarLine вернул ответ без распознанных GPS-точек за этот день."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: java.io.InterruptedIOException) {
                starLineTrackError = "StarLine не ответил за отведённое время. Проверь связь и повтори загрузку позже."
            } catch (failure: Exception) {
                starLineTrackError = failure.message ?: "Не удалось загрузить маршрут StarLine."
            } finally {
                starLineTrackLoading = false
            }
        }
    }

    suspend fun refreshTenetStateAfterStarLineConfirmation() {
        if (integrationMode != VehicleIntegrationMode.TENET_AND_STARLINE || !tenetConnector.isReady) return
        try {
            val freshTenetState = withContext(Dispatchers.IO) {
                tenetConnector.refreshIovState()
            }
            updateTenetIovSnapshot(freshTenetState)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }

    fun executeStarLineTimedStart(minutes: Int) {
        if (tenetRecentlyConfirmsStarLineTarget(StarLineCommand.START_ENGINE)) {
            securityCommandMessage = "TENET IOV уже подтвердил работающий двигатель. Повторный запуск через StarLine не отправлен."
            return
        }
        if (securityCommandBusy) return
        val device = starLineDevice ?: return
        if (!remoteVehicleOperationGuard.compareAndSet(false, true)) {
            securityCommandMessage = "Уже выполняется другая команда автомобиля через StarLine или TENET. Дождись её результата."
            return
        }
        securityCommandBusy = true
        securityCommandMessage = "Отправляем запрос запуска на $minutes минут и ожидаем подтверждение StarLine…"
        scope.launch {
            try {
                val startedAtEpochSeconds = Instant.now().epochSecond
                val result = starLineApi.startEngineForMinutes(device.id, minutes)
                result.observedState?.let { updated ->
                    val __stateDiffEvents = StarLineHistoryDiff.between(starLineState, updated, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                    starLineState = updated
                    processLocalVehicleFeatures(updated)
                    starLineApi.observeRemoteStartOwnershipFromState(device.id, updated)
                    if (updated.engineRunning == true || updated.remoteStartActive == true) engineStartUiConfirmed = true
                }
                if (result.confirmed) {
                    engineStartUiConfirmed = true
                    engineRuntimeEndsAtEpochSeconds = startedAtEpochSeconds + minutes * 60L
                    for (attempt in 0 until 12) {
                        delay(1_500)
                        val snapshot = runCatching { starLineApi.loadState(device.id, forceFresh = true) }.getOrNull() ?: continue
                        if (starLineDevice?.id == device.id) {
                            val __stateDiffEvents = StarLineHistoryDiff.between(starLineState, snapshot, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                            starLineState = snapshot
                            processLocalVehicleFeatures(snapshot)
                            starLineApi.observeRemoteStartOwnershipFromState(device.id, snapshot)
                            when {
                                snapshot.engineRunning == true || snapshot.remoteStartActive == true -> {
                                    engineStartUiConfirmed = true
                                    if (engineRuntimeEndsAtEpochSeconds == null) {
                                        engineRuntimeEndsAtEpochSeconds = startedAtEpochSeconds + minutes * 60L
                                    }
                                }
                                snapshot.engineRunning == false && snapshot.remoteStartActive != true -> {
                                    engineStartUiConfirmed = false
                                    engineRuntimeEndsAtEpochSeconds = null
                                }
                            }
                            starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
                        }
                        if (snapshot.engineRunning == true || snapshot.remoteStartActive == true) break
                    }
                }
                securityCommandMessage = if (result.confirmed) null else result.message
                if (result.accepted) {
                    historyEvents = historyStore.append(listOf(VehicleHistoryEvent(
                        id = "starline-timed-start-$minutes-${System.currentTimeMillis()}",
                        occurredAtEpochSeconds = Instant.now().epochSecond,
                        source = if (result.confirmed) "CarSmartLock · StarLine" else "CarSmartLock",
                        title = if (result.confirmed) "Двигатель запущен на $minutes мин." else "Запрос запуска на $minutes мин. отправлен",
                        detail = if (result.confirmed) "Состояние двигателя подтверждено повторным чтением StarLine." else "StarLine принял запрос; физическое выполнение пока не подтверждено. Повторно не отправлять."
                    )))
                }
                if (result.confirmed) {
                    refreshTenetStateAfterStarLineConfirmation()
                }

            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val message = failure.message ?: "Ошибка при отправке запроса запуска StarLine."
                securityCommandMessage = message
            } finally {
                securityCommandBusy = false
                remoteVehicleOperationGuard.set(false)
            }
        }
    }

    fun executeStarLineCommand(command: StarLineCommand) {
        if (tenetRecentlyConfirmsStarLineTarget(command)) {
            securityCommandMessage = "TENET IOV уже подтвердил целевое состояние автомобиля. Повторная команда StarLine не отправлена."
            return
        }
        if (command == StarLineCommand.WEBASTO_ENABLE && tenetClimateOwnsClimate) {
            securityCommandMessage = "Для этого автомобиля климат в объединённом режиме передан TENET IOV. Запуск Webasto через StarLine отключён, чтобы не было двух источников управления; выключение уже активного Webasto остаётся доступным."
            return
        }
        val isQuickTelemetryRequest = command in setOf(
            StarLineCommand.UPDATE_POSITION,
            StarLineCommand.GET_SIM_BALANCE,
            StarLineCommand.GET_SIM_BALANCE_2
        )
        if (isQuickTelemetryRequest) {
            if (quickTelemetryCommandBusy || securityCommandBusy) return
        } else if (securityCommandBusy) return
        val device = starLineDevice ?: return
        if (!isQuickTelemetryRequest && !remoteVehicleOperationGuard.compareAndSet(false, true)) {
            securityCommandMessage = "Уже выполняется другая команда автомобиля через StarLine или TENET. Дождись её результата."
            return
        }
        if (command == StarLineCommand.UPDATE_POSITION) {
            val requestedAt = Instant.now().epochSecond
            lastAutomaticGpsRequestAtEpochSeconds = requestedAt
            autoGpsCooldownVaultKey?.let { key -> runCatching { secretVault.put(key, requestedAt.toString()) } }
        }

        if (isQuickTelemetryRequest) quickTelemetryCommandBusy = true else securityCommandBusy = true
        securityCommandMessage = when {
            isQuickTelemetryRequest -> "Запрашиваем новые данные StarLine…"
            command == StarLineCommand.START_ENGINE -> "Проверяем доступность команды и актуальное состояние StarLine…"
            command == StarLineCommand.STOP_ENGINE -> "Проверяем состояние двигателя и условия безопасной остановки…"
            command == StarLineCommand.ARM -> "Проверяем состояние автомобиля перед постановкой на охрану…"
            command == StarLineCommand.DISARM -> "Проверяем состояние охраны перед снятием…"
            else -> "Отправляем текущую команду StarLine и ожидаем подтверждение…"
        }
        scope.launch {
            try {
                val result = starLineApi.sendCommand(device.id, command)
                val updated = result.observedState
                if (updated != null) {
                    val __stateDiffEvents = StarLineHistoryDiff.between(starLineState, updated, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                    starLineState = updated
                    processLocalVehicleFeatures(updated)
                    starLineApi.observeRemoteStartOwnershipFromState(device.id, updated)
                    when {
                        updated.engineRunning == true || updated.remoteStartActive == true -> engineStartUiConfirmed = true
                        updated.engineRunning == false && updated.remoteStartActive != true -> {
                            engineStartUiConfirmed = false
                            engineRuntimeEndsAtEpochSeconds = null
                        }
                    }
                }
                if (command == StarLineCommand.STOP_ENGINE && result.confirmed) {
                    engineStartUiConfirmed = false
                    engineRuntimeEndsAtEpochSeconds = null
                } else if (command == StarLineCommand.START_ENGINE && result.confirmed) {
                    engineStartUiConfirmed = true
                    engineRuntimeEndsAtEpochSeconds = null
                }
                if (result.accepted && command in setOf(StarLineCommand.START_ENGINE, StarLineCommand.STOP_ENGINE)) {

                    for (attempt in 0 until 12) {
                        delay(1_500)
                        val snapshot = runCatching { starLineApi.loadState(device.id, forceFresh = true) }.getOrNull() ?: continue
                        if (starLineDevice?.id == device.id) {
                            val __stateDiffEvents = StarLineHistoryDiff.between(starLineState, snapshot, sourceLabel = "CarSmartLock · StarLine")
                        historyEvents = historyStore.append(__stateDiffEvents)
                        notifyFromStateHistoryEvents(__stateDiffEvents)
                            starLineState = snapshot
                            processLocalVehicleFeatures(snapshot)
                            starLineApi.observeRemoteStartOwnershipFromState(device.id, snapshot)
                            when {
                                snapshot.engineRunning == true || snapshot.remoteStartActive == true -> engineStartUiConfirmed = true
                                snapshot.engineRunning == false && snapshot.remoteStartActive != true -> {
                                    engineStartUiConfirmed = false
                                    engineRuntimeEndsAtEpochSeconds = null
                                }
                            }
                            starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
                        }
                        val transitionVisible = if (command == StarLineCommand.START_ENGINE) {
                            snapshot.engineRunning == true || snapshot.remoteStartActive == true
                        } else {
                            snapshot.engineRunning == false && snapshot.remoteStartActive != true
                        }
                        if (transitionVisible) break
                    }
                }
                securityCommandMessage = if (command in setOf(StarLineCommand.START_ENGINE, StarLineCommand.STOP_ENGINE) && result.confirmed) null else result.message
                if (result.accepted) {
                    historyEvents = historyStore.append(
                        listOf(VehicleHistoryEvent(
                            id = "starline-command-${command.name}-${System.currentTimeMillis()}",
                            occurredAtEpochSeconds = Instant.now().epochSecond,
                            source = if (result.confirmed) "CarSmartLock · StarLine" else "CarSmartLock",
                            title = when {
                                result.confirmed -> when (command) {
                                    StarLineCommand.ARM -> "Охрана включена"
                                    StarLineCommand.DISARM -> "Охрана выключена"
                                    StarLineCommand.ARM_QUIET -> "Охрана включена тихо"
                                    StarLineCommand.DISARM_QUIET -> "Охрана выключена тихо"
                                    StarLineCommand.START_ENGINE -> "Двигатель запущен"
                                    StarLineCommand.STOP_ENGINE -> "Дистанционный запуск остановлен"
                                    StarLineCommand.UPDATE_POSITION -> "Координаты обновлены"
                                    StarLineCommand.SERVICE_MODE_ENABLE -> "Сервисный режим включён"
                                    StarLineCommand.SERVICE_MODE_DISABLE -> "Сервисный режим выключен"
                                    StarLineCommand.HANDS_FREE_ENABLE -> "Свободные руки включены"
                                    StarLineCommand.HANDS_FREE_DISABLE -> "Свободные руки выключены"
                                    StarLineCommand.RESET_MOTOR_HOURS -> "Счётчик моточасов сброшен"
                                    StarLineCommand.WEBASTO_ENABLE -> "Предпусковой подогреватель включён"
                                    StarLineCommand.WEBASTO_DISABLE -> "Предпусковой подогреватель выключен"
                                    else -> "Команда подтверждена"
                                }
                                else -> when (command) {
                                    StarLineCommand.ARM -> "Запрос постановки отправлен"
                                    StarLineCommand.DISARM -> "Запрос снятия отправлен"
                                    StarLineCommand.ARM_QUIET -> "Запрос тихой постановки отправлен"
                                    StarLineCommand.DISARM_QUIET -> "Запрос тихого снятия отправлен"
                                    StarLineCommand.START_ENGINE -> "Запрос запуска двигателя отправлен"
                                    StarLineCommand.STOP_ENGINE -> "Запрос остановки двигателя отправлен"
                                    StarLineCommand.HORN_AND_LIGHTS -> "Запрос звукового сигнала отправлен"
                                    StarLineCommand.UPDATE_POSITION -> "Запрос координат отправлен"
                                    StarLineCommand.SERVICE_MODE_ENABLE -> "Запрос включения сервисного режима отправлен"
                                    StarLineCommand.SERVICE_MODE_DISABLE -> "Запрос выключения сервисного режима отправлен"
                                    StarLineCommand.HANDS_FREE_ENABLE -> "Запрос включения «Свободных рук» отправлен"
                                    StarLineCommand.HANDS_FREE_DISABLE -> "Запрос выключения «Свободных рук» отправлен"
                                    StarLineCommand.DISARM_TRUNK -> "Запрос снятия охраны багажника отправлен"
                                    StarLineCommand.PANIC -> "Тревожная команда отправлена"
                                    StarLineCommand.GET_SIM_BALANCE -> "Запрос баланса SIM1 отправлен"
                                    StarLineCommand.GET_SIM_BALANCE_2 -> "Запрос баланса SIM2 отправлен"
                                    StarLineCommand.CALL_DEVICE -> "Запрос звонка на устройство отправлен"
                                    StarLineCommand.RESET_MOTOR_HOURS -> "Запрос сброса моточасов отправлен"
                                    StarLineCommand.WEBASTO_ENABLE -> "Запрос включения Webasto отправлен"
                                    StarLineCommand.WEBASTO_DISABLE -> "Запрос выключения Webasto отправлен"
                                }
                            },
                            detail = if (result.confirmed) {
                                "Изменение подтверждено повторным чтением состояния StarLine."
                            } else {
                                "Запрос принят StarLine; физическое выполнение пока не подтверждено данными StarLine."
                            }
                        ))
                    )
                }
                if (result.confirmed) {
                    refreshTenetStateAfterStarLineConfirmation()
                }
                if (command !in setOf(StarLineCommand.START_ENGINE, StarLineCommand.STOP_ENGINE)) {
                    snackbarHostState.showSnackbar(toFriendlyCommandMessage(result.message ?: "Результат команды пока не подтверждён."))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val message = failure.message ?: "Ошибка при отправке команды StarLine."
                securityCommandMessage = message
                if (command !in setOf(StarLineCommand.START_ENGINE, StarLineCommand.STOP_ENGINE)) {
                    snackbarHostState.showSnackbar("Команда не подтверждена: ${toFriendlyCommandMessage(message)}")
                }
            } finally {
                if (isQuickTelemetryRequest) {
                    quickTelemetryCommandBusy = false
                } else {
                    securityCommandBusy = false
                    remoteVehicleOperationGuard.set(false)
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.systemBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                onNotifications = {
                    selectedTab = RootTab.PROFILE
                    profileToolParentRoute = null
                    profileToolRoute = ProfileToolRoute.NOTIFICATION_CENTER
                },
                onSettings = {
                    selectedTab = RootTab.PROFILE
                    profileToolParentRoute = null
                    profileToolRoute = ProfileToolRoute.APP_SETTINGS
                }
            )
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
            androidx.compose.animation.Crossfade(targetState = selectedTab, label = "nova_tab_transition") { activeTab ->
                when (activeTab) {
                RootTab.CAR -> if (integrationMode == VehicleIntegrationMode.TENET) {
                    TenetVehicleOverviewScreen(
                        accountAuthenticated = tenetAccountAuthenticated,
                        garageVehicleDescription = tenetGarageVehicle?.description,
                        tenetPaintId = tenetPaintId,
                        garageVerified = tenetGarageVerified,
                        sdkAdapterAvailable = tenetIovDiscovery?.available == true,
                        iovSessionReady = tenetConnector.isReady,
                        refreshing = tenetIovRefreshing,
                        snapshot = tenetIovSnapshot.takeIf { tenetConnector.isReady && tenetGarageVerified },
                        fuelDisplayInLitres = fuelDisplayInLitres,
                        fuelTankCapacityLitres = fuelTankCapacityLitres,
                        lastError = tenetIovError ?: tenetIovDiscovery?.diagnostic.takeIf { tenetIovDiscovery?.available == true },
                        onRefreshTelemetry = { refreshTenetIovAdapter() },
                        onFuelUnitToggle = { fuelDisplayInLitres = !fuelDisplayInLitres },
                        onOpenAccount = { tenetSetupVisible = true },
                        onOpenSettings = {
                            selectedTab = RootTab.PROFILE
                            profileToolRoute = ProfileToolRoute.APP_SETTINGS
                        }
                    )
                } else HomeScreen(
                    onConnections = { selectedTab = RootTab.PROFILE },
                    refreshing = (starLineRefreshing && integrationMode != VehicleIntegrationMode.TENET) || tenetIovRefreshing,
                    integrationMode = integrationMode,
                    starLineConnected = integrationMode != VehicleIntegrationMode.TENET && starLineDevice != null,
                    starLineState = starLineState.takeIf { integrationMode != VehicleIntegrationMode.TENET },
                    smartComfortOptions = starLineComfortDetails.takeIf {
                        integrationMode != VehicleIntegrationMode.TENET && starLineComfortDeviceId == starLineDevice?.id
                    }.orEmpty(),
                    engineRunningConfirmed = engineStartUiConfirmed && integrationMode != VehicleIntegrationMode.TENET,
                    engineRuntimeEndsAtEpochSeconds = engineRuntimeEndsAtEpochSeconds.takeIf { integrationMode != VehicleIntegrationMode.TENET },
                    lastRefreshAtEpochSeconds = starLineLastRefreshAtEpochSeconds.takeIf { integrationMode != VehicleIntegrationMode.TENET },
                    fuelDisplayInLitres = fuelDisplayInLitres,
                    fuelTankCapacityLitres = fuelTankCapacityLitres,
                    onFuelUnitToggle = { fuelDisplayInLitres = !fuelDisplayInLitres },
                    starLineError = starLineError.takeIf { integrationMode != VehicleIntegrationMode.TENET },
                    tenetSnapshot = tenetIovSnapshot.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE && tenetConnector.isReady && tenetGarageVerified },
                    tenetVehicleDescription = tenetGarageVehicle?.description.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE },
                    vehicleProfile = localVehicleProfile,
                    tenetPaintId = tenetPaintId
                )
                RootTab.CONTROL -> if (
                    integrationMode == VehicleIntegrationMode.TENET &&
                    profileToolRoute == ProfileToolRoute.TENET_SMART_COMFORT
                ) {
                    TenetIovClimateScreen(
                        connector = tenetConnector.takeIf { tenetGarageVerified },
                        snapshot = tenetIovSnapshot.takeIf { tenetConnector.isReady && tenetGarageVerified },
                        busy = tenetIovCommandBusy,
                        climatePreferencesScope = tenetClimatePreferencesScope,
                        feedback = tenetIovCommandFeedback,
                        onClimatePlan = ::executeTenetIovClimatePlan,
                        onBack = { profileToolRoute = null; profileToolParentRoute = null }
                    )
                } else if (integrationMode == VehicleIntegrationMode.TENET) {
                    TenetIovControlScreen(
                        connector = tenetConnector,
                        snapshot = tenetIovSnapshot.takeIf { tenetConnector.isReady && tenetGarageVerified },
                        busy = tenetIovCommandBusy,
                        feedback = tenetIovCommandFeedback,
                        onCommand = ::executeTenetIovCommand,
                        onClimateAction = ::executeTenetIovAction,
                        onAcknowledgeUnresolved = ::acknowledgeTenetIovCommandAfterManualReview,
                        iovDataConsentGranted = tenetIovDataConsentGranted,
                        climatePreferencesScope = tenetClimatePreferencesScope,
                        onGrantIovDataConsent = ::grantTenetIovConsent,
                        onRevokeIovDataConsent = ::revokeTenetIovConsent,
                        onOpenAccount = { tenetSetupVisible = true },
                        onOpenSettings = {
                            selectedTab = RootTab.PROFILE
                            profileToolRoute = ProfileToolRoute.APP_SETTINGS
                        },
                        onOpenClimate = { profileToolRoute = ProfileToolRoute.TENET_SMART_COMFORT }
                    )
                } else if (profileToolRoute == ProfileToolRoute.SMART_COMFORT) {
                    SmartComfortOverviewScreen(
                        state = starLineState,
                        comfortOptions = starLineComfortDetails.takeIf { starLineComfortDeviceId == starLineDevice?.id }.orEmpty(),
                        onBack = { profileToolRoute = null; profileToolParentRoute = null },
                        onSave = { options -> starLineDevice?.id?.let { saveStarLineComfortOptions(it, options) } },
                        loading = starLineSettingsLoading || starLineComfortLoading,
                        saving = starLineSettingsSaving,
                        readOnly = starLineDevice?.isShared == true,
                        webastoAvailable = starLineWebastoSupported,
                        webastoEnableAvailable = starLineWebastoEnableSupported,
                        webastoDisableAvailable = starLineWebastoDisableSupported,
                        onWebastoCommand = { command -> pendingSecurityCommand = command },
                        saveMessage = starLineComfortSavedMessage,
                        error = starLineComfortError ?: starLineSettingsError?.takeIf { it.contains("не удалось", ignoreCase = true) || it.contains("не подтвердил", ignoreCase = true) },
                        tenetConnector = tenetConnector.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE },
                        tenetSnapshot = tenetIovSnapshot.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE && tenetConnector.isReady && tenetGarageVerified },
                        tenetClimateBusy = tenetIovCommandBusy,
                        climatePreferencesScope = tenetClimatePreferencesScope,
                        tenetClimateOwnsClimate = tenetClimateOwnsClimate,
                        tenetClimateBlockedReason = tenetClimateBlockedReason,
                        onTenetClimatePlan = ::executeTenetIovClimatePlan
                    )
                } else StarLineControlScreen(
                    onConnect = { starLineSetupVisible = true },
                    device = starLineDevice,
                    state = starLineState,
                    engineRunningConfirmed = engineStartUiConfirmed,
                    appOwnedRemoteStart = starLineDevice?.id?.let {
                        starLineApi.wasRemoteStartStartedByCarSmartLock(it)
                    } == true,
                    controls = starLineControls,
                    controlsLoading = starLineControlsLoading,
                    controlsError = starLineControlsError,
                    smartComfortOptions = starLineComfortDetails.takeIf { starLineComfortDeviceId == starLineDevice?.id }.orEmpty(),
                    smartComfortLoading = starLineComfortLoading,
                    smartComfortError = starLineComfortError,
                    starLineError = starLineError,
                    lastRefreshAtEpochSeconds = starLineLastRefreshAtEpochSeconds,
                    commandBusy = securityCommandBusy,
                    quickTelemetryBusy = quickTelemetryCommandBusy,
                    refreshing = starLineRefreshing,
                    onOpenSmartComfort = {
                        profileToolParentRoute = null
                        profileToolRoute = ProfileToolRoute.SMART_COMFORT
                    },
                    onCommand = { pendingSecurityCommand = it },
                    onStartEngineForMinutes = { minutes -> executeStarLineTimedStart(minutes) },
                    tenetConnector = tenetConnector.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE },
                    tenetSnapshot = tenetIovSnapshot.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE && tenetConnector.isReady && tenetGarageVerified },
                    tenetCommandBusy = tenetIovCommandBusy,
                    tenetCommandFeedback = tenetIovCommandFeedback,
                    tenetClimateOwnsClimate = tenetClimateOwnsClimate,
                    onTenetCommand = ::executeTenetIovCommand,
                    onTenetClimateAction = ::executeTenetIovAction,
                    onTenetClimatePlan = ::executeTenetIovClimatePlan,
                    onTenetAcknowledgeUnresolved = ::acknowledgeTenetIovCommandAfterManualReview,
                    includeTenetClimateControls = false
                )
                RootTab.SECURITY -> if (integrationMode == VehicleIntegrationMode.TENET) {
                    TenetIovSecurityScreen(
                        connector = tenetConnector,
                        snapshot = tenetIovSnapshot.takeIf { tenetConnector.isReady && tenetGarageVerified },
                        busy = tenetIovCommandBusy,
                        feedback = tenetIovCommandFeedback,
                        onCommand = ::executeTenetIovCommand,
                        onOpenSettings = {
                            selectedTab = RootTab.PROFILE
                            profileToolRoute = ProfileToolRoute.APP_SETTINGS
                        }
                    )
                } else SecurityScreen(
                    onConnect = { starLineSetupVisible = true },
                    device = starLineDevice,
                    state = starLineState,
                    events = historyEvents,
                    lastRefreshAtEpochSeconds = starLineLastRefreshAtEpochSeconds,
                    deviceSettings = starLineDeviceSettings.takeIf { starLineSettingsDeviceId == starLineDevice?.id },
                    settingsLoading = starLineSettingsLoading,
                    starLineError = starLineError
                )
                RootTab.HISTORY -> if (integrationMode == VehicleIntegrationMode.TENET) {
                    TenetHistoryPendingScreen(
                        iovReady = tenetConnector.isReady && tenetGarageVerified,
                        events = historyEvents.filter { it.source.contains("TENET", ignoreCase = true) },
                        onOpenSettings = {
                            selectedTab = RootTab.PROFILE
                            profileToolRoute = ProfileToolRoute.APP_SETTINGS
                        }
                    )
                } else HistoryScreen(
                    events = historyEvents,
                    cloudLoading = historyCloudLoading,
                    cloudError = historyCloudError,
                    cloudLastLoadedAt = starLineLastRefreshAtEpochSeconds
                )
                RootTab.PROFILE -> if (
                    integrationMode == VehicleIntegrationMode.TENET && profileToolRoute in setOf(
                        ProfileToolRoute.VEHICLE_PROFILE,
                        ProfileToolRoute.DEVICE_SETTINGS,
                        ProfileToolRoute.SMART_COMFORT,
                        ProfileToolRoute.OBD,
                        ProfileToolRoute.TRACKS,
                        ProfileToolRoute.SIM,
                        ProfileToolRoute.REMINDERS,
                        ProfileToolRoute.GEOFENCES
                    )
                ) {
                    ProfileScreen(
                        integrationMode = integrationMode,
                        tenetAccountAuthenticated = tenetAccountAuthenticated,
                        tenetGarageVehicle = tenetGarageVehicle,
                        tenetGarageVerified = tenetGarageVerified,
                        tenetAccountStatusMessage = tenetAccountStatusMessage,
                        onOpenTenetAccount = { tenetSetupVisible = true },
                        onStarLine = { },
                        onRefreshSettings = { },
                        settingsLoading = false,
                        settingsError = null,
                        starLineSettings = null,
                        starLineDevice = null,
                        starLineState = null,
                        vehicleProfile = localVehicleProfile,
                        tenetPaintId = tenetPaintId,
                        onTenetPaintChange = changeTenetPaint,
                        onOpenTools = { route ->
                            if (route == ProfileToolRoute.APP_SETTINGS || route == ProfileToolRoute.REMINDERS || route == ProfileToolRoute.GEOFENCES || route == ProfileToolRoute.NOTIFICATIONS || route == ProfileToolRoute.PERMISSIONS || route == ProfileToolRoute.NOTIFICATION_CENTER) {
                                profileToolRoute = route
                            }
                        }
                    )
                } else when (profileToolRoute) {
                    ProfileToolRoute.APP_SETTINGS -> AppSettingsScreen(
                        deviceName = starLineDevice?.name,
                        connected = integrationMode != VehicleIntegrationMode.TENET && starLineDevice != null,
                        integrationMode = integrationMode,
                        onIntegrationModeChanged = ::changeIntegrationMode,
                        tenetAccountAuthenticated = tenetAccountAuthenticated,
                        tenetGarageVerified = tenetGarageVerified,
                        tenetAccountStatusMessage = tenetAccountStatusMessage,
                        onOpenTenetAccount = { tenetSetupVisible = true },
                        tenetIovDataConsentGranted = tenetIovDataConsentGranted,
                        onGrantTenetConsent = ::grantTenetIovConsent,
                        onRevokeTenetConsent = ::revokeTenetIovConsent,
                        biometricEnabled = biometricEnabled,
                        onManageAppLock = onManageAppLock,
                        onBiometricSettingChanged = onBiometricSettingChanged,
                        onBack = { profileToolRoute = null; profileToolParentRoute = null },
                        onOpen = { route ->
                            profileToolParentRoute = ProfileToolRoute.APP_SETTINGS
                            profileToolRoute = route
                        }
                    )
                    ProfileToolRoute.NOTIFICATION_CENTER -> if (integrationMode == VehicleIntegrationMode.TENET) {
                        TenetNotificationPendingScreen(onBack = { profileToolRoute = null; profileToolParentRoute = null })
                    } else NotificationCenterScreen(
                        events = historyEvents,
                        onBack = { profileToolRoute = null; profileToolParentRoute = null },
                        onOpenNotificationSettings = {
                            profileToolParentRoute = ProfileToolRoute.NOTIFICATION_CENTER
                            profileToolRoute = ProfileToolRoute.NOTIFICATIONS
                        },
                        onOpenHistory = {
                            profileToolRoute = null
                            selectedTab = RootTab.HISTORY
                        }
                    )
                    ProfileToolRoute.VEHICLE_PROFILE -> VehicleProfileEditorScreen(
                        profile = localVehicleProfile,
                        hasSelectedDevice = starLineDevice != null,
                        saving = vehicleProfileSaving,
                        readOnly = starLineDevice?.isShared == true,
                        saveMessage = vehicleProfileSaveMessage,
                        tenetPaintId = tenetPaintId,
                        onTenetPaintChange = changeTenetPaint,
                        onSave = { profile ->
                            val deviceId = starLineDevice?.id
                            if (!deviceId.isNullOrBlank() && !vehicleProfileSaving) {
                                scope.launch {
                                    vehicleProfileSaving = true
                                    vehicleProfileSaveMessage = null
                                    try {

                                        localVehicleProfile = localFeaturesStore.saveVehicleProfile(deviceId, profile)
                                        val current = starLineApi.loadVehicleInfo(deviceId)
                                        val saved = starLineApi.saveVehicleInfo(
                                            deviceId,
                                            current.copy(
                                                name = profile.vehicleName,
                                                registrationPlate = profile.registrationPlate,
                                                vin = profile.vin,
                                                category = profile.category
                                            )
                                        )
                                        val wantedVin = profile.vin.trim().uppercase()
                                        val wantedPlate = profile.registrationPlate.trim().uppercase()
                                        val expectedCategory = when (profile.category.lowercase()) {
                                            "легковой" -> "car"
                                            "грузовой" -> "truck"
                                            "автобус" -> "bus"
                                            else -> "unknown"
                                        }
                                        val wantedName = profile.vehicleName.trim()
                                        if (saved.name.orEmpty().trim() != wantedName || saved.registrationPlate.orEmpty().trim().uppercase() != wantedPlate || saved.category?.lowercase() != expectedCategory) {
                                            throw IllegalStateException("StarLine принял запрос, но имя, госномер или категория не совпали при повторном чтении. Остальные данные уже сохранены в CarSmartLock.")
                                        }
                                        // VIN StarLine часто оставляет прежним: его подтверждает само устройство по CAN. Это не ошибка.
                                        val vinAcceptedByStarLine = saved.vin.orEmpty().trim().uppercase() == wantedVin
                                        starLineDeviceSettings = starLineApi.loadDeviceSettings(deviceId)
                                        starLineSettingsDeviceId = deviceId
                                        vehicleProfileSaveMessage = if (vinAcceptedByStarLine || wantedVin.isBlank()) {
                                            "Сохранено: данные автомобиля обновлены в CarSmartLock и StarLine."
                                        } else {
                                            "Сохранено в приложении. StarLine оставил свой VIN без изменений (его подтверждает само устройство) — приложение использует VIN, указанный здесь."
                                        }
                                        profileToolRoute = null
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        vehicleProfileSaveMessage = "Данные сохранены локально в CarSmartLock. Профиль StarLine не обновлён: ${failure.message ?: "ошибка API"}"
                                    } finally {
                                        vehicleProfileSaving = false
                                    }
                                }
                            }
                        },
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null }
                    )
                    ProfileToolRoute.REMINDERS -> RemindersScreen(
                        reminders = localReminders,
                        currentMileageKm = starLineState?.mileageKm,
                        currentMotorHours = starLineState?.motorHours,
                        dueIds = localReminders.filter { !it.notified && localFeaturesStore.isReminderDue(it, starLineState?.mileageKm, starLineState?.motorHours) }.map { it.id }.toSet(),
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null },
                        onAdd = { reminder ->
                            localReminders = localFeaturesStore.saveReminder(reminder)
                            processLocalVehicleFeatures(starLineState)
                        },
                        onDelete = { id -> localReminders = localFeaturesStore.deleteReminder(id) },
                        onArchive = { id, archived -> localReminders = localFeaturesStore.archiveReminder(id, archived) }
                    )
                    ProfileToolRoute.GEOFENCES -> GeofencesScreen(
                        geofences = localGeofences,
                        currentLatitude = starLineState?.latitude,
                        currentLongitude = starLineState?.longitude,
                        currentPositionAt = starLineState?.positionUpdatedAtEpochSeconds,
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null },
                        onAdd = { zone -> localGeofences = localFeaturesStore.saveGeofence(zone) },
                        onDelete = { id -> localGeofences = localFeaturesStore.deleteGeofence(id) }
                    )
                    ProfileToolRoute.NOTIFICATIONS -> NotificationSettingsScreen(
                        starLineEnabled = integrationMode != VehicleIntegrationMode.TENET,
                        enabled = localNotificationSettings,
                        starLineConfig = starLinePushConfig.takeIf { starLinePushDeviceId == starLineDevice?.id },
                        starLineDeviceName = starLineDevice?.name,
                        starLineLoading = starLinePushLoading,
                        starLineSaving = starLinePushSaving,
                        starLineReadOnly = starLineDevice?.isShared == true,
                        starLineError = starLinePushError,
                        notificationPermissionGranted = notificationPermissionGranted,
                        onRequestNotificationPermission = ::requestNotificationAccess,
                        onRefreshStarLine = { starLineDevice?.id?.let(::refreshStarLinePushConfig) },
                        onSaveStarLine = { config -> starLineDevice?.id?.let { saveStarLinePushConfig(it, config) } },
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null },
                        onToggle = { category, checked ->
                            localFeaturesStore.setNotificationEnabled(category, checked)
                            localNotificationSettings = localNotificationSettings + (category to checked)
                            if (checked && !notificationPermissionGranted) requestNotificationAccess()
                            if (checked) processLocalVehicleFeatures(starLineState)
                        }
                    )
                    ProfileToolRoute.PERMISSIONS -> AppPermissionsScreen(
                        notificationPermissionGranted = notificationPermissionGranted,
                        onRequestNotificationPermission = ::requestNotificationAccess,
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null }
                    )
                    ProfileToolRoute.DEVICE_SETTINGS -> DeviceSettingsOverviewScreen(
                        deviceSettings = starLineDeviceSettings.takeIf { starLineSettingsDeviceId == starLineDevice?.id },
                        state = starLineState,
                        controlKeys = (starLineDevice?.supportedControlTypes.orEmpty() + starLineControls.map { it.key }).toSet(),
                        comfortOptions = starLineComfortOptions.takeIf { starLineSettingsDeviceId == starLineDevice?.id }.orEmpty(),
                        loading = starLineSettingsLoading,
                        saving = starLineSettingsSaving,
                        readOnly = starLineDevice?.isShared == true,
                        error = starLineSettingsError,
                        onSaveRemoteStart = { config -> starLineDevice?.id?.let { saveStarLineRemoteStartSettings(it, config) } },
                        onSaveSensors = { config -> starLineDevice?.id?.let { saveStarLineSensorSettings(it, config) } },
                        onOpenSim = { profileToolRoute = ProfileToolRoute.SIM },
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null }
                    )
                    ProfileToolRoute.SMART_COMFORT -> SmartComfortOverviewScreen(
                        state = starLineState,
                        comfortOptions = starLineComfortDetails.takeIf { starLineComfortDeviceId == starLineDevice?.id }.orEmpty(),
                        onBack = { profileToolRoute = null; profileToolParentRoute = null },
                        onSave = { options -> starLineDevice?.id?.let { saveStarLineComfortOptions(it, options) } },
                        loading = starLineSettingsLoading || starLineComfortLoading,
                        saving = starLineSettingsSaving,
                        readOnly = starLineDevice?.isShared == true,
                        webastoAvailable = starLineWebastoSupported,
                        webastoEnableAvailable = starLineWebastoEnableSupported,
                        webastoDisableAvailable = starLineWebastoDisableSupported,
                        onWebastoCommand = { command -> pendingSecurityCommand = command },
                        saveMessage = starLineComfortSavedMessage,
                        error = starLineComfortError ?: starLineSettingsError?.takeIf { it.contains("не удалось", ignoreCase = true) || it.contains("не подтвердил", ignoreCase = true) },
                        tenetConnector = tenetConnector.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE },
                        tenetSnapshot = tenetIovSnapshot.takeIf { integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE && tenetConnector.isReady && tenetGarageVerified },
                        tenetClimateBusy = tenetIovCommandBusy,
                        climatePreferencesScope = tenetClimatePreferencesScope,
                        tenetClimateOwnsClimate = tenetClimateOwnsClimate,
                        tenetClimateBlockedReason = tenetClimateBlockedReason,
                        onTenetClimatePlan = ::executeTenetIovClimatePlan
                    )
                    ProfileToolRoute.TENET_SMART_COMFORT -> TenetIovClimateScreen(
                        connector = tenetConnector.takeIf { tenetGarageVerified },
                        snapshot = tenetIovSnapshot.takeIf { tenetConnector.isReady && tenetGarageVerified },
                        busy = tenetIovCommandBusy,
                        climatePreferencesScope = tenetClimatePreferencesScope,
                        feedback = tenetIovCommandFeedback,
                        onClimatePlan = ::executeTenetIovClimatePlan,
                        onBack = { profileToolRoute = null; profileToolParentRoute = null }
                    )
                    ProfileToolRoute.OBD -> StarLineObdScreen(
                        report = starLineObdReport.takeIf { starLineObdDeviceId == starLineDevice?.id },
                        loading = starLineObdLoading,
                        error = starLineObdError,
                        onRefresh = { starLineDevice?.id?.let(::refreshStarLineObd) },
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null }
                    )
                    ProfileToolRoute.TRACKS -> StarLineTrackReplayScreen(
                        track = starLineTrack.takeIf { starLineTrackDeviceId == starLineDevice?.id },
                        loading = starLineTrackLoading,
                        error = starLineTrackError,
                        onLoadDay = { date -> starLineDevice?.id?.let { refreshStarLineTrack(it, date) } },
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null }
                    )
                    ProfileToolRoute.SIM -> SimManagementOverviewScreen(
                        deviceName = starLineDevice?.name,
                        phoneNumber = starLineDeviceSettings.takeIf { starLineSettingsDeviceId == starLineDevice?.id }?.vehicleInfo?.phoneNumber
                            ?: starLineDeviceSettings.takeIf { starLineSettingsDeviceId == starLineDevice?.id }?.simPhoneNumber,
                        simSlots = starLineDeviceSettings.takeIf { starLineSettingsDeviceId == starLineDevice?.id }?.vehicleInfo?.simSlots.orEmpty(),
                        balance = starLineState?.simBalance,
                        onRequestBalance = { slot -> pendingSecurityCommand = if (slot == 2) StarLineCommand.GET_SIM_BALANCE_2 else StarLineCommand.GET_SIM_BALANCE },
                        loading = securityCommandBusy,
                        simSaving = vehicleProfileSaving,
                        readOnly = starLineDevice?.isShared == true,
                        simSaveMessage = vehicleProfileSaveMessage,
                        onSaveSimSlots = { slots, phone -> starLineDevice?.id?.let { saveStarLineSimSlots(it, slots, phone) } },
                        onBack = { profileToolRoute = profileToolParentRoute; profileToolParentRoute = null }
                    )
                    null -> ProfileScreen(
                        integrationMode = integrationMode,
                        tenetAccountAuthenticated = tenetAccountAuthenticated,
                        tenetGarageVehicle = tenetGarageVehicle,
                        tenetGarageVerified = tenetGarageVerified,
                        tenetAccountStatusMessage = tenetAccountStatusMessage,
                        onOpenTenetAccount = { tenetSetupVisible = true },
                        onStarLine = { if (integrationMode != VehicleIntegrationMode.TENET) starLineSetupVisible = true },
                        onRefreshSettings = { starLineDevice?.id?.let(::refreshStarLineDeviceProfile) },
                        settingsLoading = starLineSettingsLoading,
                        settingsError = starLineSettingsError,
                        starLineSettings = starLineDeviceSettings.takeIf { starLineSettingsDeviceId == starLineDevice?.id },
                        starLineDevice = starLineDevice,
                        starLineState = starLineState,
                        vehicleProfile = localVehicleProfile,
                        tenetPaintId = tenetPaintId,
                        onTenetPaintChange = changeTenetPaint,
                        onOpenTools = { route -> profileToolParentRoute = null; profileToolRoute = route }
                    )
                }
                }
            }
        }
    }

    if (showStarLineOnboarding) {
        AlertDialog(
            onDismissRequest = {
                showStarLineOnboarding = false
                appContext.getSharedPreferences("carsmartlock.onboarding", android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("starline_choice_done", true).apply()
            },
            title = { Text("Подключить StarLine?") },
            text = { Text("Это необязательно. Можно войти в StarLine ID сейчас или пропустить этот шаг и подключить аккаунт позже в разделе «Профиль». Если у тебя уже была сохранённая сессия, CarSmartLock попробует восстановить её автоматически.") },
            confirmButton = {
                Button(onClick = {
                    showStarLineOnboarding = false
                    appContext.getSharedPreferences("carsmartlock.onboarding", android.content.Context.MODE_PRIVATE)
                        .edit().putBoolean("starline_choice_done", true).apply()
                    starLineSetupVisible = true
                }) { Text("Подключить StarLine") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showStarLineOnboarding = false
                    appContext.getSharedPreferences("carsmartlock.onboarding", android.content.Context.MODE_PRIVATE)
                        .edit().putBoolean("starline_choice_done", true).apply()
                }) { Text("Позже") }
            }
        )
    }

    if (starLineSetupVisible) {
        StarLineSetupDialog(
            api = starLineApi,
            onDismiss = { starLineSetupVisible = false },
            onConnected = { device, state ->
                val previous = starLineState.takeIf { starLineDevice?.id == device.id }
                val transitions = StarLineHistoryDiff.between(previous, state, sourceLabel = "CarSmartLock · StarLine")
                val events = if (starLineDevice?.id != device.id) {
                    transitions + VehicleHistoryEvent(
                        id = "starline-connected-${System.currentTimeMillis()}",
                        occurredAtEpochSeconds = Instant.now().epochSecond,
                        source = "CarSmartLock",
                        title = "StarLine подключён",
                        detail = device.name
                    )
                } else transitions
                historyEvents = historyStore.append(events)
                starLineDevice = device
                starLineState = state
                processLocalVehicleFeatures(state)
                starLineApi.observeRemoteStartOwnershipFromState(device.id, state)
                engineStartUiConfirmed = state.engineRunning == true || state.remoteStartActive == true
                starLineError = null
                starLineLastRefreshAtEpochSeconds = Instant.now().epochSecond
                starLineRefreshMessage = "Подключение StarLine готово."
                refreshStarLineControlLibrary(device.id)
            },
            onDisconnected = {
                starLineDeviceSettings = null
                starLineSettingsDeviceId = null
                starLineComfortOptions = emptyList()
                starLineComfortDetails = emptyList()
                starLineComfortDeviceId = null
                starLineComfortError = null
                starLineComfortLoading = false
                starLineObdReport = null
                starLineObdDeviceId = null
                starLineObdError = null
                starLineTrack = null
                starLineTrackDeviceId = null
                starLineTrackError = null
                starLineSettingsError = null
                historyEvents = historyStore.append(
                    listOf(VehicleHistoryEvent(
                        id = "starline-disconnected-${System.currentTimeMillis()}",
                        occurredAtEpochSeconds = Instant.now().epochSecond,
                        source = "CarSmartLock",
                        title = "StarLine отключён",
                        detail = "Локальная интеграция отключена в настройках CarSmartLock"
                    ))
                )
                starLineDevice = null
                starLineState = null
                starLineControls = emptyList()
                starLineControlsDeviceId = null
                starLineControlsError = null
                starLineError = null
                starLineRefreshMessage = null
                starLineLastRefreshAtEpochSeconds = null
            }
        )
    }

    if (tenetSetupVisible) {
        TenetAccountSetupDialog(
            accountAuthenticated = tenetAccountAuthenticated,
            accountUserId = tenetAccountUserId,
            initialVin = tenetSavedVin,
            isBusy = tenetAccountBusy,
            statusMessage = tenetAccountStatusMessage,
            onOAuthLogin = ::startTenetOAuthLogin,
            onRetryGarage = ::retryTenetGarageCheck,
            onLogout = ::disconnectTenetAccount,
            onDismiss = { if (!tenetAccountBusy) tenetSetupVisible = false }
        )
    }

    tenetOAuthAuthUri?.let { authUri ->
        TenetOAuthWebViewDialog(
            authUri = authUri,
            onRedirect = ::completeTenetOAuthLogin,
            onDismiss = ::cancelTenetOAuthLogin
        )
    }

    pendingSecurityCommand?.let { requested ->
        val title = when (requested) {
            StarLineCommand.ARM -> "Поставить автомобиль на охрану?"
            StarLineCommand.DISARM -> "Снять автомобиль с охраны?"
            StarLineCommand.ARM_QUIET -> "Поставить на охрану тихо?"
            StarLineCommand.DISARM_QUIET -> "Снять с охраны тихо?"
            StarLineCommand.START_ENGINE -> "Запустить двигатель дистанционно?"
            StarLineCommand.STOP_ENGINE -> "Остановить дистанционный запуск?"
            StarLineCommand.HORN_AND_LIGHTS -> "Подать звуковой сигнал?"
            StarLineCommand.UPDATE_POSITION -> "Запросить координаты автомобиля?"
            StarLineCommand.SERVICE_MODE_ENABLE -> "Включить сервисный режим?"
            StarLineCommand.SERVICE_MODE_DISABLE -> "Выключить сервисный режим?"
            StarLineCommand.HANDS_FREE_ENABLE -> "Включить режим «Свободные руки»?"
            StarLineCommand.HANDS_FREE_DISABLE -> "Выключить режим «Свободные руки»?"
            StarLineCommand.DISARM_TRUNK -> "Снять багажник с охраны?"
            StarLineCommand.PANIC -> "Включить тревожный сигнал на 15 секунд?"
            StarLineCommand.GET_SIM_BALANCE -> "Запросить баланс SIM1?"
            StarLineCommand.GET_SIM_BALANCE_2 -> "Запросить баланс SIM2?"
            StarLineCommand.CALL_DEVICE -> "Позвонить на устройство StarLine?"
            StarLineCommand.RESET_MOTOR_HOURS -> "Сбросить счётчик моточасов?"
            StarLineCommand.WEBASTO_ENABLE -> "Включить предпусковой подогреватель?"
            StarLineCommand.WEBASTO_DISABLE -> "Выключить предпусковой подогреватель?"
        }
        val description = when (requested) {
            StarLineCommand.ARM -> "Автомобиль будет поставлен на охрану."
            StarLineCommand.DISARM -> "Охрана автомобиля будет выключена."
            StarLineCommand.ARM_QUIET -> "Автомобиль будет поставлен на охрану без звукового подтверждения."
            StarLineCommand.DISARM_QUIET -> "Автомобиль будет снят с охраны без звукового подтверждения."
            StarLineCommand.START_ENGINE -> "CarSmartLock отправит команду удалённого запуска двигателя через StarLine. Запускай двигатель только на открытом воздухе или в хорошо проветриваемом месте — не в закрытом гараже."
            StarLineCommand.STOP_ENGINE -> "CarSmartLock отправит команду остановки только активного дистанционного запуска. Команда блокируется, если автомобиль движется."
            StarLineCommand.HORN_AND_LIGHTS -> "StarLine подаст звуковой сигнал. Фактическое звучание не подтверждается телеметрией."
            StarLineCommand.UPDATE_POSITION -> "Попросить StarLine обновить координаты. Новая точка появится после ответа GPS-модуля."
            StarLineCommand.SERVICE_MODE_ENABLE -> "Включить сервисный режим охранного комплекса."
            StarLineCommand.SERVICE_MODE_DISABLE -> "Выключить сервисный режим охранного комплекса."
            StarLineCommand.HANDS_FREE_ENABLE -> "Включить режим автоматического управления охраной по близости метки."
            StarLineCommand.HANDS_FREE_DISABLE -> "Выключить режим «Свободные руки»."
            StarLineCommand.DISARM_TRUNK -> "Снять багажник с охраны. Остальная охрана автомобиля остаётся включённой, если так настроен комплекс."
            StarLineCommand.PANIC -> "Включить тревожную команду StarLine на 15 секунд. Используй только при необходимости: сирена может привлечь внимание окружающих."
            StarLineCommand.GET_SIM_BALANCE -> "Запросить баланс SIM1 охранного комплекса."
            StarLineCommand.GET_SIM_BALANCE_2 -> "Запросить баланс SIM2 охранного комплекса. Действие доступно только если устройство действительно поддерживает второй слот."
            StarLineCommand.CALL_DEVICE -> "StarLine инициирует звонок на устройство. Возможна тарификация мобильной сетью; убедись, что номер и тариф известны."
            StarLineCommand.RESET_MOTOR_HOURS -> "Счётчик моточасов будет сброшен. Это действие нельзя отменить. CarSmartLock проверит, что автомобиль стоит, двигатель выключен и текущее значение счётчика получено."
            StarLineCommand.WEBASTO_ENABLE -> "Включить штатную команду Webasto через StarLine. Убедись, что автомобиль припаркован в безопасном и проветриваемом месте и подогреватель исправен."
            StarLineCommand.WEBASTO_DISABLE -> "Выключить предпусковой подогреватель через StarLine."
        }
        AlertDialog(
            onDismissRequest = { if (!securityCommandBusy) pendingSecurityCommand = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(description)
                    Text(
                        "Перед отправкой CarSmartLock заново читает состояние StarLine. После запроса приложение ждёт подтверждения от автомобиля и не отправляет команду повторно автоматически.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (requested == StarLineCommand.ARM && (
                        starLineState?.let { StarLinePositionFreshness.currentMovement(it, Instant.now().epochSecond) } == true ||
                            starLineState?.anyDoorOpen == true || starLineState?.hoodOpen == true || starLineState?.trunkOpen == true
                    )) {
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
                        executeStarLineCommand(requested)
                    },
                    enabled = !securityCommandBusy
                ) { Text("Отправить команду") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSecurityCommand = null }, enabled = !securityCommandBusy) { Text("Отмена") }
            }
        )
    }

}

@Composable
private fun AppTopBar(onNotifications: () -> Unit, onSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(com.carsmartlock.R.drawable.carsmartlock_brand_mark),
            contentDescription = "CarSmartLock · TENET × StarLine",
            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text("CarSmartLock", fontWeight = FontWeight.Black, fontSize = 15.sp, letterSpacing = 1.8.sp)
            Text("CONNECTED MOBILITY", fontSize = 8.sp, letterSpacing = 1.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onNotifications) {
            Icon(Icons.Outlined.NotificationsNone, contentDescription = "Уведомления и события", tint = MaterialTheme.colorScheme.onSurface)
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Outlined.Settings, contentDescription = "Настройки", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun TenetIovPendingScreen(
    accountAuthenticated: Boolean,
    accountUserId: Long?,
    garageVehicle: TenetGarageCar?,
    garageVehicleCount: Int?,
    garageVerified: Boolean,
    accountStatusMessage: String?,
    onOpenAccount: () -> Unit,
    onRetryGarage: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SettingsScreenHeader("TENET IOV", "Штатная телематика автомобиля", onOpenSettings) }
        item {
            SettingsCard(spacing = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIconBadge(Icons.Outlined.DirectionsCar, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Штатный канал TENET", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        SettingsStatusPill("IOV SDK не подключён", cs.tertiary)
                    }
                }
                Text(
                    "Вход в аккаунт TENET и проверка автомобиля в гараже — отдельный этап. Они не создают телематическую IOV-сессию и не дают доступ к удалённым командам.",
                    color = cs.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp
                )
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.55f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIconBadge(if (accountAuthenticated) Icons.Outlined.CheckCircle else Icons.Outlined.Person, tint = if (accountAuthenticated) cs.primary else cs.tertiary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (accountAuthenticated) "Аккаунт TENET авторизован" else "Аккаунт TENET не подключён", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        if (accountAuthenticated) Text(accountUserId?.let { "ID аккаунта: $it" } ?: "Сессия аккаунта сохранена", color = cs.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
                if (accountAuthenticated) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsIconBadge(if (garageVerified && garageVehicle != null) Icons.Outlined.CheckCircle else Icons.Outlined.Info, tint = if (garageVerified && garageVehicle != null) cs.primary else cs.tertiary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(when {
                                garageVehicle != null -> "Автомобиль найден в гараже"
                                garageVerified -> "VIN не найден в гараже"
                                else -> "Гараж ещё не проверен"
                            }, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            garageVehicle?.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = cs.onSurfaceVariant, fontSize = 11.sp) }
                            garageVehicleCount?.let { Text("Автомобилей в гараже: $it", color = cs.onSurfaceVariant, fontSize = 11.sp) }
                        }
                    }
                }
                accountStatusMessage?.let { Text(it, color = cs.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp) }
                Button(onClick = onOpenAccount, modifier = Modifier.fillMaxWidth()) {
                    Text(if (accountAuthenticated) "Управление аккаунтом TENET" else "Подключить аккаунт TENET")
                }
                if (accountAuthenticated) {
                    OutlinedButton(onClick = onRetryGarage, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Проверить гараж повторно")
                    }
                }
            }
        }
        item {
            SettingsCard(spacing = 8.dp) {
                Text("Что пока недоступно", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("Пробег, топливо, запас хода, давление в шинах, двигатель, охрана и климат появятся после подключения разрешённого IOV SDK и получения свежего VehicleState.", color = cs.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
                Text("Команды запуска, замков, багажника и подогревов сейчас не отправляются. Кнопки не показываются до подтверждения реальной поддержки.", color = cs.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
        item {
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("Настройки режимов подключения")
            }
        }
    }
}

@Composable
private fun TenetHistoryPendingScreen(
    iovReady: Boolean,
    events: List<VehicleHistoryEvent>,
    onOpenSettings: () -> Unit
) {
    if (iovReady) {
        HistoryScreen(
            events = events,
            cloudLoading = false,
            cloudError = null,
            cloudLastLoadedAt = null,
            subtitle = "Подтверждённые события TENET и команды CarSmartLock",
            emptyDescription = "После активации IOV здесь появятся подтверждённые команды и изменения состояния, полученные через TENET. Серверная история поездок будет доступна только если её предоставит официальный IOV SDK."
        )
    } else {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { SettingsScreenHeader("История TENET", "События и поездки штатной телематики", onOpenSettings) }
            item {
                SettingsCard(spacing = 10.dp) {
                    SettingsIconBadge(Icons.Outlined.History, size = 48.dp)
                    Text("История появится после активации IOV", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "Пока IOV-сессия не активна, события TENET недоступны. После подключения в этой ленте будут отображаться только события, полученные или подтверждённые через TENET.",
                        color = cs.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp
                    )
                    OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Подключение TENET")
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    onConnections: () -> Unit,
    refreshing: Boolean,
    integrationMode: VehicleIntegrationMode,
    starLineConnected: Boolean,
    starLineState: StarLineState?,
    smartComfortOptions: List<StarLineSmartComfortOption>,
    engineRunningConfirmed: Boolean,
    engineRuntimeEndsAtEpochSeconds: Long?,
    lastRefreshAtEpochSeconds: Long?,
    fuelDisplayInLitres: Boolean,
    fuelTankCapacityLitres: Int?,
    onFuelUnitToggle: () -> Unit,
    starLineError: String?,
    tenetSnapshot: VehicleSnapshot?,
    tenetVehicleDescription: String? = null,
    vehicleProfile: LocalVehicleProfile? = null,
    tenetPaintId: String = ""
) {
    val context = LocalContext.current
    val smartComfortHeatingConfigured = remember(smartComfortOptions) {
        smartComfortOptions.any { option ->
            option.enabled && option.id in setOf(
                "eng_seat_heater",
                "eng_steering_wheel_heater",
                "eng_window_mirror_heater"
            )
        }
    }

    val smartComfortAutoScenarioConfigured = remember(smartComfortOptions) {
        smartComfortOptions.any { it.id == "eng_climate_cfg_auto" && it.enabled }
    }
    val starLineObservedAt = starLineState?.stateUpdatedAtEpochSeconds?.let(Instant::ofEpochSecond)
    val displayedMileage = preferNewestTelemetryValue(tenetSnapshot?.mileageKm, starLineState?.mileageKm, starLineObservedAt)
    val displayedRange = preferNewestTelemetryValue(tenetSnapshot?.rangeKm, starLineState?.rangeKm, starLineObservedAt)
    val displayedFuelPercent = preferNewestTelemetryValue(tenetSnapshot?.fuelPercent, starLineState?.fuelPercent, starLineObservedAt)
    val displayedFuelLitres = preferNewestTelemetryValue(tenetSnapshot?.fuelLitres, starLineState?.fuelLitres, starLineObservedAt)
    val displayedCabinTemperature = preferNewestTelemetryValue(tenetSnapshot?.cabinTemperatureCelsius, starLineState?.cabinTemperatureCelsius, starLineObservedAt)
    val displayedLatitude = preferNewestTelemetryValue(tenetSnapshot?.latitude, starLineState?.latitude, starLineObservedAt)
    val displayedLongitude = preferNewestTelemetryValue(tenetSnapshot?.longitude, starLineState?.longitude, starLineObservedAt)
    val tenetDriverSetpoint = tenetSnapshot?.driverSetTemperatureCelsius?.value
    val tenetPassengerSetpoint = tenetSnapshot?.passengerSetTemperatureCelsius?.value
    val tenetLatitudeObservation = tenetSnapshot?.latitude
    val tenetPositionIsNewer = tenetLatitudeObservation?.observedAt?.let { observedAt ->
        starLineObservedAt == null || observedAt >= starLineObservedAt
    } == true
    val displayedTenetAt = tenetSnapshot?.updatedAt?.epochSecond
    val displayedRefreshAt = lastRefreshAtEpochSeconds ?: displayedTenetAt
    val updatedAtLabel = displayedRefreshAt?.let(::formatUiTimestamp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val apiRemainingSeconds = starLineState?.remoteStartTimerRaw?.takeIf { it in 1..3_600 }?.toLong()
        val apiTimerBase = starLineState?.stateUpdatedAtEpochSeconds ?: lastRefreshAtEpochSeconds
        val apiRuntimeDeadline = if (apiRemainingSeconds != null && apiTimerBase != null) apiTimerBase + apiRemainingSeconds else null
        val displayedRuntimeDeadline = engineRuntimeEndsAtEpochSeconds ?: apiRuntimeDeadline
        val remoteStartSessionActive = starLineState?.remoteStartActive == true ||
            (starLineState?.remoteStartTimerRaw?.let { it > 0 } == true) ||
            (engineRunningConfirmed && engineRuntimeEndsAtEpochSeconds != null)
        val smartComfortStateKnown = starLineState?.smartComfortActive != null
        val smartComfortInferredFromConfiguration = !smartComfortStateKnown &&
            remoteStartSessionActive && smartComfortAutoScenarioConfigured && smartComfortHeatingConfigured
        val heaterActive = starLineState?.webastoActive == true ||
            (starLineState?.webastoTimerRaw?.let { it > 0 } == true) ||
            starLineState?.smartComfortActive == true ||
            smartComfortInferredFromConfiguration ||
            smartComfortHeatingConfigured
        item {
            VehicleHeroCard(
                onConnections = onConnections,
                integrationMode = integrationMode,
                starLineConnected = starLineConnected,
                state = starLineState,
                engineRunningConfirmed = engineRunningConfirmed,
                engineRuntimeEndsAtEpochSeconds = displayedRuntimeDeadline,
                heaterActive = heaterActive,
                tenetSnapshot = tenetSnapshot,
                tenetVehicleDescription = tenetVehicleDescription,
                vehicleProfile = vehicleProfile,
                tenetPaintId = tenetPaintId
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SectionHeader("СОСТОЯНИЕ АВТОМОБИЛЯ")
                    updatedAtLabel?.let {
                        Text("Последнее обновление: $it", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                    when {
                        refreshing -> Text("Обновляем телеметрию…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        !starLineConnected && tenetSnapshot != null -> Text(
                            "Обновлено из штатной телематики TENET IOV",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                        !starLineConnected -> Text(
                            when (integrationMode) {
                                VehicleIntegrationMode.TENET -> "Ожидается активация штатной IOV-сессии TENET"
                                VehicleIntegrationMode.STARLINE -> "Автоматическое обновление начнётся после подключения StarLine"
                                VehicleIntegrationMode.TENET_AND_STARLINE -> if (starLineConnected) "Показаны данные StarLine; штатный IOV-канал ещё не подключён" else "Подключи StarLine или проверь подключение TENET IOV"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                        starLineState == null && tenetSnapshot != null -> Text("Используем штатную телематику TENET IOV; StarLine пока не вернул состояние", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        starLineState == null -> Text("Ожидаем первый ответ от StarLine", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        !starLineError.isNullOrBlank() -> Text("Не удалось обновить · повторим автоматически", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                    if (starLineState?.isCachedResponse == true) {
                        Text("Показано последнее сохранённое состояние", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                }
                if (refreshing) {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Пробег", displayedMileage?.let { "%.0f".format(it) } ?: "—", "км", Icons.Outlined.Speed, Modifier.weight(1f))
                MetricCard("Запас хода", displayedRange?.let { "%.0f".format(it) } ?: "—", "км", Icons.Outlined.Route, Modifier.weight(1f))
            }
        }
        item {
            val percent = displayedFuelPercent
            val apiLitres = displayedFuelLitres
            val estimatedLitres = percent?.let { pct -> fuelTankCapacityLitres?.let { capacity -> pct.coerceIn(0.0, 100.0) * capacity / 100.0 } }
            val litresValue = apiLitres ?: estimatedLitres
            val fuelValue = if (fuelDisplayInLitres) {
                litresValue?.let { (if (apiLitres == null) "≈" else "") + "%.1f".format(it) } ?: "—"
            } else {
                (percent ?: if (apiLitres != null && fuelTankCapacityLitres != null) apiLitres * 100.0 / fuelTankCapacityLitres else null)
                    ?.let { "%.0f".format(it) } ?: "—"
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    "Топливо",
                    fuelValue,
                    if (fuelDisplayInLitres) "л." else "%",
                    Icons.Outlined.LocalGasStation,
                    Modifier.weight(1f),
                    onClick = onFuelUnitToggle
                )
                MetricCard(
                    "Аккумулятор",
                    starLineState?.batteryVoltage?.let { "%.2f".format(it) }
                        ?: tenetSnapshot?.batteryPercent?.value?.let { "%.0f".format(it) } ?: "—",
                    if (starLineState?.batteryVoltage != null) "В" else if (tenetSnapshot?.batteryPercent != null) "%" else "",
                    Icons.Outlined.BatteryChargingFull,
                    Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Двигатель", starLineState?.engineTemperatureCelsius?.let { "%.1f".format(it) } ?: "—", "°C", Icons.Outlined.Thermostat, Modifier.weight(1f))
                MetricCard("Салон", displayedCabinTemperature?.let { "%.1f".format(it) } ?: "—", "°C", Icons.Outlined.Air, Modifier.weight(1f))
            }
        }
        if (!tenetSnapshot?.tires.isNullOrEmpty()) {
            item {
                SectionHeader("ДАВЛЕНИЕ И ТЕМПЕРАТУРА ШИН", "Данные получены из штатной телематики TENET IOV")
            }
            item { TenetTireGrid(tenetSnapshot) }
        }
        if (tenetDriverSetpoint != null || tenetPassengerSetpoint != null) {
            item {
                SettingsCard(spacing = 8.dp) {
                    SectionHeader("КЛИМАТ TENET", "Уставки IOV, не фактическая температура воздуха")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard("Водитель", tenetDriverSetpoint?.let { "%.1f".format(it) } ?: "—", "°C", Icons.Outlined.Thermostat, Modifier.weight(1f))
                        MetricCard("Пассажир", tenetPassengerSetpoint?.let { "%.1f".format(it) } ?: "—", "°C", Icons.Outlined.Thermostat, Modifier.weight(1f))
                    }
                }
            }
        }
        if (displayedLatitude != null && displayedLongitude != null &&
            displayedLatitude in -90.0..90.0 && displayedLongitude in -180.0..180.0
        ) {
            val tenetLocationAt = tenetSnapshot?.latitude?.observedAt?.epochSecond
            val starLineLocationAt = starLineState?.positionUpdatedAtEpochSeconds
            val selectedLocationAt = if (tenetPositionIsNewer) tenetLocationAt else starLineLocationAt
            val selectedLocationFresh = if (tenetPositionIsNewer) {
                selectedLocationAt?.let { Instant.now().epochSecond - it <= 5 * 60L } == true
            } else {
                starLineState?.let { StarLinePositionFreshness.isFresh(it, Instant.now().epochSecond) } == true
            }
            val selectedMovement = if (tenetPositionIsNewer) tenetSnapshot?.speedKph?.value?.let { it > 2.0 }
                else starLineState?.let { StarLinePositionFreshness.currentMovement(it, Instant.now().epochSecond) }
            item {
                LocationCard(
                    latitude = displayedLatitude,
                    longitude = displayedLongitude,
                    moving = selectedMovement,
                    positionFresh = selectedLocationFresh,
                    updatedAt = selectedLocationAt,
                    onOpenMap = {
                        val lat = displayedLatitude
                        val lon = displayedLongitude
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(CarSmartLock)")))
                        }.onFailure {
                            Toast.makeText(context, "Не найдено приложение для открытия карты", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
        if (starLineState != null && (starLineState.gpsSatellites != null || starLineState.gsmSignalLevel != null || starLineState.simBalance != null)) {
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
        val tenetAlarmObservation = tenetSnapshot?.alarmTriggered
        val tenetAlarmIsNewer = tenetAlarmObservation?.observedAt?.let { observedAt ->
            starLineObservedAt == null || observedAt >= starLineObservedAt
        } == true
        val selectedAlarmActive = if (tenetAlarmIsNewer) {
            tenetAlarmObservation?.value == true
        } else {
            starLineState?.alarmTriggered == true
        }
        if (selectedAlarmActive) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (tenetAlarmIsNewer) "TENET IOV сообщает о тревоге. Проверь автомобиль."
                            else "StarLine сообщает о тревоге. Проверь автомобиль.",
                            color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.SemiBold, fontSize = 12.sp
                        )
                    }
                }
            }
        }
        if (!starLineError.isNullOrBlank()) {
            item {
                Text(
                    "Не удалось обновить состояние автомобиля. Проверь подключение StarLine.",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 11.sp
                )
            }
        }
    }
}

private fun vehicleSecurityIndicatorColor(state: StarLineState?): Color = when {
    state?.alarmTriggered == true -> Color(0xFFFF6975)
    state?.isArmed == true -> Color(0xFF72E6C2)
    state?.isArmed == false -> Color(0xFFFF6975)
    else -> Color(0xFFFFC56B)
}

private fun alarmCauseLabel(state: StarLineState?): String? {
    val flags = state?.alarmFlags ?: return null
    return when {
        flags.hijack == true -> "АНТИОГРАБЛЕНИЕ"
        flags.shockHigh == true -> "СИЛЬНЫЙ УДАР"
        flags.shockLow == true -> "УДАР"
        flags.tilt == true -> "НАКЛОН"
        flags.door == true -> "ДВЕРЬ"
        flags.hood == true -> "КАПОТ"
        flags.trunk == true -> "БАГАЖНИК"
        flags.moving == true -> "ДВИЖЕНИЕ"
        flags.ignition == true -> "ЗАЖИГАНИЕ"
        flags.additionalHigh == true || flags.additionalLow == true -> "ДОПОЛНИТЕЛЬНЫЙ ДАТЧИК"
        flags.hbrakeFlag == true || flags.pbrakeFlag == true -> "ТОРМОЗ"
        else -> null
    }
}

/** Fits a single, complete vehicle-title line into the available left column width. */
@Composable
private fun AutoFitVehicleTitleLine(
    text: String,
    preferredFontSize: androidx.compose.ui.unit.TextUnit,
    minFontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val textMeasurer = rememberTextMeasurer()
        val availableWidth = constraints.maxWidth
        val fittedFontSize = remember(text, preferredFontSize, minFontSize, availableWidth, textMeasurer) {
            if (availableWidth == Constraints.Infinity) {
                preferredFontSize
            } else {
                (preferredFontSize.value.toInt() downTo minFontSize.value.toInt())
                    .firstOrNull { candidate ->
                        val layout = textMeasurer.measure(
                            text = text,
                            style = TextStyle(
                                fontSize = candidate.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp
                            ),
                            maxLines = 1,
                            softWrap = false,
                            constraints = Constraints(maxWidth = availableWidth)
                        )
                        !layout.didOverflowWidth
                    }
                    ?.sp ?: minFontSize
            }
        }

        Text(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            fontSize = fittedFontSize,
            lineHeight = (fittedFontSize.value + 1f).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun VehicleHeroCard(
    onConnections: () -> Unit,
    integrationMode: VehicleIntegrationMode,
    starLineConnected: Boolean,
    state: StarLineState?,
    engineRunningConfirmed: Boolean,
    engineRuntimeEndsAtEpochSeconds: Long?,
    heaterActive: Boolean,
    tenetSnapshot: VehicleSnapshot?,
    tenetVehicleDescription: String? = null,
    vehicleProfile: LocalVehicleProfile? = null,
    tenetPaintId: String = ""
) {
    val vehicleIdentity = remember(integrationMode, tenetVehicleDescription, vehicleProfile) {
        resolveVehicleVisualIdentity(integrationMode, tenetVehicleDescription, vehicleProfile)
    }
    val tenetVehicleModelCode = vehicleIdentity.tenetModelCode
    val tenetVehicleDisplayName = vehicleIdentity.title
    val vehicleTitleLines = remember(tenetVehicleDisplayName) {
        vehicleHeroTitleLines(tenetVehicleDisplayName)
    }
    val starLineTime = state?.stateUpdatedAtEpochSeconds?.let(Instant::ofEpochSecond)
    val tenetUpdatedAt = tenetSnapshot?.updatedAt
    val tenetVisualIsNewer = tenetUpdatedAt != null &&
        (starLineTime == null || tenetUpdatedAt >= starLineTime)
    val tenetDoors = tenetSnapshot?.doors?.value
    val visualDriverDoorOpen = if (tenetVisualIsNewer) tenetDoors?.frontLeftOpen ?: state?.driverDoorOpen else state?.driverDoorOpen ?: tenetDoors?.frontLeftOpen
    val visualPassengerDoorOpen = if (tenetVisualIsNewer) tenetDoors?.frontRightOpen ?: state?.frontPassengerDoorOpen else state?.frontPassengerDoorOpen ?: tenetDoors?.frontRightOpen
    val visualRearLeftDoorOpen = if (tenetVisualIsNewer) tenetDoors?.rearLeftOpen ?: state?.rearLeftDoorOpen else state?.rearLeftDoorOpen ?: tenetDoors?.rearLeftOpen
    val visualRearRightDoorOpen = if (tenetVisualIsNewer) tenetDoors?.rearRightOpen ?: state?.rearRightDoorOpen else state?.rearRightDoorOpen ?: tenetDoors?.rearRightOpen
    val visualHoodOpen = if (tenetVisualIsNewer) tenetSnapshot?.hoodOpen?.value ?: tenetDoors?.hoodOpen ?: state?.hoodOpen else state?.hoodOpen ?: tenetSnapshot?.hoodOpen?.value ?: tenetDoors?.hoodOpen
    val visualTrunkOpen = if (tenetVisualIsNewer) tenetSnapshot?.trunkOpen?.value ?: tenetDoors?.trunkOpen ?: state?.trunkOpen else state?.trunkOpen ?: tenetSnapshot?.trunkOpen?.value ?: tenetDoors?.trunkOpen
    val visualArmed = if (tenetVisualIsNewer) tenetSnapshot?.securityArmed?.value ?: state?.isArmed else state?.isArmed ?: tenetSnapshot?.securityArmed?.value
    val visualAlarm = if (tenetVisualIsNewer) tenetSnapshot?.alarmTriggered?.value ?: state?.alarmTriggered else state?.alarmTriggered ?: tenetSnapshot?.alarmTriggered?.value
    val visualAnyDoorOpen = if (tenetVisualIsNewer) tenetSnapshot?.anyDoorOpen?.value ?: state?.anyDoorOpen else state?.anyDoorOpen ?: tenetSnapshot?.anyDoorOpen?.value
    val visualEngineRunning = if (tenetVisualIsNewer) tenetSnapshot?.engineRunning?.value ?: resolveEngineRunningState(state, engineRunningConfirmed) else resolveEngineRunningState(state, engineRunningConfirmed) ?: tenetSnapshot?.engineRunning?.value
    Box(
        modifier = Modifier.fillMaxWidth().animateContentSize().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1E3545), Color(0xFF14232F), Color(0xFF101923))))
            .padding(horizontal = 18.dp, vertical = 17.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(
                "МОЙ АВТОМОБИЛЬ",
                color = Color(0xFFB2C7D2),
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        vehicleTitleLines.forEach { titleLine ->
                            AutoFitVehicleTitleLine(
                                text = titleLine,
                                preferredFontSize = if (vehicleTitleLines.size > 1) 22.sp else 25.sp,
                                minFontSize = if (vehicleTitleLines.size > 1) 16.sp else 15.sp
                            )
                        }
                    }
                    Text(
                        vehicleIdentity.subtitle,
                        color = Color(0xFFB2C7D2),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 2
                    )
                }
                TenetT7Visualization(
                    driverDoorOpen = visualDriverDoorOpen,
                    passengerDoorOpen = visualPassengerDoorOpen,
                    rearLeftDoorOpen = visualRearLeftDoorOpen,
                    rearRightDoorOpen = visualRearRightDoorOpen,
                    hoodOpen = visualHoodOpen,
                    trunkOpen = visualTrunkOpen,
                    anyDoorOpen = visualAnyDoorOpen,
                    armed = visualArmed,
                    alarmTriggered = visualAlarm,
                    alarmCause = if (visualAlarm == true && !tenetVisualIsNewer) alarmCauseLabel(state) else null,
                    engineRunning = visualEngineRunning,
                    engineRuntimeEndsAtEpochSeconds = engineRuntimeEndsAtEpochSeconds,
                    heaterActive = heaterActive,
                    vehicleModelCode = tenetVehicleModelCode,
                    vehicleDisplayName = tenetVehicleDisplayName,
                    bodyType = vehicleIdentity.bodyType,
                    tenetPaintId = tenetPaintId,
                    modifier = Modifier.padding(start = 5.dp).size(176.dp, 132.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val securityIndicatorColor = when {
                    visualAlarm == true -> Color(0xFFFF6975)
                    visualArmed == true -> Color(0xFF72E6C2)
                    visualArmed == false -> Color(0xFFFF6975)
                    else -> Color(0xFFFFC56B)
                }
                Box(
                    Modifier.size(7.dp).clip(CircleShape).background(securityIndicatorColor)
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val securityLabel = when (visualArmed) {
                        true -> "ОХРАНА ВКЛЮЧЕНА"
                        false -> "ОХРАНА СНЯТА"
                        null -> if (state != null || tenetSnapshot != null) "ОХРАНА: НЕТ ДАННЫХ" else when (integrationMode) {
                            VehicleIntegrationMode.TENET -> "ОЖИДАЕТСЯ ТЕЛЕМАТИКА TENET IOV"
                            VehicleIntegrationMode.STARLINE -> "НЕТ СВЯЗИ СО STARLINE"
                            VehicleIntegrationMode.TENET_AND_STARLINE -> "НЕТ ДАННЫХ ТЕЛЕМАТИКИ"
                        }
                    }
                    Text(securityLabel, color = securityIndicatorColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    if (integrationMode != VehicleIntegrationMode.STARLINE && tenetSnapshot != null && tenetVisualIsNewer) {
                        Text("Состояние из TENET IOV", color = Color(0xFFB2C7D2), fontSize = 8.sp, maxLines = 1)
                    }
                    if (integrationMode == VehicleIntegrationMode.TENET && state == null && tenetSnapshot == null) {
                        Text("Штатный канал IOV ещё не подключён", color = Color(0xFFB2C7D2), fontSize = 8.sp, maxLines = 1)
                    }
                    if (visualAlarm == true) Text("ТРЕВОГА · ПРОВЕРЬ АВТОМОБИЛЬ", color = Color(0xFFFF9AA3), fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Spacer(Modifier.width(4.dp))
                OutlinedButton(
                    onClick = onConnections,
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, Color(0xFF74E7C3)),
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text("Подключения", color = Color(0xFFBDF5E4), fontSize = 11.sp)
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Outlined.ChevronRight, null, tint = Color(0xFFBDF5E4), modifier = Modifier.size(15.dp))
                }
            }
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
private fun MetricCard(
    title: String,
    value: String,
    unit: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(22.dp),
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
                Text("Сработавшие датчики", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer)
            }
            Text(
                flags.joinToString(" · "),
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun LocationCard(
    latitude: Double,
    longitude: Double,
    moving: Boolean?,
    positionFresh: Boolean,
    updatedAt: Long?,
    onOpenMap: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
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
                        null -> if (positionFresh) "Статус движения не передан" else "GPS устарел"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
            if (!positionFresh) {
                Text("Статус движения будет обновлён по новой GPS-точке.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            }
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

private fun resolveEngineRunningState(state: StarLineState?, localConfirmed: Boolean): Boolean? = when {
    state?.engineRunning == true || state?.remoteStartActive == true -> true
    state?.engineRunning == false && state.remoteStartActive != true -> false
    localConfirmed -> true
    else -> null
}

@Composable
private fun StarLineControlScreen(
    onConnect: () -> Unit,
    device: StarLineDevice?,
    state: StarLineState?,
    engineRunningConfirmed: Boolean,
    appOwnedRemoteStart: Boolean,
    controls: List<StarLineControl>,
    controlsLoading: Boolean,
    controlsError: String?,
    smartComfortOptions: List<StarLineSmartComfortOption>,
    smartComfortLoading: Boolean,
    smartComfortError: String?,
    starLineError: String?,
    lastRefreshAtEpochSeconds: Long?,
    commandBusy: Boolean,
    quickTelemetryBusy: Boolean,
    refreshing: Boolean,
    onOpenSmartComfort: () -> Unit,
    onCommand: (StarLineCommand) -> Unit,
    onStartEngineForMinutes: (Int) -> Unit,
    tenetConnector: TenetConnector? = null,
    tenetSnapshot: VehicleSnapshot? = null,
    tenetCommandBusy: Boolean = false,
    tenetCommandFeedback: String? = null,
    onTenetCommand: (VehicleCommand) -> Unit = {},
    onTenetClimateAction: (TenetIovAction) -> Unit = {},
    onTenetClimatePlan: (List<TenetIovAction>) -> Unit = {},
    onTenetAcknowledgeUnresolved: () -> Unit = {},
    includeTenetClimateControls: Boolean = true,
    tenetClimateOwnsClimate: Boolean = false
) {
    val anyVehicleCommandBusy = commandBusy || tenetCommandBusy
    val nowEpochSeconds = Instant.now().epochSecond
    val starLineStateObservedEpoch = listOfNotNull(
        state?.stateUpdatedAtEpochSeconds,
        state?.commonUpdatedAtEpochSeconds
    ).maxOrNull()?.takeIf { it in (nowEpochSeconds - 300)..(nowEpochSeconds + 30) }
    val starLineObservedAt = starLineStateObservedEpoch?.let(Instant::ofEpochSecond)
    val freshTenetEngine = tenetSnapshot?.engineRunning?.takeIf {
        !it.isStale && it.observedAt.epochSecond in (nowEpochSeconds - 300)..(nowEpochSeconds + 30)
    }
    val freshTenetSecurity = tenetSnapshot?.securityArmed?.takeIf {
        !it.isStale && it.observedAt.epochSecond in (nowEpochSeconds - 300)..(nowEpochSeconds + 30)
    }
    val armedStateForUi = preferNewestTelemetryValue(
        freshTenetSecurity,
        state?.isArmed?.takeIf { starLineObservedAt != null },
        starLineObservedAt
    ) ?: state?.isArmed
    val starLineEngineState = resolveEngineRunningState(state, engineRunningConfirmed)
    val engineRunningForUi = preferNewestTelemetryValue(
        freshTenetEngine,
        starLineEngineState,
        starLineObservedAt
    )
    val advertisedKeys = if (device?.isShared == true) emptySet() else buildSet {
        addAll(device?.supportedControlTypes.orEmpty())
        controls.forEach { add(it.key) }
    }
    fun has(alias: String) = alias in advertisedKeys
    val armAvailable = has("arm_start") || has("arm")
    val disarmAvailable = has("arm_stop") || has("arm")
    val quietArmAvailable = has("arm_start_quiet") || has("arm_quiet")
    val quietDisarmAvailable = has("arm_stop_quiet") || has("arm_quiet")

    val startAvailable = StarLineCommandProtocol.supportsEngineStart(advertisedKeys)
    val stopAvailable = StarLineCommandProtocol.supportsEngineStop(advertisedKeys)
    val movementNow = Instant.now().epochSecond
    val movementForSafety = state?.let { it.copy(isMoving = StarLinePositionFreshness.currentMovement(it, movementNow)) }

    val startBlockReason = movementForSafety?.let { StarLineCommandSafety.startBlockReason(it) }
    val stopBlockReason = movementForSafety?.let {
        StarLineCommandSafety.stopBlockReason(it, appOwnedRemoteStart = appOwnedRemoteStart)
    }
    val appOwnedStopCanUseTelemetryFallback = appOwnedRemoteStart && state?.let {
        it.engineRunning == null && it.remoteStartActive != true
    } == true
    val stopCanRefreshGpsBeforeAttempt =
        (state?.engineRunning == true || state?.remoteStartActive == true || appOwnedStopCanUseTelemetryFallback) &&
            state?.isOnline != false
    val canSendStarLineStart = !anyVehicleCommandBusy && !controlsLoading &&
        state != null && state.isOnline != false && engineRunningForUi == false && startBlockReason == null
    val canSendStarLineStop = !anyVehicleCommandBusy && !controlsLoading &&
        state != null && state.isOnline != false && engineRunningForUi == true &&
        (stopBlockReason == null || stopCanRefreshGpsBeforeAttempt)
    val starLineEquivalentTenetCommands = buildSet {
        if (startAvailable && canSendStarLineStart) add(VehicleCommand.START_ENGINE)
        if (stopAvailable && canSendStarLineStop) add(VehicleCommand.STOP_ENGINE)
        if (armAvailable) add(VehicleCommand.ARM_SECURITY)
        if (disarmAvailable) add(VehicleCommand.DISARM_SECURITY)
        if (has("poke")) add(VehicleCommand.HORN_AND_LIGHTS)
    }
    var showTimedStartDialog by rememberSaveable(device?.id) { mutableStateOf(false) }
    var selectedTimedStartMinutes by rememberSaveable(device?.id) { mutableStateOf(10) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader("УПРАВЛЕНИЕ", "Охрана, двигатель и функции автомобиля")
        }
        if (device?.isShared == true) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("ОБЩИЙ ДОСТУП · ТОЛЬКО ПРОСМОТР", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text("StarLine передал устройство как общее. CarSmartLock пока не распознаёт официальные права записи для этой роли, поэтому автомобильные команды и изменение настроек отключены.", fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        if (device.accessRoles.isNotEmpty()) Text("Роли: ${device.accessRoles.joinToString()}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
        if (!starLineError.isNullOrBlank()) {
            item {
                Text(starLineError, fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.error)
            }
        }
        if (device == null) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                        Text("Подключи StarLine", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("После подключения появятся только команды, которые объявлены именно твоим блоком.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
                        Button(onClick = onConnect, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                            Text("Подключить StarLine")
                        }
                    }
                }
            }
        } else {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text("ОХРАНА", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                                Text(
                                    when (armedStateForUi) {
                                        true -> "Автомобиль под охраной"
                                        false -> "Охрана выключена"
                                        null -> "Состояние охраны не получено"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                            Text(
                                when (state?.isOnline) { true -> "На связи"; false -> "Нет связи"; null -> "Данные получены" },
                                color = if (state?.isOnline == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        if (startAvailable || stopAvailable) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (startAvailable) {
                                    VehicleStateCommandButton(
                                        label = "Запустить",
                                        icon = Icons.Outlined.PowerSettingsNew,
                                        highlighted = shouldHighlightStartEngine(engineRunningForUi),
                                        enabled = canSendStarLineStart,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (has("ign_start_nn")) showTimedStartDialog = true
                                        else onCommand(StarLineCommand.START_ENGINE)
                                    }
                                }
                                if (stopAvailable) {
                                    VehicleStateCommandButton(
                                        label = "Остановить",
                                        icon = Icons.Outlined.PowerSettingsNew,
                                        highlighted = shouldHighlightStopEngine(engineRunningForUi),
                                        enabled = canSendStarLineStop,
                                        modifier = Modifier.weight(1f)
                                    ) { onCommand(StarLineCommand.STOP_ENGINE) }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VehicleStateCommandButton(
                                label = "Поставить",
                                icon = Icons.Outlined.Lock,
                                highlighted = shouldHighlightArmSecurity(armedStateForUi),
                                enabled = !anyVehicleCommandBusy && state != null && state.isOnline != false && armedStateForUi == false && armAvailable,
                                modifier = Modifier.weight(1f)
                            ) { onCommand(StarLineCommand.ARM) }
                            VehicleStateCommandButton(
                                label = "Снять",
                                icon = Icons.Outlined.LockOpen,
                                highlighted = shouldHighlightDisarmSecurity(armedStateForUi),
                                enabled = !anyVehicleCommandBusy && state != null && state.isOnline != false && armedStateForUi == true && disarmAvailable,
                                modifier = Modifier.weight(1f)
                            ) { onCommand(StarLineCommand.DISARM) }
                        }
                        if (quietArmAvailable || quietDisarmAvailable) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (quietArmAvailable) {
                                    VehicleStateCommandButton(
                                        label = "Поставить тихо",
                                        highlighted = shouldHighlightArmSecurity(armedStateForUi),
                                        enabled = !anyVehicleCommandBusy && state != null && state.isOnline != false &&
                                            armedStateForUi == false && StarLineCommandSafety.armQuietBlockReason(state) == null,
                                        modifier = Modifier.weight(1f),
                                        compact = true
                                    ) { onCommand(StarLineCommand.ARM_QUIET) }
                                }
                                if (quietDisarmAvailable) {
                                    VehicleStateCommandButton(
                                        label = "Снять тихо",
                                        highlighted = shouldHighlightDisarmSecurity(armedStateForUi),
                                        enabled = !anyVehicleCommandBusy && state != null && state.isOnline != false &&
                                            armedStateForUi == true && StarLineCommandSafety.disarmQuietBlockReason(state) == null,
                                        modifier = Modifier.weight(1f),
                                        compact = true
                                    ) { onCommand(StarLineCommand.DISARM_QUIET) }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (refreshing) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                            Text(
                                if (refreshing) "Автоматически обновляем состояние…"
                                else lastRefreshAtEpochSeconds?.let { "Последнее обновление: ${formatUiTimestamp(it)}" } ?: "Ожидаем первое обновление состояния",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (has("poke") || has("update_position") || has("getbalance") || has("panic") || has("disarm_trunk") || has("call") || has("motohours_reset")) {
                item {
                    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("БЫСТРЫЕ ДЕЙСТВИЯ", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                            if (has("poke") || has("update_position")) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (has("poke")) ActionCommandButton("Сигнал", !anyVehicleCommandBusy && state != null && state.isOnline != false, Modifier.weight(1f)) { onCommand(StarLineCommand.HORN_AND_LIGHTS) }
                                    if (has("update_position")) ActionCommandButton("Обновить GPS", !anyVehicleCommandBusy && !quickTelemetryBusy && state != null && state.isOnline != false, Modifier.weight(1f)) { onCommand(StarLineCommand.UPDATE_POSITION) }
                                }
                            }
                            if (has("getbalance") || has("disarm_trunk")) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (has("getbalance")) ActionCommandButton("Баланс SIM", !anyVehicleCommandBusy && !quickTelemetryBusy && state != null && state.isOnline != false, Modifier.weight(1f)) { onCommand(StarLineCommand.GET_SIM_BALANCE) }
                                    if (has("disarm_trunk")) ActionCommandButton("Снять охрану багажника", !anyVehicleCommandBusy && armedStateForUi == true, Modifier.weight(1f)) { onCommand(StarLineCommand.DISARM_TRUNK) }
                                }
                            }
                            if (has("call")) {
                                OutlinedButton(
                                    onClick = { onCommand(StarLineCommand.CALL_DEVICE) },
                                    enabled = !anyVehicleCommandBusy && state != null,
                                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                                ) { Text("Позвонить на устройство", fontSize = 11.sp) }
                                if (!anyVehicleCommandBusy && state == null) {
                                    Text("Звонок станет доступен после первого успешного чтения StarLine.", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (has("motohours_reset")) {
                                OutlinedButton(
                                    onClick = { onCommand(StarLineCommand.RESET_MOTOR_HOURS) },
                                    enabled = !anyVehicleCommandBusy && engineRunningForUi == false && state != null && state.isOnline != false && state.engineRunning == false && state.remoteStartActive != true && state.motorHours != null,
                                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                                ) { Text("Сбросить счётчик моточасов (${state?.motorHours?.let { "${it.toInt()} ч" } ?: "— ч"})", fontSize = 11.sp) }
                                if (!anyVehicleCommandBusy && (state?.engineRunning != false || state?.remoteStartActive == true || state?.motorHours == null)) {
                                    Text("Сброс доступен при выключенном двигателе и полученном значении моточасов.", fontSize = 9.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (has("panic")) {
                                OutlinedButton(
                                    onClick = { onCommand(StarLineCommand.PANIC) },
                                    enabled = !anyVehicleCommandBusy && state != null && state.isOnline != false,
                                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                                ) { Text("Тревожный сигнал на 15 секунд", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Thermostat, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("УПРАВЛЕНИЕ КЛИМАТОМ", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                                Text(
                                    "Подогревы сидений, руля, стёкол и другие функции автомобиля (${smartComfortOptions.countedStarLineComfortOptionCount() + if (tenetConnector != null) TENET_CLIMATE_OPTION_COUNT else 0} шт.)",
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        when {
                            smartComfortLoading -> Text("Загружаем настройки комфорта StarLine…", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            !smartComfortError.isNullOrBlank() -> Text("Не удалось загрузить список функций: $smartComfortError", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.error)
                            smartComfortOptions.isEmpty() -> Text("StarLine пока не вернул список опций комфорта.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> Unit
                        }
                        OutlinedButton(
                            onClick = onOpenSmartComfort,
                            enabled = device?.isShared != true && !smartComfortLoading,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Thermostat, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Настроить подогревы и климат", fontSize = 11.sp)
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Outlined.ChevronRight, null, modifier = Modifier.size(16.dp))
                        }
                        val webastoEnableAvailable = has("webasto_on") || has("webasto")
                        val webastoDisableAvailable = has("webasto_off") || has("webasto")
                        if (webastoEnableAvailable || webastoDisableAvailable) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Предпусковой подогреватель", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(when (state?.webastoActive) { true -> "Включён"; false -> "Выключен"; null -> "Состояние не получено" }, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (state?.webastoActive == true && webastoDisableAvailable) {
                                    OutlinedButton(onClick = { onCommand(StarLineCommand.WEBASTO_DISABLE) }, enabled = !anyVehicleCommandBusy, shape = RoundedCornerShape(12.dp)) { Text("Выключить", fontSize = 10.sp) }
                                } else if (state?.webastoActive == true) {
                                    Text("Команда выключения не объявлена этим блоком.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else if (tenetClimateOwnsClimate) {
                                    Text(
                                        if (state?.webastoActive == false) "Климат передан TENET IOV; запуск через StarLine отключён." else "Нет подтверждения состояния; второй источник обогрева заблокирован.",
                                        fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else if (state?.webastoActive == false && webastoEnableAvailable) {
                                    Button(onClick = { onCommand(StarLineCommand.WEBASTO_ENABLE) }, enabled = !anyVehicleCommandBusy && state.isOnline != false, shape = RoundedCornerShape(12.dp)) { Text("Включить", fontSize = 10.sp) }
                                } else if (state?.webastoActive == false) {
                                    Text("Команда включения не объявлена этим блоком.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Text("Состояние не получено", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            if (has("valet") || has("hfree")) {
                item {
                    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("РЕЖИМЫ АВТОМОБИЛЯ", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                            if (has("valet")) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Сервисный режим", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text(if (state?.valetMode == true) "Включён" else if (state?.valetMode == false) "Выключен" else "Состояние не получено", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (state?.valetMode == true) {
                                        OutlinedButton(onClick = { onCommand(StarLineCommand.SERVICE_MODE_DISABLE) }, enabled = !anyVehicleCommandBusy, shape = RoundedCornerShape(12.dp)) { Text("Выключить", fontSize = 10.sp) }
                                    } else {
                                        Button(onClick = { onCommand(StarLineCommand.SERVICE_MODE_ENABLE) }, enabled = !anyVehicleCommandBusy, shape = RoundedCornerShape(12.dp)) { Text("Включить", fontSize = 10.sp) }
                                    }
                                }
                            }
                            if (has("hfree")) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Свободные руки", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text(if (state?.handsFreeMode == true) "Включены" else if (state?.handsFreeMode == false) "Выключены" else "Состояние не получено", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (state?.handsFreeMode == true) {
                                        OutlinedButton(onClick = { onCommand(StarLineCommand.HANDS_FREE_DISABLE) }, enabled = !anyVehicleCommandBusy, shape = RoundedCornerShape(12.dp)) { Text("Выключить", fontSize = 10.sp) }
                                    } else {
                                        Button(onClick = { onCommand(StarLineCommand.HANDS_FREE_ENABLE) }, enabled = !anyVehicleCommandBusy, shape = RoundedCornerShape(12.dp)) { Text("Включить", fontSize = 10.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (controlsLoading || anyVehicleCommandBusy || quickTelemetryBusy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                anyVehicleCommandBusy -> "Выполняем команду автомобиля и проверяем результат…"
                                quickTelemetryBusy -> "Обновляем GPS / баланс SIM. Управление двигателем остаётся доступным…"
                                else -> "Обновляем возможности StarLine…"
                            },
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (!controlsError.isNullOrBlank() && !controlsLoading) {
                item {
                    Text("Ошибка каталога: $controlsError. На экране сохранён предыдущий список; перед каждой отправкой CarSmartLock заново проверяет alias через API.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 15.sp)
                }
            }
        }
        if (tenetConnector != null) {
            item {
                TenetIovControlSection(
                    connector = tenetConnector,
                    snapshot = tenetSnapshot,
                    busy = anyVehicleCommandBusy,
                    feedback = tenetCommandFeedback,
                    onCommand = onTenetCommand,
                    onClimateAction = onTenetClimateAction,
                    onClimatePlan = onTenetClimatePlan,
                    onAcknowledgeUnresolved = onTenetAcknowledgeUnresolved,
                    hiddenBasicCommands = starLineEquivalentTenetCommands,
                    includeClimateControls = includeTenetClimateControls,
                    sharedStarLineState = state
                )
            }
        }
        }
    if (showTimedStartDialog) {
        AlertDialog(
            onDismissRequest = { if (!anyVehicleCommandBusy) showTimedStartDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Запуск двигателя на время") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Выбери продолжительность. Этот режим доступен только при наличии ign_start_nn в каталоге выбранного StarLine.", fontSize = 12.sp, lineHeight = 17.sp)
                    Text("$selectedTimedStartMinutes минут", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Для StarLine минимальная продолжительность дистанционного запуска по документации StarLine — 10 минут.", fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 15, 20).forEach { value ->
                            OutlinedButton(onClick = { selectedTimedStartMinutes = value }, enabled = !anyVehicleCommandBusy, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                                Text(if (selectedTimedStartMinutes == value) "✓ $value" else "$value", fontSize = 10.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30, 45, 60).forEach { value ->
                            OutlinedButton(onClick = { selectedTimedStartMinutes = value }, enabled = !anyVehicleCommandBusy, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(if (selectedTimedStartMinutes == value) "✓ $value" else "$value", fontSize = 10.sp)
                            }
                        }
                    }
                    Text("StarLine сохраняет собственные аппаратные блокировки запуска. Не запускай двигатель в закрытом гараже; автомобиль должен быть безопасно припаркован.", fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(onClick = {
                    showTimedStartDialog = false
                    onStartEngineForMinutes(selectedTimedStartMinutes)
                }, enabled = !anyVehicleCommandBusy && state != null && startBlockReason == null) { Text("Запустить на $selectedTimedStartMinutes мин.") }
            },
            dismissButton = {
                TextButton(onClick = { showTimedStartDialog = false }, enabled = !anyVehicleCommandBusy) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun VehicleStateCommandButton(
    label: String,
    highlighted: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(if (compact) 12.dp else 13.dp)
    val contentPadding = PaddingValues(
        horizontal = if (compact) 7.dp else 9.dp,
        vertical = if (compact) 10.dp else 12.dp
    )
    val fontSize = if (compact) 10.sp else 11.sp
    val content: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                label,
                fontSize = fontSize,
                maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (highlighted) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = shape,
            contentPadding = contentPadding,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
            )
        ) { content() }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = shape,
            contentPadding = contentPadding,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
            )
        ) { content() }
    }
}

@Composable
private fun ActionCommandButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 11.dp)
    ) {
        Text(label, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun toFriendlyCommandMessage(message: String): String = when {
    message.contains("Запуск двигателя подтверждён", ignoreCase = true) -> "Двигатель запущен, состояние подтверждено StarLine."
    message.contains("Остановка дистанционного двигателя подтверждена", ignoreCase = true) -> "Дистанционный запуск остановлен, состояние подтверждено StarLine."
    message.contains("тихом режиме", ignoreCase = true) && message.contains("подтверждено", ignoreCase = true) -> message
    message.contains("Сервисный режим", ignoreCase = true) && message.contains("подтверждён", ignoreCase = true) -> message
    message.contains("Свободные руки", ignoreCase = true) && message.contains("подтверждены", ignoreCase = true) -> message
    message.contains("Координаты обновлены", ignoreCase = true) || message.contains("Баланс SIM обновлён", ignoreCase = true) -> message
    message.contains("StarLine принял", ignoreCase = true) -> message
    message.contains("подтвержд", ignoreCase = true) -> "Изменение состояния автомобиля подтверждено StarLine."
    message.contains("уже включена", ignoreCase = true) -> "Охрана уже включена."
    message.contains("уже выключена", ignoreCase = true) -> "Охрана уже выключена."
    message.contains("недавно отправлялась", ignoreCase = true) || message.contains("ещё не разрешён", ignoreCase = true) ->
        "Предыдущий запрос ещё обрабатывается. Подожди несколько секунд или потяни обновление состояния."
    message.contains("тихую постановку", ignoreCase = true) || message.contains("тихое снятие", ignoreCase = true) || message.contains("Тихая охрана отклонена", ignoreCase = true) -> message
    message.contains("тихом режиме", ignoreCase = true) -> message
    message.contains("заблокирована проверкой безопасности", ignoreCase = true) || message.contains("Запуск заблокирован", ignoreCase = true) || message.contains("Остановка заблокирована", ignoreCase = true) -> message
    message.contains("Тихая постановка заблокирована", ignoreCase = true) || message.contains("Тихое снятие заблокировано", ignoreCase = true) -> message
    message.contains("не содержат", ignoreCase = true) || message.contains("не объявил", ignoreCase = true) ->
        "Эта команда не поддерживается текущей конфигурацией StarLine."
    message.contains("StarLine принял", ignoreCase = true) -> message
    else -> message.takeIf { it.isNotBlank() } ?: "Не удалось подтвердить команду. Обнови состояние и попробуй снова."
}

private fun isSecurityHistoryEvent(event: VehicleHistoryEvent): Boolean {
    val text = "${event.title} ${event.detail} ${event.source}".lowercase()
    return listOf(
        "тревог", "удар", "наклон", "антиограб", "паник", "взлом", "проник", "движен", "дополнительн",
        "двер", "капот", "багаж", "замок", "охран", "зажиган", "тормоз", "arm", "disarm",
        "alarm", "shock", "tilt", "hijack", "door", "hood", "trunk", "ignition"
    ).any(text::contains) || ("флаг" in text && ("датчик" in text || "движен" in text || "дополнительн" in text))
}

@Composable
private fun SecurityScreen(
    onConnect: () -> Unit,
    device: StarLineDevice?,
    state: StarLineState?,
    events: List<VehicleHistoryEvent>,
    lastRefreshAtEpochSeconds: Long?,
    deviceSettings: StarLineDeviceSettings?,
    settingsLoading: Boolean,
    starLineError: String?
) {
    val eventSensorFlags = state?.alarmFlags?.let { flags ->
        listOfNotNull(
            flags.additionalHigh?.takeIf { it }?.let { "Дополнительный датчик · высокий уровень" },
            flags.additionalLow?.takeIf { it }?.let { "Дополнительный датчик · низкий уровень" },
            flags.door?.takeIf { it }?.let { "Датчик двери" },
            flags.hood?.takeIf { it }?.let { "Датчик капота" },
            flags.trunk?.takeIf { it }?.let { "Датчик багажника" },
            flags.shockHigh?.takeIf { it }?.let { "Сильный удар" },
            flags.shockLow?.takeIf { it }?.let { "Удар" },
            flags.tilt?.takeIf { it }?.let { "Наклон" },
            flags.hijack?.takeIf { it }?.let { "Антиограбление" },
            flags.moving?.takeIf { it }?.let { "Движение" },
            flags.ignition?.takeIf { it }?.let { "Зажигание" },
            flags.hbrakeFlag?.takeIf { it }?.let { "Ручной тормоз" },
            flags.pbrakeFlag?.takeIf { it }?.let { "Стояночный тормоз" }
        )
    }.orEmpty()
    val recentSecurityEvents = events.asSequence()
        .filter(::isSecurityHistoryEvent)
        .distinctBy { it.id }
        .take(6)
        .toList()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SectionHeader("ОХРАНА", "Состояние защиты, кузова и датчиков") }
        if (starLineError != null) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))) {
                    Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Не удалось обновить охрану", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(starLineError, fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        }
        if (device == null || state == null) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                        Text("Данные охраны пока недоступны", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Подключи StarLine. Состояние будет обновляться автоматически, пока CarSmartLock открыта.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                        Button(onClick = onConnect, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                            Text("Подключить StarLine")
                        }
                    }
                }
            }
        } else {
            item {
                Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        val securityStatusColor = when {
                            state.alarmTriggered == true -> MaterialTheme.colorScheme.error
                            state.isArmed == true -> MaterialTheme.colorScheme.primary
                            state.isArmed == false -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.tertiary
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(
                                securityStatusColor.copy(alpha = 0.12f)
                            ), contentAlignment = Alignment.Center) {
                                Icon(
                                    if (state.alarmTriggered == true) Icons.Outlined.WarningAmber else Icons.Outlined.Shield,
                                    null,
                                    tint = securityStatusColor,
                                    modifier = Modifier.size(27.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("ОХРАНА STARLINE", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                                Text(
                                    when (state.isArmed) {
                                        true -> "Автомобиль под охраной"
                                        false -> "Охрана выключена"
                                        null -> "Состояние охраны не получено"
                                    },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = securityStatusColor
                                )
                            }
                            Box(Modifier.size(9.dp).clip(CircleShape).background(securityStatusColor))
                        }
                        Text(
                            when (state.alarmTriggered) {
                                true -> "Обнаружено срабатывание тревоги. Проверь последние события ниже."
                                false -> "Активных тревог нет."
                                null -> "Статус тревоги не передан текущим ответом StarLine."
                            },
                            fontSize = 12.sp,
                            color = if (state.alarmTriggered == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp
                        )
                        lastRefreshAtEpochSeconds?.let {
                            Text("Последнее обновление: ${formatUiTimestamp(it)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusCard(
                        "Двери",
                        state.anyDoorOpen?.let { if (it) "Открыты" else "Закрыты" } ?: "Нет данных",
                        Icons.Outlined.Lock,
                        when (state.anyDoorOpen) { true -> MaterialTheme.colorScheme.error; false -> MaterialTheme.colorScheme.primary; null -> MaterialTheme.colorScheme.tertiary },
                        Modifier.weight(1f)
                    )
                    StatusCard(
                        "Капот",
                        state.hoodOpen?.let { if (it) "Открыт" else "Закрыт" } ?: "Нет данных",
                        Icons.Outlined.DirectionsCar,
                        when (state.hoodOpen) { true -> MaterialTheme.colorScheme.error; false -> MaterialTheme.colorScheme.primary; null -> MaterialTheme.colorScheme.tertiary },
                        Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusCard(
                        "Багажник",
                        state.trunkOpen?.let { if (it) "Открыт" else "Закрыт" } ?: "Нет данных",
                        Icons.Outlined.DirectionsCar,
                        when (state.trunkOpen) { true -> MaterialTheme.colorScheme.error; false -> MaterialTheme.colorScheme.primary; null -> MaterialTheme.colorScheme.tertiary },
                        Modifier.weight(1f)
                    )
                    val ignition = state.ignitionOn ?: state.engineRunning
                    StatusCard(
                        "Зажигание",
                        ignition?.let { if (it) "Включено" else "Выключено" } ?: "Нет данных",
                        Icons.Outlined.PowerSettingsNew,
                        when (ignition) { true -> MaterialTheme.colorScheme.tertiary; false -> MaterialTheme.colorScheme.primary; null -> MaterialTheme.colorScheme.tertiary },
                        Modifier.weight(1f)
                    )
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, null, tint = if (state.alarmTriggered == true || eventSensorFlags.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Флаги последних событий", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        if (state.alarmTriggered == true || eventSensorFlags.isNotEmpty()) {
                            Text(
                                (listOfNotNull(if (state.alarmTriggered == true) "Текущий флаг тревоги" else null) + eventSensorFlags).distinct().joinToString(" · ").let { "В последнем отчёте StarLine отмечено: $it" },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                                lineHeight = 17.sp
                            )
                        } else {
                            Text(
                                if (state.alarmFlags == null && state.alarmTriggered == null) "StarLine пока не передал флаги тревожных датчиков." else "В последнем отчёте StarLine нет отмеченных тревожных флагов.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                        state.alarmFlags?.updatedAtEpochSeconds?.let {
                            Text("Данные датчиков: ${formatUiTimestamp(it)}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 7.dp)) {
                        Text("РЕЖИМЫ И НАСТРОЙКИ ДАТЧИКОВ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 7.dp))
                        FeatureRow(Icons.Outlined.Security, "Антиограбление", state.hijackMode?.let { if (it) "Включено" else "Выключено" } ?: "Нет данных от StarLine")
                        FeatureRow(Icons.Outlined.WarningAmber, "Датчик удара", state.shockSensorBypassed?.let { if (it) "Отключён (bypass)" else "Включён" } ?: "Состояние не передано")
                        FeatureRow(Icons.Outlined.WarningAmber, "Датчик наклона", state.tiltSensorBypassed?.let { if (it) "Отключён (bypass)" else "Включён" } ?: "Состояние не передано")
                        val sensorSettings = deviceSettings?.sensorSettings
                        if (settingsLoading) {
                            Text("Загружаем настройки датчиков StarLine…", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (sensorSettings != null) {
                            FeatureRow(Icons.Outlined.Tune, "Удар · предупредительный уровень", sensorSettings.shockLight?.let { "$it / 14" } ?: "Не передан")
                            FeatureRow(Icons.Outlined.Tune, "Удар · тревожный уровень", sensorSettings.shockHeavy?.let { "$it / 14" } ?: "Не передан")
                            FeatureRow(Icons.Outlined.Tune, "Наклон · чувствительность", sensorSettings.tiltSensitivity?.let { "$it / 14" } ?: "Не передана")
                        } else {
                            Text("Пороговые значения не получены. Открой настройки StarLine: доступна запись только подтверждённых полей shock_light, shock_heavy и tilt_sens.", fontSize = 9.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Пороги и антиограбление можно изменить в Профиль → Настройки StarLine. Неподтверждённую запись этих режимов CarSmartLock не предлагает.", fontSize = 9.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("ПОСЛЕДНИЕ СОБЫТИЯ ОХРАНЫ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        if (recentSecurityEvents.isEmpty()) {
                            Text("Зафиксированных событий тревоги пока нет. Новые события StarLine и изменения состояния CarSmartLock появятся здесь автоматически.", fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            recentSecurityEvents.forEach { event ->
                                val eventText = "${event.title} ${event.detail}".lowercase()
                                val eventCleared = "флаг сброшен" in eventText || "тревога сброшена" in eventText || "предупреждение tpms снято" in eventText
                                val severe = !eventCleared && (listOf("тревог", "удар", "наклон", "паник", "взлом", "проник", "антиограб", "дополнительн", "shock", "tilt", "hijack", "tpms").any(eventText::contains) || ("флаг" in eventText && ("датчик" in eventText || "движен" in eventText)))
                                val routine = listOf("включена", "выключена", "снята", "подтверждено").any(eventText::contains)
                                val eventTint = when {
                                    severe -> MaterialTheme.colorScheme.error
                                    routine -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.tertiary
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(eventTint.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                                        Icon(if (severe) Icons.Outlined.WarningAmber else Icons.Outlined.History, null, tint = eventTint, modifier = Modifier.size(17.dp))
                                    }
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(event.title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Text(event.detail, fontSize = 10.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("${formatUiTimestamp(event.occurredAtEpochSeconds)} · ${event.source}", fontSize = 9.sp, color = eventTint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatUiTimestamp(epochSeconds: Long): String {
    if (epochSeconds < 946_684_800L) return "Нет данных"
    return runCatching {
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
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
private fun HistoryScreen(
    events: List<VehicleHistoryEvent>,
    cloudLoading: Boolean,
    cloudError: String?,
    cloudLastLoadedAt: Long?,
    subtitle: String = "Все события автомобиля в одной ленте",
    emptyDescription: String = "Новые изменения охраны, двигателя, дверей, тревог и локальных функций будут добавляться автоматически. При включённых уведомлениях CarSmartLock также покажет системный push."
) {
    var selectedRange by rememberSaveable { mutableStateOf("today") }
    var selectedCategory by rememberSaveable { mutableStateOf("all") }
    var periodStart by rememberSaveable { mutableStateOf(java.time.LocalDate.now().minusDays(7).toString()) }
    var periodEnd by rememberSaveable { mutableStateOf(java.time.LocalDate.now().toString()) }
    val parsedPeriodStart = runCatching { java.time.LocalDate.parse(periodStart) }.getOrNull()
    val parsedPeriodEnd = runCatching { java.time.LocalDate.parse(periodEnd) }.getOrNull()
    val periodValid = parsedPeriodStart != null && parsedPeriodEnd != null && !parsedPeriodEnd.isBefore(parsedPeriodStart)
    val today = java.time.LocalDate.now()
    val filteredEvents = events.filter { event ->
        val eventDate = Instant.ofEpochSecond(event.occurredAtEpochSeconds)
            .atZone(ZoneId.systemDefault()).toLocalDate()
        val inDateRange = when (selectedRange) {
            "today" -> eventDate == today
            "yesterday" -> eventDate == today.minusDays(1)
            "week" -> !eventDate.isBefore(today.minusDays(6)) && !eventDate.isAfter(today)
            "period" -> periodValid && !eventDate.isBefore(parsedPeriodStart!!) && !eventDate.isAfter(parsedPeriodEnd!!)
            else -> true
        }
        val text = "${event.title} ${event.detail} ${event.source}".lowercase()
        val inCategory = when (selectedCategory) {
            "security" -> listOf("охран", "тревог", "arm", "disarm", "антиограб", "удар", "наклон", "паник", "движен", "дополнительн").any(text::contains) || ("флаг" in text && ("датчик" in text || "движен" in text || "дополнительн" in text))
            "engine" -> listOf("двигател", "запуск", "останов", "зажиган", "мотор", "engine", "webasto").any(text::contains)
            "body" -> listOf("двер", "капот", "багаж", "замок", "стекл", "кузов").any(text::contains)
            "location" -> listOf("координат", "gps", "позици", "геозон", "маршрут", "местополож").any(text::contains)
            "diagnostics" -> listOf("ошиб", "датчик", "obd", "dtc", "диагност", "акб", "напряж", "температур").any(text::contains)
            "other" -> listOf("охран", "тревог", "arm", "disarm", "антиограб", "удар", "наклон", "паник", "двигател", "запуск", "останов", "зажиган", "мотор", "engine", "webasto", "двер", "капот", "багаж", "замок", "стекл", "кузов", "координат", "gps", "позици", "геозон", "маршрут", "местополож", "ошиб", "датчик", "obd", "dtc", "диагност", "акб", "напряж", "температур").none(text::contains)
            else -> true
        }
        inDateRange && inCategory
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("ИСТОРИЯ СОБЫТИЙ", subtitle)
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("today" to "Сегодня", "yesterday" to "Вчера", "week" to "Неделя", "period" to "Период", "all" to "Всё").forEach { (key, label) ->
                    if (selectedRange == key) {
                        Button(
                            onClick = { selectedRange = key },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text(label, fontSize = 9.sp, maxLines = 1) }
                    } else {
                        OutlinedButton(
                            onClick = { selectedRange = key },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text(label, fontSize = 9.sp, maxLines = 1) }
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "all" to "Все события",
                    "security" to "Охрана",
                    "engine" to "Двигатель",
                    "body" to "Двери и замки",
                    "location" to "Местоположение",
                    "diagnostics" to "Диагностика",
                    "other" to "Прочее"
                ).forEach { (key, label) ->
                    if (selectedCategory == key) {
                        Button(onClick = { selectedCategory = key }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp), shape = RoundedCornerShape(18.dp)) { Text(label, fontSize = 10.sp, maxLines = 1) }
                    } else {
                        OutlinedButton(onClick = { selectedCategory = key }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp), shape = RoundedCornerShape(18.dp)) { Text(label, fontSize = 10.sp, maxLines = 1) }
                    }
                }
            }
        }
        if (selectedRange == "period") {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ПОЛЬЗОВАТЕЛЬСКИЙ ПЕРИОД", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = periodStart, onValueChange = { periodStart = it }, modifier = Modifier.weight(1f), label = { Text("С") }, placeholder = { Text("ГГГГ-ММ-ДД") }, singleLine = true)
                            OutlinedTextField(value = periodEnd, onValueChange = { periodEnd = it }, modifier = Modifier.weight(1f), label = { Text("По") }, placeholder = { Text("ГГГГ-ММ-ДД") }, singleLine = true)
                        }
                        if (!periodValid) Text("Проверь формат дат и порядок периода.", color = MaterialTheme.colorScheme.error, fontSize = 10.sp)
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (cloudLoading) {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        if (cloudError == null && cloudLastLoadedAt != null) Icons.Outlined.CheckCircle else Icons.Outlined.History,
                        null,
                        tint = if (cloudError == null && cloudLastLoadedAt != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        when {
                            cloudLastLoadedAt != null -> "Автосинхронизация StarLine · ${formatUiTimestamp(cloudLastLoadedAt)}"
                            cloudLoading -> "Автосинхронизация StarLine…"
                            cloudError != null -> "Автосинхронизация StarLine не выполнена"
                            else -> "Автосинхронизация StarLine ожидается"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (cloudError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (cloudError != null) {
                        Text(cloudError, fontSize = 9.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (filteredEvents.isEmpty()) {
            item {
                SettingsEmptyState(
                    Icons.Outlined.History,
                    if (events.isEmpty()) "Пока нет событий" else if (selectedCategory == "all") "За этот период событий нет" else "Нет событий в этой категории",
                    emptyDescription
                )
            }
        } else {
            items(filteredEvents, key = { it.id }) { event ->
                val text = "${event.title} ${event.detail} ${event.source}".lowercase()
                val alarmCleared = "флаг сброшен" in text || "тревога сброшена" in text || "предупреждение tpms снято" in text
                val critical = !alarmCleared && (listOf("тревог", "удар", "наклон", "паник", "взлом", "проник", "антиограб", "anti-hijack", "shock", "tilt", "hijack", "tpms", "дополнительн").any(text::contains) || ("флаг" in text && ("датчик" in text || "движен" in text)))
                val warning = !critical && listOf("открыт", "открыта", "открыты", "низк", "напряжен", "ошиб", "не в сети", "сбой").any(text::contains)
                val positive = !critical && !warning && listOf("включен", "включена", "запущен", "закрыт", "закрыты", "подтвержден").any(text::contains)
                val accent = when {
                    critical -> MaterialTheme.colorScheme.error
                    warning -> MaterialTheme.colorScheme.tertiary
                    positive -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val eventIcon = when {
                    critical -> Icons.Outlined.WarningAmber
                    text.contains("двигател") || text.contains("запуск") -> Icons.Outlined.PowerSettingsNew
                    text.contains("двер") || text.contains("капот") || text.contains("багаж") -> Icons.Outlined.DirectionsCar
                    text.contains("охран") || text.contains("arm") || text.contains("disarm") -> Icons.Outlined.Security
                    else -> Icons.Outlined.History
                }
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(eventIcon, null, tint = accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(event.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
                            Text(event.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
                            Text("${formatUiTimestamp(event.occurredAtEpochSeconds)} · ${event.source}", color = accent, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    integrationMode: VehicleIntegrationMode,
    tenetAccountAuthenticated: Boolean,
    tenetGarageVehicle: TenetGarageCar?,
    tenetGarageVerified: Boolean,
    tenetAccountStatusMessage: String?,
    onOpenTenetAccount: () -> Unit,
    onStarLine: () -> Unit,
    onRefreshSettings: () -> Unit,
    settingsLoading: Boolean,
    settingsError: String?,
    starLineSettings: StarLineDeviceSettings?,
    starLineDevice: StarLineDevice?,
    starLineState: StarLineState?,
    vehicleProfile: LocalVehicleProfile?,
    tenetPaintId: String = "",
    onTenetPaintChange: (String) -> Unit = {},
    onOpenTools: (ProfileToolRoute) -> Unit
) {
    var showAllDetails by rememberSaveable { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val tenetOnly = integrationMode == VehicleIntegrationMode.TENET
    val statusText = if (tenetOnly) {
        when {
            tenetGarageVehicle != null -> "Автомобиль найден в гараже TENET"
            tenetGarageVerified -> "VIN не найден в гараже"
            tenetAccountAuthenticated -> "Аккаунт авторизован"
            else -> "TENET не подключён"
        }
    } else when (starLineState?.isOnline) {
        true -> "На связи"
        false -> "Нет связи"
        null -> if (starLineState != null) "Данные получены" else if (starLineDevice != null) "Ожидаем ответ" else "Нет данных"
    }
    val statusColor = when {
        tenetOnly && tenetGarageVehicle != null -> cs.primary
        tenetOnly -> cs.tertiary
        starLineState?.isOnline == false -> cs.error
        starLineState != null -> cs.primary
        else -> cs.tertiary
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SettingsSectionTitle("Мой автомобиль", "Профиль устройства и доступность функций") }
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIconBadge(Icons.Outlined.DirectionsCar, size = 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (tenetOnly) tenetGarageVehicle?.description?.takeIf { it.isNotBlank() } ?: "Автомобиль TENET"
                            else starLineDevice?.name ?: "Автомобиль не подключён",
                            fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp
                        )
                        Text(
                            if (tenetOnly) "Штатная телематика TENET IOV"
                            else starLineDevice?.model ?: starLineState?.deviceTypeName ?: "StarLine",
                            color = cs.onSurfaceVariant, fontSize = 13.sp
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SettingsStatusPill(statusText, statusColor)
                    if (!tenetOnly && starLineDevice?.isShared == true) SettingsStatusPill("Общий доступ · только просмотр", cs.tertiary)
                }
                HorizontalDivider(color = cs.outline.copy(alpha = 0.3f))
                Column {
                    if (tenetOnly) {
                        SettingsInfoRow("VIN", tenetGarageVehicle?.vin)
                        SettingsInfoRow("Проверка гаража", if (tenetGarageVerified) "Завершена" else "Не выполнена")
                        SettingsInfoRow("Год выпуска", tenetGarageVehicle?.productionYear)
                        SettingsInfoRow("Последняя проверка", if (tenetGarageVerified) "Гараж проверен" else "Не проверялся")
                        Box(Modifier.padding(top = 10.dp)) {
                            com.carsmartlock.ui.TenetPaintPicker(
                                modelCode = tenetModelCodeFromGarageDescription(tenetGarageVehicle?.description) ?: "T7",
                                selectedId = tenetPaintId,
                                onSelect = onTenetPaintChange
                            )
                        }
                    } else {
                        SettingsInfoRow("Название автомобиля", vehicleProfile?.vehicleName)
                        SettingsInfoRow("Госномер", vehicleProfile?.registrationPlate)
                        SettingsInfoRow("VIN", vehicleProfile?.vin)
                        SettingsInfoRow("Последние данные", starLineState?.updatedAtEpochSeconds?.let(::formatUiTimestamp))
                        if (showAllDetails) {
                            SettingsInfoRow("Имя устройства", starLineSettings?.deviceName ?: starLineDevice?.name)
                            SettingsInfoRow("Номер SIM-карты", starLineSettings?.simPhoneNumber)
                            SettingsInfoRow("Прошивка", starLineSettings?.firmwareVersion ?: starLineDevice?.firmwareVersion ?: starLineState?.firmwareVersion)
                            SettingsInfoRow("Тип устройства", starLineDevice?.model ?: starLineState?.deviceTypeName)
                            SettingsInfoRow("Категория", vehicleProfile?.category ?: starLineState?.category)
                            SettingsInfoRow("Привод", vehicleProfile?.driveLayout?.let { TenetCatalog.driveLabel(normalizeDriveLayout(it)) })
                            SettingsInfoRow("Объём бака", vehicleProfile?.let { profile ->
                                val modelCode = tenetModelCodeFromGarageDescription(tenetGarageVehicle?.description)
                                    ?: resolveVehicleVisualIdentity(integrationMode, tenetGarageVehicle?.description, profile).tenetModelCode
                                val capacity = modelCode?.let { TenetCatalog.tankCapacityLitres(it, profile.driveLayout) }
                                    ?: profile.fuelTankLitres.takeIf { it in 10..300 }
                                capacity?.let { "$it л" }
                            })
                            SettingsInfoRow("ID устройства", starLineDevice?.id)
                        }
                    }
                }
                if (!tenetOnly) {
                    TextButton(onClick = { showAllDetails = !showAllDetails }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(if (showAllDetails) "Скрыть подробности" else "Показать все данные", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { onOpenTools(ProfileToolRoute.VEHICLE_PROFILE) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Редактировать данные автомобиля", fontSize = 14.sp)
                    }
                    if (starLineDevice == null) {
                        Button(onClick = onStarLine, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                            Text("Подключить StarLine", fontSize = 14.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onRefreshSettings,
                            enabled = !settingsLoading,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (settingsLoading) {
                                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Загружаем сведения…", fontSize = 14.sp)
                            } else {
                                Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (starLineSettings == null) "Загрузить сведения устройства" else "Обновить сведения устройства", fontSize = 14.sp)
                            }
                        }
                        if (!settingsError.isNullOrBlank()) SettingsErrorCard(settingsError)
                    }
                    SettingsNote(
                        if (starLineSettings == null) "Профиль автомобиля, SIM и прошивку можно загрузить из StarLine. Значения, которые сервер не вернул, остаются пустыми."
                        else "Данные профиля и SIM получаются из StarLine. VIN заполняется автоматически, если блок передаёт его в API."
                    )
                } else {
                    Text(
                        tenetAccountStatusMessage ?: "Данные штатной телематики появятся после подключения разрешённого IOV SDK. Авторизация аккаунта не означает активную IOV-сессию.",
                        fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onOpenTenetAccount, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(if (tenetAccountAuthenticated) "Аккаунт и гараж TENET" else "Подключить аккаунт TENET")
                    }
                }
            }
        }
        item { SettingsSectionTitle("Настройки и функции", "Приложение, автомобиль и подключение") }
        item {
            val connectionItems = buildList {
                add(SettingsNavItem(Icons.Outlined.Settings, "Настройки", "Безопасность, уведомления и режимы подключения") { onOpenTools(ProfileToolRoute.APP_SETTINGS) })
                if (!tenetOnly) {
                    add(SettingsNavItem(
                        Icons.Outlined.Security,
                        if (starLineDevice == null) "Подключить StarLine" else "Подключение StarLine",
                        if (starLineDevice == null) "Войти в аккаунт и выбрать устройство" else "Аккаунт и выбор устройства",
                        onStarLine
                    ))
                }
                if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
                    add(SettingsNavItem(
                        Icons.Outlined.DirectionsCar,
                        "Подключение TENET",
                        if (tenetAccountAuthenticated) "Аккаунт, гараж и проверка автомобиля" else "Вход в TENET ID и выбор автомобиля",
                        onOpenTenetAccount
                    ))
                }
            }
            SettingsNavGroup(connectionItems)
        }
    }
}

@Composable
private fun AppSettingsScreen(
    deviceName: String?,
    connected: Boolean,
    integrationMode: VehicleIntegrationMode,
    onIntegrationModeChanged: (VehicleIntegrationMode) -> Unit,
    tenetAccountAuthenticated: Boolean,
    tenetGarageVerified: Boolean,
    tenetAccountStatusMessage: String?,
    onOpenTenetAccount: () -> Unit,
    tenetIovDataConsentGranted: Boolean,
    onGrantTenetConsent: () -> Unit,
    onRevokeTenetConsent: () -> Unit,
    biometricEnabled: Boolean,
    onManageAppLock: () -> Unit,
    onBiometricSettingChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpen: (ProfileToolRoute) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SettingsScreenHeader("Настройки", "Параметры CarSmartLock и автомобиля", onBack) }
        item {
            SettingsCard(spacing = 10.dp) {
                Text("Режим телематики", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(
                    "Выбери источник данных автомобиля. Объединённый режим использует оба подключённых устройства.",
                    fontSize = 12.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        VehicleIntegrationMode.STARLINE to "StarLine",
                        VehicleIntegrationMode.TENET to "TENET",
                        VehicleIntegrationMode.TENET_AND_STARLINE to "StarLine + TENET"
                    ).forEach { (mode, label) ->
                        val selected = integrationMode == mode
                        if (selected) {
                            Button(
                                onClick = { onIntegrationModeChanged(mode) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) { Text(label, fontSize = 10.5.sp, maxLines = 2, lineHeight = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                        } else {
                            OutlinedButton(
                                onClick = { onIntegrationModeChanged(mode) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(13.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) { Text(label, fontSize = 10.5.sp, maxLines = 2, lineHeight = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                        }
                    }
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                if (integrationMode != VehicleIntegrationMode.TENET) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsIconBadge(Icons.Outlined.Security, tint = if (connected) cs.primary else cs.tertiary, size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("StarLine", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(if (connected) deviceName ?: "Устройство подключено" else "Устройство не подключено", fontSize = 11.sp, color = cs.onSurfaceVariant)
                        }
                        SettingsStatusPill(if (connected) "Онлайн" else "Нет связи", if (connected) cs.primary else cs.tertiary)
                    }
                    if (integrationMode != VehicleIntegrationMode.STARLINE) {
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                    }
                }
                if (integrationMode != VehicleIntegrationMode.STARLINE) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsIconBadge(Icons.Outlined.DirectionsCar, tint = if (tenetGarageVerified) cs.primary else cs.tertiary, size = 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("TENET IOV", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                when {
                                    !tenetAccountAuthenticated -> "Аккаунт не подключён"
                                    tenetGarageVerified -> "Автомобиль найден в гараже"
                                    tenetAccountStatusMessage?.contains("503", ignoreCase = true) == true -> "Сервис TENET временно недоступен"
                                    else -> "Ожидается проверка автомобиля"
                                },
                                fontSize = 11.sp, color = cs.onSurfaceVariant
                            )
                        }
                        SettingsStatusPill(
                            when {
                                !tenetAccountAuthenticated -> "Не подключён"
                                tenetGarageVerified -> "Проверен"
                                else -> "Ожидание"
                            },
                            if (tenetGarageVerified) cs.primary else cs.tertiary
                        )
                    }
                    Text(
                        "Удалённое управление появится после подключения разрешённого IOV SDK и активации отдельной сессии автомобиля. Вход в TENET ID сам по себе не включает телематику.",
                        fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant
                    )
                    Button(onClick = onOpenTenetAccount, modifier = Modifier.fillMaxWidth()) {
                        Text(if (tenetAccountAuthenticated) "Управление аккаунтом TENET" else "Подключить аккаунт TENET")
                    }
                    if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
                        TenetIovDataConsentCard(
                            granted = tenetIovDataConsentGranted,
                            onGrant = onGrantTenetConsent,
                            onRevoke = onRevokeTenetConsent,
                            compact = true
                        )
                    }
                }
            }
        }
        item { SettingsSectionTitle("Безопасность приложения") }
        item {
            SettingsCard(spacing = 8.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIconBadge(Icons.Outlined.Lock, size = 42.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("PIN-код входа", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Запрашивается только при открытии CarSmartLock", fontSize = 12.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    SettingsStatusPill("Включён", cs.primary)
                }
                HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                SettingsToggleRow(
                    title = "Вход по отпечатку",
                    subtitle = if (biometricEnabled) "Разрешён на этом устройстве" else "Не используется",
                    checked = biometricEnabled,
                    onChange = onBiometricSettingChanged
                )
                OutlinedButton(onClick = onManageAppLock, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Сменить PIN-код", fontSize = 14.sp)
                }
            }
        }
        if (integrationMode != VehicleIntegrationMode.TENET) {
            item { SettingsSectionTitle("Автомобиль и устройство") }
            item {
                SettingsNavGroup(
                    listOf(
                        SettingsNavItem(Icons.Outlined.DirectionsCar, "Данные автомобиля", "Название, госномер, VIN и категория") { onOpen(ProfileToolRoute.VEHICLE_PROFILE) },
                        SettingsNavItem(Icons.Outlined.Tune, "Настройки StarLine", "Автозапуск, датчики и параметры, подтверждённые API") { onOpen(ProfileToolRoute.DEVICE_SETTINGS) },
                        SettingsNavItem(Icons.Outlined.SimCard, "SIM-карта и баланс", "Номера, слоты SIM, баланс и каталог тарифов") { onOpen(ProfileToolRoute.SIM) }
                    )
                )
            }
        }
        item { SettingsSectionTitle("Уведомления и планирование") }
        item {
            SettingsNavGroup(
                buildList {
                    add(SettingsNavItem(
                        Icons.Outlined.NotificationsNone,
                        "Уведомления",
                        if (integrationMode == VehicleIntegrationMode.TENET) "Локальные уведомления CarSmartLock" else "События CarSmartLock и push-подписки StarLine"
                    ) { onOpen(ProfileToolRoute.NOTIFICATIONS) })
                    add(SettingsNavItem(Icons.Outlined.Security, "Разрешения", "Доступ к уведомлениям и системным настройкам") { onOpen(ProfileToolRoute.PERMISSIONS) })
                    if (integrationMode != VehicleIntegrationMode.TENET) {
                        add(SettingsNavItem(Icons.Outlined.Timer, "Напоминания", "По дате, пробегу и моточасам") { onOpen(ProfileToolRoute.REMINDERS) })
                        add(SettingsNavItem(Icons.Outlined.Route, "Геозоны", "Оповещения при входе и выходе из зоны") { onOpen(ProfileToolRoute.GEOFENCES) })
                    }
                }
            )
        }
        if (integrationMode != VehicleIntegrationMode.TENET) {
            item { SettingsSectionTitle("Данные и маршруты") }
            item {
                SettingsNavGroup(
                    listOf(
                        SettingsNavItem(Icons.Outlined.Info, "OBD и ошибки DTC", "Данные OBD, если они передаются блоком") { onOpen(ProfileToolRoute.OBD) },
                        SettingsNavItem(Icons.Outlined.Route, "Маршруты", "GPS-трек и воспроизведение поездки") { onOpen(ProfileToolRoute.TRACKS) }
                    )
                )
            }
        }
        item {
            SettingsNote("Недоступные функции не включаются искусственно: CarSmartLock показывает только те команды и поля, которые подтвердил подключённый блок. Сохранение параметров проверяется повторным чтением, когда API это поддерживает.")
        }
    }
}

@Composable
private fun TenetNotificationPendingScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingsScreenHeader("Уведомления TENET", "События штатной телематики", onBack) }
        item {
            SettingsCard(spacing = 10.dp) {
                SettingsIconBadge(Icons.Outlined.NotificationsNone, size = 46.dp)
                Text("Событий пока нет", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    "Уведомления TENET появятся после подключения разрешённого IOV SDK и получения событий от автомобиля. История и уведомления StarLine в режиме «Только TENET» скрыты.",
                    color = cs.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun NotificationCenterScreen(
    events: List<VehicleHistoryEvent>,
    onBack: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val orderedEvents = events.sortedByDescending { it.occurredAtEpochSeconds }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SettingsScreenHeader("Уведомления", "Последние события автомобиля", onBack) }
        item {
            SettingsCard(spacing = 10.dp) {
                Text(if (orderedEvents.isEmpty()) "Пока нет событий" else "Событий: ${orderedEvents.size}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Здесь собраны события, сохранённые CarSmartLock: изменения состояния при обновлении данных и записи StarLine, загруженные через раздел «История». Это не оперативная push-лента и не гарантированно полный архив сервера.",
                    fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant
                )
                OutlinedButton(onClick = onOpenNotificationSettings, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)); Text("Настроить уведомления", fontSize = 14.sp)
                }
            }
        }
        if (orderedEvents.isEmpty()) {
            item {
                SettingsEmptyState(
                    Icons.Outlined.NotificationsNone,
                    "Новых событий пока нет",
                    "После обновления состояния или загрузки истории StarLine новые записи появятся здесь."
                )
            }
        } else {
            items(orderedEvents.take(100), key = { it.id }) { event ->
                SettingsCard(padding = 14.dp, spacing = 0.dp) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        SettingsIconBadge(Icons.Outlined.NotificationsNone, size = 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(event.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
                            Text(event.detail, fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
                            Text("${formatUiTimestamp(event.occurredAtEpochSeconds)} · ${event.source}", fontSize = 12.sp, color = cs.tertiary)
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Outlined.History, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)); Text("Открыть полную историю", fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value?.takeIf { it.isNotBlank() } ?: "Нет данных", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ReadOnlyFeatureRow(title: String, detail: String, available: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(
            if (available) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
            contentDescription = null,
            tint = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 1.dp).size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, fontSize = 10.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(if (available) "Есть" else "Не доступно", fontSize = 9.sp, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatOneDecimal(value: Double): String = String.format(java.util.Locale.US, "%.1f", value)

@Composable
private fun ConnectionCard(title: String, subtitle: String, status: String, icon: ImageVector, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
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
