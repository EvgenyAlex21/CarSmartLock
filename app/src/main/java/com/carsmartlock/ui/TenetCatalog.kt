package com.carsmartlock.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.carsmartlock.data.local.normalizeDriveLayout

/** Цвет окраски кузова конкретной модели TENET. */
data class TenetPaint(val id: String, val label: String, val swatch: Color)

data class TenetModelSpec(
    val code: String,
    val bodyType: VehicleBodyType,
    val allowedDriveLayouts: List<String>,
    val defaultDriveLayout: String,
    val tankByDrive: Map<String, Int>,
    val paints: List<TenetPaint>
)

/**
 * Каталог моделей TENET. Параметры бака здесь заданы по модели и типу привода,
 * а не по общему правилу для всех автомобилей марки.
 * Фотографии загружаются по HTTPS и кэшируются в приложении.
 */
object TenetCatalog {
    private fun paint(id: String, label: String, color: Long) = TenetPaint(id, label, Color(color))

    private val black = paint("black", "Глубокий чёрный", 0xFF25282B)
    private val white = paint("white", "Искрящийся белый", 0xFFF2F4F5)
    private val gray = paint("tech_gray", "Технологичный серый", 0xFF858B91)
    private val red = paint("red", "Огненно-красный", 0xFFC62632)
    private val seaBlue = paint("blue", "Морской синий", 0xFF326D9A)
    private val azureBlue = paint("blue", "Лазурный синий", 0xFF4A91C7)
    private val silver = paint("silver", "Серебристый", 0xFFB7BEC5)
    private val steelGray = paint("steel_gray", "Стальной серый", 0xFF41494F)
    private val green = paint("green", "Изумрудный зелёный", 0xFF176B58)
    private val greenMetallic2 = paint("green_metallic_2", "Зелёный металлик –2", 0xFF47766B)
    private val nobleGray = paint("noble_gray", "Благородный серый", 0xFF657579)

    private val specs = listOf(
        TenetModelSpec("T4", VehicleBodyType.CROSSOVER, listOf("FWD", "AWD"), "FWD", mapOf("FWD" to 51, "AWD" to 57), listOf(black, white, gray, red)),
        TenetModelSpec("T4L", VehicleBodyType.CROSSOVER, listOf("FWD", "AWD"), "FWD", mapOf("FWD" to 51, "AWD" to 57), listOf(black, white, gray, red)),
        TenetModelSpec("T7", VehicleBodyType.CROSSOVER, listOf("FWD", "AWD"), "FWD", mapOf("FWD" to 51, "AWD" to 57), listOf(black, white, gray, red, seaBlue, silver, steelGray)),
        // T8 combines the seven named colours on the model page with the separately
        // listed Green Metallic -2 variant from the current dealer configurator.
        TenetModelSpec("T8", VehicleBodyType.CROSSOVER, listOf("FWD", "AWD"), "FWD", mapOf("FWD" to 57, "AWD" to 57), listOf(green, greenMetallic2, black, gray, silver, azureBlue, white, nobleGray)),
        TenetModelSpec("T9", VehicleBodyType.SUV, listOf("AWD"), "AWD", mapOf("AWD" to 65), listOf(black, white, gray, green)),
        TenetModelSpec("A8", VehicleBodyType.SEDAN, listOf("FWD"), "FWD", mapOf("FWD" to 55), listOf(black, white, nobleGray))
    )

    val models: List<String> = specs.map { it.code }

    fun spec(modelCode: String?): TenetModelSpec? = specs.firstOrNull {
        it.code.equals(modelCode?.trim(), ignoreCase = true)
    }

    fun bodyTypeFor(modelCode: String?): VehicleBodyType =
        spec(modelCode)?.bodyType ?: VehicleBodyType.CROSSOVER

    fun paintsFor(modelCode: String?): List<TenetPaint> =
        spec(modelCode)?.paints ?: spec("T7")!!.paints

    fun paintOrDefault(id: String?, modelCode: String? = "T7"): TenetPaint {
        val options = paintsFor(modelCode)
        return options.firstOrNull { it.id == id?.trim()?.lowercase() } ?: options.first()
    }

    fun allowedDriveLayouts(modelCode: String?): List<String> =
        spec(modelCode)?.allowedDriveLayouts ?: listOf("FWD", "RWD", "AWD")

