package com.carsmartlock.data.source.starline

import org.json.JSONArray
import org.json.JSONObject

/**
 * Maps the documented shape reported by the owner's sanitized A97 response.
 * Unknown/nullable values stay null; undocumented units are retained as raw
 * values rather than being presented as km/h, litres, etc.
 */
internal object StarLinePayloadMapper {
    fun map(root: JSONObject): StarLineState {
        val payload = root.optJSONObject("data") ?: root
        val state = payload.optJSONObject("state")
        val common = payload.optJSONObject("common")
        val position = payload.optJSONObject("position")
        val obd = payload.optJSONObject("obd")
        val alarm = payload.optJSONObject("alarm_state")
        val remoteStart = payload.optJSONObject("r_start")
        val electric = payload.optJSONObject("electric_status")
        val extra = payload.optJSONObject("sys_extra_state")

        val activityTs = firstLong(payload, "activity_ts")
        val commonTs = firstLong(common, "ts")
        val stateTs = firstLong(state, "ts")
        val positionTs = firstLong(position, "ts")
        val driverDoorOpen = firstBoolean(state, "driver_door")
        val frontPassengerDoorOpen = firstBoolean(state, "front_pass_door")
        val rearLeftDoorOpen = firstBoolean(state, "rear_left_door")
        val rearRightDoorOpen = firstBoolean(state, "rear_right_door")
        val aggregateDoorOpen = firstBoolean(state, "door")
        val individualDoorFlags = listOf(driverDoorOpen, frontPassengerDoorOpen, rearLeftDoorOpen, rearRightDoorOpen)
        val anyDoorOpen = when {
            // Any individual open flag wins over a stale/contradictory aggregate bit.
            individualDoorFlags.any { it == true } || aggregateDoorOpen == true -> true
            individualDoorFlags.all { it == false } -> false
            aggregateDoorOpen == false -> false
            else -> null
        }
        val obdTs = firstLong(obd, "ts")
        val fuelTs = firstLong(obd, "fuel_ts")
        val fuelReserveTs = firstLong(obd, "fuel_reserve_ts")
        val mileageTs = firstLong(obd, "mileage_ts")
        val alarmTs = firstLong(alarm, "ts")
        val latestTs = listOfNotNull(
            activityTs, commonTs, stateTs, positionTs, obdTs, fuelTs,
            fuelReserveTs, mileageTs, alarmTs
        ).maxOrNull()

        // The supplied A97 schema uses x/y; StarLine v3 maps x=longitude, y=latitude.
        val longitude = firstDouble(position, "x")
        val latitude = firstDouble(position, "y")

        val balance = payload.optJSONArray("balance")?.let(::mapBalance)
        val functions = stringsFromArray(payload.optJSONArray("functions"), "value")
        val comfortOptions = stringsFromArray(payload.optJSONArray("comfort_options"), "value")
        val reedCount = payload.optJSONArray("reed_list")?.length() ?: 0

        return StarLineState(
            isOnline = firstBoolean(payload, "online", "is_online", "connected"),
            dataStatusCode = firstInt(payload, "status"),
            deviceAlias = firstString(payload, "alias"),
            deviceTypeName = firstString(payload, "typename"),
            deviceType = firstInt(payload, "type"),
            category = firstString(payload, "category"),
            firmwareVersion = firstString(payload, "firmware_version"),
            batteryType = firstString(payload, "battery_type") ?: firstString(common, "battery_type"),
            slmMode = firstBoolean(payload, "slm_mode"),
            registrationDateEpochSeconds = firstLong(payload, "reg_date"),
            commonRegistrationDateEpochSeconds = firstLong(common, "reg_date"),
            activityAtEpochSeconds = activityTs,
            commonUpdatedAtEpochSeconds = commonTs,
            stateUpdatedAtEpochSeconds = stateTs,
            positionUpdatedAtEpochSeconds = positionTs,
            obdUpdatedAtEpochSeconds = obdTs,
            fuelUpdatedAtEpochSeconds = fuelTs,
            fuelReserveAtEpochSeconds = fuelReserveTs,
            mileageUpdatedAtEpochSeconds = mileageTs,

            isArmed = firstBoolean(state, "arm"),
            alarmTriggered = firstBoolean(state, "alarm"),
            armAuthWait = firstBoolean(state, "arm_auth_wait"),
            armMovingPb = firstBoolean(state, "arm_moving_pb"),
            hijackMode = firstBoolean(state, "hijack"),
            engineRunning = firstBoolean(state, "run"),
            ignitionOn = firstBoolean(state, "ign"),
            remoteStartActive = firstBoolean(state, "r_start"),
            remoteStartTimerRaw = firstInt(state, "r_start_timer"),
            remoteStartWakeupAtEpochSeconds = firstLong(remoteStart, "wakeup_ts"),
            remoteStartCapabilities = remoteStart?.let {
                StarLineRemoteStartCapabilities(
                    battery = firstBoolean(it.optJSONObject("battery"), "has"),
                    schedule = firstBoolean(it.optJSONObject("cron"), "has"),
                    period = firstBoolean(it.optJSONObject("period"), "has"),
                    temperature = firstBoolean(it.optJSONObject("temp"), "has")
                )
            },

            anyDoorOpen = anyDoorOpen,
            driverDoorOpen = driverDoorOpen,
            frontPassengerDoorOpen = frontPassengerDoorOpen,
            rearLeftDoorOpen = rearLeftDoorOpen,
            rearRightDoorOpen = rearRightDoorOpen,
            hoodOpen = firstBoolean(state, "hood"),
            trunkOpen = firstBoolean(state, "trunk"),
            hbrakeFlag = firstBoolean(state, "hbrake"),
            pbrakeFlag = firstBoolean(state, "pbrake"),
            shockSensorBypassed = firstBoolean(state, "shock_bpass"),
            tiltSensorBypassed = firstBoolean(state, "tilt_bpass"),
            additionalSensorBypassed = firstBoolean(state, "add_sens_bpass"),
            highLockMode = firstBoolean(state, "hlock"),
            neutralGear = firstBoolean(state, "neutral"),
            outputActive = firstBoolean(state, "out"),
            relayActive = firstBoolean(state, "relay"),
            smartComfortActive = firstBoolean(state, "smart_comfort"),
            stayHomeMode = firstBoolean(state, "stay_home"),
            superuserMode = firstBoolean(state, "superuser"),
            valetMode = firstBoolean(state, "valet"),
            handsFreeMode = firstBoolean(state, "hfree"),
            webastoActive = firstBoolean(state, "webasto"),
            webastoTimerRaw = firstInt(state, "webasto_timer"),
            dvrActive = firstBoolean(state, "dvr"),
            dvrTimerRaw = firstInt(state, "dvr_timer"),
            motorHours = firstDouble(state, "motohrs"),
            parkingPayAutoExtend = firstBoolean(state, "parking_pay_auto_extend"),
            parkingPayAutoStop = firstBoolean(state, "parking_pay_auto_stop"),
            parkingPayCity = firstBoolean(state, "parking_pay_city"),
            parkingPayIndicator = firstBoolean(state, "parking_pay_ind"),
            parkingPayTimerRaw = firstInt(state, "parking_pay_timer"),
            generalOutput1 = primitiveString(state, "general_out_1"),
            generalOutput2 = primitiveString(state, "general_out_2"),
            generalOutput3 = primitiveString(state, "general_out_3"),
            generalOutput4 = primitiveString(state, "general_out_4"),

            alarmFlags = alarm?.let {
                StarLineAlarmFlags(
                    additionalHigh = firstBoolean(it, "add_h"),
                    additionalLow = firstBoolean(it, "add_l"),
                    door = firstBoolean(it, "door"),
                    hbrakeFlag = firstBoolean(it, "hbrake"),
                    hijack = firstBoolean(it, "hijack"),
                    hood = firstBoolean(it, "hood"),
                    ignition = firstBoolean(it, "ign"),
                    moving = firstBoolean(it, "move"),
                    pbrakeFlag = firstBoolean(it, "pbrake"),
                    shockHigh = firstBoolean(it, "shock_h"),
                    shockLow = firstBoolean(it, "shock_l"),
                    tilt = firstBoolean(it, "tilt"),
                    trunk = firstBoolean(it, "trunk"),
                    updatedAtEpochSeconds = alarmTs
                )
            },

            engineTemperatureCelsius = firstDouble(common, "etemp"),
            cabinTemperatureCelsius = firstDouble(common, "ctemp"),
            heaterAirTemperatureRaw = firstDouble(common, "heater_air_temp"),
            heaterLiquidTemperatureRaw = firstDouble(common, "heater_liquid_temp"),
            mayakTemperatureRaw = firstDouble(common, "mayak_temp"),
            motorHoursResetAtEpochSeconds = firstLong(common, "motohours_reset_ts"),
            batteryVoltage = firstDouble(common, "battery"),
            gpsSignalLevel = firstInt(common, "gps_lvl"),
            gsmSignalLevel = firstInt(common, "gsm_lvl"),
            latitude = latitude,
            longitude = longitude,
            isMoving = firstBoolean(position, "is_move"),
            directionDegrees = firstDouble(position, "dir"),
            engineRpm = firstInt(position, "rpm"),
            positionSpeedRaw = firstDouble(position, "s"),
            positionRRaw = firstDouble(position, "r"),
            gpsSatellites = firstInt(position, "sat_qty"),

            mileageKm = firstDouble(obd, "mileage"),
            fuelPercent = firstDouble(obd, "fuel_percent"),
            fuelConvertedRaw = firstDouble(obd, "fuel_converted"),
            rangeKm = firstDouble(obd, "dist_to_empty"),
            fuelLitres = firstDouble(obd, "fuel_litres"),
            simBalance = balance,
            electricStatus = electric?.let {
                StarLineElectricStatus(
                    batteryPercent = firstDouble(it, "battery_percents"),
                    batteryWtRaw = firstDouble(it, "battery_wt"),
                    isCharging = firstBoolean(it, "charging")
                )
            },
            systemExtraState = extra?.let {
                StarLineSystemExtraState(lowVoltageWarning = firstBoolean(it, "tag_low_voltage"))
            },
            supportedFunctions = functions,
            comfortOptions = comfortOptions,
            reedSensorCount = reedCount,
            updatedAtEpochSeconds = latestTs
        )
    }

