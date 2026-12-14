package com.carsmartlock.data.source.tenet

import android.net.Uri
import android.util.Base64
import com.carsmartlock.security.AndroidSecretVault
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class TenetOAuthClient(
    private val vault: AndroidSecretVault,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
) {

    fun beginAuthorization(vinForLaterMatch: String): Uri {
        require(VIN_PATTERN.matches(vinForLaterMatch.trim().uppercase())) {
            "VIN должен содержать 17 допустимых символов."
        }
        val verifier = randomUrlSafe(64)
        val state = randomUrlSafe(24)
        val challenge = codeChallenge(verifier)

        vault.put(KEY_PENDING_VERIFIER, verifier)
        vault.put(KEY_PENDING_STATE, state)
        vault.put(KEY_PENDING_VIN, vinForLaterMatch.trim().uppercase())

        return Uri.Builder()
            .scheme("https")
            .authority(HYDRA_HOST)
            .path(AUTH_PATH)
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("audience", AUDIENCE)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("response_mode", "fragment")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("refresh", "true")
            .appendQueryParameter("scope", "offline_access openid")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
    }

    suspend fun completeAuthorization(redirect: Uri): TenetOAuthTokens = withContext(Dispatchers.IO) {
        val verifier = vault.get(KEY_PENDING_VERIFIER)
        val expectedState = vault.get(KEY_PENDING_STATE)
        try {
            if (!isRedirectUrl(redirect.toString())) {
                throw TenetOAuthException("TENET ID вернул неожиданный адрес завершения авторизации.")
            }
            val params = parseCodeAndState(redirect)
            params["error"]?.let { error ->
                val detail = params["error_description"] ?: error
                throw TenetOAuthException("TENET ID отклонил вход: $detail")
            }
            val code = params["code"]
                ?: throw TenetOAuthException("В ответе TENET ID не найден код авторизации.")
            if (verifier.isNullOrBlank()) {
                throw TenetOAuthException("Сессия входа устарела или уже использована, попробуй войти заново.")
            }
            if (expectedState.isNullOrBlank() || params["state"] != expectedState) {
                throw TenetOAuthException("Ответ TENET ID не прошёл проверку state — вход отменён.")
            }
            exchangeCode(code, verifier)
        } finally {
            vault.remove(KEY_PENDING_VERIFIER)
            vault.remove(KEY_PENDING_STATE)
        }
    }

    fun cancelAuthorization() {
        vault.remove(KEY_PENDING_VERIFIER)
        vault.remove(KEY_PENDING_STATE)
        vault.remove(KEY_PENDING_VIN)
    }

    fun consumePendingVin(): String? {
        val vin = vault.get(KEY_PENDING_VIN)
        vault.remove(KEY_PENDING_VIN)
        return vin
    }

    private fun exchangeCode(code: String, verifier: String): TenetOAuthTokens {
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", REDIRECT_URI)
            .add("client_id", CLIENT_ID)
            .add("code_verifier", verifier)
            .build()
        val request = Request.Builder()
            .url("https://$HYDRA_HOST$TOKEN_PATH")
            .post(body)
            .header("Accept", "application/json")
            .build()
        try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching { JSONObject(text).optString("error_description") }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                    throw TenetOAuthException(
                        "TENET ID отказал в обмене кода на токен (HTTP ${response.code})" +
                            (detail?.let { ": $it" } ?: "")
                    )
                }
                val json = try {
                    JSONObject(text)
                } catch (_: Exception) {
                    throw TenetOAuthException("TENET ID вернул не-JSON ответ на обмен токена.")
                }
                val accessToken = json.optString("access_token").takeUnless { it.isBlank() }
                    ?: throw TenetOAuthException("TENET ID не вернул access_token.")
                return TenetOAuthTokens(
                    accessToken = accessToken,
                    refreshToken = json.optString("refresh_token").takeUnless { it.isBlank() },
                    idToken = json.optString("id_token").takeUnless { it.isBlank() },
                    expiresInSeconds = if (json.has("expires_in")) json.optLong("expires_in") else null
                )
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: TenetOAuthException) {
            throw failure
        } catch (failure: Exception) {
            throw TenetOAuthException("Не удалось обменять код на токен: ${failure.message ?: failure::class.java.simpleName}")
        }
    }

    private fun parseCodeAndState(uri: Uri): Map<String, String> {
        val fromQuery = buildMap {
            for (name in uri.queryParameterNames) uri.getQueryParameter(name)?.let { put(name, it) }
        }
        val fromFragment = uri.fragment?.let(::parseFormEncoded).orEmpty()
        return fromQuery + fromFragment
    }

    private fun parseFormEncoded(raw: String): Map<String, String> =
        raw.split('&').filter { it.isNotBlank() }.associate { pair ->
            val idx = pair.indexOf('=')
            if (idx < 0) {
                Uri.decode(pair) to ""
            } else {
                Uri.decode(pair.substring(0, idx)) to Uri.decode(pair.substring(idx + 1))
            }
        }

    private fun randomUrlSafe(byteLength: Int): String {
        val bytes = ByteArray(byteLength)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    companion object {
        const val HYDRA_HOST = "idp.tenet.ru"
        const val AUTH_PATH = "/oauth2/auth"
        const val TOKEN_PATH = "/oauth2/token"
        const val CLIENT_ID = "deb780de-349a-4fb2-beaf-b60c126a338c"
        const val AUDIENCE = "com.kodix.tenet"

        const val REDIRECT_URI = "https://app.omoda.dev/auth"

        fun isRedirectUrl(url: String): Boolean {
            val candidate = runCatching { Uri.parse(url) }.getOrNull() ?: return false
            val expected = Uri.parse(REDIRECT_URI)
            return candidate.scheme.equals(expected.scheme, ignoreCase = true) &&
                candidate.host.equals(expected.host, ignoreCase = true) &&
                candidate.path == expected.path
        }

        private val VIN_PATTERN = Regex("[A-HJ-NPR-Z0-9]{17}")
        private const val KEY_PENDING_VERIFIER = "tenet_oauth_pending_verifier"
        private const val KEY_PENDING_STATE = "tenet_oauth_pending_state"
        private const val KEY_PENDING_VIN = "tenet_oauth_pending_vin"
    }
}

data class TenetOAuthTokens(
    val accessToken: String,
    val refreshToken: String?,
    val idToken: String?,
    val expiresInSeconds: Long?
)

class TenetOAuthException(message: String) : Exception(message)
