package com.novadrive.data.source.starline

import org.json.JSONArray
import org.json.JSONObject

/**
 * Maps the compact track schema used by StarLine 2's decompiled DataNode and
 * StopNode models. Unknown fields and units are deliberately preserved only
 * when typed; no speed unit or STOP duration unit is inferred.
 */
internal object StarLineTrackPayloadMapper {
    fun map(root: JSONObject): List<StarLineTrackPoint> {
        val points = mutableListOf<StarLineTrackPoint>()
        collect(root, points)
        val unique = points.distinctBy { Triple(it.latitude, it.longitude, it.timestampEpochSeconds) }
        return if (unique.size > 1 && unique.all { it.timestampEpochSeconds != null }) {
            unique.sortedBy { it.timestampEpochSeconds }
        } else {
            unique
        }
    }

    private fun collect(value: Any?, output: MutableList<StarLineTrackPoint>) {
        when (value) {
            is JSONObject -> {
                // The StarLine library's track node keys are y=latitude, x=longitude,
                // t=Unix timestamp (seconds), s=speed and i=speed classifier/index.
                val latitude = firstDouble(value, "y", "latitude", "lat")
                val longitude = firstDouble(value, "x", "longitude", "lng", "lon")
                if (latitude != null && longitude != null &&
                    latitude in -90.0..90.0 && longitude in -180.0..180.0
                ) {
                    val speedKmh = firstDouble(value, "speed_kmh", "speedKmh")
                    output += StarLineTrackPoint(
                        latitude = latitude,
                        longitude = longitude,
                        timestampEpochSeconds = firstLong(value, "t", "timestamp", "ts", "time"),
                        directionDegrees = firstDouble(value, "direction", "dir", "heading"),
                        speedValue = speedKmh ?: firstDouble(value, "s", "speed"),
                        speedUnit = when {
                            speedKmh != null -> "км/ч"
                            else -> firstString(value, "speed_unit", "speedUnit", "unit")
                        },
                        speedIndex = firstInt(value, "i", "speedIndex"),
                        nodeType = firstString(value, "type")?.uppercase(),
                        waitingTimeRaw = firstInt(value, "waiting_time", "waitingTime")
                    )
                }
                val keys = value.keys()
                while (keys.hasNext()) {
                    when (val child = value.opt(keys.next())) {
                        is JSONObject, is JSONArray -> collect(child, output)
                    }
                }
            }
            is JSONArray -> for (index in 0 until value.length()) collect(value.opt(index), output)
        }
    }

    private fun firstString(json: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            val value = json.opt(key)
            if (value is String && value.isNotBlank() && value != "null") return value
            if (value is Number) return value.toString()
        }
        return null
    }

    private fun firstDouble(json: JSONObject, vararg keys: String): Double? {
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

    private fun firstLong(json: JSONObject, vararg keys: String): Long? {
        for (key in keys) {
            when (val value = json.opt(key)) {
                is Number -> return value.toLong()
                is String -> value.toLongOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun firstInt(json: JSONObject, vararg keys: String): Int? {
        for (key in keys) {
            when (val value = json.opt(key)) {
                is Number -> return value.toInt()
                is String -> value.toIntOrNull()?.let { return it }
            }
        }
        return null
    }
}
