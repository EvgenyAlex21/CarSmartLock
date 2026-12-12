package com.novadrive.data.source.starline

import com.novadrive.security.AndroidSecretVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
 * Personal, read-only StarLine Open API client.
 *
 * Authentication follows the public sample published in StarLine's own
 * `starline/openapi` GitLab project (app code -> app token -> SLID user token
 * -> slnet session). Password is used only for the login request and is never
 * persisted. App credentials and returned tokens are encrypted by Android
 * Keystore through [AndroidSecretVault].
 *
 * Command execution intentionally remains disabled until its exact request
 * schema and confirmation semantics are verified for the developer account
 * and the installed A97 firmware.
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
                isOnline = firstBoolean(item, "online", "is_online", "connected"),
                model = firstString(item, "model", "type", "device_type"),
                serialNumber = firstString(item, "serial", "serial_number", "imei")
            )
        }.distinctBy { it.id }
    }

    override suspend fun loadControls(deviceId: String): List<StarLineControl> = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбран StarLine." }
        ensureSession()
        // Read-only capability discovery. The path is documented in a public
        // OpenAPI specification mirror and must be cross-checked with the
        // developer portal before relying on it for command enablement.
        val root = authenticatedGet("/json/device/${pathSegment(deviceId)}/ctrls_library")
        ensureApiSuccess(root)
        val controls = root.optJSONObject("controls")
            ?: root.optJSONObject("data")?.optJSONObject("controls")
            ?: throw StarLineApiException("StarLine не вернул библиотеку кнопок управления.")
        val keys = controls.keys()
        buildList {
            while (keys.hasNext()) {
                val key = keys.next()
                val item = controls.optJSONObject(key)
                val title = item?.optString("title")?.takeIf { it.isNotBlank() && it != "null" } ?: key
                add(StarLineControl(key = key, title = title))
            }
        }.sortedBy { it.key }
    }

    override suspend fun loadState(deviceId: String): StarLineState = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбран StarLine." }
        ensureSession()
        val root = authenticatedGet("/json/v3/device/${pathSegment(deviceId)}/data")
        ensureApiSuccess(root)
        lastSanitizedSchema = buildSanitizedSchema(root)
        val payload = root.optJSONObject("data") ?: root
        val state = payload.optJSONObject("state") ?: payload
        val common = payload.optJSONObject("common") ?: payload
        val position = payload.optJSONObject("position") ?: payload.optJSONObject("gps")

        val timestamp = firstLong(payload, "timestamp", "time", "updated_at", "updatedAt")
            ?: firstLong(common, "timestamp", "time", "updated_at")
            ?: firstLong(root, "timestamp", "time")

        // StarLine's v3 position object uses x=longitude and y=latitude.
        // This coordinate order is documented in StarLine support discussion.
        val longitude = position?.let { firstDouble(it, "x", "lon", "longitude") }
        val latitude = position?.let { firstDouble(it, "y", "lat", "latitude") }

        StarLineState(
            isOnline = firstBoolean(state, "online", "is_online")
                ?: firstBoolean(payload, "online", "is_online"),
            isArmed = firstBoolean(state, "arm", "armed", "is_armed"),
            alarmTriggered = firstBoolean(state, "alarm", "alert", "alarm_triggered"),
            engineRunning = firstBoolean(state, "run", "engine_running"),
            ignitionOn = firstBoolean(state, "ign", "ignition"),
            remoteStartActive = firstBoolean(state, "r_start", "remote_start"),
            anyDoorOpen = firstBoolean(state, "door", "doors_open"),
            hoodOpen = firstBoolean(state, "hood", "hood_open"),
            trunkOpen = firstBoolean(state, "trunk", "trunk_open"),
            handbrakeOn = firstBoolean(state, "handbrake", "hand_brake"),
            brakePedalPressed = firstBoolean(state, "brake", "brake_pedal"),
            shockSensorBypassed = firstBoolean(state, "shock_bypass", "shock_sensor_bypassed"),
            tiltSensorBypassed = firstBoolean(state, "tilt_bypass", "tilt_sensor_bypassed"),
            engineTemperatureCelsius = firstDouble(common, "etemp", "engine_temperature"),
            cabinTemperatureCelsius = firstDouble(common, "ctemp", "cabin_temperature"),
            batteryVoltage = firstDouble(common, "battery", "voltage", "bat_voltage"),
            gpsSatellites = firstInt(common, "sat", "satellites", "gps_satellites"),
            gsmSignalLevel = firstInt(common, "gsm", "gsm_level", "signal"),
            latitude = latitude,
            longitude = longitude,
            updatedAtEpochSeconds = timestamp,
            mileageKm = firstDouble(common, "mileage", "mileage_km") ?: firstDouble(state, "mileage"),
            fuelPercent = firstDouble(common, "fuel", "fuel_level", "fuel_percent")
        )
    }

    override suspend fun sendCommand(deviceId: String, command: StarLineCommand): StarLineCommandResult {
        // No command is sent in this build. The next phase will enable only
        // commands whose exact API schema and A97 support have been verified.
        return StarLineCommandResult(
            accepted = false,
            message = "Команды StarLine пока заблокированы: сначала завершаем проверку схемы Open API и устройства A97."
        )
    }

    suspend fun forgetCredentials() = withContext(Dispatchers.IO) {
        listOf(
            KEY_APP_ID, KEY_APP_SECRET, KEY_LOGIN, KEY_SLID_TOKEN, KEY_SLNET_TOKEN,
            KEY_USER_ID, KEY_SESSION_EXPIRY, KEY_DEVICE_ID
        ).forEach(vault::remove)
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

