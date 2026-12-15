package com.carsmartlock.ui

import com.carsmartlock.data.local.LocalVehicleProfile
import com.carsmartlock.data.model.VehicleIntegrationMode
import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleIdentityTest {
    @Test
    fun autoDoesNotTurnPassengerCarIntoBusBecauseOfStaleStarLineCategory() {
        val profile = LocalVehicleProfile(
            vehicleName = "Toyota Camry",
            category = "Автобус",
            bodyType = ""
        )

        val identity = resolveVehicleVisualIdentity(
            integrationMode = VehicleIntegrationMode.STARLINE,
            tenetGarageDescription = null,
            profile = profile
        )

        assertEquals(VehicleBodyType.SEDAN, identity.bodyType)
    }

    @Test
    fun autoUsesExplicitModelAndBodyHints() {
        assertEquals(VehicleBodyType.SUV, inferAutomaticBodyType("TENET T9"))
        assertEquals(VehicleBodyType.SEDAN, inferAutomaticBodyType("TENET A8"))
        assertEquals(VehicleBodyType.CROSSOVER, inferAutomaticBodyType("Toyota RAV4"))
        assertEquals(VehicleBodyType.BUS, inferAutomaticBodyType("ПАЗ 3205"))
        assertEquals(VehicleBodyType.TRUCK, inferAutomaticBodyType("КАМАЗ 5490"))
        assertEquals(VehicleBodyType.SEDAN, inferAutomaticBodyType("Мой автомобиль"))
    }
    @Test
    fun starLineIntegrationTitleUsesTwoReadableLines() {
        assertEquals(
            listOf("Сигнализация", "StarLine"),
            vehicleHeroTitleLines("Сигнализация Starline")
        )
        assertEquals(
            listOf("Сигнализация", "StarLine A97"),
            vehicleHeroTitleLines("Сигнализация Star Line A97")
        )
    }

    @Test
    fun genericVehicleTitleRemainsOneLogicalLine() {
        assertEquals(listOf("Автомобиль"), vehicleHeroTitleLines("Автомобиль"))
        assertEquals(listOf("Мой автомобиль"), vehicleHeroTitleLines("  "))
    }

}
