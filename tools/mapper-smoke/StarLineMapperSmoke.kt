import com.carsmartlock.data.source.starline.StarLinePayloadMapper
import com.carsmartlock.data.source.starline.StarLineTrackPayloadMapper
import com.carsmartlock.data.source.starline.StarLineAlarmFlags
import com.carsmartlock.data.history.StarLineHistoryDiff
import org.json.JSONArray
import org.json.JSONObject

/** Synthetic test-only fixture. All values and coordinates are invented. */
fun main() {
    val state = JSONObject(mapOf(
        "arm" to true, "alarm" to false, "run" to false, "ign" to false,
        "r_start" to true, "r_start_timer" to 17, "arm_auth_wait" to false,
        "arm_moving_pb" to false, "hijack" to false, "door" to true, "driver_door" to true,
        "front_pass_door" to false, "rear_left_door" to false, "rear_right_door" to false,
        "hood" to false, "trunk" to false, "hbrake" to true, "pbrake" to false,
        "shock_bpass" to false, "tilt_bpass" to true, "add_sens_bpass" to false,
        "motohrs" to 44.5, "valet" to false, "hfree" to true, "webasto" to false,
        "dvr" to true, "dvr_timer" to 120, "webasto_timer" to JSONObject.NULL,
        "parking_pay_timer" to JSONObject.NULL, "parking_pay_auto_extend" to false,
        "parking_pay_auto_stop" to true, "parking_pay_city" to false, "parking_pay_ind" to true,
        "general_out_1" to true, "general_out_2" to JSONObject.NULL,
        "general_out_3" to 0, "general_out_4" to "off", "ts" to 1796848790L
    ))
    val common = JSONObject(mapOf(
        "ts" to 1796848790L, "etemp" to 6.5, "ctemp" to 19.2, "battery" to 12.4,
        "gps_lvl" to 3, "gsm_lvl" to 17, "battery_type" to "volt",
        "heater_air_temp" to JSONObject.NULL, "heater_liquid_temp" to JSONObject.NULL,
        "mayak_temp" to JSONObject.NULL, "motohours_reset_ts" to JSONObject.NULL
    ))
    val position = JSONObject(mapOf(
        "ts" to 1796848700L, "x" to -73.9857, "y" to 40.7484,
        "dir" to 90, "is_move" to false, "rpm" to 0, "s" to 0, "r" to 1.2,
        "sat_qty" to 7
    ))
    val obd = JSONObject(mapOf(
        "ts" to 1796848790L, "mileage" to 12345, "mileage_ts" to 1796830165L,
        "fuel_percent" to 61, "fuel_converted" to 37, "fuel_litres" to JSONObject.NULL,
        "dist_to_empty" to 318, "fuel_ts" to 1796848790L, "fuel_reserve_ts" to 1796830049L
    ))
    val alarm = JSONObject(mapOf(
        "add_h" to false, "add_l" to true, "door" to true, "hbrake" to true,
        "hijack" to false, "hood" to false, "ign" to false, "move" to false,
        "pbrake" to false, "shock_h" to false, "shock_l" to true,
        "tilt" to false, "trunk" to false, "ts" to 1796848000L
    ))
    val remoteStart = JSONObject(mapOf(
        "battery" to JSONObject(mapOf("has" to true)),
        "cron" to JSONObject(mapOf("has" to true)),
        "period" to JSONObject(mapOf("has" to false)),
        "temp" to JSONObject(mapOf("has" to true)),
        "wakeup_ts" to 1796850000L
    ))
    val root = JSONObject(mapOf("data" to JSONObject(mapOf(
        "status" to 3, "alias" to "Synthetic A97", "category" to "alarm", "type" to 7,
        "typename" to "StarLine A97", "firmware_version" to "synthetic-test", "battery_type" to "volt",
        "slm_mode" to false, "activity_ts" to 1796848700L,
        "state" to state, "common" to common, "position" to position,
        "obd" to obd, "alarm_state" to alarm, "r_start" to remoteStart,
        "functions" to JSONArray((0 until 29).map { JSONObject(mapOf("value" to "fn_$it")) }),
        "comfort_options" to JSONArray(emptyList()), "reed_list" to JSONArray(emptyList()),
        "balance" to JSONArray(listOf(JSONObject(mapOf(
            "key" to "slot-1", "value" to 75.5, "currency" to "TEST", "country" to "XX", "operator" to "synthetic",
            "state" to 1, "slot" to 1, "mcc" to 999, "extra_low_balance" to false,
            "has_tariff_offer" to true, "ts" to 1796848700L, "option_expires_ts" to JSONObject.NULL
        )))),
        "electric_status" to JSONObject(mapOf("battery_percents" to JSONObject.NULL, "battery_wt" to JSONObject.NULL, "charging" to JSONObject.NULL)),
        "sys_extra_state" to JSONObject(mapOf("tag_low_voltage" to false))
    ))))

    val mapped = StarLinePayloadMapper.map(root)
    check(mapped.dataStatusCode == 3)
    check(mapped.isOnline == null) // status code is intentionally not guessed as online/offline
    check(mapped.isArmed == true && mapped.alarmTriggered == false)
    check(mapped.remoteStartActive == true && mapped.remoteStartTimerRaw == 17)
    check(mapped.hijackMode == false)
    check(mapped.engineTemperatureCelsius == 6.5 && mapped.cabinTemperatureCelsius == 19.2)
    check(mapped.batteryVoltage == 12.4)
    check(mapped.latitude == 40.7484 && mapped.longitude == -73.9857)
    check(mapped.anyDoorOpen == true && mapped.driverDoorOpen == true)

    // Individual door flags must override an inconsistent aggregate `door=false`.
    val inconsistentDoorState = StarLinePayloadMapper.map(JSONObject(mapOf("data" to JSONObject(mapOf(
        "state" to JSONObject(mapOf(
            "door" to false, "driver_door" to true, "front_pass_door" to false,
            "rear_left_door" to false, "rear_right_door" to false
        ))
    )))))
    check(inconsistentDoorState.anyDoorOpen == true)
    val incompleteDoorState = StarLinePayloadMapper.map(JSONObject(mapOf("data" to JSONObject(mapOf(
        "state" to JSONObject(mapOf("driver_door" to false))
    )))))
    check(incompleteDoorState.anyDoorOpen == null)
    check(mapped.hbrakeFlag == true && mapped.pbrakeFlag == false)
    check(mapped.alarmFlags?.additionalLow == true && mapped.alarmFlags.shockLow == true)
    check(mapped.fuelPercent == 61.0 && mapped.rangeKm == 318.0)
    check(mapped.fuelConvertedRaw == 37.0 && mapped.fuelLitres == null)
    check(mapped.mileageKm == 12345.0 && mapped.motorHours == 44.5)
    check(mapped.supportedFunctions.size == 29)
    check(mapped.remoteStartCapabilities?.battery == true && mapped.remoteStartCapabilities.temperature == true)
    check(mapped.systemExtraState?.lowVoltageWarning == false)
    check(mapped.simBalance?.mcc == 999 && mapped.simBalance.hasTariffOffer == true)
    check(mapped.dvrTimerRaw == 120 && mapped.webastoTimerRaw == null)
    val previousSnapshot = mapped.copy(
        isArmed = false,
        engineRunning = false,
        anyDoorOpen = false,
        alarmFlags = StarLineAlarmFlags(shockHigh = false, tilt = false)
    )
    val nextSnapshot = mapped.copy(
        isArmed = true,
        engineRunning = true,
        anyDoorOpen = true,
        alarmFlags = StarLineAlarmFlags(shockHigh = true, tilt = true),
        updatedAtEpochSeconds = 1_800_000_000L
    )
    val historyEvents = StarLineHistoryDiff.between(previousSnapshot, nextSnapshot)
    check(historyEvents.any { it.title == "Охрана" && it.detail == "Охрана включена" })
    check(historyEvents.any { it.title == "Двигатель" && it.detail == "Двигатель работает" })
    check(historyEvents.any { it.title == "Датчик удара · высокий уровень" })
    check(historyEvents.any { it.title == "Датчик наклона" })
    check(StarLineHistoryDiff.between(previousSnapshot, nextSnapshot.copy(isCachedResponse = true)).isEmpty())
    // Official StarLine 3.9.2692 track node schema (DataNode / StopNode):
    // t=time, y=latitude, x=longitude, s=speed, i=speed index; STOP adds waiting_time.
    val movementNode = JSONObject(mapOf("t" to 1_795_000_000L, "y" to 55.75, "x" to 37.61, "s" to 21, "i" to 2))
    val stopNode = JSONObject(mapOf("t" to 1_795_000_060L, "y" to 55.751, "x" to 37.611, "s" to 0, "i" to 0, "type" to "STOP", "waiting_time" to 300))
    val trackNodes = JSONArray(listOf(movementNode, stopNode))
    val trackSlice = JSONObject(mapOf("nodes" to trackNodes))
    val trackPayload = JSONObject(mapOf("slices" to JSONArray(listOf(trackSlice))))
    val trackPoints = StarLineTrackPayloadMapper.map(trackPayload)
    check(trackPoints.size == 2)
    check(trackPoints[0].timestampEpochSeconds == 1_795_000_000L)
    check(trackPoints[0].latitude == 55.75 && trackPoints[0].longitude == 37.61)
    check(trackPoints[0].speedValue == 21.0 && trackPoints[0].speedUnit == null)
    check(trackPoints[0].speedIndex == 2)
    check(trackPoints[1].nodeType == "STOP" && trackPoints[1].waitingTimeRaw == 300)

    // Documented POST /json/v1/device/{id}/ways schema: root `way[]`,
    // TRACK contains `nodes[]`, and for this endpoint x=latitude/y=longitude.
    val officialNodeA = JSONObject(mapOf(
        "type" to "POINT", "t" to 1_795_100_000L,
        "x" to 56.14482, "y" to 47.17119, "s" to 34.0, "d" to 92.0,
        "ins_data" to JSONObject(mapOf("side" to 0, "max" to 0.1, "avg" to 0.05))
    ))
    val officialNodeB = JSONObject(mapOf(
        "type" to "POINT", "t" to 1_795_100_060L,
        "x" to 56.14510, "y" to 47.17200, "s" to 41.0, "d" to 95.0,
        "ins_data" to JSONObject(mapOf("side" to 0, "max" to 0.2, "avg" to 0.07))
    ))
    val officialTrack = JSONObject(mapOf(
        "type" to "TRACK", "mileage" to 1_250.0, "moving_time" to 180,
        "nodes" to JSONArray(listOf(officialNodeA, officialNodeB))
    ))
    val officialStop = JSONObject(mapOf(
        "type" to "STOP", "t" to 1_795_100_240L,
        "x" to 56.14520, "y" to 47.17220,
        "waiting_time" to 120, "travel_time" to 180
    ))
    val officialTrackResponse = JSONObject(mapOf(
        "code" to 200, "codestring" to "OK", "mileage" to 1_370.0,
        "travel_time" to 240, "waiting_time" to 120,
        "way" to JSONArray(listOf(officialTrack, officialStop,
            JSONObject(mapOf("type" to "TZ", "t" to 1_795_100_000L)),
            JSONObject(mapOf("type" to "NO_SIGNAL", "t" to 1_795_100_300L))))
    ))
    val officialMapped = StarLineTrackPayloadMapper.mapDetailed(officialTrackResponse)
    check(!officialMapped.truncated)
    check(officialMapped.points.size == 3)
    check(officialMapped.points[0].latitude == 56.14482 && officialMapped.points[0].longitude == 47.17119)
    check(officialMapped.points[0].speedValue == 34.0 && officialMapped.points[0].speedUnit == "км/ч")
    check(officialMapped.points[0].directionDegrees == 92.0)
    check(officialMapped.points.last().nodeType == "STOP" && officialMapped.points.last().waitingTimeRaw == 120)

    println("STARLINE_A97_STATE_HISTORY_AND_OFFICIAL_TRACK_SCHEMA_SMOKE_OK")
}
