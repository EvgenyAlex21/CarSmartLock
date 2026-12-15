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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay
import java.time.Instant

@Composable
fun TenetT7Visualization(
    vehicleModelCode: String? = "T7",
    vehicleDisplayName: String? = null,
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
    bodyType: VehicleBodyType = VehicleBodyType.CROSSOVER,
    tenetPaintId: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val normalizedModelCode = vehicleModelCode?.trim()?.uppercase()
        ?.takeIf { it.matches(Regex("(?:T\\d{1,2}L?|A8)")) }
    val vehicleName = vehicleDisplayName?.takeIf { it.isNotBlank() }
        ?: normalizedModelCode?.let { "TENET $it" }
        ?: "TENET"
    val vehicleImageResource = remember(normalizedModelCode, tenetPaintId, context) {
        TenetCatalog.photoResId(context, normalizedModelCode, tenetPaintId)
    }
    var photoArtworkAvailable by remember(normalizedModelCode, tenetPaintId) {
        mutableStateOf(vehicleImageResource != null)
    }
    val anchors = remember(photoArtworkAvailable, bodyType, normalizedModelCode) {
        if (photoArtworkAvailable) photoAnchorsFor(normalizedModelCode, bodyType)
        else anchorsFor(bodyType)
    }
    // When the actual photo is mirrored, the direction vectors of moving panels must
    // be mirrored too. A fallback silhouette is not mirrored, so it keeps the normal direction.
    val photoIsMirrored = photoArtworkAvailable && TenetCatalog.shouldMirrorPhoto(normalizedModelCode)
    val animationXDirection = if (photoIsMirrored) -1f else 1f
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
        append(vehicleName).append(". ").append(statusText)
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
        if (normalizedModelCode != null) {
            TenetVehicleArtwork(
                modelCode = normalizedModelCode,
                paintId = tenetPaintId,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(top = 18.dp, bottom = 13.dp),
                fallbackBodyType = bodyType,
                onPhotoAvailabilityChanged = { photoArtworkAvailable = it }
            )
        } else {
            GenericVehicleSilhouette(bodyType = bodyType, modifier = Modifier.fillMaxSize())
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDimension = size.minDimension
            // Do not clamp these anchors: the original T7 dome intentionally uses an
            // oversized ellipse so its inner contour and outer halo remain visibly separate.
            // Other body types provide their own safe, body-specific ellipse in anchorsFor().
            val baseTopLeft = Offset(w * anchors.domeLeft, h * anchors.domeTop)
            val canopySize = Size(w * anchors.domeWidth, h * anchors.domeHeight)
            val glowTopLeft = Offset(w * anchors.glowLeft, h * anchors.glowTop)
            val glowSize = Size(w * anchors.glowWidth, h * anchors.glowHeight)
            val domeCenter = Offset(baseTopLeft.x + canopySize.width * 0.5f, baseTopLeft.y + canopySize.height * 0.48f)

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
                    topLeft = glowTopLeft,
                    size = glowSize,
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
                    val orientedShift = Offset(shift.x * animationXDirection, shift.y)
                    drawArc(
                        color = Color(0xFFFF6572).copy(alpha = 0.58f + pulse * 0.38f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = baseTopLeft + orientedShift * pulse,
                        size = canopySize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                val crack = Path().apply {
                    val cx = baseTopLeft.x + canopySize.width * 0.50f
                    val top = baseTopLeft.y + canopySize.height * 0.05f
                    val dx = canopySize.width
                    val dy = canopySize.height
                    moveTo(cx, top)
                    val mirror = animationXDirection
                    lineTo(cx - dx * 0.045f * mirror, top + dy * 0.22f)
                    lineTo(cx + dx * 0.008f * mirror, top + dy * 0.34f)
                    lineTo(cx - dx * 0.055f * mirror, top + dy * 0.57f)
                    lineTo(cx - dx * 0.018f * mirror, top + dy * 0.72f)
                    moveTo(cx - dx * 0.045f * mirror, top + dy * 0.22f)
                    lineTo(cx - dx * 0.13f * mirror, top + dy * 0.29f)
                    moveTo(cx + dx * 0.008f * mirror, top + dy * 0.34f)
                    lineTo(cx + dx * 0.105f * mirror, top + dy * 0.23f)
                    moveTo(cx - dx * 0.055f * mirror, top + dy * 0.57f)
                    lineTo(cx - dx * 0.15f * mirror, top + dy * 0.64f)
                }
                drawPath(
                    path = crack,
                    color = Color(0xFFFF6572).copy(alpha = 0.72f + pulse * 0.28f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(
                    color = Color(0xFFFF6572).copy(alpha = 0.18f + pulse * 0.10f),
                    radius = minDimension * (0.12f + pulse * 0.018f),
                    center = domeCenter,
                    style = Stroke(width = 1.4.dp.toPx())
                )
                if (alarmCause?.contains("УДАР") == true) {
                    val center = domeCenter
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
                        val startX = if (photoIsMirrored) 0.70f else 0.30f
                        val endX = if (photoIsMirrored) 0.60f else 0.40f
                        drawLine(
                            color = Color(0xFFFF7B85).copy(alpha = 0.5f + pulse * 0.35f),
                            start = Offset(w * startX, y),
                            end = Offset(w * endX, y - h * 0.035f),
                            strokeWidth = 1.4.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            data class OpenPanel(
                val hinge: Offset,
                val closedEnd: Offset,
                val openEnd: Offset,
                val label: String,
                val labelAt: Offset
            )
            val beltY = anchors.beltY
            val frontX = anchors.frontDoorX
            val rearX = anchors.rearDoorX
            val panels = buildList {
                if (driverDoorOpen == true) add(
                    OpenPanel(
                        hinge = Offset(w * frontX, h * (beltY + 0.04f)),
                        closedEnd = Offset(w * frontX, h * (beltY + 0.12f)),
                        openEnd = Offset(w * (frontX + 0.08f * animationXDirection), h * (beltY + 0.14f)),
                        label = "Дверь",
                        labelAt = Offset(w * (frontX + 0.06f * animationXDirection), h * (beltY + 0.16f))
                    )
                )
                if (passengerDoorOpen == true) add(
                    OpenPanel(
                        hinge = Offset(w * (frontX - 0.02f * animationXDirection), h * (beltY - 0.02f)),
                        closedEnd = Offset(w * (frontX - 0.02f * animationXDirection), h * (beltY - 0.10f)),
                        openEnd = Offset(w * (frontX + 0.06f * animationXDirection), h * (beltY - 0.12f)),
                        label = "Дверь",
                        labelAt = Offset(w * (frontX + 0.04f * animationXDirection), h * (beltY - 0.14f))
                    )
                )
                if (rearLeftDoorOpen == true) add(
                    OpenPanel(
                        hinge = Offset(w * rearX, h * (beltY + 0.04f)),
                        closedEnd = Offset(w * rearX, h * (beltY + 0.12f)),
                        openEnd = Offset(w * (rearX + 0.08f * animationXDirection), h * (beltY + 0.14f)),
                        label = "Дверь",
                        labelAt = Offset(w * (rearX + 0.06f * animationXDirection), h * (beltY + 0.16f))
                    )
                )
                if (rearRightDoorOpen == true) add(
                    OpenPanel(
                        hinge = Offset(w * (rearX - 0.02f * animationXDirection), h * (beltY - 0.02f)),
                        closedEnd = Offset(w * (rearX - 0.02f * animationXDirection), h * (beltY - 0.10f)),
                        openEnd = Offset(w * (rearX + 0.06f * animationXDirection), h * (beltY - 0.12f)),
                        label = "Дверь",
                        labelAt = Offset(w * (rearX + 0.04f * animationXDirection), h * (beltY - 0.14f))
                    )
                )
                if (hoodOpen == true) add(
                    OpenPanel(
                        hinge = Offset(w * anchors.hoodX, h * anchors.hoodY),
                        closedEnd = Offset(w * (anchors.hoodX - 0.08f * animationXDirection), h * (anchors.hoodY - 0.02f)),
                        openEnd = Offset(w * (anchors.hoodX - 0.10f * animationXDirection), h * (anchors.hoodY - 0.14f)),
                        label = "Капот",
                        labelAt = Offset(w * (anchors.hoodX - 0.12f * animationXDirection), h * (anchors.hoodY - 0.16f))
                    )
                )
                if (trunkOpen == true) add(
                    OpenPanel(
                        hinge = Offset(w * anchors.trunkX, h * anchors.trunkY),
                        closedEnd = Offset(w * (anchors.trunkX + 0.07f * animationXDirection), h * anchors.trunkY),
                        openEnd = Offset(w * (anchors.trunkX + 0.09f * animationXDirection), h * (anchors.trunkY - 0.12f)),
                        label = "Багаж",
                        labelAt = Offset(w * (anchors.trunkX + 0.04f * animationXDirection), h * (anchors.trunkY - 0.14f))
                    )
                )
                if (anyDoorOpen == true && listOf(driverDoorOpen, passengerDoorOpen, rearLeftDoorOpen, rearRightDoorOpen).none { it == true }) {
                    add(
                        OpenPanel(
                            hinge = Offset(w * (frontX + 0.02f * animationXDirection), h * (beltY + 0.04f)),
                            closedEnd = Offset(w * (frontX + 0.02f * animationXDirection), h * (beltY + 0.12f)),
                            openEnd = Offset(w * (frontX + 0.10f * animationXDirection), h * (beltY + 0.14f)),
                            label = "Двери",
                            labelAt = Offset(w * (frontX + 0.08f * animationXDirection), h * (beltY + 0.16f))
                        )
                    )
                }
            }
                        panels.forEach { panel ->
                val markerColor = if (alarm) Color(0xFFFF6572) else Color(0xFFFFC56B)
                val swing = 0.55f + pulse * 0.45f
                val tip = Offset(
                    panel.closedEnd.x + (panel.openEnd.x - panel.closedEnd.x) * swing,
                    panel.closedEnd.y + (panel.openEnd.y - panel.closedEnd.y) * swing
                )
                val panelPath = Path().apply {
                    moveTo(panel.hinge.x, panel.hinge.y)
                    lineTo(tip.x, tip.y)
                    val orthoX = -(tip.y - panel.hinge.y) * 0.12f
                    val orthoY = (tip.x - panel.hinge.x) * 0.12f
                    lineTo(tip.x + orthoX, tip.y + orthoY)
                    lineTo(panel.hinge.x + orthoX * 0.4f, panel.hinge.y + orthoY * 0.4f)
                    close()
                }
                drawPath(
                    path = panelPath,
                    color = markerColor.copy(alpha = 0.22f + pulse * 0.18f)
                )
                drawLine(
                    color = markerColor.copy(alpha = 0.85f + pulse * 0.15f),
                    start = panel.hinge,
                    end = tip,
                    strokeWidth = 3.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = markerColor.copy(alpha = 0.95f),
                    radius = minDimension * 0.022f,
                    center = panel.hinge
                )
                drawCircle(
                    color = markerColor.copy(alpha = 0.35f + pulse * 0.25f),
                    radius = minDimension * (0.05f + pulse * 0.012f),
                    center = tip,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }

                        if (alarm && !alarmCause.isNullOrBlank()) {
                val eventPoint = when {
                    alarmCause.contains("КАПОТ") -> Offset(w * (anchors.hoodX - 0.02f * animationXDirection), h * (anchors.hoodY - 0.02f))
                    alarmCause.contains("БАГАЖНИК") -> Offset(w * (anchors.trunkX + 0.02f * animationXDirection), h * (anchors.trunkY - 0.02f))
                    alarmCause.contains("ДВЕРЬ") -> Offset(w * (frontX + 0.02f * animationXDirection), h * (beltY + 0.04f))
                    else -> domeCenter
                }
                drawCircle(
                    color = Color(0xFFFF6572).copy(alpha = 0.24f + pulse * 0.16f),
                    radius = minDimension * (0.055f + pulse * 0.012f),
                    center = eventPoint,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            if (engineRunning == true) {
                val exhaust = Offset(w * anchors.exhaustX, h * anchors.exhaustY)
                val driftX = w * anchors.smokeDx
                val driftY = h * anchors.smokeDy
                // A quadratic plume rises from the rear bumper and curls upward/backward;
                // it no longer travels horizontally from the rear-wheel area.
                val control = Offset(
                    exhaust.x + driftX * 0.70f,
                    exhaust.y + driftY * 0.55f - h * 0.025f
                )
                val destination = Offset(exhaust.x + driftX, exhaust.y + driftY)
                for (index in 0..2) {
                    val progress = (smokePhase + index / 3f) % 1f
                    val inverse = 1f - progress
                    val center = Offset(
                        inverse * inverse * exhaust.x + 2f * inverse * progress * control.x + progress * progress * destination.x,
                        inverse * inverse * exhaust.y + 2f * inverse * progress * control.y + progress * progress * destination.y
                    )
                    val radius = minDimension * (0.012f + 0.020f * progress)
                    val alpha = (1f - progress) * 0.32f
                    val smoke = Color(0xFFDCE4E8).copy(alpha = alpha)
                    drawCircle(smoke, radius, center)
                    drawCircle(
                        smoke.copy(alpha = alpha * 0.68f),
                        radius * 0.72f,
                        center = Offset(center.x + radius * 0.55f, center.y - radius * 0.16f)
                    )
                }
            }
        }
        if (openElements.isNotEmpty()) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                openElements.take(4).forEach { name ->
                    Surface(
                        color = Color(0xCC1A2A32),
                        contentColor = Color(0xFFFFC56B),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            name.replaceFirstChar { it.uppercase() },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontSize = 7.sp,
                            maxLines = 1
                        )
                    }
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
