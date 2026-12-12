package com.carsmartlock.data.source.tenet

/** Minimal, non-sensitive HTTP metadata for a public TENET Gateway probe. */
data class TenetEndpointProbe(
    val statusCode: Int?,
    val requestId: String? = null,
    val retryAfter: String? = null,
    val networkFailure: Boolean = false
)

/**
 * Interprets a 503 from the documented Cars endpoint using a second, read-only
 * public endpoint. Response bodies and personal profile data are never retained.
 */
object TenetGarageDiagnosticFormatter {
    fun format(cars: TenetEndpointProbe, clientInfo: TenetEndpointProbe): String {
        val diagnosis = when (clientInfo.statusCode) {
            in 200..299 -> "Контрольный запрос ClientInfo вернул HTTP ${clientInfo.statusCode}: токен принимается другим методом Gateway. Сбой локализован на обработке списка автомобилей Cars или связанной с ним службе данных."
            401, 403 -> "Контрольный запрос ClientInfo вернул HTTP ${clientInfo.statusCode}: один и тот же токен не принят контрольным методом. Нужна проверка формата/срока токена и контекста аккаунта; повторять пароль сейчас не требуется."
            503 -> "Контрольный запрос ClientInfo тоже вернул HTTP 503. Это похоже на более широкий сбой доступа к данным TENET Gateway, а не только на ошибку метода Cars."
            null -> if (clientInfo.networkFailure) {
                "Контрольный запрос ClientInfo не получил HTTP-ответ из-за сетевой ошибки/тайм-аута."
            } else {
                "Контрольный запрос ClientInfo не вернул код HTTP."
            }
            else -> "Контрольный запрос ClientInfo вернул HTTP ${clientInfo.statusCode}; это отдельный ответ Gateway, который поможет поддержке локализовать причину."
        }

        return buildString {
            append("TENET Gateway: GET /garage/v1/Cars вернул HTTP ")
            append(cars.statusCode ?: 503)
            append(". ")
            append(diagnosis)
            cars.requestId?.let { append(" ID запроса Cars: ").append(it).append('.') }
            clientInfo.requestId?.let { append(" ID проверки ClientInfo: ").append(it).append('.') }
            cars.retryAfter?.let { append(" Retry-After от Cars: ").append(it).append('.') }
            clientInfo.retryAfter?.let { append(" Retry-After от ClientInfo: ").append(it).append('.') }
            append(" Ответы ClientInfo не сохраняются; пароль и токен повторно не отправляются.")
        }
    }
}
