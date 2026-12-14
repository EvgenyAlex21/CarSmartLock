package com.carsmartlock.data.local

import android.content.Context
import com.carsmartlock.data.model.VehicleIntegrationMode

/** Stores the selected provider mode independently from provider credentials. */
class VehicleIntegrationModeStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun read(): VehicleIntegrationMode = runCatching {
        VehicleIntegrationMode.valueOf(preferences.getString(KEY_MODE, null) ?: DEFAULT_MODE.name)
    }.getOrDefault(DEFAULT_MODE)

    fun save(mode: VehicleIntegrationMode) {
        preferences.edit().putString(KEY_MODE, mode.name).apply()
    }

    private companion object {
        const val PREFERENCES = "carsmartlock.vehicle.integration"
        const val KEY_MODE = "provider_mode"
        val DEFAULT_MODE = VehicleIntegrationMode.STARLINE
    }
}
