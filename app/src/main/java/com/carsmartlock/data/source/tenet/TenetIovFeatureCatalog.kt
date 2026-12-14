package com.carsmartlock.data.source.tenet

enum class TenetIovFeatureGroup {
    VEHICLE_STATE,
    ENGINE,
    ACCESS_AND_BODY,
    CLIMATE,
    SECURITY,
    LOCATION,
    ENERGY_AND_PREPARATION,
    ACCOUNT_AND_PAIRING
}

enum class TenetIovEvidence {
                                                                                                    
    CONFIRMED_BY_OWNER_IN_OFFICIAL_APP,
                                                                                
    METHOD_FOUND_IN_DECOMPILED_BRIDGE,
                                                                                                  
    VEHICLE_SUPPORT_UNVERIFIED
}

data class TenetIovFeature(
    val id: String,
    val title: String,
    val group: TenetIovFeatureGroup,
    val sdkMethods: List<String>,
    val evidence: TenetIovEvidence,
    val note: String? = null
)

   
                                                                                        
                                                                                             
                                                                            
   
object TenetIovFeatureCatalog {
    val features = listOf(
        TenetIovFeature("vehicle_state", "Состояние автомобиля", TenetIovFeatureGroup.VEHICLE_STATE,
            listOf("getVehicleState", "listenToStateUpdate", "removeAllStateListeners"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("engine_start", "Удалённый запуск двигателя", TenetIovFeatureGroup.ENGINE,
            listOf("startEngine"), TenetIovEvidence.CONFIRMED_BY_OWNER_IN_OFFICIAL_APP),
        TenetIovFeature("engine_stop", "Остановка двигателя", TenetIovFeatureGroup.ENGINE,
            listOf("stopEngine"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("door_lock", "Закрытие дверей", TenetIovFeatureGroup.ACCESS_AND_BODY,
            listOf("lockDoors"), TenetIovEvidence.CONFIRMED_BY_OWNER_IN_OFFICIAL_APP),
        TenetIovFeature("door_unlock", "Открытие дверей", TenetIovFeatureGroup.ACCESS_AND_BODY,
            listOf("unlockDoors"), TenetIovEvidence.CONFIRMED_BY_OWNER_IN_OFFICIAL_APP),
        TenetIovFeature("trunk_unlock", "Разблокировка багажника", TenetIovFeatureGroup.ACCESS_AND_BODY,
            listOf("unlockTrunkDoor"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("power_trunk", "Электропривод багажника", TenetIovFeatureGroup.ACCESS_AND_BODY,
            listOf("openPowerTrunkDoor", "closePowerTrunkDoor"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE,
            note = "Методы присутствуют в libIOVTelematics.so; доступность для конкретного VIN должна подтвердить IOV-адаптер."),
        TenetIovFeature("windows", "Стёкла", TenetIovFeatureGroup.ACCESS_AND_BODY,
            listOf("openWindows", "closeWindows", "ventilateWindows"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("sunroof", "Люк / панорамная крыша", TenetIovFeatureGroup.ACCESS_AND_BODY,
            listOf("openSunroof", "closeSunroof", "tiltSunroof"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE,
            note = "Методы и типы ELECTRIC/PANORAMIC присутствуют в libIOVTelematics.so; доступность для конкретного VIN должна подтвердить IOV-адаптер."),
        TenetIovFeature("climate", "Климат-контроль", TenetIovFeatureGroup.CLIMATE,
            listOf("controlClimate"), TenetIovEvidence.CONFIRMED_BY_OWNER_IN_OFFICIAL_APP),
        TenetIovFeature("seat_climate", "Обогрев и вентиляция сидений", TenetIovFeatureGroup.CLIMATE,
            listOf("controlSeatsClimate", "onePressHeating", "onePressCooling"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE,
            note = "Декомпилированный SeatsClimateControlDto и конвертер управляют передними сиденьями водителя/пассажира и задними левым/правым местами: driver/passenger/left/right. Это 4 управляемых места для обогрева и вентиляции. VehicleState также содержит middleSeatHeatingLevel/middleVentilationLevel для чтения, но control DTO не содержит middle-полей; отдельную кнопку среднего заднего места не показываем."),
        TenetIovFeature("steering_heat", "Обогрев рулевого колеса", TenetIovFeatureGroup.CLIMATE,
            listOf("enableSteeringWheelHeating", "disableSteeringWheelHeating"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("windshield_heat", "Обогрев лобового стекла", TenetIovFeatureGroup.CLIMATE,
            listOf("enableWindshieldHeating", "disableWindshieldHeating"), TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED),
        TenetIovFeature("defrost", "Обогрев заднего стекла", TenetIovFeatureGroup.CLIMATE,
            listOf("enableRearAirDefrost", "disableRearAirDefrost"), TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED),
        TenetIovFeature("anti_theft", "Режим противоугонной защиты", TenetIovFeatureGroup.SECURITY,
            listOf("enableAntiTheftMode", "disableAntiTheftMode", "getAntiTheftAlarmState"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("horn", "Звуковой сигнал и световая вспышка", TenetIovFeatureGroup.SECURITY,
            listOf("hornAndBlinkFlashlights"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("location", "Местоположение автомобиля", TenetIovFeatureGroup.LOCATION,
            listOf("getLocation", "getVehicleLocationShutdownSetting", "enableVehicleLocation", "disableVehicleLocation"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("charging", "Настройки зарядки", TenetIovFeatureGroup.ENERGY_AND_PREPARATION,
            listOf("configureCharging", "getChargeConfig"), TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED),
        TenetIovFeature("drive_preparation", "Подготовка к поездке", TenetIovFeatureGroup.ENERGY_AND_PREPARATION,
            listOf("configureDrivePreparation", "getDrivePreparationConfig"), TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED),
        TenetIovFeature("preparation", "Расписание предварительной подготовки", TenetIovFeatureGroup.ENERGY_AND_PREPARATION,
            listOf("configurePreparation", "getPreparationConfig"), TenetIovEvidence.VEHICLE_SUPPORT_UNVERIFIED),
        TenetIovFeature("qr_pairing", "Связка по QR-коду", TenetIovFeatureGroup.ACCOUNT_AND_PAIRING,
            listOf("checkQRCode", "confirmQRCodeLogin", "cancelQRCodeLogin"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE),
        TenetIovFeature("token_refresh", "Обновление IOV-токена и taskId", TenetIovFeatureGroup.ACCOUNT_AND_PAIRING,
            listOf("setNewToken", "setNewTaskId", "logout"), TenetIovEvidence.METHOD_FOUND_IN_DECOMPILED_BRIDGE)
    )

    val ownerConfirmed = features.filter { it.evidence == TenetIovEvidence.CONFIRMED_BY_OWNER_IN_OFFICIAL_APP }
    val byGroup = features.groupBy { it.group }

    fun groupTitle(group: TenetIovFeatureGroup): String = when (group) {
        TenetIovFeatureGroup.VEHICLE_STATE -> "СОСТОЯНИЕ АВТОМОБИЛЯ"
        TenetIovFeatureGroup.ENGINE -> "ДВИГАТЕЛЬ"
        TenetIovFeatureGroup.ACCESS_AND_BODY -> "ДОСТУП И КУЗОВ"
        TenetIovFeatureGroup.CLIMATE -> "КЛИМАТ И КОМФОРТ"
        TenetIovFeatureGroup.SECURITY -> "БЕЗОПАСНОСТЬ"
        TenetIovFeatureGroup.LOCATION -> "ГЕОЛОКАЦИЯ"
        TenetIovFeatureGroup.ENERGY_AND_PREPARATION -> "ЭНЕРГИЯ И ПОДГОТОВКА"
        TenetIovFeatureGroup.ACCOUNT_AND_PAIRING -> "АККАУНТ И ПРИВЯЗКА"
    }
}
