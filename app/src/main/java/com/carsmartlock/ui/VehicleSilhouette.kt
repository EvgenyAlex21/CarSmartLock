package com.carsmartlock.ui

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

private typealias Pt = Pair<Float, Float>

/**
 * Контур кузова в нормализованных координатах всей области визуализации (0..1 по ширине и высоте).
 * Передняя часть слева, задняя справа — как на фото TENET, поэтому точки анимаций
 * (двери, капот, багажник, выхлоп) попадают на те же места.
 */
private data class SilhouetteSpec(
    val body: List<Pt>,
    val glass: List<List<Pt>>,
    val wheelRadius: Float = 0.095f,
    val wheelCenters: List<Float> = listOf(0.28f, 0.76f)
)

private fun specFor(type: VehicleBodyType): SilhouetteSpec = when (type) {
    VehicleBodyType.SEDAN -> SilhouetteSpec(
        body = listOf(
            0.09f to 0.64f, 0.09f to 0.55f, 0.12f to 0.50f, 0.30f to 0.47f, 0.41f to 0.31f,
            0.62f to 0.31f, 0.73f to 0.46f, 0.89f to 0.48f, 0.93f to 0.54f, 0.93f to 0.64f
        ),
        glass = listOf(
            listOf(0.33f to 0.465f, 0.42f to 0.34f, 0.50f to 0.34f, 0.50f to 0.465f),
            listOf(0.52f to 0.465f, 0.52f to 0.34f, 0.61f to 0.34f, 0.69f to 0.465f)
        )
    )
    VehicleBodyType.HATCHBACK -> SilhouetteSpec(
        body = listOf(
            0.10f to 0.64f, 0.10f to 0.55f, 0.13f to 0.50f, 0.30f to 0.47f, 0.40f to 0.31f,
            0.66f to 0.31f, 0.88f to 0.47f, 0.92f to 0.54f, 0.92f to 0.64f
        ),
        glass = listOf(
            listOf(0.33f to 0.465f, 0.41f to 0.34f, 0.49f to 0.34f, 0.49f to 0.465f),
            listOf(0.51f to 0.465f, 0.51f to 0.34f, 0.65f to 0.34f, 0.79f to 0.465f)
        )
    )
    VehicleBodyType.WAGON -> SilhouetteSpec(
        body = listOf(
            0.09f to 0.64f, 0.09f to 0.55f, 0.12f to 0.50f, 0.30f to 0.47f, 0.40f to 0.31f,
            0.80f to 0.31f, 0.91f to 0.38f, 0.93f to 0.54f, 0.93f to 0.64f
        ),
        glass = listOf(
            listOf(0.33f to 0.465f, 0.41f to 0.34f, 0.49f to 0.34f, 0.49f to 0.465f),
            listOf(0.51f to 0.465f, 0.51f to 0.34f, 0.64f to 0.34f, 0.64f to 0.465f),
            listOf(0.66f to 0.465f, 0.66f to 0.34f, 0.79f to 0.34f, 0.87f to 0.40f, 0.87f to 0.465f)
        )
    )
    VehicleBodyType.CROSSOVER -> SilhouetteSpec(
        body = listOf(
            0.09f to 0.65f, 0.09f to 0.54f, 0.12f to 0.48f, 0.30f to 0.45f, 0.40f to 0.27f,
            0.74f to 0.27f, 0.89f to 0.36f, 0.93f to 0.52f, 0.93f to 0.65f
        ),
        glass = listOf(
            listOf(0.33f to 0.445f, 0.41f to 0.30f, 0.51f to 0.30f, 0.51f to 0.445f),
            listOf(0.53f to 0.445f, 0.53f to 0.30f, 0.72f to 0.30f, 0.84f to 0.37f, 0.85f to 0.445f)
        ),
        wheelRadius = 0.100f
    )
    VehicleBodyType.SUV -> SilhouetteSpec(
        body = listOf(
            0.09f to 0.66f, 0.09f to 0.52f, 0.13f to 0.46f, 0.30f to 0.44f, 0.36f to 0.24f,
            0.84f to 0.24f, 0.92f to 0.30f, 0.93f to 0.66f
        ),
        glass = listOf(
            listOf(0.32f to 0.43f, 0.37f to 0.27f, 0.50f to 0.27f, 0.50f to 0.43f),
            listOf(0.52f to 0.43f, 0.52f to 0.27f, 0.69f to 0.27f, 0.69f to 0.43f),
            listOf(0.71f to 0.43f, 0.71f to 0.27f, 0.83f to 0.27f, 0.88f to 0.31f, 0.88f to 0.43f)
        ),
        wheelRadius = 0.105f
    )
    VehicleBodyType.MINIVAN -> SilhouetteSpec(
        body = listOf(
            0.09f to 0.64f, 0.09f to 0.54f, 0.13f to 0.48f, 0.28f to 0.45f, 0.40f to 0.26f,
            0.80f to 0.26f, 0.91f to 0.40f, 0.93f to 0.54f, 0.93f to 0.64f
        ),
        glass = listOf(
            listOf(0.31f to 0.44f, 0.41f to 0.29f, 0.50f to 0.29f, 0.50f to 0.44f),
            listOf(0.52f to 0.44f, 0.52f to 0.29f, 0.65f to 0.29f, 0.65f to 0.44f),
            listOf(0.67f to 0.44f, 0.67f to 0.29f, 0.79f to 0.29f, 0.87f to 0.41f, 0.87f to 0.44f)
        )
    )
    VehicleBodyType.PICKUP -> SilhouetteSpec(
        body = listOf(
            0.08f to 0.65f, 0.08f to 0.53f, 0.12f to 0.47f, 0.30f to 0.45f, 0.39f to 0.28f,
            0.56f to 0.28f, 0.60f to 0.45f, 0.60f to 0.47f, 0.93f to 0.47f, 0.93f to 0.65f
        ),
        glass = listOf(
            listOf(0.32f to 0.44f, 0.40f to 0.31f, 0.48f to 0.31f, 0.48f to 0.44f),
            listOf(0.50f to 0.44f, 0.50f to 0.31f, 0.55f to 0.31f, 0.58f to 0.44f)
        ),
        wheelRadius = 0.105f
    )
    VehicleBodyType.COUPE -> SilhouetteSpec(
        body = listOf(
            0.09f to 0.64f, 0.09f to 0.56f, 0.13f to 0.51f, 0.32f to 0.48f, 0.46f to 0.34f,
            0.62f to 0.34f, 0.80f to 0.48f, 0.91f to 0.50f, 0.93f to 0.56f, 0.93f to 0.64f
        ),
        glass = listOf(
            listOf(0.36f to 0.475f, 0.47f to 0.37f, 0.58f to 0.37f, 0.58f to 0.475f),
            listOf(0.60f to 0.475f, 0.60f to 0.37f, 0.63f to 0.37f, 0.74f to 0.475f)
        ),
        wheelRadius = 0.09f
    )
    VehicleBodyType.TRUCK -> SilhouetteSpec(
        body = listOf(
            0.08f to 0.66f, 0.08f to 0.30f, 0.12f to 0.26f, 0.32f to 0.26f, 0.35f to 0.40f,
            0.37f to 0.40f, 0.37f to 0.20f, 0.93f to 0.20f, 0.93f to 0.66f
        ),
        glass = listOf(
            listOf(0.11f to 0.31f, 0.30f to 0.31f, 0.32f to 0.43f, 0.11f to 0.43f)
        ),
        wheelRadius = 0.10f,
        wheelCenters = listOf(0.22f, 0.64f, 0.80f)
    )
    VehicleBodyType.BUS -> SilhouetteSpec(
        body = listOf(
            0.07f to 0.66f, 0.07f to 0.30f, 0.11f to 0.24f, 0.90f to 0.24f, 0.94f to 0.30f, 0.94f to 0.66f
        ),
        glass = listOf(
            listOf(0.10f to 0.28f, 0.22f to 0.28f, 0.22f to 0.46f, 0.10f to 0.46f),
            listOf(0.26f to 0.28f, 0.38f to 0.28f, 0.38f to 0.46f, 0.26f to 0.46f),
            listOf(0.42f to 0.28f, 0.54f to 0.28f, 0.54f to 0.46f, 0.42f to 0.46f),
            listOf(0.58f to 0.28f, 0.70f to 0.28f, 0.70f to 0.46f, 0.58f to 0.46f),
            listOf(0.74f to 0.28f, 0.86f to 0.28f, 0.86f to 0.46f, 0.74f to 0.46f)
        ),
        wheelRadius = 0.10f,
        wheelCenters = listOf(0.24f, 0.78f)
    )
}