    fun defaultDriveLayout(modelCode: String?): String =
        spec(modelCode)?.defaultDriveLayout ?: "FWD"

    fun tankCapacityLitres(modelCode: String?, driveLayout: String?): Int? {
        val model = spec(modelCode) ?: return null
        val drive = normalizeDriveLayout(driveLayout)
        return model.tankByDrive[drive] ?: model.tankByDrive[model.defaultDriveLayout]
    }

    fun driveLabel(driveLayout: String?): String = when (normalizeDriveLayout(driveLayout)) {
        "FWD" -> "Передний привод"
        "RWD" -> "Задний привод"
        else -> "Полный привод"
    }

    /** Прямые изображения в одинаковом каталожном ракурсе спереди-сбоку. */
    private val photoUrls: Map<String, Map<String, String>> = mapOf(
        "T4" to mapOf(
            "black" to "https://maximum-tenet.ru/img/pics/models/T4/side/black.png",
            "white" to "https://maximum-tenet.ru/img/pics/models/T4/side/white.png",
            "tech_gray" to "https://maximum-tenet.ru/img/pics/models/T4/side/gray.png",
            "red" to "https://maximum-tenet.ru/img/pics/models/T4/side/red.png"
        ),
        "T4L" to mapOf(
            // Dealer photo set in a consistent front-left three-quarter angle.
            "black" to "https://image-server.autospot.ru/images/1/0/2/2/2/6/26059502/origin/26059502.png",
            "white" to "https://image-server.autospot.ru/images/1/0/2/2/2/6/26059500/origin/26059500.png",
            "tech_gray" to "https://image-server.autospot.ru/images/1/0/2/2/2/6/26059501/origin/26059501.png",
            "red" to "https://img.perxis.ru/unsafe/chry/originals/d83crnito5r7ch3uuc0g/original"
        ),
        "T7" to mapOf(
            "black" to "https://www.avtogermes.ru/images/marks/tenet/t7/i/colors/gch/tenet-t7-i-chernyj-metallik.c0421092cb52c076f86160f6db04d70e.png",
            "white" to "https://www.avtogermes.ru/images/marks/tenet/t7/i/colors/ib/tenet-t7-i-belyj-metallik.ef81e7385ec2ed92d9e5172f4d9eed46.png",
            "tech_gray" to "https://www.avtogermes.ru/images/marks/tenet/t7/i/colors/st/tenet-t7-i-seryj-metallik.499c54dab858502d55e413990a8e8235.png",
            "red" to "https://www.avtogermes.ru/images/marks/tenet/t7/i/colors/_4/tenet-t7-i-krasnyj-metallik.c55e822f02f72154f04cfade12c434b9.png",
            "blue" to "https://www.avtogermes.ru/images/marks/tenet/t7/i/colors/mrs/tenet-t7-i-sinij-metallik.baeaabc1f9f289a896812300a8a0ad1b.png",
            "silver" to "https://www.avtogermes.ru/images/marks/tenet/t7/i/colors/sb/tenet-t7-i-serebristyj-metallik.709aea01b6aa401667e381c6a8ff186b.png",
            "steel_gray" to "https://www.avtogermes.ru/images/marks/tenet/t7/i/colors/_6/tenet-t7-i-seryj-metallik.e18fe7116fcb88c36330cd4c3f1b4594.png"
        ),
        "T8" to mapOf(
            "black" to "https://www.avtogermes.ru/images/marks/chery/tenet-t8/i/colors/gch/chery-tenet-t8-i-chernyj-metallik.3eded2a9de1985b29b0fa8ca7287f806.png",
            "white" to "https://www.avtogermes.ru/images/marks/chery/tenet-t8/i/colors/ib/chery-tenet-t8-i-belyj.bf4725f1c9ce64d4ffc46f6f8fcad3dd.png",
            "tech_gray" to "https://www.avtogermes.ru/images/marks/chery/tenet-t8/i/colors/st/chery-tenet-t8-i-seryj-metallik.a8996faf2019a7921e84ae3012ac1ddd.png",
            "silver" to "https://www.avtogermes.ru/images/marks/chery/tenet-t8/i/colors/sb/chery-tenet-t8-i-serebristyj-metallik.81abdbceb6e9fb54d09532d76a4bc716.png",
            "blue" to "https://www.avtogermes.ru/images/marks/chery/tenet-t8/i/colors/ls/chery-tenet-t8-i-goluboj-metallik.0517f1208e240e6f7f342ff6421ede3a.png",
            "green" to "https://www.avtogermes.ru/images/marks/chery/tenet-t8/i/colors/iz/chery-tenet-t8-i-izumrudnyj-zelenyj.a18d88adf7145889ee126c355796670f.png",
            "green_metallic_2" to "https://www.avtogermes.ru/images/marks/chery/tenet-t8/i/colors/_2/chery-tenet-t8-i-zelenyj-metallik.db062f921d80e7c6ad99b2a0ced2ca66.png",
            "noble_gray" to "https://image-server.autospot.ru/images/1/0/2/2/2/22989822/resize/1200x900/22989822.png"
        ),
        "T9" to mapOf(
            "black" to "https://adom.ru/uploads/models/24871108/body/medium/6aec294de71c38.20044046.webp",
            "white" to "https://adom.ru/uploads/models/24871108/body/medium/6aec294de706e2.09499562.webp",
            "tech_gray" to "https://adom.ru/uploads/models/24871108/body/medium/6aec294de71622.46389849.webp",
            "green" to "https://adom.ru/uploads/models/24871108/body/medium/6aec294de719a4.89289605.webp"
        ),
        "A8" to mapOf(
            "black" to "https://cdn.saloncentr.ru/uploads/models/25072720/body/largecard_6abe4cbba3a4b1.82482565.webp",
            "white" to "https://cdn.saloncentr.ru/uploads/models/25072720/body/largecard_6abe4cbba39909.22148894.webp",
            "noble_gray" to "https://cdn.saloncentr.ru/uploads/models/25072720/body/largecard_6abe4cbba3a838.77319741.webp"
        )
    )

