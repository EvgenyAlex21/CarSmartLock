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
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
) : StarLineOpenApiClient {

    private val stateRequestMutex = Mutex()
    private val commandRequestMutex = Mutex()
    @Volatile private var lastCommandAttemptAtEpochMillis: Long = 0L
    @Volatile private var cachedStateDeviceId: String? = null
    @Volatile private var cachedState: StarLineState? = null
    @Volatile private var cachedStateFetchedAtEpochSeconds: Long = 0L
    @Volatile private var cachedEventDescriptions: Map<Pair<Int, Int>, String>? = null
    @Volatile private var cachedObdDeviceId: String? = null
    @Volatile private var cachedObdReport: StarLineObdReport? = null
    @Volatile private var cachedObdFetchedAtEpochSeconds: Long = 0L
    @Volatile private var cachedTrackKey: String? = null
    @Volatile private var cachedTrack: StarLineTrack? = null
    @Volatile private var cachedTrackFetchedAtEpochSeconds: Long = 0L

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
        val rawDevices = findDeviceCollection(root)
        if (rawDevices.isEmpty()) {
            throw StarLineApiException("StarLine авторизовал аккаунт, но список устройств не найден в ответе API.")
        }
        rawDevices.mapNotNull { item ->
            val id = firstString(item, "id", "device_id", "deviceId", "uid") ?: return@mapNotNull null
            val name = firstString(item, "alias", "name", "title", "model") ?: "Устройство StarLine"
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
                supportedFunctions = readStringArray(item.optJSONArray("functions")),
                supportedControlTypes = readControlTypes(item.optJSONArray("controls"))
            )
        }.distinctBy { it.id }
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
        val sections = listOf(
            "remote_start" to "Автозапуск",
            "webasto" to "Предпусковой подогреватель",
            "monitoring" to "Телематика и мониторинг",
            "shock_sens" to "Датчики удара"
        ).mapNotNull { (key, title) ->
            val value = data.opt(key)
            if (value != null && value != JSONObject.NULL) title else null
        }
        val values = listOf(
            "remote_start" to "Автозапуск",
            "webasto" to "Webasto",
            "monitoring" to "Мониторинг",
            "shock_sens" to "Датчики удара"
        ).flatMap { (key, title) ->
            flattenSafeSettings(data.optJSONObject(key), title).take(30)
        }.take(80)
        StarLineDeviceSettings(
            deviceName = firstString(general, "name", "alias"),
            simPhoneNumber = firstString(general, "tel", "phone", "phone_number"),
            firmwareVersion = firstString(general, "fw_version", "firmware_version"),
            availableSections = sections,
            values = values,
            fetchedAtEpochSeconds = Instant.now().epochSecond
        )
    }

    override suspend fun loadObdReport(deviceId: String): StarLineObdReport = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        val now = Instant.now().epochSecond
        val cached = cachedObdReport
        if (cached != null && cachedObdDeviceId == deviceId && now - cachedObdFetchedAtEpochSeconds < OBD_CACHE_TTL_SECONDS) {
            return@withContext cached
        }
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
                val item = rawErrors.optJSONObject(index) ?: continue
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
                .put("split_way", false)
        )
        ensureApiSuccess(response)
        val data = response.optJSONObject("data") ?: response.optJSONObject("result") ?: response
        val points = mutableListOf<StarLineTrackPoint>()
        collectTrackPoints(data, points)
        val normalized = points.distinctBy { Triple(it.latitude, it.longitude, it.timestampEpochSeconds) }
            .let { list -> if (list.size > 1 && list.all { it.timestampEpochSeconds != null }) list.sortedBy { it.timestampEpochSeconds } else list }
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

    override suspend fun loadComfortOptions(deviceId: String): List<String> = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        ensureSession()
        val root = authenticatedGet("/json/v1/device/${pathSegment(deviceId)}/supported_comfort_options")
        ensureApiSuccess(root)
        val data = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root
        val raw = data.opt("comfort_options")
            ?: data.opt("options")
            ?: data.opt("supported_comfort_options")
            ?: data
        extractComfortOptionNames(raw).distinct().take(50)
    }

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
            if (depth > 4 || result.size >= 100) return
            when (value) {
                is JSONObject -> {
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val normalized = key.lowercase()
                        if (listOf("password", "passwd", "secret", "token", "pin", "code", "imei", "serial", "phone", "tel").any { it in normalized }) continue
                        visit(value.opt(key), if (path.isBlank()) key else "$path.$key", depth + 1)
                    }
                }
                is JSONArray -> Unit // Preserve only simple, named settings values.
                is String -> if (value.isNotBlank() && value.length <= 120) result += StarLineSettingValue(section, path, value)
                is Number, is Boolean -> result += StarLineSettingValue(section, path, value.toString())
                else -> Unit
            }
        }
        visit(root, "", 0)
        return result
    }

    /** StarLine v3 position objects use x=longitude and y=latitude, as in device state. */
    private fun collectTrackPoints(value: Any?, output: MutableList<StarLineTrackPoint>) {
        when (value) {
            is JSONObject -> {
                val latitude = firstDouble(value, "latitude", "lat") ?: firstDouble(value, "y")
                val longitude = firstDouble(value, "longitude", "lon", "lng") ?: firstDouble(value, "x")
                if (latitude != null && longitude != null && latitude in -90.0..90.0 && longitude in -180.0..180.0) {
                    output += StarLineTrackPoint(
                        latitude = latitude,
                        longitude = longitude,
                        timestampEpochSeconds = firstLong(value, "timestamp", "ts", "time"),
                        directionDegrees = firstDouble(value, "direction", "dir", "heading")
                    )
                }
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val child = value.opt(key)
                    if (child is JSONObject || child is JSONArray) collectTrackPoints(child, output)
                }
            }
            is JSONArray -> for (index in 0 until value.length()) collectTrackPoints(value.opt(index), output)
        }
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
            val mapped = StarLinePayloadMapper.map(root)
            cachedStateDeviceId = deviceId
            cachedState = mapped
            cachedStateFetchedAtEpochSeconds = now
            mapped
        }
    }

    override suspend fun sendCommand(deviceId: String, command: StarLineCommand): StarLineCommandResult =
        withContext(Dispatchers.IO) {
            require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
            commandRequestMutex.withLock {
                val nowMillis = System.currentTimeMillis()
                if (nowMillis - lastCommandAttemptAtEpochMillis < COMMAND_DEBOUNCE_MS) {
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Команда недавно отправлялась. Подожди подтверждения и обнови состояние перед повторной попыткой."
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
                val before = loadState(deviceId, forceFresh = true)
                if (before.isArmed == null) {
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "StarLine не передал достоверный флаг охраны. Команда не отправлена.",
                        observedState = before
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

                lastCommandAttemptAtEpochMillis = System.currentTimeMillis()
                vault.put(pendingArmTargetKey(deviceId), targetArmed.toString())
                vault.put(pendingArmAtKey(deviceId), lastCommandAttemptAtEpochMillis.toString())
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
        nowMillis: Long
    ): StarLineCommandResult {
        ensureSession()
        val before = loadState(deviceId, forceFresh = true)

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
        val wireCommand = StarLineCommandProtocol.resolveEngineCommand(command, advertised)
        if (wireCommand == null) {
            val alias = StarLineCommandProtocol.requiredAlias(command) ?: "команду двигателя"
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

        val payload = JSONObject()
            .put("type", wireCommand.type)
            .put(wireCommand.valueField, wireCommand.value)

        lastCommandAttemptAtEpochMillis = System.currentTimeMillis()
        vault.put(pendingActionKey, command.name)
        vault.put(pendingAtKey, lastCommandAttemptAtEpochMillis.toString())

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
            return StarLineCommandResult(
                accepted = false,
                message = "StarLine не подтвердил приём команды: ${rejected.message ?: "неизвестный ответ"}. Автоматической повторной отправки не будет.",
                observedState = before,
                requestMayHaveReachedServer = true
            )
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
        nowMillis: Long
    ): StarLineCommandResult {
        ensureSession()
        val before = loadState(deviceId, forceFresh = true)
        if (before.isOnline == false) {
            return StarLineCommandResult(
                accepted = false,
                message = "Команда не отправлена: StarLine не подтвердил связь с устройством.",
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
        lastCommandAttemptAtEpochMillis = System.currentTimeMillis()
        vault.put(pendingActionKey, command.name)
        vault.put(pendingAtKey, lastCommandAttemptAtEpochMillis.toString())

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
            StarLineCommand.GET_SIM_BALANCE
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
            StarLineCommand.GET_SIM_BALANCE -> {
                val oldTimestamp = before.simBalance?.updatedAtEpochSeconds ?: 0L
                val newTimestamp = latest.simBalance?.updatedAtEpochSeconds ?: 0L
                newTimestamp > oldTimestamp
            }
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
        StarLineCommand.GET_SIM_BALANCE -> "Баланс SIM обновлён по данным A97."
        else -> actionAcceptedMessage(command)
    }

    private fun actionAcceptedMessage(command: StarLineCommand): String = when (command) {
        StarLineCommand.HORN_AND_LIGHTS -> "StarLine принял запрос звукового сигнала. Сам факт звучания не подтверждается телеметрией."
        StarLineCommand.DISARM_TRUNK -> "StarLine принял запрос на снятие багажника с охраны. Отдельное подтверждение состояния не предоставлено."
        StarLineCommand.PANIC -> "StarLine принял тревожную команду. Срабатывание сирены не подтверждается телеметрией."
        StarLineCommand.UPDATE_POSITION -> "StarLine принял запрос координат, но новая GPS-точка пока не получена."
        StarLineCommand.GET_SIM_BALANCE -> "StarLine принял запрос баланса SIM, но новый баланс пока не получен."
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

    private suspend fun authenticatedPostJson(path: String, json: JSONObject): JSONObject {
        val token = vault.get(KEY_SLNET_TOKEN)
            ?: throw StarLineApiException("Нет активной сессии StarLine.")
        val body = json.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("https://$API_HOST$path")
            .header("Cookie", "slnet=$token")
            .header("Accept", "application/json")
            .post(body)
            .build()
        return executeJson(request)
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
        vault.get(KEY_DEVICE_ID)?.let {
            clearPendingArmCommand(it)
            clearPendingEngineCommand(it)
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

    private suspend fun executeJson(request: Request): JSONObject = withContext(Dispatchers.IO) {
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw StarLineApiException("StarLine вернул HTTP ${response.code}.")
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
            throw StarLineApiException("StarLine API вернул код $code.")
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
                is JSONObject -> firstString(value, "value", "type", "key")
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

    private fun findDeviceCollection(root: JSONObject): List<JSONObject> {
        val directData = root.opt("data")
        if (directData is JSONArray) {
            val directItems = (0 until directData.length()).mapNotNull { directData.optJSONObject(it) }
            if (directItems.isNotEmpty()) return directItems
        }
        val queue = ArrayDeque<JSONObject>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val keys = current.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = current.opt(key)
                if (key.equals("devices", true) || key.equals("device_list", true) || key.equals("sharedDevices", true)) {
                    when (value) {
                        is JSONArray -> return (0 until value.length()).mapNotNull { value.optJSONObject(it) }
                        is JSONObject -> {
                            val names = value.names()
                            val mapped = if (names == null) emptyList() else
                                (0 until names.length()).mapNotNull { index -> value.optJSONObject(names.optString(index)) }
                            if (mapped.isNotEmpty()) return mapped
                        }
                    }
                }
                if (value is JSONObject) queue.add(value)
            }
        }
        return emptyList()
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
        private const val TRACK_CACHE_TTL_SECONDS = 90L
        private const val MAX_TRACK_RANGE_SECONDS = 86_400L
        private const val COMMAND_CONFIRMATION_ATTEMPTS = 5
        private const val COMMAND_CONFIRMATION_DELAY_MS = 2_500L
        private const val COMMAND_DEBOUNCE_MS = 15_000L
        // Persist an unresolved target for two minutes. The next send is blocked
        // across app restarts until a fresh snapshot resolves it or the interval expires.
        private const val COMMAND_PENDING_TIMEOUT_MS = 120_000L
        private const val KEY_PENDING_ARM_TARGET_PREFIX = "starline.pending_arm_target."
        private const val KEY_PENDING_ARM_AT_PREFIX = "starline.pending_arm_at."
        private const val KEY_PENDING_ENGINE_ACTION_PREFIX = "starline.pending_engine_action."
        private const val KEY_PENDING_ENGINE_AT_PREFIX = "starline.pending_engine_at."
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

