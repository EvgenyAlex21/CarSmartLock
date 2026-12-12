package com.novadrive.data.source.starline

import com.novadrive.security.AndroidSecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpCookie
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Personal StarLine Open API client. Read operations are quota-throttled;
 * write operations are exposed only for aliases advertised by the selected device.
 * ARM/DISARM and engine start/stop require a fresh state confirmation. Other A97
 * actions report server acceptance separately from a confirmed vehicle-state change.
 *
 * Authentication follows the public sample published in StarLine's own
 * `starline/openapi` GitLab project (app code -> app token -> SLID user token
 * -> slnet session). Password is used only for the login request and is never
 * persisted. App credentials and returned tokens are encrypted by Android
 * Keystore through [AndroidSecretVault].
 *
 * All write operations are gated only by the selected device's controls catalogue
 * (device.info.controls / controls[].type / device-scoped ctrls_library),
 * never by data.functions. The current public StarLine client pattern uses
 * type=arm, arm=1 for ARM when arm_start is advertised, and
 * type=arm_stop, arm_stop=1 for DISARM when arm_stop is advertised. A generic
 * arm=0 fallback is used only when that is the only declared control. This
 * wire contract still requires a live test on the user's A97. Every request
 * is preflighted against fresh vehicle state and verified with fresh reads.
 * No automatic POST retries are performed because a lost response may follow
 * a successful send.
 */
