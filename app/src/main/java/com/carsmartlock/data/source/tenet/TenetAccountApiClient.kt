package com.carsmartlock.data.source.tenet

import com.carsmartlock.security.AndroidSecretVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

   
                                       
  
                                                                                  
                                                                                     
                                                                                            
  
                                                                                      
                                                                                      
   
class TenetAccountApiClient(
    private val vault: AndroidSecretVault,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
                                                                                          
                                                                                
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
) {
    suspend fun loginAndFindVehicle(
        login: String,
        password: CharArray,
        vin: String
    ): TenetAccountConnectResult = withContext(Dispatchers.IO) {
        try {
            require(login.isNotBlank()) { "Укажи логин TENET." }
            require(password.isNotEmpty()) { "Укажи пароль TENET." }
            require(VIN_PATTERN.matches(vin.trim().uppercase())) { "VIN должен содержать 17 допустимых символов." }

                                                                                         
                                                                                         
            val passwordValue = String(password)
            val url = HttpUrl.Builder()
                .scheme("https")
                .host(GATEWAY_HOST)
                .addPathSegments("garage/v1/Auth/LoginByPassword")
                .addQueryParameter("l", login.trim())
                .addQueryParameter("p", passwordValue)
                .build()

            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .header("Cache-Control", "no-store")
                .header("Pragma", "no-cache")
                .build()

            val loginJson = executeJson(request, "Не удалось войти в аккаунт TENET")
            val accessToken = loginJson.optString("AccessToken").takeUnless { it.isBlank() || it == "null" }
                ?: throw TenetAccountApiException(
                    loginJson.optString("InfoMessage").ifBlank { "TENET не вернул AccessToken." }
                )
            val normalizedVin = vin.trim().uppercase()
            val refreshToken = loginJson.optString("RefreshToken").takeUnless { it.isBlank() || it == "null" }
            val userId = loginJson.optLong("UserId").takeIf { it > 0L }

                                                                             
            vault.put(KEY_ACCESS_TOKEN, accessToken)
            if (refreshToken != null) vault.put(KEY_REFRESH_TOKEN, refreshToken) else vault.remove(KEY_REFRESH_TOKEN)
            userId?.let { vault.put(KEY_USER_ID, it.toString()) } ?: vault.remove(KEY_USER_ID)
            vault.put(KEY_LOGIN_AT_EPOCH_SECONDS, (System.currentTimeMillis() / 1000L).toString())
                                                                                        
                                                               
            vault.put(KEY_LAST_VIN, normalizedVin)

            val cars = try {
                loadCarsWithToken(accessToken)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                                                                                           
                return@withContext TenetAccountConnectResult(
                    authenticated = true,
                    userId = userId,
                    vehicleCount = null,
                    matchedVehicle = null,
                    message = "Аккаунт TENET авторизован, токен сохранён. Список автомобилей пока недоступен: ${safeMessage(failure)} VIN ещё не подтверждён. Можно повторить только проверку гаража без повторного входа."
                )
            }
            val matched = cars.firstOrNull { it.vin.equals(normalizedVin, ignoreCase = true) }
            TenetAccountConnectResult(
                authenticated = true,
                userId = userId,
                vehicleCount = cars.size,
                matchedVehicle = matched,
                message = if (matched != null) {
                    "Вход выполнен. Автомобиль с указанным VIN найден в гараже TENET. IOV-сессия CarSmartLock ещё не создана."
                } else {
                    "Вход выполнен, но автомобиль с указанным VIN не найден в гараже этого аккаунта. Проверь VIN и права доступа."
                }
            )
        } finally {
            password.fill('\u0000')
        }
    }

    suspend fun restoreSession(): TenetAccountSessionStatus = withContext(Dispatchers.IO) {
        val token = vault.get(KEY_ACCESS_TOKEN)
        if (token.isNullOrBlank()) return@withContext TenetAccountSessionStatus(false, null, null)
        TenetAccountSessionStatus(
            authenticated = true,
            userId = vault.get(KEY_USER_ID)?.toLongOrNull(),
            loginAtEpochSeconds = vault.get(KEY_LOGIN_AT_EPOCH_SECONDS)?.toLongOrNull()
        )
    }

    suspend fun loadCars(): List<TenetGarageCar> = withContext(Dispatchers.IO) {
        val token = vault.get(KEY_ACCESS_TOKEN)
            ?: throw TenetAccountApiException("Сначала войди в аккаунт TENET.")
        loadCarsWithToken(token)
    }

       
                                                                                
                                                 
       
    suspend fun retryGarageCheck(): TenetAccountConnectResult = withContext(Dispatchers.IO) {
        val token = vault.get(KEY_ACCESS_TOKEN)
            ?: throw TenetAccountApiException("Сначала войди в аккаунт TENET.")
        val vin = vault.get(KEY_LAST_VIN)
            ?: throw TenetAccountApiException("VIN для повторной проверки не сохранён. Выполни вход и укажи VIN ещё раз.")
        val cars = loadCarsWithToken(token)
        val matched = cars.firstOrNull { it.vin.equals(vin, ignoreCase = true) }
        val userId = vault.get(KEY_USER_ID)?.toLongOrNull()
        TenetAccountConnectResult(
            authenticated = true,
            userId = userId,
            vehicleCount = cars.size,
            matchedVehicle = matched,
            message = if (matched != null) {
                "Гараж TENET успешно загружен. Указанный VIN найден. IOV-сессия CarSmartLock ещё не создана."
            } else {
                "Гараж TENET успешно загружен (${cars.size} автомобилей), но сохранённый VIN в списке не найден. Проверь привязку автомобиля в официальном аккаунте."
            }
        )
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        vault.remove(KEY_ACCESS_TOKEN)
        vault.remove(KEY_REFRESH_TOKEN)
        vault.remove(KEY_USER_ID)
        vault.remove(KEY_LOGIN_AT_EPOCH_SECONDS)
        vault.remove(KEY_LAST_VIN)
    }

    private fun loadCarsWithToken(accessToken: String): List<TenetGarageCar> {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host(GATEWAY_HOST)
            .addPathSegments("garage/v1/Cars")
            .build()
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $accessToken")
            .build()
        val body = try {
            executeBody(request, "Не удалось получить список автомобилей TENET")
        } catch (failure: TenetAccountApiException) {
            if (failure.httpStatus != 503) throw failure

                                                                                          
                                                                                            
            val clientInfoProbe = probeClientInfo(accessToken)
            val carsProbe = TenetEndpointProbe(
                statusCode = failure.httpStatus,
                requestId = failure.requestId,
                retryAfter = failure.retryAfter
            )
            throw TenetAccountApiException(
                TenetGarageDiagnosticFormatter.format(carsProbe, clientInfoProbe).take(620),
                failure,
                httpStatus = failure.httpStatus,
                requestId = failure.requestId,
                retryAfter = failure.retryAfter
            )
        }
        val array = when {
            body.trimStart().startsWith("[") -> JSONArray(body)
            body.trimStart().startsWith("{") -> {
                val root = JSONObject(body)
                root.optJSONArray("Cars")
                    ?: root.optJSONArray("Data")
                    ?: root.optJSONArray("Items")
                    ?: root.optJSONArray("items")
                    ?: throw TenetAccountApiException("TENET вернул неожиданный формат списка автомобилей.")
            }
            else -> throw TenetAccountApiException("TENET вернул пустой или неизвестный ответ гаража.")
        }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val vin = item.optString("VinNumber").takeUnless { it.isBlank() || it == "null" }
                    ?: item.optString("VIN").takeUnless { it.isBlank() || it == "null" }
                    ?: continue
                add(
                    TenetGarageCar(
                        carId = item.optLong("CarId").takeIf { it > 0L },
                        vin = vin,
                        description = item.optString("CarDescr").takeUnless { it == "null" }.orEmpty(),
                        isOwner = if (item.has("IsOwner") && !item.isNull("IsOwner")) item.optBoolean("IsOwner") else null,
                        productionYear = item.optString("ProductionYear").takeUnless { it == "null" }
                    )
                )
            }
        }
    }

       
                                                                           
                                                                                     
       
    private fun probeClientInfo(accessToken: String): TenetEndpointProbe {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host(GATEWAY_HOST)
            .addPathSegments("garage/v1/ClientInfo")
            .build()
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("Cache-Control", "no-store")
            .header("Pragma", "no-cache")
            .header("Authorization", "Bearer $accessToken")
            .build()

        return try {
                                                                                      
                                                    
            val diagnosticHttp = http.newBuilder()
                .callTimeout(8, TimeUnit.SECONDS)
                .build()
            diagnosticHttp.newCall(request).execute().use { response ->
                TenetEndpointProbe(
                    statusCode = response.code,
                    requestId = safeRequestId(response.header("X-Request-ID")
                        ?: response.header("Request-ID")
                        ?: response.header("X-Correlation-ID")
                        ?: response.header("Trace-ID")),
                    retryAfter = safeRetryAfter(response.header("Retry-After"))
                )
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: IOException) {
            TenetEndpointProbe(statusCode = null, networkFailure = true)
        } catch (_: Exception) {
            TenetEndpointProbe(statusCode = null, networkFailure = true)
        }
    }

    private fun safeRequestId(value: String?): String? = value
        ?.trim()
        ?.takeIf { it.length in 1..96 && SAFE_REQUEST_ID.matches(it) }

    private fun safeRetryAfter(value: String?): String? = value
        ?.trim()
        ?.takeIf { it.length in 1..64 && it.all { char -> char.isLetterOrDigit() || char in ", :._+-" } }

    private fun executeJson(request: Request, fallback: String): JSONObject {
        val body = executeBody(request, fallback)
        return try {
            JSONObject(body)
        } catch (_: Exception) {
            throw TenetAccountApiException("TENET вернул ответ, который не является JSON-объектом.")
        }
    }

    private fun executeBody(request: Request, fallback: String): String {
        try {
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = when (response.code) {
                        400, 401 -> "Проверь логин и пароль TENET (HTTP ${response.code})."
                        403 -> "TENET отказал в доступе для этого аккаунта (HTTP 403)."
                        429 -> "TENET временно ограничил запросы. Попробуй позже."
                        503 -> "$fallback: TENET Gateway сообщил ServiceUnavailable (HTTP 503). Это недоступность сервиса обработки данных, а не подтверждение ошибки пароля или VIN. Повтори запрос позже."
                        in 500..599 -> "$fallback: TENET Gateway временно не может обработать запрос (HTTP ${response.code}). Повтори позже."
                        in 300..399 -> "TENET вернул перенаправление. Оно остановлено, чтобы не передавать учётные данные другому адресу."
                        else -> "$fallback (HTTP ${response.code})."
                    }
                    throw TenetAccountApiException(
                        message.take(220),
                        httpStatus = response.code,
                        requestId = safeRequestId(response.header("X-Request-ID")
                            ?: response.header("Request-ID")
                            ?: response.header("X-Correlation-ID")
                            ?: response.header("Trace-ID")),
                        retryAfter = safeRetryAfter(response.header("Retry-After"))
                    )
                }
                if (body.isBlank()) throw TenetAccountApiException("$fallback: пустой ответ.")
                return body
            }
        } catch (failure: TenetAccountApiException) {
            throw failure
        } catch (failure: IOException) {
            throw TenetAccountApiException("$fallback: нет соединения или произошёл сетевой сбой.", failure)
        } catch (failure: Exception) {
            throw TenetAccountApiException("$fallback: ${safeMessage(failure)}", failure)
        }
    }

    private fun safeMessage(failure: Exception): String = when (failure) {
        is TenetAccountApiException -> failure.message.orEmpty()
        is IOException -> "ошибка сети"
        else -> failure::class.java.simpleName
    }.take(220)

    companion object {
        private val VIN_PATTERN = Regex("[A-HJ-NPR-Z0-9]{17}")
        private const val GATEWAY_HOST = "gateway.tenet.ru"
        private const val KEY_ACCESS_TOKEN = "tenet_account_access_token"
        private const val KEY_REFRESH_TOKEN = "tenet_account_refresh_token"
        private const val KEY_USER_ID = "tenet_account_user_id"
        private const val KEY_LOGIN_AT_EPOCH_SECONDS = "tenet_account_login_at"
        private const val KEY_LAST_VIN = "tenet_account_last_vin"
        private val SAFE_REQUEST_ID = Regex("[A-Za-z0-9._:-]{1,96}")
    }
}

data class TenetAccountConnectResult(
    val authenticated: Boolean,
    val userId: Long?,
    val vehicleCount: Int?,
    val matchedVehicle: TenetGarageCar?,
    val message: String
)

data class TenetAccountSessionStatus(
    val authenticated: Boolean,
    val userId: Long?,
    val loginAtEpochSeconds: Long?
)

data class TenetGarageCar(
    val carId: Long?,
    val vin: String,
    val description: String,
    val isOwner: Boolean?,
    val productionYear: String?
) {
    override fun toString(): String =
        "TenetGarageCar(carId=$carId, vin=[REDACTED], description=$description, isOwner=$isOwner, productionYear=$productionYear)"
}

class TenetAccountApiException(
    message: String,
    cause: Throwable? = null,
    val httpStatus: Int? = null,
    val requestId: String? = null,
    val retryAfter: String? = null
) : Exception(message, cause)
