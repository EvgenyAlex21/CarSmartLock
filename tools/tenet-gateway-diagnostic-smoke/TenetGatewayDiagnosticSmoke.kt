package com.carsmartlock.data.source.tenet

fun main() {
    val cars503 = TenetEndpointProbe(
        statusCode = 503,
        requestId = "req-cars-123",
        retryAfter = "60"
    )
    val profile200 = TenetEndpointProbe(
        statusCode = 200,
        requestId = "req-profile-456"
    )
    val isolated = TenetGarageDiagnosticFormatter.format(cars503, profile200)
    check("HTTP 503" in isolated)
    check("ClientInfo вернул HTTP 200" in isolated)
    check("локализован на обработке списка автомобилей" in isolated)
    check("req-cars-123" in isolated && "Retry-After от Cars: 60" in isolated)
    check("пароль и токен повторно не отправляются" in isolated)

    val broadOutage = TenetGarageDiagnosticFormatter.format(
        cars503,
        TenetEndpointProbe(statusCode = 503, requestId = "req-profile-503")
    )
    check("тоже вернул HTTP 503" in broadOutage)
    check("более широкий сбой" in broadOutage)

    val authMismatch = TenetGarageDiagnosticFormatter.format(
        cars503,
        TenetEndpointProbe(statusCode = 401)
    )
    check("HTTP 401" in authMismatch)
    check("не принят контрольным методом" in authMismatch)

    val networkFailure = TenetGarageDiagnosticFormatter.format(
        cars503,
        TenetEndpointProbe(statusCode = null, networkFailure = true)
    )
    check("сетевой ошибки/тайм-аута" in networkFailure)

    println("CARSMARTLOCK_TENET_GATEWAY_DIAGNOSTIC_SMOKE_OK")
}