    fun photoUrl(modelCode: String?, paintId: String?): String? {
        val model = modelCode?.trim()?.uppercase().orEmpty()
        val paint = paintOrDefault(paintId, model).id
        return photoUrls[model]?.get(paint)
    }

    fun photoResourceNames(modelCode: String, paintId: String?): List<String> {
        val model = modelCode.trim().lowercase()
        val paint = paintId?.trim()?.lowercase().orEmpty()
        return buildList {
            if (paint.isNotBlank()) {
                // Для выбранного цвета допустимо только его точное локальное фото.
                // Это не позволяет показать, например, белую машину при выборе синей.
                add("tenet_${model}_$paint")
                // Legacy-фото T7 graphite точно соответствует чёрной окраске.
                if (model == "t7" && paint == "black") add("tenet_t7_graphite")
            } else {
                // Общие фото модели используются только до выбора конкретной окраски.
                if (model == "t7") add("tenet_t7_graphite")
                add("tenet_${model}_default")
                add("tenet_${model}_user")
                if (model == "t7") add("tenet_t7_user")
            }
        }.distinct()
    }

    /** T9/A8 фотографии в подключённых каталогах имеют противоположную ориентацию. */
    fun shouldMirrorPhoto(modelCode: String?): Boolean =
        modelCode.equals("T9", ignoreCase = true) || modelCode.equals("A8", ignoreCase = true)

    fun photoResId(context: Context, modelCode: String?, paintId: String?): Int? {
        val code = modelCode?.takeIf { it.isNotBlank() } ?: return null
        return photoResourceNames(code, paintId).firstNotNullOfOrNull { name ->
            context.resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 }
        }
    }

    fun hasAnyPhoto(context: Context, modelCode: String?): Boolean =
        !modelCode.isNullOrBlank() && (photoUrls[modelCode.trim().uppercase()]?.isNotEmpty() == true || photoResId(context, modelCode, null) != null)

    fun hasPaintPhoto(context: Context, modelCode: String?, paintId: String?): Boolean {
        val code = modelCode?.trim()?.uppercase().orEmpty()
        if (code.isBlank()) return false
        val paint = paintOrDefault(paintId, code).id
        val hasRemote = photoUrls[code]?.containsKey(paint) == true
        val hasLocal = context.resources.getIdentifier("tenet_${code.lowercase()}_$paint", "drawable", context.packageName) != 0
        return hasRemote || hasLocal
    }
}
