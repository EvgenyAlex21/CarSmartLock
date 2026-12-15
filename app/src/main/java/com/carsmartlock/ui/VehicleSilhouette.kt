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

/**
 * Опорные точки для анимаций поверх автомобиля (нормализованные координаты всей области 0..1).
 * Купол охраны, двери, капот, багажник и выхлоп берутся отсюда, поэтому для каждого типа кузова
 * анимация ложится на контур машины, а не на фото TENET.
 */
data class VehicleAnchors(
    val domeLeft: Float, val domeTop: Float, val domeWidth: Float, val domeHeight: Float,
    val glowLeft: Float, val glowTop: Float, val glowWidth: Float, val glowHeight: Float,
    val frontDoorX: Float, val rearDoorX: Float, val beltY: Float,
    val hoodX: Float, val hoodY: Float,
    val trunkX: Float, val trunkY: Float,
    val exhaustX: Float, val exhaustY: Float,
    val smokeDx: Float, val smokeDy: Float
)

/** Геометрия двух дуг и опорных точек TENET T7 из исходной реализации репозитория. */
val PhotoVehicleAnchors = VehicleAnchors(
    // Не уменьшать: исходная композиция использует большой купол и отдельную внешнюю дугу.
    domeLeft = 0.08f, domeTop = 0.02f, domeWidth = 0.84f, domeHeight = 1.08f,
    glowLeft = 0.02f, glowTop = -0.04f, glowWidth = 0.96f, glowHeight = 1.20f,
    frontDoorX = 0.52f, rearDoorX = 0.66f, beltY = 0.50f,
    hoodX = 0.30f, hoodY = 0.48f,
    trunkX = 0.86f, trunkY = 0.50f,
    // Точка дыма — у заднего бампера, выше заднего колеса.
    exhaustX = 0.935f, exhaustY = 0.59f,
    smokeDx = 0.020f, smokeDy = -0.13f
)


/**
 * Координаты анимаций для фотографий TENET. Все изображения в интерфейсе теперь
 * приводятся к единому направлению: передняя часть автомобиля смотрит влево.
 * Для T9/A8 само фото зеркалится в TenetVehicleArtwork, поэтому вместе с ним
 * зеркально преобразуются все опорные точки купола, дверей, капота, багажника и выхлопа.
 * Для T7 сохранена исходная геометрия двух отдельных дуг из репозитория; для A8/T9
 * пара дуг отдельно подогнана под пропорции соответствующей фотографии. Другие кузова
 * получают геометрию по контуру универсального силуэта. Цветовые фото модели используют
 * одинаковые якоря, чтобы анимация не меняла положение при переключении окраски.
 */
fun photoAnchorsFor(modelCode: String?, bodyType: VehicleBodyType): VehicleAnchors {
    val isReverseSource = modelCode.equals("A8", ignoreCase = true) || modelCode.equals("T9", ignoreCase = true)
    val base = when (bodyType) {
        VehicleBodyType.SEDAN -> PhotoVehicleAnchors.copy(
            domeLeft = 0.20f, domeTop = 0.105f, domeWidth = 0.60f, domeHeight = 0.49f,
            glowLeft = 0.15f, glowTop = 0.045f, glowWidth = 0.70f, glowHeight = 0.61f,
            frontDoorX = 0.57f, rearDoorX = 0.43f, beltY = 0.56f,
            hoodX = 0.78f, hoodY = 0.57f, trunkX = 0.14f, trunkY = 0.56f,
            // Source image faces right; these coordinates become the rear-right exhaust after mirroring.
            exhaustX = 0.065f, exhaustY = 0.59f, smokeDx = -0.020f
        )
        VehicleBodyType.SUV -> PhotoVehicleAnchors.copy(
            domeLeft = 0.17f, domeTop = 0.085f, domeWidth = 0.66f, domeHeight = 0.55f,
            glowLeft = 0.12f, glowTop = 0.025f, glowWidth = 0.76f, glowHeight = 0.67f,
            frontDoorX = 0.61f, rearDoorX = 0.43f, beltY = 0.55f,
            hoodX = 0.79f, hoodY = 0.56f, trunkX = 0.13f, trunkY = 0.55f,
            exhaustX = 0.065f, exhaustY = 0.59f, smokeDx = -0.020f
        )
        VehicleBodyType.TRUCK, VehicleBodyType.BUS -> anchorsFor(bodyType)
        else -> PhotoVehicleAnchors
    }
    if (!isReverseSource) return base

    // T9/A8 source photographs face right. After scaleX=-1 their geometry faces left.
    return base.copy(
        domeLeft = 1f - base.domeLeft - base.domeWidth,
        glowLeft = 1f - base.glowLeft - base.glowWidth,
        frontDoorX = 1f - base.frontDoorX,
        rearDoorX = 1f - base.rearDoorX,
        hoodX = 1f - base.hoodX,
        trunkX = 1f - base.trunkX,
        exhaustX = 1f - base.exhaustX,
        // The mirrored photo now faces left like every other on-screen car.
        // Keep the smoke behind the rear bumper, rising away from the rear wheel.
        smokeDx = -base.smokeDx
    )
}

