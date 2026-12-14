package com.carsmartlock.data.source.starline

import com.carsmartlock.security.AndroidSecretVault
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

   
                                                                          
                                                                                   
                                                                                 
                                                                                     
  
                                                                       
                                                                              
                                                                              
                                                                          
                                         
  
                                                                                  
                                                                          
                                                                           
                                                            
                                                                              
                                                                           
                                                                            
                                                                            
                                                                             
                     
   
class StarLineHttpApiClient(
    private val vault: AndroidSecretVault,
    private val http: OkHttpClient = OkHttpClient.Builder()
                                                                                 
        .retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
) : StarLineOpenApiClient {

    private val stateRequestMutex = Mutex()
    private val commandRequestMutex = Mutex()
                                                                                  
                                                                            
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
                                                                                  
                                                                                  
        sharedDeviceIds = devices.filter { it.isShared }.map { it.id }.toSet()
        val currentDeviceIds = devices.map { it.id }.toSet()
        val newlyReportedXmlFlags = devices.mapNotNull { device ->
            device.usesXmlSettings?.let { device.id to it }
        }.toMap()
                                                                              
                                                                               
                                                                       
        deviceUsesXmlSettings = deviceUsesXmlSettings
            .filterKeys { it in currentDeviceIds } + newlyReportedXmlFlags
        deviceListLoaded = true
        devices
    }

    override suspend fun loadControls(deviceId: String): List<StarLineControl> = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбран StarLine." }
        ensureSession()

                                                                                     
                                                                               
                                                                                  
                                                                              
                                                                                     
        val infoRoot = runCatching {
            authenticatedGet("/json/v1/device/${pathSegment(deviceId)}/info")
        }.getOrNull()
        val deviceControlKeys = extractDeviceControlKeys(infoRoot)

        val libraryRoot = runCatching {
            authenticatedGet("/json/device/${pathSegment(deviceId)}/ctrls_library")
        }.getOrNull()
        val libraryTitles = extractControlTitles(libraryRoot)

                                                                           
                                                                               
                                                                  
        val summaryControlKeys = runCatching {
            loadDevices().firstOrNull { it.id == deviceId }?.supportedControlTypes.orEmpty()
        }.getOrDefault(emptyList())

                                                                                   
                                                                                   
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
                val dictionaryDescription = if (groupId != null && type != null) descriptions[groupId to type] else null
                val rawDescription = firstString(
                    item,
                    "description", "desc", "title", "name", "event_name", "eventName",
                    "text", "message", "label", "event_description", "eventDescription"
                )
                val description = dictionaryDescription?.takeIf { it.isNotBlank() }
                    ?: rawDescription?.takeIf { it.isNotBlank() }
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
        val settingsVin = StarLineSettingsPresentation.extractVehicleVin(values)
        val resolvedVehicleInfo = if (settingsVin != null && vehicleInfo?.vin.isNullOrBlank()) {
            (vehicleInfo ?: StarLineVehicleInfo()).copy(vin = settingsVin)
        } else {
            vehicleInfo
        }
        StarLineDeviceSettings(
            deviceName = firstString(general, "name", "alias") ?: vehicleInfo?.name,
            simPhoneNumber = firstString(general, "tel", "phone", "phone_number") ?: vehicleInfo?.phoneNumber,
            firmwareVersion = firstString(general, "fw_version", "firmware_version"),
            availableSections = sections,
            values = values,
            vehicleInfo = resolvedVehicleInfo,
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
                                                                                                    
        val existing = loadVehicleInfo(deviceId)
                                                                               
                                                                              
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

    override suspend fun loadObdReport(deviceId: String, forceRefresh: Boolean): StarLineObdReport = withContext(Dispatchers.IO) {
        require(deviceId.isNotBlank()) { "Не выбрано устройство StarLine." }
        val now = Instant.now().epochSecond
        val cached = cachedObdReport
        if (!forceRefresh && cached != null && cachedObdDeviceId == deviceId && now - cachedObdFetchedAtEpochSeconds < OBD_CACHE_TTL_SECONDS) {
            return@withContext cached
        }
                                                                                    
                                                                                     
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
            paramsError = "Ответ получен, но структура obd_params не распознана. Нужен обезличенный пример ответа StarLine."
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
            errorsError = "Ответ получен, но массив obd_errors не найден. Это нельзя трактовать как отсутствие ошибок; нужна обезличенная структура ответа StarLine."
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
                                                                                  
        ensureApiSuccess(data)
                                                                           
                                                                                 
        val normalized = StarLineTrackPayloadMapper.mapDetailed(data)
        val track = StarLineTrack(
            points = normalized.points,
            beginEpochSeconds = beginEpochSeconds,
            endEpochSeconds = endEpochSeconds,
                                                                                            
                                                                                   
            distanceKm = firstDouble(data, "distance_km", "mileage_km")
                ?: firstDouble(data, "mileage")?.div(1_000.0),
            durationSeconds = firstLong(data, "duration_seconds", "duration_sec", "travel_time_seconds", "travel_time", "moving_time"),
            fetchedAtEpochSeconds = now,
            truncated = normalized.truncated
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

                                                                                     
                                                                                    
                                                                                         
                                                                                    
        val before = loadSmartComfortOptions(deviceId)
        val beforeById = before.associateBy { it.id }
        val changed = options.filter { requested ->
            val current = beforeById[requested.id]
                ?: throw StarLineApiException("Опция ${requested.name ?: requested.id} больше не объявлена этим StarLine. Обнови список; запрос не отправлен.")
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
                        message = "Предыдущий запрос охраны остаётся неподтверждённым: StarLine не вернул состояние охраны. CarSmartLock не отправит повторную команду, пока состояние не станет известно.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                    PendingArmDecision.BLOCK_RETRY -> return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Предыдущий запрос охраны ещё не разрешён. CarSmartLock не отправит повторную команду, пока не увидит результат или не истечёт защитный интервал. Обнови состояние StarLine позже.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                    PendingArmDecision.EXPIRED -> {
                                                                                            
                                                                                            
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

                if (targetArmed && (before.anyDoorOpen == true || before.hoodOpen == true || before.trunkOpen == true)) {
                    val reasons = buildList {
                        if (before.anyDoorOpen == true) add("открыта дверь")
                        if (before.hoodOpen == true) add("открыт капот")
                        if (before.trunkOpen == true) add("открыт багажник")
                    }
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Постановка на охрану заблокирована: ${reasons.joinToString()}. Команда не отправлена.",
                        observedState = before
                    )
                }

                val requiredAlias = if (targetArmed) "arm_start" else "arm_stop"
                                                                                    
                                                                                      
                                                                           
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
                        "Список controls конкретного StarLine и ctrls_library не содержат $requiredAlias или общий ключ arm."
                    }
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "$detail Команда не отправлена. Сначала обнови каталог доступных команд в настройках StarLine.",
                        observedState = before
                    )
                }

                                                                                      
                                                                                  
                                                                                  
                                                                              
                                                                                  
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
                                                                                           
                                                                                        
                    throw cancelled
                } catch (error: Exception) {
                    cachedState = null
                    cachedStateDeviceId = null
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "Не удалось надёжно прочитать ответ отправки. Запрос мог дойти до StarLine; не повторяй его сразу. Сначала обнови состояние StarLine. (${error.message ?: "неизвестная ошибка"})",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                }
                try {
                    ensureCommandAccepted(response)
                } catch (rejected: StarLineApiException) {
                                                                                      
                                                                                            
                                                                 
                    cachedState = null
                    cachedStateDeviceId = null
                    return@withLock StarLineCommandResult(
                        accepted = false,
                        message = "StarLine не подтвердил приём команды: ${rejected.message ?: "неизвестный ответ"}. Запрос не будет отправлен повторно автоматически; обнови состояние StarLine перед следующей попыткой.",
                        observedState = before,
                        requestMayHaveReachedServer = true
                    )
                }
                val commandId = firstString(response, "command_id", "commandId", "id")
                invalidateStateCache()

                                                                             
                                                                                       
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
                                message = if (targetArmed) "Охрана включена и подтверждена состоянием StarLine." else "Охрана выключена и подтверждена состоянием StarLine.",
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
                message = "Команда двигателя не отправлена: StarLine сообщил, что блок не в сети.",
                observedState = before
            )
        }
        // Keep ownership evidence alive while fresh StarLine reads continue to
        // confirm that the engine is running. An explicit OFF state clears it.
        observeRemoteStartOwnershipFromState(deviceId, before)
        val appOwnedRemoteStart = wasRemoteStartStartedByCarSmartLock(deviceId)
        val engineActiveFromTelemetry = before.engineRunning == true || before.remoteStartActive == true
        val engineTelemetryUnknown = before.engineRunning == null && before.remoteStartActive != true
        if (command == StarLineCommand.STOP_ENGINE &&
            !engineActiveFromTelemetry && !(appOwnedRemoteStart && engineTelemetryUnknown)
        ) {
            return StarLineCommandResult(
                accepted = false,
                message = "Остановка не отправлена: StarLine не подтвердил работающий двигатель, активный дистанционный запуск или ранее подтверждённый запуск CarSmartLock.",
                observedState = before
            )
        }

                                                                                    
                                                                                      
                                                                                     
                                                                                         
        before = before.copy(
            isMoving = StarLinePositionFreshness.currentMovement(before, Instant.now().epochSecond)
        )

                                                                                  
                                                                       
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
            val detail = controlsError?.let { "Не удалось получить каталог команд StarLine: $it." }
                ?: "Выбранный StarLine не объявил ни один из вариантов: $alias."
            return StarLineCommandResult(
                accepted = false,
                message = "$detail Запрос не отправлен.",
                observedState = before
            )
        }

                                                                                
                                                                                 
                                           
        val safetyReason = when (command) {
            StarLineCommand.START_ENGINE -> StarLineCommandSafety.startBlockReason(before)
            StarLineCommand.STOP_ENGINE -> StarLineCommandSafety.stopBlockReason(
                before,
                appOwnedRemoteStart = appOwnedRemoteStart
            )
            else -> "Неподдерживаемая команда двигателя."
        }
        if (safetyReason != null) {
            return StarLineCommandResult(accepted = false, message = safetyReason, observedState = before)
        }

        val payload = if (timedCommand != null) {
                                                                               
                                                                  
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
                        "Запуск двигателя подтверждён состоянием StarLine."
                    } else {
                        "Остановка дистанционного двигателя подтверждена состоянием StarLine."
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

                                                            
    private suspend fun sendAdvertisedActionLocked(
        deviceId: String,
        command: StarLineCommand,
        nowMillis: Long,
        confirmationAttemptsOverride: Int? = null
    ): StarLineCommandResult {
        ensureSession()
        val before = loadState(deviceId, forceFresh = true)
                                                                                    
                                                                                    
                                                                                    
                                        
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
                else -> null
            }
            StarLineCommand.CALL_DEVICE -> null
            StarLineCommand.WEBASTO_ENABLE -> when {
                before.isOnline != true -> "Включение Webasto заблокировано: связь с StarLine не подтверждена."
                before.webastoActive == true -> "Предпусковой подогреватель уже включён."
                else -> null
            }
            StarLineCommand.WEBASTO_DISABLE -> when {
                before.isOnline != true -> "Выключение Webasto заблокировано: связь с StarLine не подтверждена."
                before.webastoActive == null -> "Выключение Webasto заблокировано: текущее состояние подогревателя неизвестно."
                before.webastoActive == false -> "Предпусковой подогреватель уже выключен."
                else -> null
            }
            StarLineCommand.RESET_MOTOR_HOURS -> when {
                before.isOnline == false -> "Сброс моточасов заблокирован: StarLine сообщил, что блок не в сети."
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
            val alreadyAtTarget = when (command) {
                StarLineCommand.ARM_QUIET -> before.isArmed == true
                StarLineCommand.DISARM_QUIET -> before.isArmed == false
                StarLineCommand.SERVICE_MODE_ENABLE -> before.valetMode == true
                StarLineCommand.SERVICE_MODE_DISABLE -> before.valetMode == false
                StarLineCommand.HANDS_FREE_ENABLE -> before.handsFreeMode == true
                StarLineCommand.HANDS_FREE_DISABLE -> before.handsFreeMode == false
                StarLineCommand.WEBASTO_ENABLE -> before.webastoActive == true
                StarLineCommand.WEBASTO_DISABLE -> before.webastoActive == false
                else -> false
            }
            if (gpsTimestampAdvanced || alreadyAtTarget) {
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
            val detail = controlsError?.let { "Не удалось получить каталог команд StarLine: $it." }
                ?: "Выбранный StarLine не объявил команду $alias."
            return StarLineCommandResult(accepted = false, message = "$detail Запрос не отправлен.", observedState = before)
        }

        val candidatePayloads = buildList {
            add(JSONObject().put("type", wireCommand.type).put(wireCommand.valueField, wireCommand.value))
            if (wireCommand.valueField != "value") {
                add(JSONObject().put("type", wireCommand.type).put("value", wireCommand.value))
            }
            add(JSONObject().put("type", wireCommand.type))
            when (command) {
                StarLineCommand.ARM_QUIET -> {
                    add(JSONObject().put("type", "arm").put("arm", 1).put("silent", 1))
                    add(JSONObject().put("type", "arm_start").put("arm_start", 1).put("silent", 1))
                }
                StarLineCommand.DISARM_QUIET -> {
                    add(JSONObject().put("type", "arm").put("arm", 0).put("silent", 1))
                    add(JSONObject().put("type", "arm_stop").put("arm_stop", 1).put("silent", 1))
                }
                else -> Unit
            }
        }.distinctBy { it.toString() }

        val commandAttemptAt = System.currentTimeMillis()
        lastCommandAttemptsByKey[commandAttemptKey(deviceId, command)] = commandAttemptAt
        vault.put(pendingActionKey, command.name)
        vault.put(pendingAtKey, commandAttemptAt.toString())

        var response: JSONObject? = null
        var lastReject: String? = null
        var mayHaveReached = false
        for (payload in candidatePayloads) {
            try {
                val attempt = authenticatedPostJson("/json/v1/device/${pathSegment(deviceId)}/set_param", payload)
                mayHaveReached = true
                ensureCommandAccepted(attempt)
                response = attempt
                break
            } catch (cancelled: CancellationException) {
                clearPendingAction(deviceId, command)
                throw cancelled
            } catch (rejected: StarLineApiException) {
                lastReject = rejected.message
                continue
            } catch (error: Exception) {
                clearPendingAction(deviceId, command)
                invalidateStateCache()
                return StarLineCommandResult(
                    accepted = false,
                    message = "Ответ StarLine не получен. Команда могла дойти до устройства; не повторяй её сразу. (${error.message ?: "ошибка соединения"})",
                    observedState = before,
                    requestMayHaveReachedServer = true
                )
            }
        }
        if (response == null) {
            clearPendingAction(deviceId, command)
            invalidateStateCache()
            val quietHint = if (command == StarLineCommand.ARM_QUIET || command == StarLineCommand.DISARM_QUIET) {
                " Тихая охрана отклонена API этого устройства (code=400). Используй обычные «Поставить» / «Снять» — они проходят по другому каналу."
            } else ""
            return StarLineCommandResult(
                accepted = false,
                message = "StarLine не подтвердил приём команды: ${lastReject ?: "неизвестный ответ"}.$quietHint Автоматической повторной отправки не будет.",
                observedState = before,
                requestMayHaveReachedServer = mayHaveReached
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
                                                                               
                                                                                  
                                                                                  
                                                                                     
        val confirmationAttempts = confirmationAttemptsOverride ?: when (command) {
            StarLineCommand.UPDATE_POSITION -> COMMAND_CONFIRMATION_ATTEMPTS
            StarLineCommand.GET_SIM_BALANCE, StarLineCommand.GET_SIM_BALANCE_2 -> 1
            StarLineCommand.ARM_QUIET, StarLineCommand.DISARM_QUIET -> 6
            else -> COMMAND_CONFIRMATION_ATTEMPTS
        }
        val confirmationDelayMs = when (command) {
            StarLineCommand.ARM_QUIET, StarLineCommand.DISARM_QUIET -> 1_800L
            else -> COMMAND_CONFIRMATION_DELAY_MS
        }
        repeat(confirmationAttempts) {
            delay(confirmationDelayMs)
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

        clearPendingAction(deviceId, command)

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
        StarLineCommand.ARM_QUIET -> "Автомобиль поставлен на охрану в тихом режиме; состояние подтверждено StarLine."
        StarLineCommand.DISARM_QUIET -> "Автомобиль снят с охраны в тихом режиме; состояние подтверждено StarLine."
        StarLineCommand.SERVICE_MODE_ENABLE -> "Сервисный режим включён и подтверждён StarLine."
        StarLineCommand.SERVICE_MODE_DISABLE -> "Сервисный режим выключен и подтверждён StarLine."
        StarLineCommand.HANDS_FREE_ENABLE -> "Свободные руки включены и подтверждены StarLine."
        StarLineCommand.HANDS_FREE_DISABLE -> "Свободные руки выключены и подтверждены StarLine."
        StarLineCommand.UPDATE_POSITION -> "Координаты обновлены; новый timestamp получен от StarLine."
        StarLineCommand.GET_SIM_BALANCE -> "Баланс SIM1 обновлён по данным StarLine."
        StarLineCommand.GET_SIM_BALANCE_2 -> "Баланс SIM2 обновлён по данным StarLine."
        StarLineCommand.RESET_MOTOR_HOURS -> "Счётчик моточасов сброшен; новое значение получено от StarLine."
        StarLineCommand.WEBASTO_ENABLE -> "Предпусковой подогреватель включён и подтверждён StarLine."
        StarLineCommand.WEBASTO_DISABLE -> "Предпусковой подогреватель выключен и подтверждён StarLine."
        else -> actionAcceptedMessage(command)
    }

    private fun actionAcceptedMessage(command: StarLineCommand): String = when (command) {
        StarLineCommand.ARM_QUIET -> "StarLine принял тихую постановку. Состояние охраны пока не подтверждено повторным чтением — обнови экран через несколько секунд."
        StarLineCommand.DISARM_QUIET -> "StarLine принял тихое снятие. Состояние охраны пока не подтверждено повторным чтением — обнови экран через несколько секунд."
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

       
                                                                                
                                                                                   
       
    fun observeRemoteStartOwnershipFromState(deviceId: String, state: StarLineState) {
        if (deviceId.isBlank()) return
        val active = state.engineRunning == true || state.remoteStartActive == true
        if (active) {
            val requestedAt = vault.get(remoteStartRequestKey(deviceId))?.toLongOrNull()
            val ownedAt = vault.get(remoteStartOwnershipKey(deviceId))?.toLongOrNull()
            if (requestedAt != null && requestedAt > 0L || ownedAt != null && ownedAt > 0L) {
                // Refresh the ownership lease on every fresh positive engine read;
                // otherwise a long-running engine eventually loses its stop authorization.
                vault.put(remoteStartOwnershipKey(deviceId), System.currentTimeMillis().toString())
                vault.remove(remoteStartRequestKey(deviceId))
            }
        } else if (state.engineRunning == false && state.remoteStartActive != true) {
            vault.remove(remoteStartOwnershipKey(deviceId))
                                                                                    
                                                                           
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

    fun wasRemoteStartStartedByCarSmartLock(deviceId: String): Boolean {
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
                                                                                 
                                                                               
                                                                                
                                  
        timeoutSeconds?.let { call.timeout().timeout(it, TimeUnit.SECONDS) }
        call.execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(body) }.getOrNull()?.let { json ->
                    firstString(json, "codestring", "message", "error_description", "error", "reason")
                }?.take(240)
                val message = "StarLine вернул HTTP ${response.code}${detail?.let { ": $it" }.orEmpty()}."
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

       
                                                                               
                                                                               
                                                                                
       
    private fun buildSanitizedSchema(root: JSONObject): String {
        val lines = mutableListOf("CarSmartLock · безопасная структура ответа StarLine", "Значения чувствительных полей скрыты.")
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

       
                                                                          
                                                                         
       
    private fun findDeviceCollections(root: JSONObject): List<DeviceCollectionEntry> {
        val owned = mutableListOf<DeviceCollectionEntry>()
        val shared = mutableListOf<DeviceCollectionEntry>()
        val queue = ArrayDeque<JSONObject>()
        queue.add(root)
                                                                             
                                                      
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
                                                                                
        return owned + shared
    }

       
                                                                             
                                                                          
                                                                        
                                                                             
       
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

       
                                                                        
                                                                               
                                                                            
                                 
       
    private fun settingsWritePath(deviceId: String, section: String): String {
        val xmlSettings = deviceUsesXmlSettings[deviceId]
            ?: throw StarLineApiException(
                "StarLine не передал supported_features.config.xml для устройства. Обнови список устройств; запись настроек пока заблокирована, чтобы не выбрать неверный API-маршрут."
            )
        val versioned = if (xmlSettings) "" else "/v3"
        return "/json$versioned/device/${pathSegment(deviceId)}/settings/$section"
    }

    private suspend fun ensureDeviceWritable(deviceId: String) {
                                                                              
                                                                                 
        if (!deviceListLoaded) loadDevices()
        require(deviceId !in sharedDeviceIds) {
            "Это устройство предоставлено через общий доступ. CarSmartLock пока разрешает только просмотр, пока StarLine не подтвердит права управления для этой роли."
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
        private const val SESSION_LIFETIME_SECONDS = 23L * 60L * 60L                                          
                                                                                          
                                                                                       
        private const val MIN_STATE_REFRESH_INTERVAL_SECONDS = 45L
                                                                                
                                                                           
        private const val OBD_CACHE_TTL_SECONDS = 10_800L
        private const val OBD_MANUAL_REFRESH_COOLDOWN_SECONDS = 90L
        private const val TRACK_CACHE_TTL_SECONDS = 90L
        private const val TRACK_REQUEST_TIMEOUT_SECONDS = 18L
        private const val MAX_TRACK_RANGE_SECONDS = 86_400L
        private const val COMMAND_CONFIRMATION_ATTEMPTS = 3
        private const val COMMAND_CONFIRMATION_DELAY_MS = 1_200L
        private const val COMMAND_DEBOUNCE_MS = 5_000L
                                                                                 
                                                                                          
        private const val COMMAND_PENDING_TIMEOUT_MS = 35_000L
                                                                                   
                                                                                      
        private const val MAX_REMOTE_START_OWNERSHIP_AGE_MS = 12L * 60L * 60L * 1_000L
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

