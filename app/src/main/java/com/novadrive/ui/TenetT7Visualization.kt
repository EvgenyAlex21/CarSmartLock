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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        bodyOpen -> Color(0xFFFFC56B)
        armed == true -> Color(0xFF72E6C2)
        else -> Color(0xFF8495A2)
    }
    val transition = rememberInfiniteTransition(label = "vehicle_security_canopy")
    val pulse by transition.animateFloat(
        initialValue = 0.26f,
        targetValue = if (alarm) 0.95f else 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (alarm) 520 else 1550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "security_canopy_pulse"
    )
    val statusText = when {
        alarm -> "ТРЕВОГА"
        bodyOpen -> if (openElements.size == 1) "ОТКРЫТО: ${openElements.first()}" else "КУЗОВ ОТКРЫТ"
        armed == true -> "ОХРАНА ВКЛЮЧЕНА"
        armed == false && allClosed -> "КУЗОВ ЗАКРЫТ · ОХРАНА СНЯТА"
        allClosed -> "КУЗОВ ЗАКРЫТ"
        else -> "СОСТОЯНИЕ НЕПОЛНОЕ"
    }
    val description = buildString {
        append("TENET T7")
        append(". ").append(statusText)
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
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter),
            color = Color(0xE817252D),
            contentColor = Color.White,
            shape = CircleShape,
            shadowElevation = 2.dp
        ) {
            Text(
                statusText,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                color = if (alarm) Color(0xFFFFA8AF) else haloColor,
                fontSize = 7.sp,
                lineHeight = 9.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}
