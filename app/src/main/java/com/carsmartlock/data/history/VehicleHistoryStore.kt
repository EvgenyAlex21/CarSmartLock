package com.carsmartlock.data.history

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class VehicleHistoryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun readAll(): List<VehicleHistoryEvent> {
        val json = preferences.getString(KEY_EVENTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val time = item.optLong("time", 0L)
                    val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
                    add(
                        VehicleHistoryEvent(
                            id = id,
                            occurredAtEpochSeconds = time,
                            source = item.optString("source", "CarSmartLock"),
                            title = title,
                            detail = item.optString("detail", "")
                        )
                    )
                }
            }.sortedByDescending { it.occurredAtEpochSeconds }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun append(events: List<VehicleHistoryEvent>): List<VehicleHistoryEvent> {
        if (events.isEmpty()) return readAll()
        val merged = (events + readAll())
            .distinctBy { it.id }
            .sortedByDescending { it.occurredAtEpochSeconds }
            .take(MAX_EVENTS)
        val array = JSONArray()
        merged.forEach { event ->
            array.put(
                JSONObject()
                    .put("id", event.id)
                    .put("time", event.occurredAtEpochSeconds)
                    .put("source", event.source)
                    .put("title", event.title)
                    .put("detail", event.detail)
            )
        }
        preferences.edit().putString(KEY_EVENTS, array.toString()).apply()
        return merged
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY_EVENTS).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "carsmartlock_vehicle_history"
        const val KEY_EVENTS = "events_v1"
        const val MAX_EVENTS = 1_000
    }
}
