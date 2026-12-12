package com.carsmartlock.data.source.starline

                                                                                   
data class StarLineSettingPresentation(
    val title: String,
    val value: String,
    val valueKind: String,
    val editorState: String,
    val explanation: String?
)

object StarLineSettingsPresentation {
    private val knownLabels = mapOf(
        "enabled" to "Включено",
        "warm_up" to "Время работы двигателя",
        "period_start" to "Интервал периодического запуска",
        "temp_start" to "Порог температуры двигателя",
        "battery_start" to "Порог напряжения аккумулятора",
        "clock_start" to "Режим запуска по времени",
        "next_start" to "Следующий запуск",
        "timers" to "Расписание запуска",
        "shock_light" to "Предупредительный уровень датчика удара",
        "shock_heavy" to "Тревожный уровень датчика удара",
        "tilt_sens" to "Чувствительность датчика наклона",
        "gsm_lvl" to "Уровень GSM",
        "gps_lvl" to "Уровень GPS",
        "apn" to "Точка доступа APN",
        "monitoring" to "Мониторинг",
        "turbo_timer" to "Турботаймер",
        "hands_free" to "Свободные руки",
        "central_lock" to "Центральный замок",
        "siren" to "Сирена",
        "light" to "Световая индикация"
    )

    private val remotelyEditableKeys = setOf(
        "enabled", "warm_up", "period_start", "temp_start", "battery_start", "timers",
        "shock_light", "shock_heavy", "tilt_sens"
    )

    fun present(value: StarLineSettingValue): StarLineSettingPresentation {
        val leafKey = value.key.substringAfterLast('.').substringBefore('[').lowercase()
        val title = knownLabels[leafKey] ?: humanize(value.key)
        val kind = when (value.type) {
            StarLineSettingValueType.BOOLEAN -> "Логический параметр"
            StarLineSettingValueType.NUMBER -> "Числовой параметр"
            StarLineSettingValueType.TEXT -> "Текстовый параметр"
        }
        val displayValue = when {
            value.type == StarLineSettingValueType.BOOLEAN && value.value.equals("true", true) -> "Включено"
            value.type == StarLineSettingValueType.BOOLEAN && value.value.equals("false", true) -> "Выключено"
            else -> value.value
        }
        val keyIsKnownEditable = leafKey in remotelyEditableKeys &&
            ((value.section.equals("Автозапуск", true) && leafKey in setOf("enabled", "warm_up", "period_start", "temp_start", "battery_start", "timers")) ||
             (value.section.equals("Датчики удара", true) && leafKey in setOf("shock_light", "shock_heavy", "tilt_sens")))
        return StarLineSettingPresentation(
            title = title,
            value = displayValue,
            valueKind = kind,
            editorState = if (keyIsKnownEditable) "Есть типизированный редактор" else "Только чтение",
            explanation = if (keyIsKnownEditable) {
                "Изменение выполняется в отдельном редакторе с проверкой диапазона и повторным чтением."
            } else {
                "API передал значение, но для этого поля нет подтверждённого типизированного способа записи в CarSmartLock."
            }
        )
    }

    fun extractVehicleVin(values: List<StarLineSettingValue>): String? {
        val vinKeys = setOf("vin", "vinnumber", "vehiclevin", "vehiclenumbervin", "vehicleidentificationnumber")
        return values.firstNotNullOfOrNull { setting ->
            val key = setting.key.substringAfterLast('.').substringBefore('[')
                .filter(Char::isLetterOrDigit)
                .lowercase()
            setting.value.trim().uppercase().takeIf { key in vinKeys && VIN_PATTERN.matches(it) }
        }
    }

    private val VIN_PATTERN = Regex("[A-HJ-NPR-Z0-9]{17}")

    fun humanize(path: String): String = path
        .substringAfterLast('.')
        .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .replace('_', ' ')
        .replace(Regex("\\[(\\d+)]"), " №$1")
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
}
