package com.novadrive.data.source.starline

import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque

/**
 * Maps the compact track schema used by StarLine 2's decompiled DataNode and
 * StopNode models. Traversal is iterative so a malformed/deep response cannot
 * overflow the main process stack. A hard node cap also bounds parsing work.
 */
internal data class StarLineTrackMapping(
    val points: List<StarLineTrackPoint>,
    val truncated: Boolean
)

internal object StarLineTrackPayloadMapper {
    private const val MAX_VISITED_NODES = 80_000
    private const val MAX_TRACK_POINTS = 16_000

    fun map(root: JSONObject): List<StarLineTrackPoint> = mapDetailed(root).points

    fun mapDetailed(root: JSONObject): StarLineTrackMapping {
        val points = ArrayList<StarLineTrackPoint>()
        val pending = ArrayDeque<Any>()
        pending.addLast(root)
        var visitedNodes = 0

        while (pending.isNotEmpty() && visitedNodes < MAX_VISITED_NODES && points.size < MAX_TRACK_POINTS) {
            when (val value = pending.removeLast()) {
                is JSONObject -> {
                    visitedNodes++
                    // StarLine's compact track node keys: y=latitude, x=longitude,
                    // t=Unix timestamp (seconds), s=speed and i=speed classifier/index.
                    val latitude = firstDouble(value, "y", "latitude", "lat")
                    val longitude = firstDouble(value, "x", "longitude", "lng", "lon")
                    if (latitude != null && longitude != null &&
                        latitude in -90.0..90.0 && longitude in -180.0..180.0
                    ) {
                        val speedKmh = firstDouble(value, "speed_kmh", "speedKmh")
                        points += StarLineTrackPoint(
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

                    // Add children in reverse to preserve depth-first array order.
                    val children = ArrayList<Any>()
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        when (val child = value.opt(keys.next())) {
                            is JSONObject, is JSONArray -> children += child
                        }
                    }
                    for (index in children.lastIndex downTo 0) pending.addLast(children[index])
                }
                is JSONArray -> {
                    visitedNodes++
                    for (index in value.length() - 1 downTo 0) {
                        when (val child = value.opt(index)) {
                            is JSONObject, is JSONArray -> pending.addLast(child)
                        }
                    }
                }
            }
        }

        val unique = points.distinctBy { Triple(it.latitude, it.longitude, it.timestampEpochSeconds) }
        val ordered = if (unique.size > 1 && unique.all { it.timestampEpochSeconds != null }) {
            unique.sortedBy { it.timestampEpochSeconds }
        } else {
            unique
        }
        return StarLineTrackMapping(points = ordered, truncated = pending.isNotEmpty())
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
