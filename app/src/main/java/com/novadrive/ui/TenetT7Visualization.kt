package com.novadrive.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant
import com.novadrive.R

/** User-provided TENET T7 image with a live animated security-canopy indicator. */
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
    engineRunning: Boolean? = null,
    engineRuntimeEndsAtEpochSeconds: Long? = null,
    heaterActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bodyFlags = listOf(driverDoorOpen, passengerDoorOpen, rearLeftDoorOpen, rearRightDoorOpen, hoodOpen, trunkOpen)
    val allDoorsClosed = anyDoorOpen == false ||
        listOf(driverDoorOpen, passengerDoorOpen, rearLeftDoorOpen, rearRightDoorOpen).all { it == false }
    val allClosed = allDoorsClosed && hoodOpen == false && trunkOpen == false
    val bodyOpen = anyDoorOpen == true || bodyFlags.any { it == true }
    val openElements = buildList {
        if (driverDoorOpen == true) add("водительская дверь")
        if (passengerDoorOpen == true) add("пассажирская дверь")
        if (rearLeftDoorOpen == true) add("задняя левая дверь")
        if (rearRightDoorOpen == true) add("задняя правая дверь")
        if (hoodOpen == true) add("капот")
        if (trunkOpen == true) add("багажник")
    }

    val alarm = alarmTriggered == true
    val haloColor = when {
        alarm -> Color(0xFFFF626E)
        engineRunning == true -> Color(0xFF62C9FF)
        bodyOpen -> Color(0xFFFFC56B)
        armed == true -> Color(0xFF72E6C2)
        armed == false && engineRunning == false -> Color(0xFF8797A5)
        else -> Color(0xFF8495A2)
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
    val transition = rememberInfiniteTransition(label = "vehicle_security_canopy")
    val pulse by transition.animateFloat(
        initialValue = 0.26f,
        targetValue = if (alarm) 0.95f else 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = when { alarm -> 520; engineRunning == true -> 900; bodyOpen -> 850; armed == true -> 1550; else -> 1900 }, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "security_canopy_pulse"
    )
    val statusText = when {
        alarm -> "ТРЕВОГА"
        engineRunning == true -> "ДВИГАТЕЛЬ ЗАПУЩЕН"
        bodyOpen -> if (openElements.size == 1) "ОТКРЫТО: ${openElements.first()}" else "КУЗОВ ОТКРЫТ"
        armed == true && engineRunning == false -> "ОХРАНА ВКЛЮЧЕНА · ДВИГАТЕЛЬ ОСТАНОВЛЕН"
        armed == false && engineRunning == false && allClosed -> "ОХРАНА СНЯТА · ДВИГАТЕЛЬ ОСТАНОВЛЕН"
        armed == true -> "ОХРАНА ВКЛЮЧЕНА"
        armed == false && allClosed -> "КУЗОВ ЗАКРЫТ · ОХРАНА СНЯТА"
        engineRunning == false -> "ДВИГАТЕЛЬ ОСТАНОВЛЕН"
        allClosed -> "КУЗОВ ЗАКРЫТ"
        else -> "СОСТОЯНИЕ НЕПОЛНОЕ"
    }
    val description = buildString {
        append("TENET T7")
        append(". ").append(statusText)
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
            drawArc(
                color = haloColor.copy(alpha = pulse),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.08f, size.height * 0.02f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 1.08f),
                style = Stroke(width = 3.dp.toPx())
            )
            drawArc(
                color = haloColor.copy(alpha = pulse * 0.24f),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.02f, -size.height * 0.04f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.96f, size.height * 1.20f),
                style = Stroke(width = 5.dp.toPx())
            )
            if (alarm) {
                // Alarm visualization: a fractured security canopy, not just a red pulse.
                // The crack is deliberately kept above the vehicle silhouette.
                val crack = Path().apply {
                    moveTo(size.width * 0.50f, size.height * 0.025f)
                    lineTo(size.width * 0.465f, size.height * 0.105f)
                    lineTo(size.width * 0.505f, size.height * 0.145f)
                    lineTo(size.width * 0.455f, size.height * 0.235f)
                    lineTo(size.width * 0.485f, size.height * 0.285f)
                    moveTo(size.width * 0.465f, size.height * 0.105f)
                    lineTo(size.width * 0.405f, size.height * 0.135f)
                    moveTo(size.width * 0.505f, size.height * 0.145f)
                    lineTo(size.width * 0.565f, size.height * 0.105f)
                    moveTo(size.width * 0.455f, size.height * 0.235f)
                    lineTo(size.width * 0.395f, size.height * 0.265f)
                }
                drawPath(
                    path = crack,
                    color = Color(0xFFFF6572).copy(alpha = 0.72f + pulse * 0.28f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                )
                // A subtle impact ring makes the alarm transition readable at a glance.
                drawCircle(
                    color = Color(0xFFFF6572).copy(alpha = 0.16f + pulse * 0.10f),
                    radius = size.minDimension * (0.18f + pulse * 0.025f),
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.19f),
                    style = Stroke(width = 1.4.dp.toPx())
                )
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
                    color = if (alarm) Color(0xFFFFA8AF) else haloColor,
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
