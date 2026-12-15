package com.carsmartlock.ui

import com.carsmartlock.data.local.LocalVehicleProfile
import com.carsmartlock.data.model.VehicleIntegrationMode
import java.time.Year
import java.util.Locale

/** Тип кузова для универсальной иконки автомобиля на главном экране. */
enum class VehicleBodyType(val key: String, val label: String) {
    CROSSOVER("crossover", "Кроссовер"),
    SEDAN("sedan", "Седан"),
    HATCHBACK("hatchback", "Хэтчбек"),
    WAGON("wagon", "Универсал"),
    SUV("suv", "Внедорожник"),
    MINIVAN("minivan", "Минивэн"),
    PICKUP("pickup", "Пикап"),
    COUPE("coupe", "Купе"),
    TRUCK("truck", "Грузовик"),
    BUS("bus", "Автобус");

    companion object {
        fun fromKey(key: String?): VehicleBodyType? =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) }
    }
}

/**
 * Значения поля LocalVehicleProfile.bodyType:
 * пусто — определить по подсказкам в названии/модели (не по категории StarLine),
 * BODY_TYPE_TENET — фото TENET, иначе ключ VehicleBodyType.
 */
const val BODY_TYPE_AUTO = ""
const val BODY_TYPE_TENET = "tenet"

fun isValidProfileBodyType(value: String?): Boolean =
    value.isNullOrEmpty() || isTenetBodyKey(value) || VehicleBodyType.fromKey(value) != null

data class VinInfo(val manufacturer: String?, val modelYear: Int?)

/**
 * Офлайн-расшифровка VIN: производитель по WMI (первые 3 символа) и модельный год по 10-му символу.
 * Кузов и модель из VIN офлайн определить нельзя, поэтому тип кузова выбирается в профиле.
 */
object VinDecoder {
    private val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY123456789"
    private val VIN_PATTERN = Regex("[A-HJ-NPR-Z0-9]{17}")

    private val WMI_BRANDS = mapOf(
        "XTA" to "LADA", "XTT" to "УАЗ", "X7L" to "Renault", "XW7" to "Toyota", "Z94" to "Hyundai",
        "Z8N" to "Nissan", "X9F" to "Ford", "XUF" to "Chevrolet",
        "WVW" to "Volkswagen", "WV1" to "Volkswagen", "WV2" to "Volkswagen", "WAU" to "Audi",
        "WBA" to "BMW", "WBS" to "BMW", "WDB" to "Mercedes-Benz", "WDD" to "Mercedes-Benz",
        "WP0" to "Porsche", "VF1" to "Renault", "VF3" to "Peugeot", "VF7" to "Citroën",
        "ZFA" to "Fiat", "TMB" to "Škoda", "YV1" to "Volvo", "SAL" to "Land Rover", "SAJ" to "Jaguar",
        "JTD" to "Toyota", "JTE" to "Toyota", "JTM" to "Toyota", "JTN" to "Toyota", "2T1" to "Toyota",
        "JHM" to "Honda", "1HG" to "Honda", "JN1" to "Nissan", "JMZ" to "Mazda",
        "KMH" to "Hyundai", "KNA" to "Kia", "KND" to "Kia", "KPT" to "SsangYong",
        "1FA" to "Ford", "1FT" to "Ford", "1G1" to "Chevrolet", "5YJ" to "Tesla", "7SA" to "Tesla",
        "LVV" to "Chery", "LGW" to "Great Wall", "LB3" to "Geely", "L6T" to "Geely", "LC0" to "BYD",
        "LFV" to "Volkswagen", "LSV" to "Volkswagen", "LSG" to "Chevrolet", "LVS" to "Ford"
    )

    fun isValidVin(vin: String?): Boolean = vin?.trim()?.uppercase(Locale.ROOT)?.let(VIN_PATTERN::matches) == true

