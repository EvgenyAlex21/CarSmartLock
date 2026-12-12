package com.carsmartlock.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay
import java.time.Instant
import com.carsmartlock.R

@Composable
fun TenetT7Visualization(
    driverDoorOpen: Boolean? = null,
    passengerDoorOpen: Boolean? = null,
    rearLeftDoorOpen: Boolean? = null,
    rearRightDoorOpen: Boolean? = null,
    hoodOpen: Boolean? = null,
    trunkOpen: Boolean? = null,
    anyDoorOpen: Boolean? = null,
    armed: Boolean? = null,
    alarmTriggered: Boolean? = null,
    alarmCause: String? = null,
    engineRunning: Boolean? = null,
    engineRuntimeEndsAtEpochSeconds: Long? = null,
    heaterActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val openElements = buildList {
        if (driverDoorOpen == true) add("водительская дверь")
        if (passengerDoorOpen == true) add("пассажирская дверь")
        if (rearLeftDoorOpen == true) add("задняя левая дверь")
        if (rearRightDoorOpen == true) add("задняя правая дверь")
        if (hoodOpen == true) add("капот")
        if (trunkOpen == true) add("багажник")
        if (anyDoorOpen == true && none { it.contains("дверь") }) add("двери")
    }
    val bodyOpen = anyDoorOpen == true ||
        driverDoorOpen == true || passengerDoorOpen == true ||
        rearLeftDoorOpen == true || rearRightDoorOpen == true ||
        hoodOpen == true || trunkOpen == true
    val alarm = alarmTriggered == true
    val canopyVisible = armed == true || alarm
    val haloColor = when {
        alarm -> Color(0xFFFF626E)
        bodyOpen -> Color(0xFFFFC56B)
        else -> Color(0xFF72E6C2)
    }
    var remainingSeconds by remember(engineRuntimeEndsAtEpochSeconds) {
        mutableStateOf(((engineRuntimeEndsAtEpochSeconds ?: 0L) - Instant.now().epochSecond).coerceAtLeast(0L))
    }
    LaunchedEffect(engineRuntimeEndsAtEpochSeconds) {
        val deadline = engineRuntimeEndsAtEpochSeconds ?: return@LaunchedEffect
        while (true) {
            val remaining = (deadline - Instant.now().epochSecond).coerceAtLeast(0L)
            remainingSeconds = remaining
            if (remaining == 0L) break
            delay(1_000L)
        }
    }
    val transition = rememberInfiniteTransition(label = "vehicle_effects")
    val pulse by transition.animateFloat(
        initialValue = 0.24f,
        targetValue = when {
            alarm -> 0.98f
            bodyOpen -> 0.88f
            armed == true -> 0.72f
            else -> 0.24f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    alarm -> 420
                    bodyOpen -> 680
                    armed == true -> 1_550
                    else -> 1_900
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "security_effect_pulse"
    )
    val smokePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "engine_exhaust_smoke"
    )
    val statusText = when {
        alarm -> if (alarmCause.isNullOrBlank()) "ТРЕВОГА" else "ТРЕВОГА · $alarmCause"
        engineRunning == true -> "ДВИГАТЕЛЬ ЗАПУЩЕН"
        bodyOpen -> if (openElements.size == 1) "ОТКРЫТО: ${openElements.first()}" else "КУЗОВ ОТКРЫТ"
        armed == true -> "ОХРАНА ВКЛЮЧЕНА"
        armed == false && engineRunning == false -> "ОХРАНА СНЯТА · ДВИГАТЕЛЬ ОСТАНОВЛЕН"
        armed == false -> "ОХРАНА СНЯТА"
        engineRunning == false -> "ДВИГАТЕЛЬ ОСТАНОВЛЕН"
        else -> "СОСТОЯНИЕ НЕПОЛНОЕ"
    }
    val description = buildString {
        append("TENET T7. ").append(statusText)
        when (engineRunning) {
            true -> append(". Двигатель работает")
            false -> append(". Двигатель остановлен")
            null -> Unit
        }
        if (openElements.isNotEmpty()) append(". Открыто: ").append(openElements.joinToString())
    }

    Box(
        modifier = modifier
            .width(176.dp)
            .height(132.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.tenet_t7_user),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(top = 18.dp, bottom = 13.dp),
            contentScale = ContentScale.Fit
        )
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDimension = size.minDimension
            val baseTopLeft = Offset(w * 0.08f, h * 0.02f)
            val canopySize = Size(w * 0.84f, h * 1.08f)

            if (canopyVisible && !alarm) {
                drawArc(
                    color = haloColor.copy(alpha = pulse),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = baseTopLeft,
                    size = canopySize,
                    style = Stroke(width = 3.dp.toPx())
                )
                drawArc(
                    color = haloColor.copy(alpha = pulse * 0.24f),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.02f, -h * 0.04f),
                    size = Size(w * 0.96f, h * 1.20f),
                    style = Stroke(width = 5.dp.toPx())
                )
            }

            if (alarm) {
                val fragments = listOf(
                    Triple(198f, 35f, Offset(-w * 0.015f, h * 0.005f)),
                    Triple(239f, 25f, Offset(w * 0.008f, -h * 0.012f)),
                    Triple(270f, 29f, Offset(-w * 0.006f, h * 0.018f)),
                    Triple(307f, 32f, Offset(w * 0.018f, -h * 0.004f))
                )
                fragments.forEach { (start, sweep, shift) ->
                    drawArc(
                        color = Color(0xFFFF6572).copy(alpha = 0.58f + pulse * 0.38f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = baseTopLeft + shift * pulse,
                        size = canopySize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                val crack = Path().apply {
                    moveTo(w * 0.50f, h * 0.025f)
                    lineTo(w * 0.465f, h * 0.105f)
                    lineTo(w * 0.505f, h * 0.145f)
                    lineTo(w * 0.455f, h * 0.235f)
                    lineTo(w * 0.485f, h * 0.285f)
                    moveTo(w * 0.465f, h * 0.105f)
                    lineTo(w * 0.405f, h * 0.135f)
                    moveTo(w * 0.505f, h * 0.145f)
                    lineTo(w * 0.565f, h * 0.105f)
                    moveTo(w * 0.455f, h * 0.235f)
                    lineTo(w * 0.395f, h * 0.265f)
                }
                drawPath(
                    path = crack,
                    color = Color(0xFFFF6572).copy(alpha = 0.72f + pulse * 0.28f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(
                    color = Color(0xFFFF6572).copy(alpha = 0.18f + pulse * 0.10f),
                    radius = minDimension * (0.18f + pulse * 0.025f),
                    center = Offset(w * 0.50f, h * 0.19f),
                    style = Stroke(width = 1.4.dp.toPx())
                )
                if (alarmCause?.contains("УДАР") == true) {
                    val center = Offset(w * 0.50f, h * 0.20f)
                    for (index in 0 until 8) {
                        val angle = Math.toRadians(index * 45.0)
                        val inner = minDimension * 0.10f
                        val outer = minDimension * (0.15f + pulse * 0.035f)
                        drawLine(
                            color = Color(0xFFFF7B85).copy(alpha = 0.45f + pulse * 0.45f),
                            start = Offset(center.x + kotlin.math.cos(angle).toFloat() * inner, center.y + kotlin.math.sin(angle).toFloat() * inner),
                            end = Offset(center.x + kotlin.math.cos(angle).toFloat() * outer, center.y + kotlin.math.sin(angle).toFloat() * outer),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
                if (alarmCause?.contains("НАКЛОН") == true) {
                    for (index in 0..2) {
                        val y = h * (0.12f + index * 0.055f)
                        drawLine(
                            color = Color(0xFFFF7B85).copy(alpha = 0.5f + pulse * 0.35f),
                            start = Offset(w * 0.30f, y),
                            end = Offset(w * 0.40f, y - h * 0.035f),
                            strokeWidth = 1.4.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            val openMarkers = buildList {
                if (driverDoorOpen == true) add(Offset(w * 0.59f, h * 0.61f) to Offset(w * 0.55f, h * 0.70f))
                if (passengerDoorOpen == true) add(Offset(w * 0.57f, h * 0.51f) to Offset(w * 0.53f, h * 0.43f))
                if (rearLeftDoorOpen == true) add(Offset(w * 0.75f, h * 0.61f) to Offset(w * 0.80f, h * 0.70f))
                if (rearRightDoorOpen == true) add(Offset(w * 0.74f, h * 0.51f) to Offset(w * 0.79f, h * 0.43f))
                if (hoodOpen == true) add(Offset(w * 0.24f, h * 0.53f) to Offset(w * 0.17f, h * 0.43f))
                if (trunkOpen == true) add(Offset(w * 0.90f, h * 0.57f) to Offset(w * 0.96f, h * 0.47f))
                if (anyDoorOpen == true && listOf(driverDoorOpen, passengerDoorOpen, rearLeftDoorOpen, rearRightDoorOpen).none { it == true }) {
                    add(Offset(w * 0.60f, h * 0.61f) to Offset(w * 0.55f, h * 0.70f))
                    add(Offset(w * 0.75f, h * 0.61f) to Offset(w * 0.80f, h * 0.70f))
                }
            }
            openMarkers.forEach { (hinge, panelEnd) ->
                val markerColor = if (alarm) Color(0xFFFF6572) else Color(0xFFFFC56B)
                val panelMotion = 0.88f + pulse * 0.18f
                val animatedPanelEnd = Offset(
                    hinge.x + (panelEnd.x - hinge.x) * panelMotion,
                    hinge.y + (panelEnd.y - hinge.y) * panelMotion
                )
                drawLine(
                    color = markerColor.copy(alpha = 0.55f + pulse * 0.40f),
                    start = hinge,
                    end = animatedPanelEnd,
                    strokeWidth = 2.1.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = markerColor.copy(alpha = 0.14f + pulse * 0.12f),
                    radius = minDimension * (0.045f + pulse * 0.008f),
                    center = hinge
                )
                drawCircle(
                    color = markerColor.copy(alpha = 0.9f),
                    radius = minDimension * 0.018f,
                    center = hinge,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            if (alarm && !alarmCause.isNullOrBlank()) {
                val eventPoint = when {
                    alarmCause.contains("КАПОТ") -> Offset(w * 0.24f, h * 0.53f)
                    alarmCause.contains("БАГАЖНИК") -> Offset(w * 0.90f, h * 0.57f)
                    alarmCause.contains("ДВЕРЬ") -> Offset(w * 0.60f, h * 0.61f)
                    else -> Offset(w * 0.50f, h * 0.20f)
                }
                drawCircle(
                    color = Color(0xFFFF6572).copy(alpha = 0.24f + pulse * 0.16f),
                    radius = minDimension * (0.055f + pulse * 0.012f),
                    center = eventPoint,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            if (engineRunning == true) {
                for (index in 0..2) {
                    val progress = (smokePhase + index / 3f) % 1f
                    val center = Offset(
                        x = w * (0.88f + 0.085f * progress),
                        y = h * (0.68f - 0.12f * progress)
                    )
                    val radius = minDimension * (0.018f + 0.025f * progress)
                    val alpha = (1f - progress) * 0.34f
                    val smoke = Color(0xFFDCE4E8).copy(alpha = alpha)
                    drawCircle(smoke, radius, center)
                    drawCircle(smoke.copy(alpha = alpha * 0.7f), radius * 0.72f, center = Offset(center.x + radius * 0.55f, center.y - radius * 0.12f))
                }
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter),
            color = Color(0xE817252D),
            contentColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            shadowElevation = 2.dp
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    statusText,
                    color = when {
                        alarm -> Color(0xFFFFA8AF)
                        armed == false -> Color(0xFFFF8D97)
                        armed == true -> haloColor
                        bodyOpen -> Color(0xFFFFC56B)
                        else -> Color(0xFFFFC56B)
                    },
                    fontSize = 7.sp,
                    lineHeight = 9.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (engineRunning == true) {
                    val minutes = remainingSeconds / 60L
                    val seconds = remainingSeconds % 60L
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (heaterActive) Icons.Outlined.Thermostat else Icons.Outlined.PowerSettingsNew,
                            contentDescription = if (heaterActive) "Подогрев активен" else "Двигатель запущен",
                            tint = if (heaterActive) Color(0xFFFFA33A) else Color(0xFFBFEAFF),
                            modifier = Modifier.width(9.dp).height(9.dp)
                        )
                        if (remainingSeconds > 0L) {
                            Text(
                                "%02d:%02d".format(minutes, seconds),
                                color = if (heaterActive) Color(0xFFFFB45C) else Color(0xFFBFEAFF),
                                fontSize = 8.sp,
                                lineHeight = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
