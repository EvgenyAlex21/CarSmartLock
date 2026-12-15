package com.carsmartlock.ui

import android.content.Context
import androidx.compose.ui.graphics.Color

/** Цвет кузова TENET. [id] входит в имя ресурса: tenet_<модель>_<id>.webp (например, tenet_t7_white). */
data class TenetPaint(val id: String, val label: String, val swatch: Color)

object TenetCatalog {
    /** Модели, для которых приложение умеет подбирать фото. */
    val models: List<String> = listOf("T4", "T4L", "T7", "T8")

    /** "" — фото по умолчанию (tenet_<модель>_user). */
    val paints: List<TenetPaint> = listOf(
        TenetPaint("", "По умолчанию", Color(0xFF5F6568)),
        TenetPaint("white", "Искрящийся белый", Color(0xFFF2F4F5)),
        TenetPaint("tech_gray", "Технологичный серый", Color(0xFF8A9096)),
        TenetPaint("steel_gray", "Стальной серый", Color(0xFF5A6269))
    )

    fun paintOrDefault(id: String?): TenetPaint = paints.firstOrNull { it.id == id?.trim()?.lowercase() } ?: paints.first()

    /** Имена ресурсов в порядке приоритета: фото нужного цвета, затем фото модели по умолчанию. */
    fun photoResourceNames(modelCode: String, paintId: String?): List<String> {
        val model = modelCode.trim().lowercase()
        val paint = paintId?.trim()?.lowercase().orEmpty()
        return buildList {
            if (paint.isNotEmpty()) add("tenet_${model}_$paint")
            add("tenet_${model}_user")
        }
    }

    fun photoResId(context: Context, modelCode: String?, paintId: String?): Int? {
        val code = modelCode?.takeIf { it.isNotBlank() } ?: return null
        return photoResourceNames(code, paintId).firstNotNullOfOrNull { name ->
            context.resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 }
        }
    }

    /** true, если для выбранного цвета есть собственное фото (а не запасное по умолчанию). */
    fun hasPaintPhoto(context: Context, modelCode: String?, paintId: String?): Boolean {
        val code = modelCode?.takeIf { it.isNotBlank() } ?: return false
        val paint = paintId?.trim()?.lowercase().orEmpty()
        if (paint.isEmpty()) return true
        return context.resources.getIdentifier("tenet_${code.lowercase()}_$paint", "drawable", context.packageName) != 0
    }
}