    fun decode(vin: String?): VinInfo? {
        val normalized = vin?.trim()?.uppercase(Locale.ROOT) ?: return null
        if (!VIN_PATTERN.matches(normalized)) return null
        val manufacturer = WMI_BRANDS[normalized.substring(0, 3)]
        val yearIndex = YEAR_CODES.indexOf(normalized[9])
        val year = if (yearIndex >= 0) {
            var candidate = 1980 + yearIndex
            val maxYear = Year.now().value + 1
            while (candidate + 30 <= maxYear) candidate += 30
            candidate.takeIf { it in 1980..maxYear }
        } else null
        if (manufacturer == null && year == null) return null
        return VinInfo(manufacturer, year)
    }
}

/** Что показывать в карточке «Мой автомобиль». */
data class VehicleVisualIdentity(
    val title: String,
    val subtitle: String,
    val bodyType: VehicleBodyType,
    /** Не null — показываем фото TENET этой модели (если ресурс есть) вместо универсальной иконки. */
    val tenetModelCode: String?
)

private const val GENERIC_VEHICLE_TITLE = "Автомобиль"

/**
 * Category values received from StarLine are coarse and may be stale or incorrectly assigned.
 * This function is therefore used only for explicit commercial categories, never as the
 * automatic passenger-car resolver.
 */
fun bodyTypeFromCategory(category: String?): VehicleBodyType = when (
    category?.trim()?.lowercase(Locale.ROOT)?.replace('_', ' ')?.replace('-', ' ')
) {
    "грузовой", "грузовик", "truck", "cargo", "commercial truck" -> VehicleBodyType.TRUCK
    "автобус", "bus", "coach", "passenger bus" -> VehicleBodyType.BUS
    else -> VehicleBodyType.SEDAN
}

/**
 * Safe automatic body selection. VIN identifies a manufacturer/model year in this app,
 * but does not contain a universally decodable body-style value. Prefer an explicit
 * body-style hint in the vehicle name and known TENET models; otherwise use a passenger
 * car silhouette. In particular, do not trust a stale StarLine "bus" category when the
 * user selected the generic "Авто" option.
 */
fun inferAutomaticBodyType(vehicleName: String?): VehicleBodyType {
    val name = vehicleName.orEmpty().trim()
    val tenetCode = tenetModelCodeFromGarageDescription(name)
    if (name.contains("tenet", ignoreCase = true) || name.contains("тенет", ignoreCase = true)) {
        return TenetCatalog.bodyTypeFor(tenetCode)
    }

    val normalized = name.lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
    if (normalized.isBlank() || normalized in setOf("авто", "автомобиль", "мой автомобиль", "car", "vehicle")) {
        return VehicleBodyType.SEDAN
    }

    fun containsHint(vararg hints: String): Boolean = hints.any { hint ->
        Regex("(^| )${Regex.escape(hint)}($| )", RegexOption.IGNORE_CASE).containsMatchIn(normalized)
    }

    return when {
        containsHint("автобус", "bus", "coach", "паз", "лиаз", "neoplan", "setra") -> VehicleBodyType.BUS
        containsHint("грузовик", "грузовой", "truck", "тягач", "фура", "камаз", "маз", "shacman", "howo") -> VehicleBodyType.TRUCK
        containsHint("пикап", "pickup") -> VehicleBodyType.PICKUP
        containsHint("минивэн", "minivan", "mpv", "multivan", "sienna", "carnival", "staria") -> VehicleBodyType.MINIVAN
        containsHint("внедорожник", "suv", "land cruiser", "prado", "pajero", "tank 300", "tank 500") -> VehicleBodyType.SUV
        containsHint("кроссовер", "crossover", "rav4", "tucson", "sportage", "tiguan", "kodiaq", "duster", "creta", "outlander", "cx 5", "cx 30", "haval jolion", "haval f7", "haval h6") -> VehicleBodyType.CROSSOVER
        containsHint("универсал", "wagon", "estate", "kombi") -> VehicleBodyType.WAGON
        containsHint("хэтчбек", "хетчбек", "hatchback") -> VehicleBodyType.HATCHBACK
        containsHint("купе", "coupe") -> VehicleBodyType.COUPE
        containsHint("седан", "sedan", "saloon") -> VehicleBodyType.SEDAN
        else -> {
            // Deliberately do not fall back to profile category: StarLine may report a stale
            // commercial category even for a passenger car. VIN is used for brand/year only.
            VehicleBodyType.SEDAN
        }
    }
}

