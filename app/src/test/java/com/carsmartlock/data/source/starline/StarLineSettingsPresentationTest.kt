package com.carsmartlock.data.source.starline

import org.junit.Assert.assertEquals
import org.junit.Test

class StarLineSettingsPresentationTest {
    @Test
    fun knownRemoteStartFieldsPointToTypedEditor() {
        val field = StarLineSettingsPresentation.present(
            StarLineSettingValue("Автозапуск", "remote_start.temp_start", "-15", StarLineSettingValueType.NUMBER)
        )
        assertEquals("Порог температуры двигателя", field.title)
        assertEquals("Есть типизированный редактор", field.editorState)
        assertEquals("-15", field.value)
    }

    @Test
    fun knownShockSensorFieldsPointToTypedEditor() {
        val field = StarLineSettingsPresentation.present(
            StarLineSettingValue("Датчики удара", "shock_light", "7", StarLineSettingValueType.NUMBER)
        )
        assertEquals("Предупредительный уровень датчика удара", field.title)
        assertEquals("Есть типизированный редактор", field.editorState)
    }

    @Test
    fun unknownWebastoFieldsRemainReadOnly() {
        val field = StarLineSettingsPresentation.present(
            StarLineSettingValue("Предпусковой подогреватель", "webasto.some_unknown_mode", "1", StarLineSettingValueType.NUMBER)
        )
        assertEquals("Some Unknown Mode", field.title)
        assertEquals("Только чтение", field.editorState)
        assertEquals(true, field.explanation?.contains("нет подтверждённого типизированного способа записи") == true)
    }

    @Test
    fun booleansAreRenderedAsHumanReadableState() {
        val enabled = StarLineSettingsPresentation.present(
            StarLineSettingValue("Основные параметры", "general.enabled", "true", StarLineSettingValueType.BOOLEAN)
        )
        val disabled = StarLineSettingsPresentation.present(
            StarLineSettingValue("Основные параметры", "general.enabled", "false", StarLineSettingValueType.BOOLEAN)
        )
        assertEquals("Включено", enabled.value)
        assertEquals("Выключено", disabled.value)
        assertEquals("Только чтение", enabled.editorState)
    }


    @Test
    fun vinFromGeneralSettingsIsAvailableForVehicleProfile() {
        val vin = "EDEFB32B4TE112710"
        val values = listOf(
            StarLineSettingValue("Основные параметры", "vehicle.vin", vin, StarLineSettingValueType.TEXT)
        )
        assertEquals(vin, StarLineSettingsPresentation.extractVehicleVin(values))
    }

    @Test
    fun invalidVinFromSettingsIsIgnored() {
        val values = listOf(
            StarLineSettingValue("Основные параметры", "vin", "INVALID", StarLineSettingValueType.TEXT)
        )
        assertEquals(null, StarLineSettingsPresentation.extractVehicleVin(values))
    }

    @Test
    fun onlyExactSectionAndKeyPairsAreClassifiedEditable() {
        val wrongSection = StarLineSettingsPresentation.present(
            StarLineSettingValue("Телематика", "temp_start", "-15", StarLineSettingValueType.NUMBER)
        )
        val unknownKey = StarLineSettingsPresentation.present(
            StarLineSettingValue("Автозапуск", "turbo_timer", "1", StarLineSettingValueType.NUMBER)
        )
        assertEquals("Только чтение", wrongSection.editorState)
        assertEquals("Только чтение", unknownKey.editorState)
    }
}
