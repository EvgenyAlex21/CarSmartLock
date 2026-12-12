package com.carsmartlock.data.source.starline

import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque

/**
 * Maps the documented StarLine `/ways` response (`way[]` -> TRACK -> nodes[])
 * and retains a legacy compact shape for earlier fixtures. Coordinate order is
 * endpoint-specific: `/ways` nodes use x=latitude/y=longitude, while `/data`
 * position uses a different mapping. Iterative traversal and hard caps bound work.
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
        // The documented /ways response has a top-level `way` array. In this
        // endpoint (unlike /data position) x is latitude and y is longitude.
        // Older StarLine 2 compact fixtures used x=longitude/y=latitude; keep
        // that legacy mapping only for responses without the documented `way`.
        val documentedWaysSchema = root.optJSONArray("way") != null

        while (pending.isNotEmpty() && visitedNodes < MAX_VISITED_NODES && points.size < MAX_TRACK_POINTS) {
            when (val value = pending.removeLast()) {
                is JSONObject -> {
                    visitedNodes++
                    val nodeType = firstString(value, "type")?.uppercase()
                    val hasNestedTrackNodes = value.optJSONArray("nodes") != null
                    val isTrackContainer = documentedWaysSchema && nodeType == "TRACK" && hasNestedTrackNodes
                    val isTimezoneMarker = documentedWaysSchema && nodeType == "TZ"
                    val isNoSignalMarker = documentedWaysSchema && nodeType == "NO_SIGNAL"

                    val latitude = if (documentedWaysSchema) {
                        firstDouble(value, "x", "latitude", "lat")
                    } else {
                        firstDouble(value, "y", "latitude", "lat")
                    }
                    val longitude = if (documentedWaysSchema) {
                        firstDouble(value, "y", "longitude", "lng", "lon")
                    } else {
                        firstDouble(value, "x", "longitude", "lng", "lon")
                    }
                    // A TRACK object wraps its `nodes`; do not insert its summary
                    // coordinate as a fake movement sample. STOP entries are real
                    // route markers and are retained as a point in the route.
                    val isPointCandidate = !isTrackContainer && !isTimezoneMarker && !isNoSignalMarker &&
                        latitude != null && longitude != null &&
                        latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
                        (!documentedWaysSchema || nodeType == "POINT" || nodeType == "STOP" || nodeType == null)
                    if (isPointCandidate) {
                        val speedKmh = firstDouble(value, "speed_kmh", "speedKmh")
                        val documentedSpeed = if (documentedWaysSchema) firstDouble(value, "s") else null
                        points += StarLineTrackPoint(
                            latitude = latitude!!,
                            longitude = longitude!!,
                            timestampEpochSeconds = firstLong(value, "t", "timestamp", "ts", "time"),
                            directionDegrees = if (documentedWaysSchema) firstDouble(value, "d", "direction", "dir", "heading")
                                else firstDouble(value, "direction", "dir", "heading"),
                            speedValue = speedKmh ?: documentedSpeed ?: firstDouble(value, "s", "speed"),
                            speedUnit = when {
                                speedKmh != null -> "км/ч"
                                documentedSpeed != null -> "км/ч"
                                else -> firstString(value, "speed_unit", "speedUnit", "unit")
                            },
                            speedIndex = firstInt(value, "i", "speedIndex"),
                            nodeType = nodeType,
                            waitingTimeRaw = firstInt(value, "waiting_time", "waitingTime")
                        )
                    }

                    // Preserve source order by pushing child containers in reverse.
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