fun resolveVehicleVisualIdentity(
    integrationMode: VehicleIntegrationMode,
    tenetGarageDescription: String?,
    profile: LocalVehicleProfile?
): VehicleVisualIdentity {
    // Режим TENET + StarLine: автомобиль берётся из гаража TENET — поведение не меняется.
    if (integrationMode == VehicleIntegrationMode.TENET_AND_STARLINE) {
        return VehicleVisualIdentity(
            title = tenetDisplayNameFromGarageDescription(tenetGarageDescription),
            subtitle = tenetGarageDescription?.takeIf { it.isNotBlank() } ?: "Автомобиль из гаража TENET",
            bodyType = TenetCatalog.bodyTypeFor(tenetModelCodeFromGarageDescription(tenetGarageDescription)),
            tenetModelCode = tenetModelCodeFromGarageDescription(tenetGarageDescription)
        )
    }

    val name = profile?.vehicleName?.trim().orEmpty()
    val bodyKey = profile?.bodyType.orEmpty()
    val looksLikeTenet = isTenetBodyKey(bodyKey) ||
        name.contains("tenet", ignoreCase = true) || name.contains("тенет", ignoreCase = true)
    if (looksLikeTenet) {
        val code = tenetModelFromBodyKey(bodyKey) ?: tenetModelCodeFromGarageDescription(name) ?: "T7"
        return VehicleVisualIdentity(
            title = "TENET $code",
            subtitle = TenetCatalog.bodyTypeFor(code).label,
            bodyType = TenetCatalog.bodyTypeFor(code),
            tenetModelCode = code
        )
    }

    val vin = VinDecoder.decode(profile?.vin)
    val bodyType = VehicleBodyType.fromKey(bodyKey) ?: inferAutomaticBodyType(name)
    val normalizedName = name.lowercase(Locale.ROOT).replace('ё', 'е').trim()
    val genericNames = setOf("мой", "моя", "мой автомобиль", "авто", "автомобиль", "car", "vehicle")
    val isGenericName = normalizedName in genericNames
    val isSingleWordLabel = name.isNotBlank() && name.none(Char::isWhitespace) && !isGenericName

    // A one-word profile value is often a nickname or a short label, not a complete
    // make/model. Keep it visible as a subtitle instead of presenting it as the whole car.
    val title = when {
        // If a one-word value is a profile nickname, prefer an actual VIN manufacturer
        // when known; otherwise use a neutral placeholder instead of treating the nickname
        // as a complete make/model (for example, "Сигнализ").
        isSingleWordLabel -> vin?.manufacturer ?: GENERIC_VEHICLE_TITLE
        name.isNotBlank() && !isGenericName -> name
        else -> vin?.manufacturer ?: GENERIC_VEHICLE_TITLE
    }
    val subtitle = buildList {
        if (isSingleWordLabel) add(name)
        add(bodyType.label)
        vin?.manufacturer?.takeIf {
            !title.contains(it, ignoreCase = true) && !name.contains(it, ignoreCase = true)
        }?.let { add(it) }
        vin?.modelYear?.let { add("$it г.") }
    }.joinToString(" · ")
    return VehicleVisualIdentity(title, subtitle, bodyType, tenetModelCode = null)
}

fun isTenetBodyKey(key: String?): Boolean = key == BODY_TYPE_TENET || key?.startsWith("${BODY_TYPE_TENET}_") == true

/** "tenet_t8" -> "T8"; "tenet" -> null (модель берётся из названия или по умолчанию T7). */
fun tenetModelFromBodyKey(key: String?): String? =
    key?.takeIf { it.startsWith("${BODY_TYPE_TENET}_") }?.removePrefix("${BODY_TYPE_TENET}_")?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