private val BodyFill = Color(0xFF2A4152)
private val BodyEdge = Color(0xFF8DA8B7)
private val GlassFill = Color(0xFF0F1D27)
private val TyreFill = Color(0xFF0B141B)

private fun List<Pt>.toPath(w: Float, h: Float): Path = Path().apply {
    forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x * w, y * h) else lineTo(x * w, y * h) }
    close()
}

/** Универсальная иконка автомобиля под выбранный тип кузова (без фото конкретной модели). */
@Composable
fun GenericVehicleSilhouette(bodyType: VehicleBodyType, modifier: Modifier = Modifier.fillMaxSize()) {
    Canvas(modifier) { drawVehicleSilhouette(specFor(bodyType)) }
}

private fun DrawScope.drawVehicleSilhouette(spec: SilhouetteSpec) {
    val w = size.width
    val h = size.height
    val edge = 1.6.dp.toPx()

    // Тень под машиной
    drawOval(
        color = Color.Black.copy(alpha = 0.28f),
        topLeft = Offset(w * 0.08f, h * 0.70f),
        size = androidx.compose.ui.geometry.Size(w * 0.86f, h * 0.07f)
    )

    val body = spec.body.toPath(w, h)
    drawPath(body, BodyFill, style = Fill)
    drawPath(body, BodyEdge, style = Stroke(width = edge, join = StrokeJoin.Round, cap = StrokeCap.Round))

    spec.glass.forEach { glass ->
        val path = glass.toPath(w, h)
        drawPath(path, GlassFill, style = Fill)
        drawPath(path, BodyEdge.copy(alpha = 0.55f), style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round))
    }

    // Фары: передняя слева (тёплая), задняя справа (красная)
    val frontY = spec.body.first().second - 0.07f
    drawCircle(Color(0xFFFFE9A8), radius = h * 0.022f, center = Offset(w * (spec.body.first().first + 0.015f), h * frontY))
    drawCircle(Color(0xFFFF6572), radius = h * 0.022f, center = Offset(w * (spec.body.last().first - 0.015f), h * frontY))

    // Колёса
    val wheelY = spec.body.last().second.coerceAtLeast(0.64f) + 0.01f
    spec.wheelCenters.forEach { cx ->
        val radius = h * spec.wheelRadius
        val center = Offset(w * cx, h * wheelY)
        drawCircle(TyreFill, radius = radius, center = center)
        drawCircle(BodyEdge, radius = radius, center = center, style = Stroke(width = edge))
        drawCircle(BodyEdge.copy(alpha = 0.75f), radius = radius * 0.45f, center = center)
    }
}