    private fun mapBalance(array: JSONArray): StarLineSimBalance? {
        val items = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        // The supplied schema exposes `key` but does not define its semantics.
        // Use the first returned SIM slot instead of guessing which key is active.
        val selected = items.firstOrNull() ?: return null
        return StarLineSimBalance(
            value = firstDouble(selected, "value"),
            currency = firstString(selected, "currency"),
            country = firstString(selected, "country"),
            operator = firstString(selected, "operator"),
            state = primitiveString(selected, "state"),
            slot = firstInt(selected, "slot"),
            mcc = firstInt(selected, "mcc"),
            extraLowBalance = firstBoolean(selected, "extra_low_balance"),
            hasTariffOffer = firstBoolean(selected, "has_tariff_offer"),
            updatedAtEpochSeconds = firstLong(selected, "ts"),
            optionExpiresAtEpochSeconds = firstLong(selected, "option_expires_ts")
        )
    }

    private fun stringsFromArray(array: JSONArray?, preferredField: String): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            when (val item = array.opt(index)) {
                is String -> item.takeIf(String::isNotBlank)
                is JSONObject -> firstString(item, preferredField, "name", "type")
                else -> null
            }
        }.distinct()
    }

    private fun firstString(json: JSONObject?, vararg keys: String): String? {
        if (json == null) return null
        for (key in keys) {
            val value = json.opt(key)
            if (value is String && value.isNotBlank() && value != "null") return value
            if (value is Number) return value.toString()
        }
        return null
    }

    private fun primitiveString(json: JSONObject?, key: String): String? {
        val value = json?.opt(key) ?: return null
        return when (value) {
            JSONObject.NULL -> null
            is String -> value.takeIf { it.isNotBlank() && it != "null" }
            is Number, is Boolean -> value.toString()
            else -> null
        }
    }

    private fun firstDouble(json: JSONObject?, vararg keys: String): Double? {
        if (json == null) return null
        for (key in keys) {
            val value = json.opt(key)
            val number = when (value) {
                is Number -> value.toDouble()
                is String -> value.replace(',', '.').toDoubleOrNull()
                else -> null
            }
            if (number != null && number.isFinite()) return number
        }
        return null
    }

    private fun firstInt(json: JSONObject?, vararg keys: String): Int? = firstDouble(json, *keys)?.toInt()

    private fun firstLong(json: JSONObject?, vararg keys: String): Long? {
        val value = firstDouble(json, *keys) ?: return null
        return if (value > 10_000_000_000.0) (value / 1000.0).toLong() else value.toLong()
    }

    private fun firstBoolean(json: JSONObject?, vararg keys: String): Boolean? {
        if (json == null) return null
        for (key in keys) {
            when (val value = json.opt(key)) {
                is Boolean -> return value
                is Number -> if (value.toInt() == 0 || value.toInt() == 1) return value.toInt() == 1
                is String -> when (value.lowercase()) {
                    "true", "1", "on", "yes", "active", "online" -> return true
                    "false", "0", "off", "no", "inactive", "offline" -> return false
                }
            }
        }
        return null
    }
}