class StarLineHttpApiClient(
    private val vault: AndroidSecretVault,
    private val http: OkHttpClient = OkHttpClient.Builder()
        // Never replay potentially state-changing POSTs after transport failure.
        .retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
) : StarLineOpenApiClient {

    private val stateRequestMutex = Mutex()
    private val commandRequestMutex = Mutex()
    // Debounce is scoped to the same device + command. A GPS/SIM request must not
    // block a different, safety-checked action such as remote engine start.
    private val lastCommandAttemptsByKey = mutableMapOf<String, Long>()

    private fun commandAttemptKey(deviceId: String, command: StarLineCommand): String =
        "$deviceId:${command.name}"
    @Volatile private var cachedStateDeviceId: String? = null
    @Volatile private var cachedState: StarLineState? = null
    @Volatile private var cachedStateFetchedAtEpochSeconds: Long = 0L
    @Volatile private var cachedEventDescriptions: Map<Pair<Int, Int>, String>? = null
    @Volatile private var cachedObdDeviceId: String? = null
    @Volatile private var cachedObdReport: StarLineObdReport? = null
    @Volatile private var cachedObdFetchedAtEpochSeconds: Long = 0L
    private val lastForcedObdRequestsByDevice = mutableMapOf<String, Long>()
    @Volatile private var cachedTrackKey: String? = null
    @Volatile private var cachedTrack: StarLineTrack? = null
    @Volatile private var cachedTrackFetchedAtEpochSeconds: Long = 0L
    @Volatile private var sharedDeviceIds: Set<String> = emptySet()
    @Volatile private var deviceUsesXmlSettings: Map<String, Boolean> = emptyMap()
    @Volatile private var deviceListLoaded: Boolean = false

    override suspend fun authenticate(
        appId: String,
        appSecret: String,
        login: String,
        password: String
    ) = withContext(Dispatchers.IO) {
        require(appId.isNotBlank()) { "Укажи App ID StarLine." }
        require(appSecret.isNotBlank()) { "Укажи App Secret StarLine." }
        require(login.isNotBlank()) { "Укажи логин StarLine ID." }

        val normalizedLogin = login.trim()
        val savedLogin = vault.get(KEY_LOGIN)
        val savedAppId = vault.get(KEY_APP_ID)
        val savedAppSecret = vault.get(KEY_APP_SECRET)
        val savedSlidToken = vault.get(KEY_SLID_TOKEN)

        // A SLID user token is long-lived in StarLine's published sample.
        // Reuse it for a fresh 24h SLNet session instead of repeatedly asking
        // StarLine ID for a new token (which may trigger CAPTCHA/2FA throttling).
        val reusableToken = savedSlidToken?.takeIf {
            it.isNotBlank() &&
                savedLogin.equals(normalizedLogin, ignoreCase = true) &&
                savedAppId == appId.trim() &&
                savedAppSecret == appSecret
        }
        val slidToken = if (reusableToken != null) {
            reusableToken
        } else {
            require(password.isNotBlank()) { "Для первого подключения или смены аккаунта нужен пароль StarLine ID." }
            val appCode = fetchAppCode(appId.trim(), appSecret)
            val appToken = fetchAppToken(appId.trim(), appSecret, appCode)
            fetchSlidToken(appToken, normalizedLogin, password)
        }

        val session = exchangeSlidToken(slidToken)

        // Persist only after the entire authentication chain succeeded.
        vault.put(KEY_APP_ID, appId.trim())
        vault.put(KEY_APP_SECRET, appSecret)
        vault.put(KEY_LOGIN, normalizedLogin)
        vault.put(KEY_SLID_TOKEN, slidToken)
        saveSession(session)
    }

    override suspend fun restoreSession(): Boolean = withContext(Dispatchers.IO) {
        val currentToken = vault.get(KEY_SLNET_TOKEN)
        val expiresAt = vault.get(KEY_SESSION_EXPIRY)?.toLongOrNull() ?: 0L
        if (!currentToken.isNullOrBlank() && expiresAt > Instant.now().epochSecond + SESSION_RENEWAL_MARGIN_SECONDS) {
            return@withContext true
        }

        val slidToken = vault.get(KEY_SLID_TOKEN)
        if (slidToken.isNullOrBlank()) return@withContext false

        val newSession = exchangeSlidToken(slidToken)
        saveSession(newSession)
        true
    }

    override suspend fun isSessionReady(): Boolean = withContext(Dispatchers.IO) {
        val token = vault.get(KEY_SLNET_TOKEN)
        val expiresAt = vault.get(KEY_SESSION_EXPIRY)?.toLongOrNull() ?: 0L
        !token.isNullOrBlank() && expiresAt > Instant.now().epochSecond
    }

    override suspend fun loadDevices(): List<StarLineDevice> = withContext(Dispatchers.IO) {
        ensureSession()
        val userId = vault.get(KEY_USER_ID)
            ?: throw StarLineApiException("StarLine не вернул идентификатор пользователя.")
        val root = authenticatedGet("/json/v3/user/${pathSegment(userId)}/data")
        ensureApiSuccess(root)
        val rawDevices = findDeviceCollections(root)
        if (rawDevices.isEmpty()) {
            throw StarLineApiException("StarLine авторизовал аккаунт, но список собственных и общих устройств не найден в ответе API.")
        }
        val devices = rawDevices.mapNotNull { entry ->
            val item = entry.payload
            val id = firstString(item, "id", "device_id", "deviceId", "uid") ?: return@mapNotNull null
            val name = firstString(item, "alias", "name", "title", "model") ?: "Устройство StarLine"
            val diagnostics = item.optJSONObject("diag") ?: item.optJSONObject("diagnostics")
            val vehicle = item.optJSONObject("vehicle") ?: item.optJSONObject("car")
            StarLineDevice(
                id = id,
                name = name,
                // `status` is preserved as an opaque code. It is not mapped to
                // online/offline because firmware families use different codes.
                statusCode = firstInt(item, "status"),
                activityAtEpochSeconds = firstLong(item, "activity_ts", "ts_activity"),
                isOnline = firstBoolean(item, "online", "is_online", "connected"),
                model = firstString(item, "typename", "model", "type", "device_type"),
                firmwareVersion = firstString(item, "firmware_version", "fw_version"),
                serialNumber = null,
                vin = firstString(item, "vin") ?: firstString(diagnostics, "vin") ?: firstString(vehicle, "vin"),
                registrationPlate = firstString(item, "registration_plate", "registrationPlate", "plate", "reg_number")
                    ?: firstString(vehicle, "registration_plate", "registrationPlate", "plate", "reg_number"),
                supportedFunctions = readStringArray(item.optJSONArray("functions")),
                supportedControlTypes = readControlTypes(item.optJSONArray("controls")),
                isShared = entry.isShared,
                accessRoles = readStringArray(item.optJSONArray("roles")),
                usesXmlSettings = readSupportedXmlSettingsFlag(item)
            )
        }.distinctBy { it.id }
        // Share-role names are not a stable permission contract. Until the public
        // API documents write scopes, shared devices are intentionally read-only.
        sharedDeviceIds = devices.filter { it.isShared }.map { it.id }.toSet()
        val currentDeviceIds = devices.map { it.id }.toSet()
        val newlyReportedXmlFlags = devices.mapNotNull { device ->
            device.usesXmlSettings?.let { device.id to it }
        }.toMap()
        // Do not discard a feature flag learned from /device/{id}/data merely
        // because /user/{id}/data omits supported_features on a later refresh.
        // Explicit true/false values from the new response always win.
        deviceUsesXmlSettings = deviceUsesXmlSettings
            .filterKeys { it in currentDeviceIds } + newlyReportedXmlFlags
        deviceListLoaded = true
        devices
    }

    override suspend fun loadControls(deviceId: String): List<StarLineControl> = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбран StarLine." }
        ensureSession()

        // Build the device command catalogue from all device-scoped control sources:
        // device.info.controls, controls[].type from user/device data, and the
        // response of ctrls_library requested for this device ID. The latter also
        // provides localized titles. data.functions is deliberately NOT used:
        // it is a separate API-capability list, not the StarLine 2 action catalogue.
        val infoRoot = runCatching {
            authenticatedGet("/json/v1/device/${pathSegment(deviceId)}/info")
        }.getOrNull()
        val deviceControlKeys = extractDeviceControlKeys(infoRoot)

        val libraryRoot = runCatching {
            authenticatedGet("/json/device/${pathSegment(deviceId)}/ctrls_library")
        }.getOrNull()
        val libraryTitles = extractControlTitles(libraryRoot)

        // The user/device summary may also carry controls[].type. It is an
        // independent per-device source and can fill gaps if the info endpoint
        // is not available on a particular firmware/API response.
        val summaryControlKeys = runCatching {
            loadDevices().firstOrNull { it.id == deviceId }?.supportedControlTypes.orEmpty()
        }.getOrDefault(emptyList())

        // Merge all device-scoped sources. A partial controls[] list must not hide
        // additional actions returned by the controls library for the same device.
        val resolvedKeys = (deviceControlKeys + summaryControlKeys + libraryTitles.keys).distinct()
        if (resolvedKeys.isEmpty()) {
            throw StarLineApiException(
                "StarLine не вернул список controls конкретного устройства. data.functions не используется как замена списку команд."
            )
        }

        resolvedKeys.map { key ->
            StarLineControl(
                key = key,
                title = libraryTitles[key] ?: knownControlTitle(key) ?: key
            )
        }.distinctBy { it.key }.sortedBy { it.title.lowercase() }
    }

    override suspend fun loadEvents(
        deviceId: String,
        periodStartEpochSeconds: Long,
        periodEndEpochSeconds: Long
    ): List<StarLineRemoteEvent> = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        require(periodStartEpochSeconds > 0L && periodEndEpochSeconds > periodStartEpochSeconds) {
            "Период истории StarLine задан неверно."
        }
        ensureSession()
        val response = authenticatedPostJson(
            "/json/v2/device/${pathSegment(deviceId)}/events",
            JSONObject()
                .put("period_start", periodStartEpochSeconds)
                .put("period_end", periodEndEpochSeconds)
        )
        ensureApiSuccess(response)
        val eventArray = response.optJSONArray("events")
            ?: response.optJSONObject("data")?.optJSONArray("events")
            ?: response.optJSONObject("result")?.optJSONArray("events")
            ?: JSONArray()
        if (eventArray.length() == 0) return@withContext emptyList()

        val descriptions = runCatching { loadEventDescriptions() }.getOrDefault(emptyMap())
        buildList {
            for (index in 0 until eventArray.length()) {
                val item = eventArray.optJSONObject(index) ?: continue
                val timestamp = firstLong(item, "timestamp", "ts", "time") ?: continue
                val groupId = firstInt(item, "groupId", "group_id")
                val type = firstInt(item, "type", "code", "event_type")
                val description = if (groupId != null && type != null) descriptions[groupId to type] else null
                add(
                    StarLineRemoteEvent(
                        occurredAtEpochSeconds = timestamp,
                        groupId = groupId,
                        type = type,
                        description = description
                    )
                )
            }
        }.sortedByDescending { it.occurredAtEpochSeconds }
    }

    override suspend fun loadDeviceSettings(deviceId: String): StarLineDeviceSettings = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureSession()
        val root = authenticatedGet("/json/v4/device/${pathSegment(deviceId)}/settings")
        ensureApiSuccess(root)
        val data = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root
        val general = data.optJSONObject("general")
            ?: data.optJSONObject("device")?.optJSONObject("general")
        val knownSectionTitles = mapOf(
            "remote_start" to "Автозапуск",
            "webasto" to "Предпусковой подогреватель",
            "monitoring" to "Телематика и мониторинг",
            "shock_sens" to "Датчики удара",
            "general" to "Основные параметры",
            "comfort" to "Комфорт по CAN",
            "battery" to "Аккумулятор",
            "sensors" to "Датчики",
            "network" to "Сеть",
            "sim" to "SIM и связь",
            "hands_free" to "Свободные руки",
            "video" to "Видеорегистратор"
        )
        val excludedRoots = setOf("device", "sim_info", "tariffs", "push_cfg", "controls", "functions", "comfort_options")
        val safeSectionObjects = data.keys().asSequence()
            .filter { key -> key.lowercase() !in excludedRoots }
            .filterNot { key -> listOf("password", "passwd", "secret", "token", "pin", "code", "imei", "serial", "phone", "tel", "imsi", "iccid").any { it in key.lowercase() } }
            .mapNotNull { key -> data.optJSONObject(key)?.let { key to it } }
            .take(80)
            .toList()
        val sections = safeSectionObjects.map { (key, _) -> knownSectionTitles[key] ?: humanizeSettingsSection(key) }
        val remoteStartObject = data.optJSONObject("remote_start") ?: data.optJSONObject("remoteStart")
        val sensorObject = data.optJSONObject("shock_sens") ?: data.optJSONObject("sensors")
        val webastoObject = data.optJSONObject("webasto")
        val values = safeSectionObjects.flatMap { (key, value) ->
            val title = knownSectionTitles[key] ?: humanizeSettingsSection(key)
            flattenSafeSettings(value, title).take(200)
        }.take(800)
        val vehicleInfo = runCatching { loadVehicleInfo(deviceId) }.getOrNull()
        StarLineDeviceSettings(
            deviceName = firstString(general, "name", "alias") ?: vehicleInfo?.name,
            simPhoneNumber = firstString(general, "tel", "phone", "phone_number") ?: vehicleInfo?.phoneNumber,
            firmwareVersion = firstString(general, "fw_version", "firmware_version"),
            availableSections = sections,
            values = values,
            vehicleInfo = vehicleInfo,
            remoteStartSettings = parseRemoteStartSettings(remoteStartObject),
            sensorSettings = parseSensorSettings(sensorObject),
            webastoSettings = flattenSafeSettings(webastoObject, "Webasto").associate { it.key to it.value },
            monitoringSettings = flattenSafeSettings(data.optJSONObject("monitoring"), "Телематика").associate { it.key to it.value },
            fetchedAtEpochSeconds = Instant.now().epochSecond
        )
    }

    override suspend fun loadVehicleInfo(deviceId: String): StarLineVehicleInfo = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureSession()
        val root = authenticatedGet("/json/device/${pathSegment(deviceId)}/info")
        ensureApiSuccess(root)
        val data = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root
        val rawSims = data.optJSONArray("sim_info") ?: data.optJSONArray("simInfo")
        val sims = buildList {
            for (index in 0 until (rawSims?.length() ?: 0)) {
                val item = rawSims?.optJSONObject(index) ?: continue
                val slot = firstInt(item, "slot") ?: continue
                add(StarLineSimSlot(slot, firstString(item, "number", "phone_number")))
            }
        }.distinctBy { it.slot }.sortedBy { it.slot }
        val deviceObject = data.optJSONObject("device")
        val vehicleObject = data.optJSONObject("vehicle") ?: data.optJSONObject("car")
            ?: deviceObject?.optJSONObject("vehicle")
        val diagnostics = data.optJSONObject("diag") ?: data.optJSONObject("diagnostics")
            ?: deviceObject?.optJSONObject("diag") ?: deviceObject?.optJSONObject("diagnostics")
        StarLineVehicleInfo(
            name = firstString(data, "name", "alias") ?: firstString(deviceObject, "name", "alias"),
            phoneNumber = firstString(data, "tel", "phone", "phone_number")
                ?: firstString(deviceObject, "tel", "phone", "phone_number"),
            simSlots = sims,
            // A97 account snapshots can carry the vehicle VIN under diag.vin;
            // /info may not duplicate it at the top level.
            vin = firstString(data, "vin") ?: firstString(vehicleObject, "vin") ?: firstString(diagnostics, "vin"),
            vinApproved = firstBoolean(data, "vin_approved", "vinApproved")
                ?: firstBoolean(vehicleObject, "vin_approved", "vinApproved"),
            registrationPlate = firstString(data, "registration_plate", "registrationPlate", "plate", "reg_number")
                ?: firstString(vehicleObject, "registration_plate", "registrationPlate", "plate", "reg_number"),
            category = firstString(data, "category") ?: firstString(vehicleObject, "category")
        )
    }

    override suspend fun saveVehicleInfo(deviceId: String, info: StarLineVehicleInfo): StarLineVehicleInfo = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureDeviceWritable(deviceId)
        val normalizedVin = info.vin.orEmpty().trim().uppercase()
        require(normalizedVin.isBlank() || (normalizedVin.length == 17 && normalizedVin.all { it in 'A'..'Z' || it in '0'..'9' } && normalizedVin.none { it in "IOQ" })) {
            "VIN должен содержать 17 символов и не включать I, O или Q."
        }
        ensureSession()
        // Read first so fields not edited by NovaDrive (phone/SIM slots/approval) are preserved.
        val existing = loadVehicleInfo(deviceId)
        // A SIM-only update must not blank profile fields which the caller did
        // not load. Explicit empty strings remain a deliberate clear request.
        val requestedName = info.name?.trim() ?: existing.name
        val requestedVin = info.vin?.trim()?.uppercase() ?: existing.vin?.trim()?.uppercase()
        val requestedPlate = info.registrationPlate?.trim()?.uppercase() ?: existing.registrationPlate?.trim()?.uppercase()
        val requestedPhoneNumber = info.phoneNumber?.trim()?.takeIf { it.isNotBlank() } ?: existing.phoneNumber
        val body = JSONObject().apply {
            requestedName?.let { put("name", it) }
            requestedVin?.let { put("vin", it) }
            requestedPlate?.let { put("registration_plate", it) }
            requestedPhoneNumber?.let { put("tel", it) }
        }
        // Do not send empty phone/SIM fields: the endpoint accepts a full Info DTO,
        // and an empty array could clear SIM registrations in the account.
        val requestedSlots = info.simSlots.ifEmpty { existing.simSlots }
        if (requestedSlots.isNotEmpty()) {
            require(requestedSlots.all { it.slot in 1..2 && it.phoneNumber.orEmpty().length <= 32 }) {
                "Номер SIM должен быть длиной не более 32 символов, слот — SIM1 или SIM2."
            }
            body.put("sim_info", JSONArray().apply {
                requestedSlots.sortedBy { it.slot }.forEach { slot ->
                    put(JSONObject().put("number", slot.phoneNumber.orEmpty().trim()).put("slot", slot.slot))
                }
            })
        }
        // StarLine 3.9.2692 maps CarType enum to lower-case CAR/TRUCK/BUS/UNKNOWN.
        val category = when (info.category?.trim()?.lowercase()) {
            "легковой", "car" -> "car"
            "грузовой", "truck" -> "truck"
            "автобус", "bus" -> "bus"
            "неизвестно", "unknown" -> "unknown"
            else -> existing.category
        }
        category?.let { body.put("category", it) }
        val response = authenticatedPostJson("/json/device/${pathSegment(deviceId)}/info", body)
        ensureApiSuccess(response)
        val verified = loadVehicleInfo(deviceId)
        require(requestedName == null || verified.name.orEmpty().trim() == requestedName.trim()) {
            "StarLine не подтвердил название устройства при повторном чтении."
        }
        require(verified.vin.orEmpty().trim().uppercase() == requestedVin.orEmpty()) {
            "StarLine не подтвердил VIN при повторном чтении."
        }
        require(verified.registrationPlate.orEmpty().trim().uppercase() == requestedPlate.orEmpty()) {
            "StarLine не подтвердил госномер при повторном чтении."
        }
        require(requestedPhoneNumber == null || verified.phoneNumber?.trim() == requestedPhoneNumber.trim()) {
            "StarLine не подтвердил основной номер телефона при повторном чтении."
        }
        requestedSlots.forEach { expected ->
            val actual = verified.simSlots.firstOrNull { it.slot == expected.slot }
            require(actual?.phoneNumber.orEmpty().trim() == expected.phoneNumber.orEmpty().trim()) {
                "StarLine не подтвердил номер SIM${expected.slot} при повторном чтении."
            }
        }
        category?.let { expected ->
            require(verified.category?.lowercase() == expected.lowercase()) {
                "StarLine не подтвердил категорию автомобиля при повторном чтении."
            }
        }
        verified
    }

    override suspend fun loadPushConfig(deviceId: String): StarLinePushConfig = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureSession()
        val root = authenticatedGet("/json/device/${pathSegment(deviceId)}/push_cfg")
        ensureApiSuccess(root)
        val data = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root.optJSONObject("push_cfg") ?: root
        parsePushConfig(data)
    }

    override suspend fun savePushConfig(deviceId: String, config: StarLinePushConfig): StarLinePushConfig = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureDeviceWritable(deviceId)
        ensureSession()
        // Never overwrite server categories that the selected device/API did not
        // return. First read the authoritative config, then send only changed
        // fields that are explicitly supported by this device.
        val current = loadPushConfig(deviceId)
        val currentFields = current.toPushFieldMap()
        val requestedFields = config.toPushFieldMap()
        val unsupported = requestedFields.filter { (key, value) -> value != null && currentFields[key] == null }
        require(unsupported.isEmpty()) {
            "StarLine не объявил категории ${unsupported.keys.joinToString()}; эти параметры не будут добавлены наугад."
        }
        val changes = requestedFields.filter { (key, value) -> value != null && currentFields[key] != value }
        require(changes.isNotEmpty()) { "Нет изменяемых категорий push-уведомлений." }
        val body = JSONObject()
        changes.forEach { (key, value) -> body.put(key, if (value == true) 1 else 0) }
        val response = authenticatedPostJson("/json/device/${pathSegment(deviceId)}/push_cfg", body)
        ensureApiSuccess(response)
        val verified = loadPushConfig(deviceId)
        val received = verified.toPushFieldMap()
        val mismatches = changes.filter { (key, value) -> received[key] != value }
        require(mismatches.isEmpty()) { "StarLine принял запрос, но не подтвердил категории: ${mismatches.keys.joinToString()}." }
        verified
    }

    override suspend fun loadSimTariffs(deviceId: String): StarLineSimTariffCatalog = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureSession()
        val root = authenticatedGet("/json/v1/device/${pathSegment(deviceId)}/tariffs")
        ensureApiSuccess(root)
        val data = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root
        val tariffsRoot = data.optJSONObject("tariffs") ?: data
        fun parseTariff(item: JSONObject): StarLineTariffOption = StarLineTariffOption(
            id = firstString(item, "id"),
            code = firstString(item, "code"),
            name = firstString(item, "name"),
            description = firstString(item, "description"),
            price = firstInt(item, "price"),
            startsAtEpochSeconds = firstLong(item, "start", "startDate"),
            endsAtEpochSeconds = firstLong(item, "end", "endDate")
        )
        fun parseTariffs(array: JSONArray?): List<StarLineTariffOption> = buildList {
            for (index in 0 until (array?.length() ?: 0)) {
                val item = array?.optJSONObject(index) ?: continue
                add(parseTariff(item))
            }
        }
        // The official 3.9.2692 SDK models both `active` and `supported`
        // as per-slot arrays. Each entry contains slot + options + source.
        val activeRoot = tariffsRoot.optJSONArray("active")
        val active = buildList {
            for (index in 0 until (activeRoot?.length() ?: 0)) {
                val slotObject = activeRoot?.optJSONObject(index) ?: continue
                val activeArray = slotObject.optJSONArray("options")
                    ?: slotObject.optJSONArray("tariffs")
                if (activeArray != null) addAll(parseTariffs(activeArray))
                else {
                    val activeObject = slotObject.optJSONObject("active")
                        ?: slotObject.optJSONObject("tariff")
                    if (activeObject != null) add(parseTariff(activeObject))
                }
            }
        }
        val supportedRoot = tariffsRoot.optJSONArray("supported")
        val supported = buildList {
            for (index in 0 until (supportedRoot?.length() ?: 0)) {
                val slotObject = supportedRoot?.optJSONObject(index) ?: continue
                val slot = firstInt(slotObject, "slot") ?: continue
                val methods = (slotObject.optJSONArray("source") ?: slotObject.optJSONArray("connection_methods"))
                    ?.let { arr -> (0 until arr.length()).mapNotNull { index -> arr.optString(index).takeIf { it.isNotBlank() } } }
                    .orEmpty()
                add(StarLineSimTariffSlot(slot, parseTariffs(slotObject.optJSONArray("options") ?: slotObject.optJSONArray("tariffs")), methods))
            }
        }
        StarLineSimTariffCatalog(active, supported, Instant.now().epochSecond)
    }

    override suspend fun connectSimTariff(
        deviceId: String,
        slot: Int,
        phoneNumber: String,
        tariffOptionId: String
    ): StarLineTariffConnectResult = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        require(slot in 1..2) { "Номер SIM-слота должен быть 1 или 2." }
        val normalizedPhone = phoneNumber.trim()
        require(normalizedPhone.isNotBlank() && normalizedPhone.length <= 32) {
            "Для выбранного слота укажи действующий номер SIM-карты."
        }
        require(tariffOptionId.isNotBlank()) { "Не выбран тариф из актуального каталога StarLine." }
        ensureDeviceWritable(deviceId)
        ensureSession()

        // Re-read the current catalogue immediately before the state-changing
        // request. Never accept a stale/injected tariff identifier from UI.
        val currentCatalog = loadSimTariffs(deviceId)
        val currentSlot = currentCatalog.supportedSlots.firstOrNull { it.slot == slot }
            ?: throw StarLineApiException("StarLine не подтвердил наличие SIM$slot для подключения тарифа.")
        val selected = currentSlot.tariffs.firstOrNull { it.id == tariffOptionId }
            ?: throw StarLineApiException("Выбранный тариф больше не доступен для SIM$slot. Обнови список предложений.")
        require(selected.price != null && selected.price >= 0) {
            "StarLine не передал цену выбранного тарифа. Подключение заблокировано до получения полной стоимости."
        }

        // The official app's ConnectTariffRequest is {slot, phone_number,
        // discount_code}; its discount_code is SupportedTariff.id (optionId).
        val request = JSONObject()
            .put("slot", slot)
            .put("phone_number", normalizedPhone)
            .put("discount_code", tariffOptionId)
        val response = authenticatedPostJson(
            "/json/v1/device/${pathSegment(deviceId)}/tariffs/connect",
            request
        )
        ensureApiSuccess(response)
        val result = response.optJSONObject("result")
        val error = response.optJSONObject("error")
        val payload = result ?: error
            ?: throw StarLineApiException("StarLine принял запрос тарифа без результата. Не повторяй запрос; обнови состояние SIM и проверь статус у оператора.")
        val statusRaw = firstString(payload, "status")
        val state = when (statusRaw?.uppercase()) {
            "NONE" -> StarLineTariffConnectionState.NONE
            "PENDING" -> StarLineTariffConnectionState.PENDING
            "SUCCESS" -> StarLineTariffConnectionState.SUCCESS
            "ERROR" -> StarLineTariffConnectionState.ERROR
            else -> StarLineTariffConnectionState.UNKNOWN
        }
        val message = firstString(payload, "message", "description", "error_description", "codestring")
            ?: firstString(response, "codestring")
        val parsed = StarLineTariffConnectResult(
            state = if (error != null && result == null && state == StarLineTariffConnectionState.UNKNOWN) StarLineTariffConnectionState.ERROR else state,
            slot = firstInt(payload, "slot") ?: slot,
            tariffOptionId = firstString(payload, "discount_code", "tariff_id") ?: tariffOptionId,
            requestId = firstString(payload, "request_id"),
            statusAtEpochSeconds = firstLong(payload, "status_ts"),
            message = message
        )
        if (parsed.state == StarLineTariffConnectionState.UNKNOWN) {
            throw StarLineApiException(
                "StarLine вернул неизвестный статус подключения тарифа${parsed.requestId?.let { " (заявка $it)" } ?: ""}. Не отправляй запрос повторно; сначала проверь состояние SIM."
            )
        }
        if (parsed.state == StarLineTariffConnectionState.ERROR) {
            throw StarLineApiException(parsed.message ?: "StarLine отклонил подключение тарифа.")
        }
        parsed
    }

    override suspend fun loadObdReport(deviceId: String, forceRefresh: Boolean): StarLineObdReport = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        val now = Instant.now().epochSecond
        val cached = cachedObdReport
        if (!forceRefresh && cached != null && cachedObdDeviceId == deviceId && now - cachedObdFetchedAtEpochSeconds < OBD_CACHE_TTL_SECONDS) {
            return@withContext cached
        }
        // Explicit user refresh bypasses NovaDrive's three-hour local cache. OBD
        // requires two API requests, so prevent repeated taps from exhausting quota.
        if (forceRefresh) {
            val previousRequestAt = synchronized(lastForcedObdRequestsByDevice) {
                val previous = lastForcedObdRequestsByDevice[deviceId]
                if (previous == null || now - previous >= OBD_MANUAL_REFRESH_COOLDOWN_SECONDS) {
                    lastForcedObdRequestsByDevice[deviceId] = now
                    null
                } else previous
            }
            if (previousRequestAt != null && now - previousRequestAt < OBD_MANUAL_REFRESH_COOLDOWN_SECONDS) {
                val waitSeconds = OBD_MANUAL_REFRESH_COOLDOWN_SECONDS - (now - previousRequestAt)
                throw StarLineApiException("Повторный запрос OBD пока не отправлен, чтобы не расходовать лимит API. Подожди ещё $waitSeconds сек.")
            }
        }
        // StarLine may still return its latest server-side OBD snapshot; this does not
        // force the alarm unit to start a new ECU diagnostic session.
        ensureSession()

        var paramsRoot: JSONObject? = null
        var errorsRoot: JSONObject? = null
        var paramsError: String? = null
        var errorsError: String? = null
        try {
            paramsRoot = authenticatedGet("/json/v1/device/${pathSegment(deviceId)}/obd_params")
            ensureApiSuccess(paramsRoot!!)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            paramsError = failure.message ?: "Не удалось получить OBD-параметры."
        }
        try {
            errorsRoot = authenticatedGet("/json/v1/device/${pathSegment(deviceId)}/obd_errors")
            ensureApiSuccess(errorsRoot!!)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            errorsError = failure.message ?: "Не удалось получить список DTC."
        }
        if (paramsRoot == null && errorsRoot == null) {
            throw StarLineApiException(
                listOfNotNull(paramsError, errorsError).distinct().joinToString("; ").ifBlank { "StarLine не вернул OBD-данные." }
            )
        }

        val paramsData = paramsRoot?.let { it.optJSONObject("data") ?: it.optJSONObject("result") ?: it }
        val obd = paramsData?.optJSONObject("obd_params") ?: paramsData?.optJSONObject("obd")
        if (paramsRoot != null && obd == null) {
            paramsError = "Ответ получен, но структура obd_params не распознана. Нужен обезличенный пример ответа A97."
        }
        val fuel = obd?.optJSONObject("fuel")
        val mileage = obd?.optJSONObject("mileage")
        val errorMetric = obd?.optJSONObject("errors")
        val fuelType = firstString(fuel, "type")?.lowercase()
        val fuelUnit = when (fuelType) {
            "percents" -> "%"
            "liters" -> "л"
            else -> null
        }
        val errorsData = errorsRoot?.let { it.optJSONObject("data") ?: it.optJSONObject("result") ?: it }
        val rawErrors = errorsData?.optJSONArray("obd_errors")
            ?: errorsData?.optJSONArray("errors")
        if (errorsRoot != null && rawErrors == null) {
            errorsError = "Ответ получен, но массив obd_errors не найден. Это нельзя трактовать как отсутствие ошибок; нужна обезличенная структура ответа A97."
        }
        val dtcs = buildList {
            for (index in 0 until (rawErrors?.length() ?: 0)) {
                val item = rawErrors?.optJSONObject(index) ?: continue
                val descriptions = item.optJSONObject("descriptions")
                add(
                    StarLineObdError(
                        code = firstString(item, "error", "code", "dtc"),
                        occurredAtEpochSeconds = firstLong(item, "error_ts", "timestamp", "ts"),
                        descriptionRu = firstString(descriptions, "ru"),
                        descriptionEn = firstString(descriptions, "en"),
                        warningLevel = firstInt(item, "warning_level")
                    )
                )
            }
        }.distinctBy { it.code to it.occurredAtEpochSeconds }

        val report = StarLineObdReport(
            fuel = fuel?.let {
                StarLineObdMetric(
                    value = firstDouble(it, "val", "value"),
                    unit = fuelUnit,
                    updatedAtEpochSeconds = firstLong(it, "ts", "timestamp")
                )
            },
            mileage = mileage?.let {
                StarLineObdMetric(
                    value = firstDouble(it, "val", "value"),
                    unit = "км",
                    updatedAtEpochSeconds = firstLong(it, "ts", "timestamp")
                )
            },
            errorCount = firstDouble(errorMetric, "val", "value")?.toInt(),
            errorCountUpdatedAtEpochSeconds = firstLong(errorMetric, "ts", "timestamp"),
            errors = dtcs,
            minimumFirmwareVersion = paramsData?.optJSONObject("requirements")?.let { firstString(it, "min_version") },
            paramsAvailable = paramsRoot != null && obd != null,
            errorListAvailable = errorsRoot != null && rawErrors != null,
            paramsError = paramsError,
            errorsError = errorsError,
            fetchedAtEpochSeconds = now
        )
        cachedObdDeviceId = deviceId
        cachedObdReport = report
        cachedObdFetchedAtEpochSeconds = now
        report
    }

    override suspend fun loadTrack(
        deviceId: String,
        beginEpochSeconds: Long,
        endEpochSeconds: Long
    ): StarLineTrack = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        require(beginEpochSeconds > 0L && endEpochSeconds > beginEpochSeconds) { "Период маршрута задан неверно." }
        require(endEpochSeconds - beginEpochSeconds <= MAX_TRACK_RANGE_SECONDS) {
            "За один запрос можно загрузить не более 24 часов маршрута. Выбери один день."
        }
        val cacheKey = "$deviceId:$beginEpochSeconds:$endEpochSeconds"
        val now = Instant.now().epochSecond
        val cached = cachedTrack
        if (cached != null && cachedTrackKey == cacheKey && now - cachedTrackFetchedAtEpochSeconds < TRACK_CACHE_TTL_SECONDS) {
            return@withContext cached
        }
        ensureSession()
        val response = authenticatedPostJson(
            "/json/v1/device/${pathSegment(deviceId)}/ways",
            JSONObject()
                .put("begin", beginEpochSeconds)
                .put("end", endEpochSeconds)
                .put("split_way", false),
            timeoutSeconds = TRACK_REQUEST_TIMEOUT_SECONDS
        )
        ensureApiSuccess(response)
        val data = response.optJSONObject("data") ?: response.optJSONObject("result") ?: response
        // StarLine 3.9.2692's own track models serialize DataNode as
        // t/y/x/s/i and StopNode as t/y/x/s/i/type/waiting_time.
        val normalized = StarLineTrackPayloadMapper.map(data)
        val track = StarLineTrack(
            points = normalized,
            beginEpochSeconds = beginEpochSeconds,
            endEpochSeconds = endEpochSeconds,
            distanceKm = firstDouble(data, "distance_km", "mileage_km"),
            durationSeconds = firstLong(data, "duration_seconds", "duration_sec", "travel_time_seconds"),
            fetchedAtEpochSeconds = now
        )
        cachedTrackKey = cacheKey
        cachedTrack = track
        cachedTrackFetchedAtEpochSeconds = now
        track
    }

    override suspend fun loadComfortOptions(deviceId: String): List<String> =
        loadSmartComfortOptions(deviceId).mapNotNull { it.name }.distinct().take(50)

    override suspend fun saveRemoteStartSettings(
        deviceId: String,
        settings: StarLineRemoteStartSettings
    ): StarLineRemoteStartSettings = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureDeviceWritable(deviceId)
        settings.warmUp?.let { require(it in 1..4) { "Время прогрева должно соответствовать одному из режимов StarLine: 10, 20, 30 минут или без ограничения." } }
        settings.periodStart?.let { value ->
            require(value == 0 || value in 2..24) { "Периодический запуск должен быть выключен (0) или установлен от 2 до 24 часов." }
        }
        settings.tempStart?.let { value ->
            require(value == 0 || value in -27..-3) { "Порог температуры должен быть 0 (выключено) или от −27 до −3 °C." }
        }
        settings.batteryStart?.let { value ->
            if (value != 0.0) {
                val min = settings.batteryStartMin ?: 11.7
                val max = settings.batteryStartMax ?: 12.3
                require(value in min..max) { "Порог напряжения должен быть от $min до $max В для этого устройства." }
            }
        }
        require(settings.timers.all { timer ->
            (timer.hour == null || timer.hour in 0..23) &&
                (timer.minute == null || timer.minute in 0..59) &&
                timer.weekdays.all { day -> day in 1..7 } &&
                (!timer.active || (timer.hour != null && timer.minute != null && timer.weekdays.isNotEmpty()))
        }) {
            "Для активного таймера укажи корректное время и хотя бы один день недели."
        }
        ensureSession()
        val body = JSONObject()
        settings.enabled?.let { body.put("enabled", it) }
        settings.warmUp?.let { body.put("warm_up", it) }
        settings.periodStart?.let { body.put("period_start", it) }
        settings.tempStart?.let { body.put("temp_start", it) }
        settings.batteryStart?.let { body.put("battery_start", it) }
        // clock_start is retained for display, but its semantics are not typed
        // by the public settings contract; never write it back unchanged.
        if (settings.timersSpecified) {
            body.put("timers", JSONArray().apply {
                settings.timers.forEach { timer ->
                    put(JSONObject()
                        .put("active", timer.active)
                        .put("hour", timer.hour ?: JSONObject.NULL)
                        .put("min", timer.minute ?: JSONObject.NULL)
                        .put("wday", JSONArray(timer.weekdays)))
                }
            })
        }
        require(body.length() > 0) { "Нет параметров автозапуска для сохранения." }
        val remoteStartPath = settingsWritePath(deviceId, "remote_start")
        val response = authenticatedPostJson(remoteStartPath, body)
        ensureApiSuccess(response)
        val verified = loadDeviceSettings(deviceId).remoteStartSettings
            ?: throw StarLineApiException("StarLine принял запрос автозапуска, но не вернул настройки для проверки.")
        require(remoteStartMatches(settings, verified)) { "StarLine не подтвердил все изменённые параметры автозапуска. Проверь настройки в официальном приложении." }
        verified
    }

    override suspend fun saveSensorSettings(
        deviceId: String,
        settings: StarLineSensorSettings
    ): StarLineSensorSettings = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureDeviceWritable(deviceId)
        listOfNotNull(settings.shockLight, settings.shockHeavy, settings.tiltSensitivity).forEach {
            require(it in 0..14) { "Чувствительность датчиков должна быть от 0 до 14 по шкале StarLine." }
        }
        ensureSession()
        val body = JSONObject()
        settings.shockLight?.let { body.put("shock_light", it) }
        settings.shockHeavy?.let { body.put("shock_heavy", it) }
        settings.tiltSensitivity?.let { body.put("tilt_sens", it) }
        require(body.length() > 0) { "Нет параметров датчиков для сохранения." }
        val sensorPath = settingsWritePath(deviceId, "shock_sens")
        val response = authenticatedPostJson(sensorPath, body)
        ensureApiSuccess(response)
        val verified = loadDeviceSettings(deviceId).sensorSettings
            ?: throw StarLineApiException("StarLine принял запрос датчиков, но не вернул настройки для проверки.")
        require(sensorSettingsMatch(settings, verified)) { "StarLine не подтвердил значения чувствительности. Проверь настройки в официальном приложении." }
        verified
    }

    override suspend fun loadSmartComfortOptions(deviceId: String): List<StarLineSmartComfortOption> = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureSession()
        val root = authenticatedGet("/json/v1/device/${pathSegment(deviceId)}/supported_comfort_options")
        ensureApiSuccess(root)
        parseSmartComfortOptions(root)
    }

    override suspend fun saveSmartComfortOptions(
        deviceId: String,
        options: List<StarLineSmartComfortOption>
    ): List<StarLineSmartComfortOption> = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureDeviceWritable(deviceId)
        require(options.isNotEmpty()) { "Список опций умного комфорта пуст." }
        ensureSession()

        // The official StarLine 3.9.2692 client builds UpdateSmartComfortOptionsItem
        // from changed options only. Sending the whole stale snapshot can overwrite
        // unrelated settings or make an unchanged modifier (for example eng_climate_cfg)
        // fail read-back verification. Re-read and diff immediately before writing.
        val before = loadSmartComfortOptions(deviceId)
        val beforeById = before.associateBy { it.id }
        val changed = options.filter { requested ->
            val current = beforeById[requested.id]
                ?: throw StarLineApiException("Опция ${requested.name ?: requested.id} больше не объявлена этим A97. Обнови список; запрос не отправлен.")
            requested.enabled != current.enabled || requested.modifier?.value != current.modifier?.value
        }
        if (changed.isEmpty()) return@withContext before

        val modifierChangedIds = changed.filter { requested ->
            requested.modifier?.value != beforeById[requested.id]?.modifier?.value
        }.map { it.id }.toSet()
        val body = JSONObject().put("comfort_options", JSONArray().apply {
            changed.forEach { option ->
                require(option.id.isNotBlank()) { "У опции умного комфорта отсутствует идентификатор." }
                val item = JSONObject().put("id", option.id).put("enabled", option.enabled)
                if (option.id in modifierChangedIds) {
                    val value = option.modifier?.value
                        ?: throw StarLineApiException("Для изменения ${option.name ?: option.id} отсутствует числовое значение modifier. Запрос не отправлен.")
                    val bounds = option.modifier
                    bounds.min?.let { require(value >= it) { "Значение ${option.name} ниже минимума StarLine." } }
                    bounds.max?.let { require(value <= it) { "Значение ${option.name} выше максимума StarLine." } }
                    bounds.step?.let { step ->
                        require(step > 0) { "Для ${option.name} сервер передал некорректный шаг настройки." }
                        bounds.min?.let { min -> require((value - min) % step == 0) { "Значение ${option.name} не соответствует шагу $step." } }
                    }
                    item.put("modifier", JSONObject().put("value", value))
                }
                put(item)
            }
        })
        val response = authenticatedPostJson("/json/v1/device/${pathSegment(deviceId)}/put_comfort_options", body)
        ensureApiSuccess(response)
        val verified = loadSmartComfortOptions(deviceId)
        val verifiedById = verified.associateBy { it.id }
        val mismatches = changed.filter { requested ->
            val actual = verifiedById[requested.id]
            val current = beforeById[requested.id]
            actual == null ||
                (requested.enabled != current?.enabled && actual.enabled != requested.enabled) ||
                (requested.id in modifierChangedIds && actual.modifier?.value != requested.modifier?.value)
        }
        require(mismatches.isEmpty()) {
            "StarLine не подтвердил изменённые опции умного комфорта: ${mismatches.map { it.name ?: it.id }.joinToString()}. Другие изменения не повторяй автоматически; перечитай настройки устройства."
        }
        verified
    }

    private fun parseSmartComfortOptions(root: JSONObject): List<StarLineSmartComfortOption> {
        val data = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root
        val array = data.optJSONArray("comfort_options") ?: data.optJSONArray("options") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = firstString(item, "id") ?: continue
                val modifier = item.optJSONObject("modifier")
                val presentation = smartComfortOptionPresentation(id)
                add(StarLineSmartComfortOption(
                    id = id,
                    group = firstString(item, "group")?.let(::localizedComfortGroup) ?: presentation.second,
                    name = firstString(item, "name", "title")?.takeIf { it != id } ?: presentation.first,
                    enabled = firstBoolean(item, "enabled") ?: false,
                    modifier = modifier?.let { StarLineComfortModifier(
                        value = firstInt(it, "value"),
                        type = firstString(it, "type"),
                        min = firstInt(it, "min"),
                        max = firstInt(it, "max"),
                        step = firstInt(it, "step")
                    ) }
                ))
            }
        }.take(100)
    }

    private fun smartComfortOptionPresentation(id: String): Pair<String, String?> = when (id) {
        // Labels are transcribed from the Russian smart_comfort_options_library
        // bundled with the supplied StarLine 3.9.2692 app. Availability is never
        // inferred from this label map: only /supported_comfort_options enables a control.
        "eng_seat_heater" -> "Подогрев сидений" to "Сиденья"
        "eng_seat_cooler" -> "Вентиляция сидений" to "Сиденья"
        "eng_steering_wheel_heater" -> "Подогрев руля" to "Руль"
        "eng_window_mirror_heater" -> "Обогрев стёкол и зеркал" to "Стёкла и зеркала"
        "eng_climate_cfg" -> "Температура климатической системы" to "Климат"
        "eng_climate_cfg_auto" -> "Автоматический режим климата" to "Климат"
        else -> id.replace('_', ' ').replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() } to null
    }

    private fun localizedComfortGroup(group: String): String = when (group.lowercase(Locale.ROOT)) {
        "seats", "seat" -> "Сиденья"
        "climate" -> "Климат"
        "windows", "glass" -> "Стёкла и зеркала"
        else -> group
    }

    private fun parseRemoteStartSettings(json: JSONObject?): StarLineRemoteStartSettings? {
        if (json == null) return null
        val timers = json.optJSONArray("timers") ?: JSONArray()
        val parsedTimers = buildList {
            for (index in 0 until timers.length()) {
                val timer = timers.optJSONObject(index) ?: continue
                val weekdays = timer.optJSONArray("wday")?.let { array ->
                    (0 until array.length()).mapNotNull { day -> array.optInt(day).takeIf { it in 1..7 } }
                }.orEmpty()
                add(StarLineRemoteStartTimer(
                    active = firstBoolean(timer, "active") ?: false,
                    hour = firstInt(timer, "hour"),
                    minute = firstInt(timer, "min", "minute"),
                    weekdays = weekdays
                ))
            }
        }
        return StarLineRemoteStartSettings(
            batteryStart = firstDouble(json, "battery_start"),
            batteryStartMin = firstDouble(json, "battery_start_min"),
            batteryStartMax = firstDouble(json, "battery_start_max"),
            clockStart = firstInt(json, "clock_start"),
            enabled = firstBoolean(json, "enabled"),
            exists = firstBoolean(json, "is_exists", "exists"),
            nextStart = firstInt(json, "next_start"),
            periodStart = firstInt(json, "period_start"),
            tempStart = firstInt(json, "temp_start"),
            warmUp = firstInt(json, "warm_up"),
            timers = parsedTimers,
            timersSpecified = json.has("timers") && json.opt("timers") is JSONArray
        )
    }

    private fun parseSensorSettings(json: JSONObject?): StarLineSensorSettings? {
        if (json == null) return null
        return StarLineSensorSettings(
            shockLight = firstInt(json, "shock_light"),
            shockHeavy = firstInt(json, "shock_heavy"),
            tiltSensitivity = firstInt(json, "tilt_sens")
        )
    }

    private fun remoteStartMatches(requested: StarLineRemoteStartSettings, actual: StarLineRemoteStartSettings): Boolean =
        (requested.enabled == null || requested.enabled == actual.enabled) &&
            (requested.warmUp == null || requested.warmUp == actual.warmUp) &&
            (requested.periodStart == null || requested.periodStart == actual.periodStart) &&
            (requested.tempStart == null || requested.tempStart == actual.tempStart) &&
            (requested.batteryStart == null || requested.batteryStart == actual.batteryStart) &&
            (!requested.timersSpecified || (actual.timersSpecified && requested.timers == actual.timers))

    private fun sensorSettingsMatch(requested: StarLineSensorSettings, actual: StarLineSensorSettings): Boolean =
        (requested.shockLight == null || requested.shockLight == actual.shockLight) &&
            (requested.shockHeavy == null || requested.shockHeavy == actual.shockHeavy) &&
            (requested.tiltSensitivity == null || requested.tiltSensitivity == actual.tiltSensitivity)

    private fun StarLinePushConfig.toPushFieldMap(): Map<String, Boolean?> = mapOf(
        "alarm" to alarm, "arb_off" to antiHijackOff, "arb_on" to antiHijackOn,
        "arm_off" to disarm, "arm_on" to arm, "balance" to lowBalance,
        "common" to general, "ign_off" to engineOff, "ign_on" to engineStart,
        "out_off" to extraChannelOff, "out_on" to extraChannelOn,
        "smart_push" to smartReminders, "control_channel" to communication,
        "parking_pay" to parking, "reminders" to reminders,
        "geofences" to geofences, "reed" to reed
    )

    private suspend fun loadEventDescriptions(): Map<Pair<Int, Int>, String> {
        cachedEventDescriptions?.let { return it }
        val root = authenticatedGet("/json/v3/library/events")
        ensureApiSuccess(root)
        val data = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root
        val descriptions = data.optJSONArray("eventDescriptions")
            ?: data.optJSONArray("event_descriptions")
            ?: data.optJSONArray("events")
            ?: JSONArray()
        val result = buildMap {
            for (index in 0 until descriptions.length()) {
                val item = descriptions.optJSONObject(index) ?: continue
                val group = firstInt(item, "group_id", "groupId") ?: continue
                val code = firstInt(item, "code", "type") ?: continue
                val title = firstString(item, "desc", "title", "name", "description") ?: continue
                put(group to code, title)
            }
        }
        cachedEventDescriptions = result
        return result
    }

    private fun flattenSafeSettings(root: JSONObject?, section: String): List<StarLineSettingValue> {
        if (root == null) return emptyList()
        val result = mutableListOf<StarLineSettingValue>()
        fun visit(value: Any?, path: String, depth: Int) {
            if (depth > 6 || result.size >= 200) return
            when (value) {
                is JSONObject -> {
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val normalized = key.lowercase()
                        if (listOf("password", "passwd", "secret", "token", "pin", "code", "imei", "serial", "phone", "tel", "imsi", "iccid").any { it in normalized }) continue
                        visit(value.opt(key), if (path.isBlank()) key else "$path.$key", depth + 1)
                    }
                }
                is JSONArray -> {
                    for (index in 0 until minOf(value.length(), 40)) {
                        visit(value.opt(index), "$path[$index]", depth + 1)
                    }
                }
                is String -> if (value.isNotBlank() && value.length <= 240) {
                    result += StarLineSettingValue(section, path, value, StarLineSettingValueType.TEXT)
                }
                is Number -> result += StarLineSettingValue(section, path, value.toString(), StarLineSettingValueType.NUMBER)
                is Boolean -> result += StarLineSettingValue(section, path, value.toString(), StarLineSettingValueType.BOOLEAN)
                else -> Unit
            }
        }
        visit(root, "", 0)
        return result
    }


    private fun humanizeSettingsSection(key: String): String = key
        .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .replace('_', ' ')
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

    /** StarLine v3 position objects use x=longitude and y=latitude, as in device state. */

    private fun parsePushConfig(root: JSONObject): StarLinePushConfig {
        fun read(vararg keys: String): Boolean? = firstBoolean(root, *keys)
        return StarLinePushConfig(
            alarm = read("alarm"),
            antiHijackOff = read("arb_off", "arbOff"),
            antiHijackOn = read("arb_on", "arbOn"),
            disarm = read("arm_off", "armOff"),
            arm = read("arm_on", "armOn"),
            lowBalance = read("balance"),
            general = read("common"),
            engineOff = read("ign_off", "ignOff"),
            engineStart = read("ign_on", "ignOn"),
            extraChannelOff = read("out_off", "outOff"),
            extraChannelOn = read("out_on", "outOn"),
            smartReminders = read("smart_push", "smartPush"),
            communication = read("control_channel", "controlChannel"),
            parking = read("parking_pay", "parkingPay"),
            reminders = read("reminders"),
            geofences = read("geofences"),
            reed = read("reed")
        )
    }

    private fun extractComfortOptionNames(raw: Any?): List<String> = when (raw) {
        is JSONArray -> (0 until raw.length()).flatMap { index ->
            when (val item = raw.opt(index)) {
                is JSONObject -> {
                    val title = firstString(item, "title", "name", "desc", "description")
                    if (title != null) listOf(title) else {
                        val key = firstString(item, "key", "type", "id")
                        key?.let { listOf(humanizeComfortOption(it)) }.orEmpty()
                    }
                }
                is String -> listOf(humanizeComfortOption(item))
                else -> emptyList()
            }
        }
        is JSONObject -> {
            val titled = firstString(raw, "title", "name", "desc", "description")
            if (titled != null) listOf(titled) else {
                raw.keys().asSequence().filter { key ->
                    val value = raw.opt(key)
                    value == true || (value is Number && value.toInt() == 1)
                }.map(::humanizeComfortOption).toList()
            }
        }
        is String -> listOf(humanizeComfortOption(raw))
        else -> emptyList()
    }

    private fun humanizeComfortOption(key: String): String = when (key.lowercase()) {
        "steering_wheel_heating", "steering_wheel_heat", "wheel_heating" -> "Обогрев руля"
        "seat_heating", "seats_heating", "seat_heat" -> "Обогрев сидений"
        "seat_ventilation", "seats_ventilation" -> "Вентиляция сидений"
        "windshield_heating", "front_window_heating" -> "Обогрев лобового стекла"
        "rear_window_heating", "rear_defrost" -> "Обогрев заднего стекла"
        "mirror_heating" -> "Обогрев зеркал"
        "climate", "climate_control" -> "Климат-контроль"
        else -> key.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    private fun extractDeviceControlKeys(root: JSONObject?): List<String> {
        if (root == null) return emptyList()
        val device = root.optJSONObject("device")
        val data = root.optJSONObject("data")
        val candidates = listOfNotNull(
            device?.optJSONObject("info")?.opt("controls"),
            root.optJSONObject("info")?.opt("controls"),
            root.opt("controls"),
            data?.optJSONObject("device")?.optJSONObject("info")?.opt("controls"),
            data?.optJSONObject("info")?.opt("controls"),
            data?.opt("controls")
        )
        return candidates.firstNotNullOfOrNull { raw -> extractControlKeys(raw).takeIf { it.isNotEmpty() } }
            .orEmpty()
    }

    private fun extractControlKeys(raw: Any?): List<String> = when (raw) {
        is JSONArray -> readControlTypes(raw).filterNot { it.lowercase() in CONTROL_LIBRARY_METADATA_KEYS }
        is JSONObject -> raw.keys().asSequence().filter { key ->
            key.isNotBlank() && key.lowercase() !in CONTROL_LIBRARY_METADATA_KEYS &&
                (raw.optJSONObject(key) != null || raw.opt(key) is String || knownControlTitle(key) != null)
        }.distinct().toList()
        else -> emptyList()
    }

    private fun extractControlTitles(root: JSONObject?): Map<String, String> {
        if (root == null) return emptyMap()
        val data = root.optJSONObject("data")
        val deviceInfo = root.optJSONObject("device")?.optJSONObject("info")
            ?: data?.optJSONObject("device")?.optJSONObject("info")
        val rawControls = root.opt("controls")
            ?: data?.opt("controls")
            ?: deviceInfo?.opt("controls")
            ?: root.optJSONObject("info")?.opt("controls")

        if (rawControls is JSONObject) {
            val result = linkedMapOf<String, String>()
            val keys = rawControls.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key.lowercase() in CONTROL_LIBRARY_METADATA_KEYS) continue
                val rawItem = rawControls.opt(key)
                val title = when (rawItem) {
                    is JSONObject -> firstString(rawItem, "title", "localized_title", "name")
                    is String -> rawItem.takeIf { it.isNotBlank() }
                    else -> null
                } ?: knownControlTitle(key) ?: continue
                result[key] = title
            }
            return result
        }
        if (rawControls is JSONArray) {
            return (0 until rawControls.length()).mapNotNull { index ->
                when (val item = rawControls.opt(index)) {
                    is String -> item.takeIf { it.isNotBlank() }?.let { key ->
                        key to (knownControlTitle(key) ?: key)
                    }
                    is JSONObject -> {
                        val key = firstString(item, "type", "key", "value") ?: return@mapNotNull null
                        key to (firstString(item, "title", "localized_title", "name") ?: knownControlTitle(key) ?: key)
                    }
                    else -> null
                }
            }.toMap()
        }

        val commands = root.optJSONObject("library")?.optJSONArray("commands")
            ?: data?.optJSONObject("library")?.optJSONArray("commands")
        if (commands != null) {
            return (0 until commands.length()).mapNotNull { index ->
                val item = commands.optJSONObject(index) ?: return@mapNotNull null
                val key = firstString(item, "key", "type") ?: return@mapNotNull null
                key to (firstString(item, "title", "localized_title", "name") ?: knownControlTitle(key) ?: key)
            }.toMap()
        }
        return emptyMap()
    }

    private fun knownControlTitle(key: String): String? = when (key) {
        "arm" -> "Управление режимом охраны"
        "arm_start" -> "Постановка на охрану"
        "arm_stop" -> "Снятие с охраны"
        "arm_start_quiet" -> "Постановка на охрану бесшумно"
        "arm_stop_quiet" -> "Снятие с охраны бесшумно"
        "arm_quiet" -> "Управление охраной бесшумно"
        "ign" -> "Управление двигателем"
        "ign_start" -> "Запуск двигателя"
        "ign_stop" -> "Выключение двигателя"
        "ign_start_nn" -> "Запуск двигателя на заданное время"
        "poke" -> "Сигнал"
        "call" -> "Звонок на устройство"
        "panic" -> "Включить режим тревоги на 15 секунд"
        "hijack" -> "Управление режимом Антиограбление"
        "valet" -> "Управление сервисным режимом"
        "hfree" -> "Управление режимом Свободные руки"
        "disarm_trunk" -> "Снятие багажника с охраны"
        "getbalance" -> "Запросить баланс SIM-карты"
        "update_position" -> "Запрос координат"
        "motohours_reset" -> "Сброс счётчика моточасов"
        "climate_on" -> "Включить климатическую систему"
        "climate_off" -> "Выключить климатическую систему"
        else -> null
    }

    override suspend fun loadState(deviceId: String, forceFresh: Boolean): StarLineState = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбран StarLine." }
        stateRequestMutex.withLock {
            val now = Instant.now().epochSecond
            val cached = cachedState
            if (!forceFresh && cached != null && cachedStateDeviceId == deviceId &&
                now - cachedStateFetchedAtEpochSeconds < MIN_STATE_REFRESH_INTERVAL_SECONDS
            ) {
                return@withLock cached.copy(isCachedResponse = true)
            }

            ensureSession()
            val root = authenticatedGet("/json/v3/device/${pathSegment(deviceId)}/data")
            ensureApiSuccess(root)
            lastSanitizedSchema = buildSanitizedSchema(root)
            // The official settings SDK chooses legacy or v3 write routes using
            // supported_features.config.xml. The device data endpoint is the
            // authoritative place to refresh this capability for the selected A97.
            val xmlSettingsFlag = readSupportedXmlSettingsFlag(root)
            if (xmlSettingsFlag != null) {
                deviceUsesXmlSettings = deviceUsesXmlSettings + (deviceId to xmlSettingsFlag)
            }
            val mapped = StarLinePayloadMapper.map(root)
            cachedStateDeviceId = deviceId
            cachedState = mapped
            cachedStateFetchedAtEpochSeconds = now
            mapped
        }
    }

    override suspend fun startEngineForMinutes(deviceId: String, minutes: Int): StarLineCommandResult =
        withContext(Dispatchers.IO) {
            require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
            if (minutes !in 5..60) {
                return@withContext StarLineCommandResult(
                    accepted = false,
                    message = "Продолжительность запуска должна быть от 5 до 60 минут."
                )
            }
            ensureDeviceWritable(deviceId)
            commandRequestMutex.withLock {
                val nowMillis = System.currentTimeMillis()
                val debounceKey = commandAttemptKey(deviceId, StarLineCommand.START_ENGINE)
                if (nowMillis - (lastCommandAttemptsByKey[debounceKey] ?: 0L) < COMMAND_DEBOUNCE_MS) {
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Команда запуска недавно отправлялась. Сначала обнови состояние двигателя; повторная отправка не выполняется автоматически."
                    )
                }
                sendEngineCommandLocked(deviceId, StarLineCommand.START_ENGINE, nowMillis, durationMinutes = minutes)
            }
        }

    override suspend fun sendCommand(deviceId: String, command: StarLineCommand): StarLineCommandResult =
        withContext(Dispatchers.IO) {
            require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
            ensureDeviceWritable(deviceId)
            commandRequestMutex.withLock {
                val nowMillis = System.currentTimeMillis()
                val debounceKey = commandAttemptKey(deviceId, command)
                if (nowMillis - (lastCommandAttemptsByKey[debounceKey] ?: 0L) < COMMAND_DEBOUNCE_MS) {
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Эта команда недавно отправлялась. Обнови состояние перед повторной попыткой. Другие команды устройства не блокируются."
                    )
                }
                if (command == StarLineCommand.START_ENGINE || command == StarLineCommand.STOP_ENGINE) {
                    return@withLock sendEngineCommandLocked(deviceId, command, nowMillis)
                }
                if (command !in setOf(StarLineCommand.ARM, StarLineCommand.DISARM)) {
                    return@withLock sendAdvertisedActionLocked(deviceId, command, nowMillis)
                }
                val targetArmed = command == StarLineCommand.ARM
                ensureSession()

                // A fresh read prevents issuing a duplicate command from an old cached state.
                var before = loadState(deviceId, forceFresh = true)
                if (before.isOnline == false) {
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Команда охраны не отправлена: StarLine сообщил, что выбранный блок не в сети.",
                        observedState = before
                    )
                }
                if (before.isArmed == null) {
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "StarLine не передал достоверный флаг охраны. Команда не отправлена.",
                        observedState = before
                    )
                }

                // As with engine control, do not interpret an old GPS `is_move`
                // value as current when arming. Request a fresh position and require
                // a newer timestamp before deciding whether the car is stationary.
                if (targetArmed &&
                    (!StarLinePositionFreshness.isFresh(before, Instant.now().epochSecond) ||
                        StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond) == null)
                ) {
                    val positionResult = sendAdvertisedActionLocked(
                        deviceId = deviceId,
                        command = StarLineCommand.UPDATE_POSITION,
                        nowMillis = nowMillis,
                        confirmationAttemptsOverride = COMMAND_CONFIRMATION_ATTEMPTS
                    )
                    val refreshed = positionResult.observedState
                    if (!positionResult.accepted || !positionResult.confirmed || refreshed == null ||
                        !StarLinePositionFreshness.isFresh(refreshed, Instant.now().epochSecond) ||
                        StarLinePositionFreshness.currentMovement(refreshed, Instant.now().epochSecond) == null
                    ) {
                        return@withLock StarLineCommandResult(
                            accepted = false,
                            message = "Постановка на охрану не отправлена: A97 пока не вернул свежую GPS-точку со статусом движения. Запрос координат: ${positionResult.message}",
                            observedState = refreshed ?: before,
                            requestMayHaveReachedServer = positionResult.requestMayHaveReachedServer
                        )
                    }
                    before = refreshed.copy(
                        isMoving = StarLinePositionFreshness.currentMovement(refreshed, Instant.now().epochSecond)
                    )
                } else if (targetArmed) {
                    before = before.copy(
                        isMoving = StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond)
                    )
                }

                // Keep an unresolved command lock in encrypted storage so an app restart
                // cannot make a second tap resend a command whose acknowledgement was lost.
                val pendingTarget = vault.get(pendingArmTargetKey(deviceId))?.toBooleanStrictOrNull()
                val pendingAt = vault.get(pendingArmAtKey(deviceId))?.toLongOrNull() ?: 0L
                when (StarLinePendingCommandGuard.evaluate(
                    currentArmed = before.isArmed,
                    pendingTarget = pendingTarget,
                    pendingAtMillis = pendingAt,
                    nowMillis = nowMillis,
                    timeoutMillis = COMMAND_PENDING_TIMEOUT_MS
                )) {
                    PendingArmDecision.NONE -> Unit
                    PendingArmDecision.RESOLVED -> clearPendingArmCommand(deviceId)
                    PendingArmDecision.UNKNOWN_STATE -> return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Предыдущий запрос охраны остаётся неподтверждённым: A97 не вернул состояние охраны. NovaDrive не отправит повторную команду, пока состояние не станет известно.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                    PendingArmDecision.BLOCK_RETRY -> return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Предыдущий запрос охраны ещё не разрешён. NovaDrive не отправит повторную команду, пока не увидит результат или не истечёт защитный интервал. Обнови состояние A97 позже.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                    PendingArmDecision.EXPIRED -> {
                        // A fresh snapshot still shows the old state after the lock window.
                        // A new send still requires a separate user confirmation in the UI.
                        clearPendingArmCommand(deviceId)
                    }
                }

                if (before.isArmed == targetArmed) {
                    return@withLock StarLineCommandResult(
                        accepted = true,
                        confirmed = true,
                        message = if (targetArmed) "Охрана уже включена." else "Охрана уже выключена.",
                        observedState = before,
                        wasAlreadyInTargetState = true
                    )
                }

                if (targetArmed && (before.isMoving != false || before.anyDoorOpen != false || before.hoodOpen != false || before.trunkOpen != false)) {
                    val reasons = buildList {
                        if (before.isMoving == true) add("автомобиль движется")
                        else if (before.isMoving == null) add("нет подтверждения, что автомобиль стоит")
                        if (before.anyDoorOpen == true) add("открыта дверь")
                        else if (before.anyDoorOpen == null) add("неизвестно состояние дверей")
                        if (before.hoodOpen == true) add("открыт капот")
                        else if (before.hoodOpen == null) add("неизвестно состояние капота")
                        if (before.trunkOpen == true) add("открыт багажник")
                        else if (before.trunkOpen == null) add("неизвестно состояние багажника")
                    }
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Постановка на охрану заблокирована проверкой безопасности: ${reasons.joinToString()}. Команда не отправлена.",
                        observedState = before
                    )
                }

                val requiredAlias = if (targetArmed) "arm_start" else "arm_stop"
                // loadControls() combines device.info.controls, controls[].type and
                // the controls library requested for this device. It does not consult
                // data.functions, which is a separate API-capability list.
                var controlsLibraryError: String? = null
                val libraryControls = try {
                    loadControls(deviceId)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    controlsLibraryError = error.message ?: error::class.java.simpleName
                    emptyList()
                }
                val advertised = libraryControls.map { it.key }.toSet()
                val wireCommand = StarLineCommandProtocol.resolveArmCommand(targetArmed, advertised)
                if (wireCommand == null) {
                    val detail = if (controlsLibraryError != null) {
                        "Не удалось получить отдельный каталог ctrls_library: $controlsLibraryError."
                    } else {
                        "Список controls конкретного A97 и ctrls_library не содержат $requiredAlias или общий ключ arm."
                    }
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "$detail Команда не отправлена. Сначала обнови каталог доступных команд в настройках StarLine.",
                        observedState = before
                    )
                }

                // The control alias is the allow-list, not necessarily the wire type.
                // Current independent StarLine client pattern: ARM uses type=arm,
                // arm=1 after arm_start is advertised; DISARM uses type=arm_stop,
                // arm_stop=1 after arm_stop is advertised. Generic arm=0 is a
                // fallback only when the device exposes only the generic control.
                val payload = JSONObject()
                    .put("type", wireCommand.type)
                    .put(wireCommand.valueField, wireCommand.value)

                val commandAttemptAt = System.currentTimeMillis()
                lastCommandAttemptsByKey[commandAttemptKey(deviceId, command)] = commandAttemptAt
                vault.put(pendingArmTargetKey(deviceId), targetArmed.toString())
                vault.put(pendingArmAtKey(deviceId), commandAttemptAt.toString())
                val response = try {
                    authenticatedPostJson("/json/v1/device/${pathSegment(deviceId)}/set_param", payload)
                } catch (cancelled: CancellationException) {
                    // Do not swallow structured concurrency cancellation. Keep the pending
                    // marker because the HTTP request may already have left the device.
                    throw cancelled
                } catch (error: Exception) {
                    cachedState = null
                    cachedStateDeviceId = null
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Не удалось надёжно прочитать ответ отправки. Запрос мог дойти до StarLine; не повторяй его сразу. Сначала обнови состояние A97. (${error.message ?: "неизвестная ошибка"})",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                }
                try {
                    ensureCommandAccepted(response)
                } catch (rejected: StarLineApiException) {
                    // A non-standard/negative acknowledgement does not prove that the
                    // server did not queue the request. Keep the persisted lock and require
                    // a fresh state read before any later retry.
                    cachedState = null
                    cachedStateDeviceId = null
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "StarLine не подтвердил приём команды: ${rejected.message ?: "неизвестный ответ"}. Запрос не будет отправлен повторно автоматически; обнови состояние A97 перед следующей попыткой.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                }
                val commandId = firstString(response, "command_id", "commandId", "id")
                invalidateStateCache()

                // A successful HTTP/API response is only an acknowledgement.
                // Confirm by observing the requested value in a fresh device snapshot.
                var lastObserved: StarLineState? = null
                repeat(COMMAND_CONFIRMATION_ATTEMPTS) {
                    delay(COMMAND_CONFIRMATION_DELAY_MS)
                    val latest = try {
                        loadState(deviceId, forceFresh = true)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (latest != null) {
                        lastObserved = latest
                        if (latest.isArmed == targetArmed) {
                            clearPendingArmCommand(deviceId)
                            return@withLock StarLineCommandResult(
                                accepted = true,
                                confirmed = true,
                                commandId = commandId,
                                message = if (targetArmed) "Охрана включена и подтверждена состоянием A97." else "Охрана выключена и подтверждена состоянием A97.",
                                observedState = latest
                            )
                        }
                    }
                }
                StarLineCommandResult(
                    accepted = true,
                    confirmed = false,
                    commandId = commandId,
                    message = "StarLine принял запрос, но изменение охраны пока не подтверждено свежими данными. Не отправляй команду повторно; обнови состояние позже.",
                    observedState = lastObserved ?: before
                )
            }
        }

    /** Must be called while commandRequestMutex is held. */
    private suspend fun sendEngineCommandLocked(
        deviceId: String,
        command: StarLineCommand,
        nowMillis: Long,
        durationMinutes: Int? = null
    ): StarLineCommandResult {
        ensureSession()
        var before = loadState(deviceId, forceFresh = true)
        if (before.isOnline == false) {
            return StarLineCommandResult(
                accepted = false,
                message = "Команда двигателя не отправлена: A97 сообщил, что блок не в сети.",
                observedState = before
            )
        }
        if (command == StarLineCommand.STOP_ENGINE && before.engineRunning != true && before.remoteStartActive != true) {
            return StarLineCommandResult(
                accepted = false,
                message = "Остановка не отправлена: A97 не подтвердил работающий двигатель или активный дистанционный запуск.",
                observedState = before
            )
        }

        // The A97 movement flag belongs to the GPS position object, whose timestamp
        // may be much older than the main state snapshot while the vehicle is parked.
        // Never use a stale `is_move=true` as a current movement signal: ask the A97
        // for a fresh position and require the newer timestamp before any engine POST.
        val needsFreshMovement = when (command) {
            StarLineCommand.START_ENGINE ->
                !StarLinePositionFreshness.isFresh(before, Instant.now().epochSecond) ||
                    StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond) == null
            // When A97 explicitly says remote start is active, it is the strongest
            // command-specific evidence for STOP. Otherwise keep the fresh-GPS gate.
            StarLineCommand.STOP_ENGINE ->
                !StarLinePositionFreshness.isFresh(before, Instant.now().epochSecond) ||
                    StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond) == null
            else -> false
        }
        if (needsFreshMovement) {
            val positionResult = sendAdvertisedActionLocked(
                deviceId = deviceId,
                command = StarLineCommand.UPDATE_POSITION,
                nowMillis = nowMillis,
                confirmationAttemptsOverride = COMMAND_CONFIRMATION_ATTEMPTS
            )
            val refreshed = positionResult.observedState
            if (!positionResult.accepted || !positionResult.confirmed || refreshed == null ||
                !StarLinePositionFreshness.isFresh(refreshed, Instant.now().epochSecond) ||
                StarLinePositionFreshness.currentMovement(refreshed, Instant.now().epochSecond) == null
            ) {
                return StarLineCommandResult(
                    accepted = false,
                    message = "Команда двигателя не отправлена: A97 пока не вернул свежую GPS-точку со статусом движения. Запрос координат: ${positionResult.message}",
                    observedState = refreshed ?: before,
                    requestMayHaveReachedServer = positionResult.requestMayHaveReachedServer
                )
            }
            before = refreshed.copy(
                isMoving = StarLinePositionFreshness.currentMovement(refreshed, Instant.now().epochSecond)
            )
        } else {
            before = before.copy(
                isMoving = StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond)
            )
        }

        // The unresolved marker survives process death. A lost HTTP response must
        // not let a second tap send the same engine operation blindly.
        val pendingActionKey = pendingEngineActionKey(deviceId)
        val pendingAtKey = pendingEngineAtKey(deviceId)
        val pendingAction = vault.get(pendingActionKey)
        val pendingAt = vault.get(pendingAtKey)?.toLongOrNull() ?: 0L
        if (!pendingAction.isNullOrBlank()) {
            val pendingCommand = runCatching { StarLineCommand.valueOf(pendingAction) }.getOrNull()
            val resolved = pendingCommand != null && StarLineCommandSafety.isConfirmed(pendingCommand, before)
            if (resolved) {
                if (pendingCommand == StarLineCommand.START_ENGINE) {
                    observeRemoteStartOwnershipFromState(deviceId, before)
                }
                clearPendingEngineCommand(deviceId)
            } else {
                val age = nowMillis - pendingAt
                if (pendingAt <= 0L || age < 0L || age < COMMAND_PENDING_TIMEOUT_MS) {
                    return StarLineCommandResult(
                        accepted = false,
                        message = "Предыдущая команда двигателя ещё не разрешена. Обнови состояние автомобиля; повторная отправка временно заблокирована.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                }
                clearPendingEngineCommand(deviceId)
            }
        }

        var controlsError: String? = null
        val controls = try {
            loadControls(deviceId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            controlsError = error.message ?: error::class.java.simpleName
            emptyList()
        }
        val advertised = controls.map { it.key }.toSet()
        val timedCommand = durationMinutes?.let { StarLineCommandProtocol.resolveTimedEngineStart(it, advertised) }
        val wireCommand = if (durationMinutes != null) null else StarLineCommandProtocol.resolveEngineCommand(command, advertised)
        if ((durationMinutes != null && timedCommand == null) || (durationMinutes == null && wireCommand == null)) {
            val alias = if (durationMinutes != null) "ign_start_nn" else StarLineCommandProtocol.requiredAlias(command) ?: "команду двигателя"
            val detail = controlsError?.let { "Не удалось получить каталог команд A97: $it." }
                ?: "Выбранный A97 не объявил ни один из вариантов: $alias."
            return StarLineCommandResult(
                accepted = false,
                message = "$detail Запрос не отправлен.",
                observedState = before
            )
        }

        // The per-device `ign` control may advertise engine-control capability.
        // resolveEngineCommand then emits the dedicated ign_start/ign_stop body;
        // no ign=1/0 payload is ever sent.
        val safetyReason = when (command) {
            StarLineCommand.START_ENGINE -> StarLineCommandSafety.startBlockReason(before)
            StarLineCommand.STOP_ENGINE -> StarLineCommandSafety.stopBlockReason(before)
            else -> "Неподдерживаемая команда двигателя."
        }
        if (safetyReason != null) {
            return StarLineCommandResult(accepted = false, message = safetyReason, observedState = before)
        }

        val payload = if (timedCommand != null) {
            // Mirrors the official StarLine 2 command model: ign_start_nn plus
            // VariableInt(name="minutes", value=selectedMinutes).
            JSONObject()
                .put("type", timedCommand.type)
                .put(timedCommand.type, 1)
                .put("minutes", timedCommand.minutes)
        } else {
            checkNotNull(wireCommand)
            JSONObject()
                .put("type", wireCommand.type)
                .put(wireCommand.valueField, wireCommand.value)
        }

        val commandAttemptAt = System.currentTimeMillis()
        lastCommandAttemptsByKey[commandAttemptKey(deviceId, command)] = commandAttemptAt
        vault.put(pendingActionKey, command.name)
        vault.put(pendingAtKey, commandAttemptAt.toString())
        val response = try {
            authenticatedPostJson("/json/v1/device/${pathSegment(deviceId)}/set_param", payload)
        } catch (cancelled: CancellationException) {
            // Preserve the pending marker: the request may already have reached StarLine.
            throw cancelled
        } catch (error: Exception) {
            cachedState = null
            cachedStateDeviceId = null
            cachedStateFetchedAtEpochSeconds = 0L
            return StarLineCommandResult(
                accepted = false,
                message = "Ответ StarLine не получен. Команда могла дойти до автомобиля; не повторяй её сразу. Сначала обнови состояние. (${error.message ?: "ошибка соединения"})",
                observedState = before,
                requestMayHaveReachedServer = true
            )
        }
        try {
            ensureCommandAccepted(response)
        } catch (rejected: StarLineApiException) {
            cachedState = null
            cachedStateDeviceId = null
            cachedStateFetchedAtEpochSeconds = 0L
            clearPendingEngineCommand(deviceId)
            if (command == StarLineCommand.START_ENGINE) vault.remove(remoteStartRequestKey(deviceId))
            return StarLineCommandResult(
                accepted = false,
                message = "StarLine не подтвердил приём команды: ${rejected.message ?: "неизвестный ответ"}. Автоматической повторной отправки не будет.",
                observedState = before,
                requestMayHaveReachedServer = true
            )
        }

        if (command == StarLineCommand.START_ENGINE) {
            // Record provenance only after a positive API acknowledgement. This is
            // not an "engine running" signal; it is promoted only after run/r_start
            // is subsequently observed in a fresh A97 state.
            vault.put(remoteStartRequestKey(deviceId), commandAttemptAt.toString())
        }

        val commandId = firstString(response, "command_id", "commandId", "id")
        cachedState = null
        cachedStateDeviceId = null
        cachedStateFetchedAtEpochSeconds = 0L

        var lastObserved: StarLineState? = null
        repeat(COMMAND_CONFIRMATION_ATTEMPTS) {
            delay(COMMAND_CONFIRMATION_DELAY_MS)
            val latest = try {
                loadState(deviceId, forceFresh = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (latest != null) {
                lastObserved = latest
                if (StarLineCommandSafety.isConfirmed(command, latest)) {
                    clearPendingEngineCommand(deviceId)
                    if (command == StarLineCommand.START_ENGINE) {
                        observeRemoteStartOwnershipFromState(deviceId, latest)
                    } else if (command == StarLineCommand.STOP_ENGINE) {
                        clearRemoteStartOwnership(deviceId)
                    }
                    val message = if (command == StarLineCommand.START_ENGINE) {
                        "Запуск двигателя подтверждён состоянием A97."
                    } else {
                        "Остановка дистанционного двигателя подтверждена состоянием A97."
                    }
                    return StarLineCommandResult(
                        accepted = true,
                        confirmed = true,
                        commandId = commandId,
                        message = message,
                        observedState = latest
                    )
                }
            }
        }
        return StarLineCommandResult(
            accepted = true,
            confirmed = false,
            commandId = commandId,
            message = "StarLine принял команду, но новое состояние двигателя пока не подтверждено. Не отправляй её повторно; обнови состояние позже.",
            observedState = lastObserved ?: before,
            requestMayHaveReachedServer = true
        )
    }

    /** Must be called while commandRequestMutex is held. */
    private suspend fun sendAdvertisedActionLocked(
        deviceId: String,
        command: StarLineCommand,
        nowMillis: Long,
        confirmationAttemptsOverride: Int? = null
    ): StarLineCommandResult {
        ensureSession()
        val before = loadState(deviceId, forceFresh = true)
        // CALL_DEVICE is a wake/ring action: allow it to be attempted even when the
        // last device snapshot explicitly reports offline. The API response decides
        // whether StarLine can route the call. Vehicle-changing commands still stop
        // on an explicit offline state.
        if (before.isOnline == false && command != StarLineCommand.CALL_DEVICE) {
            return StarLineCommandResult(
                accepted = false,
                message = "Команда не отправлена: StarLine сообщил, что выбранное устройство не в сети.",
                observedState = before
            )
        }

        val safetyReason = when (command) {
            StarLineCommand.ARM_QUIET -> StarLineCommandSafety.armQuietBlockReason(before)
            StarLineCommand.DISARM_QUIET -> StarLineCommandSafety.disarmQuietBlockReason(before)
            StarLineCommand.SERVICE_MODE_ENABLE -> if (before.valetMode == true) "Сервисный режим уже включён." else null
            StarLineCommand.SERVICE_MODE_DISABLE -> if (before.valetMode == false) "Сервисный режим уже выключен." else null
            StarLineCommand.HANDS_FREE_ENABLE -> if (before.handsFreeMode == true) "Свободные руки уже включены." else null
            StarLineCommand.HANDS_FREE_DISABLE -> if (before.handsFreeMode == false) "Свободные руки уже выключены." else null
            StarLineCommand.DISARM_TRUNK -> when {
                before.isArmed != true -> "Снятие багажника с охраны доступно, когда автомобиль поставлен на охрану."
                before.isMoving != false -> "Снятие багажника с охраны заблокировано: нет подтверждения, что автомобиль стоит."
                else -> null
            }
            StarLineCommand.CALL_DEVICE -> null
            StarLineCommand.WEBASTO_ENABLE -> when {
                before.isOnline != true -> "Включение Webasto заблокировано: связь с A97 не подтверждена."
                before.isMoving != false -> "Включение Webasto заблокировано: нет подтверждения, что автомобиль стоит."
                before.webastoActive == true -> "Предпусковой подогреватель уже включён."
                else -> null
            }
            StarLineCommand.WEBASTO_DISABLE -> when {
                before.isOnline != true -> "Выключение Webasto заблокировано: связь с A97 не подтверждена."
                before.webastoActive == null -> "Выключение Webasto заблокировано: текущее состояние подогревателя неизвестно."
                before.webastoActive == false -> "Предпусковой подогреватель уже выключен."
                else -> null
            }
            StarLineCommand.RESET_MOTOR_HOURS -> when {
                before.isOnline == false -> "Сброс моточасов заблокирован: A97 сообщил, что блок не в сети."
                StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond) != false -> "Сброс моточасов заблокирован: нужна свежая GPS-точка, подтверждающая стоянку."
                before.engineRunning != false || before.remoteStartActive == true -> "Сброс моточасов заблокирован: двигатель и дистанционный запуск должны быть выключены."
                before.motorHours == null -> "Сброс моточасов заблокирован: текущее значение счётчика не получено."
                else -> null
            }
            else -> null
        }
        if (safetyReason != null) {
            val alreadyApplied = safetyReason.contains("уже включён") || safetyReason.contains("уже выключен")
            return StarLineCommandResult(
                accepted = alreadyApplied,
                confirmed = alreadyApplied,
                message = safetyReason,
                observedState = before,
                wasAlreadyInTargetState = alreadyApplied
            )
        }

        val pendingActionKey = pendingActionKey(deviceId, command)
        val pendingAtKey = pendingActionAtKey(deviceId, command)
        val pendingAt = vault.get(pendingAtKey)?.toLongOrNull() ?: 0L
        if (vault.get(pendingActionKey) == command.name) {
            val age = nowMillis - pendingAt
            val gpsTimestampAdvanced = command == StarLineCommand.UPDATE_POSITION &&
                (before.positionUpdatedAtEpochSeconds ?: 0L) > (pendingAt / 1_000L)
            if (gpsTimestampAdvanced) {
                // The fix arrived after the original request; resolve its marker even
                // when the first short confirmation window had already expired.
                clearPendingAction(deviceId, command)
            } else {
                if (pendingAt <= 0L || age < 0L || age < COMMAND_PENDING_TIMEOUT_MS) {
                    return StarLineCommandResult(
                        accepted = false,
                        message = "Предыдущий запрос этой функции ещё не разрешён. Обнови состояние позже; повторная отправка заблокирована.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                }
                clearPendingAction(deviceId, command)
            }
        }

        var controlsError: String? = null
        val controls = try {
            loadControls(deviceId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            controlsError = error.message ?: error::class.java.simpleName
            emptyList()
        }
        val advertised = controls.map { it.key }.toSet()
        val wireCommand = StarLineCommandProtocol.resolveActionCommand(command, advertised)
        if (wireCommand == null) {
            val alias = StarLineCommandProtocol.requiredAlias(command) ?: "неизвестный alias"
            val detail = controlsError?.let { "Не удалось получить каталог команд A97: $it." }
                ?: "Выбранный A97 не объявил команду $alias."
            return StarLineCommandResult(accepted = false, message = "$detail Запрос не отправлен.", observedState = before)
        }

        val payload = JSONObject()
            .put("type", wireCommand.type)
            .put(wireCommand.valueField, wireCommand.value)
        val commandAttemptAt = System.currentTimeMillis()
        lastCommandAttemptsByKey[commandAttemptKey(deviceId, command)] = commandAttemptAt
        vault.put(pendingActionKey, command.name)
        vault.put(pendingAtKey, commandAttemptAt.toString())

        val response = try {
            authenticatedPostJson("/json/v1/device/${pathSegment(deviceId)}/set_param", payload)
        } catch (cancelled: CancellationException) {
            throw cancelled // preserve the marker: the request may already have reached StarLine
        } catch (error: Exception) {
            invalidateStateCache()
            return StarLineCommandResult(
                accepted = false,
                message = "Ответ StarLine не получен. Команда могла дойти до устройства; не повторяй её сразу. (${error.message ?: "ошибка соединения"})",
                observedState = before,
                requestMayHaveReachedServer = true
            )
        }
        try {
            ensureCommandAccepted(response)
        } catch (rejected: StarLineApiException) {
            invalidateStateCache()
            return StarLineCommandResult(
                accepted = false,
                message = "StarLine не подтвердил приём команды: ${rejected.message ?: "неизвестный ответ"}. Автоматической повторной отправки не будет.",
                observedState = before,
                requestMayHaveReachedServer = true
            )
        }

        val commandId = firstString(response, "command_id", "commandId", "id")
        invalidateStateCache()
        val requiresStateConfirmation = command in setOf(
            StarLineCommand.ARM_QUIET,
            StarLineCommand.DISARM_QUIET,
            StarLineCommand.UPDATE_POSITION,
            StarLineCommand.SERVICE_MODE_ENABLE,
            StarLineCommand.SERVICE_MODE_DISABLE,
            StarLineCommand.HANDS_FREE_ENABLE,
            StarLineCommand.HANDS_FREE_DISABLE,
            StarLineCommand.GET_SIM_BALANCE,
            StarLineCommand.GET_SIM_BALANCE_2,
            StarLineCommand.RESET_MOTOR_HOURS,
            StarLineCommand.WEBASTO_ENABLE,
            StarLineCommand.WEBASTO_DISABLE
        )
        if (!requiresStateConfirmation) {
            return StarLineCommandResult(
                accepted = true,
                confirmed = false,
                commandId = commandId,
                message = actionAcceptedMessage(command),
                observedState = before,
                requestMayHaveReachedServer = true
            )
        }
        var lastObserved: StarLineState? = null
        // GPS position is asynchronous on A97. A single 2.5-second read is too
        // short: the API may acknowledge update_position before the modem/GPS fix
        // is written into /data. Poll for up to 12.5 seconds; SIM balance remains
        // a lightweight single observation. Pending markers prevent duplicate sends.
        val confirmationAttempts = confirmationAttemptsOverride ?: when (command) {
            StarLineCommand.UPDATE_POSITION -> COMMAND_CONFIRMATION_ATTEMPTS
            StarLineCommand.GET_SIM_BALANCE, StarLineCommand.GET_SIM_BALANCE_2 -> 1
            else -> COMMAND_CONFIRMATION_ATTEMPTS
        }
        repeat(confirmationAttempts) {
            delay(COMMAND_CONFIRMATION_DELAY_MS)
            val latest = try {
                loadState(deviceId, forceFresh = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (latest != null) {
                lastObserved = latest
                if (isActionConfirmed(command, before, latest)) {
                    clearPendingAction(deviceId, command)
                    return StarLineCommandResult(
                        accepted = true,
                        confirmed = true,
                        commandId = commandId,
                        message = actionConfirmedMessage(command),
                        observedState = latest
                    )
                }
            }
        }

        return StarLineCommandResult(
            accepted = true,
            confirmed = false,
            commandId = commandId,
            message = actionAcceptedMessage(command),
            observedState = lastObserved ?: before,
            requestMayHaveReachedServer = true
        )
    }

    private fun isActionConfirmed(command: StarLineCommand, before: StarLineState, latest: StarLineState): Boolean =
        when (command) {
            StarLineCommand.UPDATE_POSITION -> {
                val oldTimestamp = before.positionUpdatedAtEpochSeconds ?: 0L
                val newTimestamp = latest.positionUpdatedAtEpochSeconds ?: 0L
                newTimestamp > oldTimestamp
            }
            StarLineCommand.GET_SIM_BALANCE, StarLineCommand.GET_SIM_BALANCE_2 -> {
                val oldTimestamp = before.simBalance?.updatedAtEpochSeconds ?: 0L
                val newTimestamp = latest.simBalance?.updatedAtEpochSeconds ?: 0L
                newTimestamp > oldTimestamp && (latest.simBalance?.slot == null || latest.simBalance.slot == if (command == StarLineCommand.GET_SIM_BALANCE) 1 else 2)
            }
            StarLineCommand.RESET_MOTOR_HOURS -> before.motorHours != null && latest.motorHours != null && latest.motorHours < before.motorHours
            StarLineCommand.WEBASTO_ENABLE -> latest.webastoActive == true
            StarLineCommand.WEBASTO_DISABLE -> latest.webastoActive == false
            else -> StarLineCommandSafety.isConfirmed(command, latest)
        }

    private fun actionConfirmedMessage(command: StarLineCommand): String = when (command) {
        StarLineCommand.ARM_QUIET -> "Автомобиль поставлен на охрану в тихом режиме; состояние подтверждено A97."
        StarLineCommand.DISARM_QUIET -> "Автомобиль снят с охраны в тихом режиме; состояние подтверждено A97."
        StarLineCommand.SERVICE_MODE_ENABLE -> "Сервисный режим включён и подтверждён A97."
        StarLineCommand.SERVICE_MODE_DISABLE -> "Сервисный режим выключен и подтверждён A97."
        StarLineCommand.HANDS_FREE_ENABLE -> "Свободные руки включены и подтверждены A97."
        StarLineCommand.HANDS_FREE_DISABLE -> "Свободные руки выключены и подтверждены A97."
        StarLineCommand.UPDATE_POSITION -> "Координаты обновлены; новый timestamp получен от A97."
        StarLineCommand.GET_SIM_BALANCE -> "Баланс SIM1 обновлён по данным A97."
        StarLineCommand.GET_SIM_BALANCE_2 -> "Баланс SIM2 обновлён по данным A97."
        StarLineCommand.RESET_MOTOR_HOURS -> "Счётчик моточасов сброшен; новое значение получено от A97."
        StarLineCommand.WEBASTO_ENABLE -> "Предпусковой подогреватель включён и подтверждён A97."
        StarLineCommand.WEBASTO_DISABLE -> "Предпусковой подогреватель выключен и подтверждён A97."
        else -> actionAcceptedMessage(command)
    }

    private fun actionAcceptedMessage(command: StarLineCommand): String = when (command) {
        StarLineCommand.HORN_AND_LIGHTS -> "StarLine принял запрос звукового сигнала. Сам факт звучания не подтверждается телеметрией."
        StarLineCommand.DISARM_TRUNK -> "StarLine принял запрос на снятие багажника с охраны. Отдельное подтверждение состояния не предоставлено."
        StarLineCommand.PANIC -> "StarLine принял тревожную команду. Срабатывание сирены не подтверждается телеметрией."
        StarLineCommand.UPDATE_POSITION -> "StarLine принял запрос координат, но новая GPS-точка пока не получена."
        StarLineCommand.GET_SIM_BALANCE -> "StarLine принял запрос баланса SIM1, но новый баланс пока не получен."
        StarLineCommand.GET_SIM_BALANCE_2 -> "StarLine принял запрос баланса SIM2, но новый баланс пока не получен."
        StarLineCommand.CALL_DEVICE -> "StarLine принял запрос звонка на устройство. Факт установления вызова не подтверждается API."
        StarLineCommand.RESET_MOTOR_HOURS -> "StarLine принял запрос сброса моточасов, но новое значение счётчика пока не подтверждено."
        StarLineCommand.WEBASTO_ENABLE, StarLineCommand.WEBASTO_DISABLE -> "StarLine принял команду Webasto, но состояние подогревателя пока не подтверждено."
        StarLineCommand.SERVICE_MODE_ENABLE, StarLineCommand.SERVICE_MODE_DISABLE -> "StarLine принял команду сервисного режима, но новое состояние пока не подтверждено."
        StarLineCommand.HANDS_FREE_ENABLE, StarLineCommand.HANDS_FREE_DISABLE -> "StarLine принял команду «Свободные руки», но новое состояние пока не подтверждено."
        else -> "StarLine принял команду. Фактическое изменение пока не подтверждено свежими данными."
    }

    private fun invalidateStateCache() {
        cachedState = null
        cachedStateDeviceId = null
        cachedStateFetchedAtEpochSeconds = 0L
    }

    private fun clearPendingAction(deviceId: String, command: StarLineCommand) {
        vault.remove(pendingActionKey(deviceId, command))
        vault.remove(pendingActionAtKey(deviceId, command))
    }

    private fun pendingActionKey(deviceId: String, command: StarLineCommand): String =
        "$KEY_PENDING_ACTION_PREFIX${digest("SHA-256", "$deviceId:${command.name}").take(16)}"

    private fun pendingActionAtKey(deviceId: String, command: StarLineCommand): String =
        "$KEY_PENDING_ACTION_AT_PREFIX${digest("SHA-256", "$deviceId:${command.name}").take(16)}"

    private suspend fun authenticatedPostJson(
        path: String,
        json: JSONObject,
        timeoutSeconds: Long? = null
    ): JSONObject {
        val token = vault.get(KEY_SLNET_TOKEN)
            ?: throw StarLineApiException("Нет активной сессии StarLine.")
        val body = json.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("https://$API_HOST$path")
            .header("Cookie", "slnet=$token")
            .header("Accept", "application/json")
            .post(body)
            .build()
        return executeJson(request, timeoutSeconds)
    }

    private fun ensureCommandAccepted(json: JSONObject) {
        // Public Open API usage example treats code=200 as the command ACK.
        // Do not infer rejection from a non-empty codestring when the numeric ACK is valid;
        // Final success is determined by the matching follow-up state field where available.
        val code = json.optString("code").takeIf { it.isNotBlank() && it != "null" }
        if (code != "200") {
            val detail = firstString(json, "codestring", "message", "error", "reason")
            throw StarLineApiException(
                detail?.let { "StarLine не подтвердил приём команды (code=${code ?: "нет кода"}): $it" }
                    ?: "StarLine не подтвердил приём команды (code=${code ?: "нет кода"})."
            )
        }
    }

    suspend fun forgetCredentials() = withContext(Dispatchers.IO) {
        sharedDeviceIds = emptySet()
        deviceUsesXmlSettings = emptyMap()
        deviceListLoaded = false
        vault.get(KEY_DEVICE_ID)?.let {
            clearPendingArmCommand(it)
            clearPendingEngineCommand(it)
            clearRemoteStartOwnership(it)
            StarLineCommand.values().forEach { command -> clearPendingAction(it, command) }
        }
        listOf(
            KEY_APP_ID, KEY_APP_SECRET, KEY_LOGIN, KEY_SLID_TOKEN, KEY_SLNET_TOKEN,
            KEY_USER_ID, KEY_SESSION_EXPIRY, KEY_DEVICE_ID
        ).forEach(vault::remove)
    }

    private fun clearPendingArmCommand(deviceId: String) {
        vault.remove(pendingArmTargetKey(deviceId))
        vault.remove(pendingArmAtKey(deviceId))
    }

    private fun clearPendingEngineCommand(deviceId: String) {
        vault.remove(pendingEngineActionKey(deviceId))
        vault.remove(pendingEngineAtKey(deviceId))
    }

    private fun pendingArmTargetKey(deviceId: String): String = "$KEY_PENDING_ARM_TARGET_PREFIX${digest("SHA-256", deviceId).take(16)}"
    private fun pendingArmAtKey(deviceId: String): String = "$KEY_PENDING_ARM_AT_PREFIX${digest("SHA-256", deviceId).take(16)}"
    private fun pendingEngineActionKey(deviceId: String): String = "$KEY_PENDING_ENGINE_ACTION_PREFIX${digest("SHA-256", deviceId).take(16)}"
    private fun pendingEngineAtKey(deviceId: String): String = "$KEY_PENDING_ENGINE_AT_PREFIX${digest("SHA-256", deviceId).take(16)}"
    private fun remoteStartOwnershipKey(deviceId: String): String = "$KEY_REMOTE_START_OWNERSHIP_PREFIX${digest("SHA-256", deviceId).take(16)}"
    private fun remoteStartRequestKey(deviceId: String): String = "$KEY_REMOTE_START_REQUEST_PREFIX${digest("SHA-256", deviceId).take(16)}"

    /**
     * Call after every fresh A97 state read. A pending START becomes owned only
     * when run/r_start is actually observed as active. A confirmed stop clears it.
     */
    fun observeRemoteStartOwnershipFromState(deviceId: String, state: StarLineState) {
        if (deviceId.isBlank()) return
        val active = state.engineRunning == true || state.remoteStartActive == true
        if (active) {
            val requestedAt = vault.get(remoteStartRequestKey(deviceId))?.toLongOrNull()
            val ownedAt = vault.get(remoteStartOwnershipKey(deviceId))?.toLongOrNull()
            if (requestedAt != null && requestedAt > 0L || ownedAt != null && ownedAt > 0L) {
                vault.put(remoteStartOwnershipKey(deviceId), (requestedAt ?: ownedAt!!).toString())
                vault.remove(remoteStartRequestKey(deviceId))
            }
        } else if (state.engineRunning == false && state.remoteStartActive != true) {
            vault.remove(remoteStartOwnershipKey(deviceId))
            // Keep a recent request marker briefly: A97 can publish the run/r_start
            // transition asynchronously after its first accepted response.
            val requestedAt = vault.get(remoteStartRequestKey(deviceId))?.toLongOrNull() ?: 0L
            val age = System.currentTimeMillis() - requestedAt
            if (requestedAt <= 0L || age < 0L || age > MAX_PENDING_REMOTE_START_REQUEST_AGE_MS) {
                vault.remove(remoteStartRequestKey(deviceId))
            }
        }
    }

    private fun clearRemoteStartOwnership(deviceId: String) {
        vault.remove(remoteStartOwnershipKey(deviceId))
        vault.remove(remoteStartRequestKey(deviceId))
    }

    fun wasRemoteStartStartedByNovaDrive(deviceId: String): Boolean {
        if (deviceId.isBlank()) return false
        val startedAtMillis = vault.get(remoteStartOwnershipKey(deviceId))?.toLongOrNull() ?: return false
        val age = System.currentTimeMillis() - startedAtMillis
        return startedAtMillis > 0L && age in 0L..MAX_REMOTE_START_OWNERSHIP_AGE_MS
    }

    fun savedDeviceId(): String? = vault.get(KEY_DEVICE_ID)
    fun savedAppId(): String? = vault.get(KEY_APP_ID)
    fun savedAppSecret(): String? = vault.get(KEY_APP_SECRET)
    fun savedLogin(): String? = vault.get(KEY_LOGIN)

    fun canReuseSlidToken(appId: String, appSecret: String, login: String): Boolean {
        if (appId.isBlank() || appSecret.isBlank() || login.isBlank()) return false
        return !vault.get(KEY_SLID_TOKEN).isNullOrBlank() &&
            vault.get(KEY_APP_ID) == appId.trim() &&
            vault.get(KEY_APP_SECRET) == appSecret &&
            vault.get(KEY_LOGIN).equals(login.trim(), ignoreCase = true)
    }

    @Volatile private var lastSanitizedSchema: String? = null

    fun lastSanitizedResponseSchema(): String? = lastSanitizedSchema

    fun saveSelectedDeviceId(deviceId: String) {
        require(deviceId.isNotBlank())
        vault.put(KEY_DEVICE_ID, deviceId)
    }

    private suspend fun ensureSession() {
        if (!restoreSession()) throw StarLineApiException("Сессия StarLine отсутствует. Подключи аккаунт в настройках.")
    }

    private suspend fun fetchAppCode(appId: String, appSecret: String): String {
        val url = HttpUrl.Builder()
            .scheme("https").host(SLID_HOST)
            .addPathSegments("apiV3/application/getCode/")
            .addQueryParameter("appId", appId)
            .addQueryParameter("secret", digest("MD5", appSecret))
            .build()
        val json = executeJson(Request.Builder().url(url).get().build())
        ensureSlidSuccess(json, "Не удалось получить код приложения StarLine")
        return json.optJSONObject("desc")?.optString("code")?.takeIf { it.isNotBlank() }
            ?: throw StarLineApiException("StarLine не вернул код приложения.")
    }

    private suspend fun fetchAppToken(appId: String, appSecret: String, appCode: String): String {
        val url = HttpUrl.Builder()
            .scheme("https").host(SLID_HOST)
            .addPathSegments("apiV3/application/getToken/")
            .addQueryParameter("appId", appId)
            .addQueryParameter("secret", digest("MD5", appSecret + appCode))
            .build()
        val json = executeJson(Request.Builder().url(url).get().build())
        ensureSlidSuccess(json, "Не удалось получить токен приложения StarLine")
        return json.optJSONObject("desc")?.optString("token")?.takeIf { it.isNotBlank() }
            ?: throw StarLineApiException("StarLine не вернул токен приложения.")
    }

    private suspend fun fetchSlidToken(appToken: String, login: String, password: String): String {
        val url = HttpUrl.Builder()
            .scheme("https").host(SLID_HOST)
            .addPathSegments("apiV3/user/login/")
            .addQueryParameter("token", appToken)
            .build()
        val body = FormBody.Builder()
            .add("login", login)
            .add("pass", digest("SHA-1", password))
            .build()
        val json = executeJson(Request.Builder().url(url).post(body).build())
        ensureSlidSuccess(json, "Не удалось войти в StarLine ID. Проверь логин, пароль и возможный запрос CAPTCHA/SMS.")
        return json.optJSONObject("desc")?.optString("user_token")?.takeIf { it.isNotBlank() }
            ?: throw StarLineApiException("StarLine не вернул пользовательский SLID-токен.")
    }

    private suspend fun exchangeSlidToken(slidToken: String): StarLineSession {
        val body = JSONObject().put("slid_token", slidToken)
            .toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("https://$API_HOST/json/v2/auth.slid")
            .post(body)
            .build()

        return withContext(Dispatchers.IO) {
            http.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw StarLineApiException("StarLine API вернул HTTP ${response.code} при создании сессии.")
                val json = parseJson(responseText)
                val userId = firstString(json, "user_id", "userId")
                    ?: json.optJSONObject("data")?.let { firstString(it, "user_id", "userId") }
                    ?: throw StarLineApiException("StarLine не вернул user_id при авторизации.")
                val cookie = response.headers.values("Set-Cookie")
                    .asSequence()
                    .flatMap { header -> runCatching { HttpCookie.parse(header).asSequence() }.getOrDefault(emptySequence()) }
                    .firstOrNull { it.name.equals("slnet", ignoreCase = true) }
                    ?.value
                    ?: throw StarLineApiException("StarLine не вернул сессионную cookie slnet.")
                StarLineSession(userId = userId, slnetCookie = cookie, expiresAtEpochSeconds = Instant.now().epochSecond + SESSION_LIFETIME_SECONDS)
            }
        }
    }

    private suspend fun authenticatedGet(path: String): JSONObject {
        val token = vault.get(KEY_SLNET_TOKEN)
            ?: throw StarLineApiException("Нет активной сессии StarLine.")
        val request = Request.Builder()
            .url("https://$API_HOST$path")
            .header("Cookie", "slnet=$token")
            .get()
            .build()
        return executeJson(request)
    }

    private suspend fun executeJson(request: Request, timeoutSeconds: Long? = null): JSONObject = withContext(Dispatchers.IO) {
        val call = http.newCall(request)
        // Track endpoints can occasionally stall on the StarLine side. Give this
        // read-only request a shorter per-call deadline so the UI gets a clear
        // timeout message instead of appearing to hang. Other commands keep the
        // normal client timeouts.
        timeoutSeconds?.let { call.timeout().timeout(it, TimeUnit.SECONDS) }
        call.execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(body) }.getOrNull()?.let { json ->
                    firstString(json, "codestring", "message", "error_description", "error", "reason")
                }?.take(240)
                val endpoint = request.url.encodedPath
                val message = if (endpoint.contains("/tariffs")) {
                    "StarLine не смог загрузить каталог тарифов (HTTP ${response.code})${detail?.let { ": $it" }.orEmpty()}. Это ответ сервера; NovaDrive не будет подменять его вымышленным каталогом."
                } else {
                    "StarLine вернул HTTP ${response.code}${detail?.let { ": $it" }.orEmpty()}."
                }
                throw StarLineApiException(message)
            }
            parseJson(body)
        }
    }

    private fun saveSession(session: StarLineSession) {
        vault.put(KEY_USER_ID, session.userId)
        vault.put(KEY_SLNET_TOKEN, session.slnetCookie)
        vault.put(KEY_SESSION_EXPIRY, session.expiresAtEpochSeconds.toString())
    }

    private fun ensureSlidSuccess(json: JSONObject, fallback: String) {
        val state = json.optString("state").toIntOrNull()
        if (state != 1) {
            val desc = json.optJSONObject("desc")
            val detail = firstString(desc, "message", "error", "reason", "description")
            val normalizedDetail = when {
                detail?.contains("captcha", ignoreCase = true) == true ->
                    "StarLine запросил CAPTCHA. Не повторяй вход много раз подряд; пройди проверку в официальном приложении/кабинете и попробуй позже."
                detail?.contains("confirmation", ignoreCase = true) == true ||
                    detail?.contains("sms", ignoreCase = true) == true ->
                    "StarLine требует дополнительное подтверждение входа (например, SMS). Текущий клиент пока не поддерживает этот шаг; подтверди вход официальным способом."
                else -> detail
            }
            throw StarLineApiException(normalizedDetail?.let { "$fallback: $it" } ?: fallback)
        }
    }

    private fun ensureApiSuccess(json: JSONObject) {
        val code = json.optString("code").takeIf { it.isNotBlank() }
        if (code != null && code != "200" && code != "0") {
            val detail = firstString(json, "codestring", "message", "error_description", "error", "reason")
                ?.take(240)
            throw StarLineApiException("StarLine API вернул код $code${detail?.let { ": $it" }.orEmpty()}.")
        }
        val state = json.optString("state").toIntOrNull()
        if (state != null && state != 1) throw StarLineApiException("StarLine отклонил запрос (state=$state).")
    }

    /**
     * Creates a shareable schema outline for debugging field mapping. It never
     * copies coordinates, identifiers, credentials, cookies, or personal data.
     * Selected non-identifying telemetry values are included to identify units.
     */
    private fun buildSanitizedSchema(root: JSONObject): String {
        val lines = mutableListOf("NovaDrive · безопасная структура ответа StarLine", "Значения чувствительных полей скрыты.")
        val sensitive = Regex("""(?i)(token|cookie|secret|password|email|phone|login|user|device.?id|imei|vin|serial|lat|lon|position|gps|address|plate|\bid\b)""")
        val safeSample = Regex("(?i)(etemp|ctemp|temperature|temp|battery|voltage|mileage|odometer|fuel|speed|arm|armed|run|ign|door|hood|trunk|alarm|online|gsm|satellites?)")
        fun visit(path: String, key: String, value: Any?, depth: Int) {
            if (depth > 8) return
            val fullPath = if (path.isEmpty()) "$.${key}" else "$path.$key"
            when (value) {
                is JSONObject -> {
                    lines += "$fullPath: object"
                    val keys = value.keys().asSequence().toList().sorted()
                    keys.forEach { child -> visit(fullPath, child, value.opt(child), depth + 1) }
                }
                is JSONArray -> {
                    lines += "$fullPath: array(size=${value.length()})"
                    val max = minOf(value.length(), 2)
                    for (index in 0 until max) {
                        val child = value.opt(index)
                        if (child is JSONObject) {
                            lines += "$fullPath[$index]: object"
                            val keys = child.keys().asSequence().toList().sorted()
                            keys.forEach { nested -> visit("$fullPath[$index]", nested, child.opt(nested), depth + 1) }
                        } else {
                            visit("$fullPath[$index]", "value", child, depth + 1)
                        }
                    }
                }
                JSONObject.NULL, null -> lines += "$fullPath: null"
                is Boolean -> lines += "$fullPath: boolean${if (!sensitive.containsMatchIn(fullPath) && safeSample.containsMatchIn(key)) " = $value" else ""}"
                is Number -> lines += "$fullPath: number${if (!sensitive.containsMatchIn(fullPath) && safeSample.containsMatchIn(key)) " = $value" else ""}"
                is String -> lines += "$fullPath: string${if (!sensitive.containsMatchIn(fullPath) && safeSample.containsMatchIn(key)) " = ${value.take(32)}" else ""}"
                else -> lines += "$fullPath: ${value::class.java.simpleName}"
            }
        }
        val keys = root.keys().asSequence().toList().sorted()
        keys.forEach { key -> visit("$", key, root.opt(key), 0) }
        return lines.joinToString("\n").take(18_000)
    }

    private fun readStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val value = array.opt(index)
            when (value) {
                is String -> value.takeIf { it.isNotBlank() }
                is JSONObject -> firstString(value, "value", "type", "key", "role", "name", "id")
                else -> null
            }
        }.distinct()
    }

    private fun readControlTypes(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            when (val item = array.opt(index)) {
                is String -> item.takeIf { it.isNotBlank() }
                is JSONObject -> firstString(item, "type", "key", "value")
                else -> null
            }
        }.distinct()
    }

    private data class DeviceCollectionEntry(val payload: JSONObject, val isShared: Boolean)

    /**
     * StarLine user data can contain both `devices` and `shared_devices`.
     * Collect both lists instead of returning the first one encountered.
     */
    private fun findDeviceCollections(root: JSONObject): List<DeviceCollectionEntry> {
        val owned = mutableListOf<DeviceCollectionEntry>()
        val shared = mutableListOf<DeviceCollectionEntry>()
        val queue = ArrayDeque<JSONObject>()
        queue.add(root)
        // Some account responses use `data: []` for owned devices instead of
        // wrapping the array in a `devices` property.
        root.optJSONArray("data")?.let { direct ->
            (0 until direct.length()).mapNotNull { direct.optJSONObject(it) }
                .forEach { owned += DeviceCollectionEntry(it, false) }
        }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val keys = current.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val normalized = key.lowercase()
                val isOwnedList = normalized in setOf("devices", "device_list", "devicelist")
                val isSharedList = normalized in setOf("shared_devices", "shareddevices", "shared_device_list", "shareddevicelist")
                val value = current.opt(key)
                if (isOwnedList || isSharedList) {
                    val destination = if (isSharedList) shared else owned
                    when (value) {
                        is JSONArray -> (0 until value.length()).mapNotNull { value.optJSONObject(it) }
                            .forEach { destination += DeviceCollectionEntry(it, isSharedList) }
                        is JSONObject -> {
                            val names = value.names()
                            if (names != null) {
                                for (index in 0 until names.length()) {
                                    value.optJSONObject(names.optString(index))?.let {
                                        destination += DeviceCollectionEntry(it, isSharedList)
                                    }
                                }
                            }
                        }
                    }
                } else if (value is JSONObject) {
                    queue.add(value)
                }
            }
        }
        // Owned entries win duplicate IDs during the distinctBy in loadDevices.
        return owned + shared
    }

    /**
     * Reads the official SDK feature flag from the common response wrappers.
     * Some account responses wrap device data in `data`/`result` and some
     * device responses additionally wrap the actual device in `device`.
     * A missing value is intentionally null; callers must not guess a route.
     */
    private fun readSupportedXmlSettingsFlag(root: JSONObject): Boolean? {
        val candidates = buildList {
            add(root)
            root.optJSONObject("data")?.let { data ->
                add(data)
                data.optJSONObject("device")?.let { add(it) }
                data.optJSONObject("result")?.let { add(it) }
            }
            root.optJSONObject("result")?.let { result ->
                add(result)
                result.optJSONObject("device")?.let { add(it) }
            }
            root.optJSONObject("device")?.let { add(it) }
        }
        for (candidate in candidates) {
            val config = candidate.optJSONObject("supported_features")?.optJSONObject("config")
                ?: candidate.optJSONObject("features")?.optJSONObject("config")
            if (config?.has("xml") == true && !config.isNull("xml")) {
                return config.optBoolean("xml")
            }
        }
        return null
    }

    /**
     * Matches the official StarLine 2 SDK routing: XML settings use the
     * unversioned endpoint, devices without XML settings use v3. If the device
     * feature flag was not returned by the account API, fail closed instead
     * of guessing a write route.
     */
    private fun settingsWritePath(deviceId: String, section: String): String {
        val xmlSettings = deviceUsesXmlSettings[deviceId]
            ?: throw StarLineApiException(
                "StarLine не передал supported_features.config.xml для устройства. Обнови список устройств; запись настроек пока заблокирована, чтобы не выбрать неверный API-маршрут."
            )
        val versioned = if (xmlSettings) "" else "/v3"
        return "/json$versioned/device/${pathSegment(deviceId)}/settings/$section"
    }

    private suspend fun ensureDeviceWritable(deviceId: String) {
        // If a mutation is attempted before account discovery completed, load
        // the authoritative own/shared list first and fail closed on API errors.
        if (!deviceListLoaded) loadDevices()
        require(deviceId !in sharedDeviceIds) {
            "Это устройство предоставлено через общий доступ. NovaDrive пока разрешает только просмотр, пока StarLine не подтвердит права управления для этой роли."
        }
    }

    private fun firstString(json: JSONObject?, vararg keys: String): String? {
        if (json == null) return null
        for (key in keys) {
            val value = json.opt(key)
            if (value is String && value.isNotBlank() && value != "null") return value
            if (value is Number) return value.toString()
        }
        return null
    }

    private fun firstDouble(json: JSONObject?, vararg keys: String): Double? {
        if (json == null) return null
        for (key in keys) {
            val value = json.opt(key)
            val number = when (value) {
                is Number -> value.toDouble()
                is String -> value.replace(',', '.').toDoubleOrNull()
                else -> null
            }
            if (number != null && number.isFinite()) return number
        }
        return null
    }

    private fun firstInt(json: JSONObject?, vararg keys: String): Int? = firstDouble(json, *keys)?.toInt()

    private fun firstLong(json: JSONObject?, vararg keys: String): Long? {
        val value = firstDouble(json, *keys) ?: return null
        // Epoch timestamps may be delivered in milliseconds.
        return if (value > 10_000_000_000.0) (value / 1000.0).toLong() else value.toLong()
    }

    private fun firstBoolean(json: JSONObject?, vararg keys: String): Boolean? {
        if (json == null) return null
        for (key in keys) {
            when (val value = json.opt(key)) {
                is Boolean -> return value
                is Number -> if (value.toInt() == 0 || value.toInt() == 1) return value.toInt() == 1
                is String -> when (value.lowercase()) {
                    "true", "1", "on", "yes", "active", "online" -> return true
                    "false", "0", "off", "no", "inactive", "offline" -> return false
                }
            }
        }
        return null
    }

    private fun pathSegment(value: String): String = java.net.URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun digest(algorithm: String, value: String): String = MessageDigest.getInstance(algorithm)
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

    private fun parseJson(raw: String): JSONObject = try {
        JSONObject(raw)
    } catch (error: Exception) {
        throw StarLineApiException("Не удалось разобрать ответ StarLine API.", error)
    }

    data class StarLineSession(
        val userId: String,
        val slnetCookie: String,
        val expiresAtEpochSeconds: Long
    )

    companion object {
        private const val SLID_HOST = "id.starline.ru"
        private const val API_HOST = "developer.starline.ru"
        private const val SESSION_LIFETIME_SECONDS = 23L * 60L * 60L // Renew before the documented 24h limit.
        // Home Assistant's official integration advises >=90 s and uses 180 s by default.
        // Keep 3-minute polling to leave room under StarLine's 1000-request/day quota.
        private const val MIN_STATE_REFRESH_INTERVAL_SECONDS = 180L
        // OBD values update slowly on many StarLine complexes; avoid repeatedly
        // consuming the daily API budget when the user reopens the screen.
        private const val OBD_CACHE_TTL_SECONDS = 10_800L
        private const val OBD_MANUAL_REFRESH_COOLDOWN_SECONDS = 90L
        private const val TRACK_CACHE_TTL_SECONDS = 90L
        private const val TRACK_REQUEST_TIMEOUT_SECONDS = 18L
        private const val MAX_TRACK_RANGE_SECONDS = 86_400L
        private const val COMMAND_CONFIRMATION_ATTEMPTS = 5
        private const val COMMAND_CONFIRMATION_DELAY_MS = 2_500L
        private const val COMMAND_DEBOUNCE_MS = 15_000L
        // Persist an unresolved target for two minutes. The next send is blocked
        // across app restarts until a fresh snapshot resolves it or the interval expires.
        private const val COMMAND_PENDING_TIMEOUT_MS = 120_000L
        // The ownership marker expires well beyond the longest supported 60-minute
        // timed start, but cannot authorize a stop indefinitely after a manual start.
        private const val MAX_REMOTE_START_OWNERSHIP_AGE_MS = 2L * 60L * 60L * 1_000L
        private const val KEY_PENDING_ARM_TARGET_PREFIX = "starline.pending_arm_target."
        private const val KEY_PENDING_ARM_AT_PREFIX = "starline.pending_arm_at."
        private const val KEY_PENDING_ENGINE_ACTION_PREFIX = "starline.pending_engine_action."
        private const val KEY_PENDING_ENGINE_AT_PREFIX = "starline.pending_engine_at."
        private const val KEY_REMOTE_START_OWNERSHIP_PREFIX = "starline.remote_start_owned."
        private const val KEY_REMOTE_START_REQUEST_PREFIX = "starline.remote_start_requested."
        private const val MAX_PENDING_REMOTE_START_REQUEST_AGE_MS = 15L * 60L * 1_000L
        private const val KEY_PENDING_ACTION_PREFIX = "starline.pending_action."
        private const val KEY_PENDING_ACTION_AT_PREFIX = "starline.pending_action_at."
        private val CONTROL_LIBRARY_METADATA_KEYS = setOf("url", "code", "codestring", "message", "device_id", "deviceid")
        private const val SESSION_RENEWAL_MARGIN_SECONDS = 120L
        private const val JSON_MEDIA_TYPE_TEXT = "application/json; charset=utf-8"
        private val JSON_MEDIA_TYPE = JSON_MEDIA_TYPE_TEXT.toMediaType()

        private const val KEY_APP_ID = "starline.app_id"
        private const val KEY_APP_SECRET = "starline.app_secret"
        private const val KEY_LOGIN = "starline.login"
        private const val KEY_SLID_TOKEN = "starline.slid_token"
        private const val KEY_SLNET_TOKEN = "starline.slnet_cookie"
        private const val KEY_USER_ID = "starline.user_id"
        private const val KEY_SESSION_EXPIRY = "starline.session_expiry"
        private const val KEY_DEVICE_ID = "starline.device_id"
    }
}

class StarLineApiException(message: String, cause: Throwable? = null) : IOException(message, cause)