private data class BodyLayout(
    val frontDoorX: Float, val rearDoorX: Float, val beltY: Float,
    val hoodX: Float, val hoodY: Float, val trunkY: Float
)

private fun layoutFor(type: VehicleBodyType): BodyLayout = when (type) {
    VehicleBodyType.SEDAN -> BodyLayout(0.44f, 0.60f, 0.465f, 0.25f, 0.48f, 0.48f)
    VehicleBodyType.HATCHBACK -> BodyLayout(0.42f, 0.58f, 0.465f, 0.25f, 0.48f, 0.47f)
    VehicleBodyType.WAGON -> BodyLayout(0.42f, 0.58f, 0.465f, 0.25f, 0.48f, 0.45f)
    VehicleBodyType.CROSSOVER -> BodyLayout(0.42f, 0.60f, 0.445f, 0.25f, 0.46f, 0.45f)
    VehicleBodyType.SUV -> BodyLayout(0.43f, 0.61f, 0.43f, 0.24f, 0.45f, 0.44f)
    VehicleBodyType.MINIVAN -> BodyLayout(0.42f, 0.60f, 0.44f, 0.23f, 0.47f, 0.45f)
    VehicleBodyType.PICKUP -> BodyLayout(0.43f, 0.52f, 0.44f, 0.24f, 0.46f, 0.47f)
    VehicleBodyType.COUPE -> BodyLayout(0.47f, 0.62f, 0.475f, 0.26f, 0.49f, 0.49f)
    VehicleBodyType.TRUCK -> BodyLayout(0.20f, 0.30f, 0.43f, 0.19f, 0.50f, 0.42f)
    VehicleBodyType.BUS -> BodyLayout(0.17f, 0.50f, 0.46f, 0.17f, 0.50f, 0.42f)
}

fun anchorsFor(type: VehicleBodyType): VehicleAnchors {
    val spec = specFor(type)
    val layout = layoutFor(type)
    val left = spec.body.minOf { it.first }
    val right = spec.body.maxOf { it.first }
    val roof = spec.body.minOf { it.second }
    val bottom = spec.body.maxOf { it.second }
    // Купол: верх у верхнего края, а концы дуги (200° и 340°) лежат выше крыши с небольшим зазором.
    val sin20 = 0.342f
    val ry = ((roof - 0.055f) / (1f - sin20)).coerceIn(0.20f, 0.42f)
    val rx = (right - left) / 2f / 0.94f
    val cx = (left + right) / 2f
    val top = 0.02f
    val domeLeft = (cx - rx).coerceAtLeast(0f)
    val domeRight = (cx + rx).coerceAtMost(1f)
    // Separate outer arc: extend the same ellipse beyond the inner contour, as in the repository.
    // drawArc uses only the upper 140 degrees, so the ellipse's unused lower half may exceed 1.0.
    val glowLeft = (domeLeft - 0.04f).coerceAtLeast(0.02f)
    val glowRight = (domeRight + 0.04f).coerceAtMost(0.98f)
    val glowTop = top - 0.05f
    val glowBottom = top + ry * 2f + 0.10f
    return VehicleAnchors(
        domeLeft = domeLeft, domeTop = top, domeWidth = domeRight - domeLeft, domeHeight = ry * 2f,
        glowLeft = glowLeft, glowTop = glowTop, glowWidth = glowRight - glowLeft, glowHeight = glowBottom - glowTop,
        frontDoorX = layout.frontDoorX, rearDoorX = layout.rearDoorX, beltY = layout.beltY,
        hoodX = layout.hoodX, hoodY = layout.hoodY,
        trunkX = right - 0.07f, trunkY = layout.trunkY,
        // Rear bumper/exhaust, not the rear-wheel centre. Puffs rise diagonally behind the body.
        exhaustX = (right - 0.005f).coerceAtMost(0.93f),
        exhaustY = (bottom - 0.07f).coerceAtLeast(0.54f),
        smokeDx = 0.020f, smokeDy = -0.13f
    )
}
