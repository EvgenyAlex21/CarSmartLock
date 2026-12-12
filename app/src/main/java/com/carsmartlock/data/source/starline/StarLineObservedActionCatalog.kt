package com.carsmartlock.data.source.starline

   
                                                                  
                                                                            
                                                                       
                                                                           
   
data class StarLineObservedAction(
    val title: String,
    val apiAlias: String?,
    val note: String? = null,
                                                                      
    val comfortOptionId: String? = null,
                                                                                         
    val requiresEngineStartAndHeater: Boolean = false
)

object StarLineObservedActionCatalog {
    const val SCREENSHOT_ACTION_COUNT = 24

    val actions = listOf(
        StarLineObservedAction("Управление режимом охраны", "arm"),
        StarLineObservedAction("Управление зажиганием", "ign", "Отдельный переключатель зажигания; не подменяет дистанционный запуск двигателя."),
        StarLineObservedAction("Сигнал", "poke"),
        StarLineObservedAction("Управление режимом Антиограбление", "hijack"),
        StarLineObservedAction("Управление сервисным режимом", "valet"),
        StarLineObservedAction("Управление режимом Свободные руки", "hfree"),
        StarLineObservedAction("Снятие багажника с охраны", "disarm_trunk"),
        StarLineObservedAction("Запросить баланс SIM-карты", "getbalance"),
        StarLineObservedAction("Запрос координат", "update_position"),
        StarLineObservedAction("Сброс счётчика моточасов", "motohours_reset"),
        StarLineObservedAction("Постановка на охрану", "arm_start"),
        StarLineObservedAction("Снятие с охраны", "arm_stop"),
        StarLineObservedAction("Звонок на устройство", "call"),
        StarLineObservedAction("Запуск двигателя", "ign_start"),
        StarLineObservedAction("Выключение двигателя", "ign_stop"),
        StarLineObservedAction("Выполнить программу гибкой логики", null, "Идентификатор программы должен прийти из настроек/каталога устройства."),
        StarLineObservedAction("Включить режим тревоги на 15 секунд", "panic"),
        StarLineObservedAction("Постановка на охрану бесшумно", "arm_start_quiet"),
        StarLineObservedAction("Снятие с охраны бесшумно", "arm_stop_quiet"),
        StarLineObservedAction("Управление охраной бесшумно", "arm_quiet"),
        StarLineObservedAction("Подогрев руля", null, "Функция доступна, когда её ID возвращён Smart Comfort API выбранного StarLine.", comfortOptionId = "eng_steering_wheel_heater"),
        StarLineObservedAction("Подогрев сидений", null, "Функция доступна, когда её ID возвращён Smart Comfort API выбранного StarLine.", comfortOptionId = "eng_seat_heater"),
        StarLineObservedAction("Подогрев стёкол и зеркал", null, "Функция доступна, когда её ID возвращён Smart Comfort API выбранного StarLine.", comfortOptionId = "eng_window_mirror_heater"),
        StarLineObservedAction("Запуск двигателя с подогревами", null, "Требуются дистанционный запуск и хотя бы один подтверждённый Smart Comfort heater.", requiresEngineStartAndHeater = true)
    )
}
