package com.carsmartlock.data.history

import com.carsmartlock.data.source.starline.StarLineState
import java.time.Instant
import java.util.UUID

   
                                                                                   
                                                         
   
data class VehicleHistoryEvent(
    val id: String,
    val occurredAtEpochSeconds: Long,
    val source: String,
    val title: String,
    val detail: String
)

object StarLineHistoryDiff {
    fun between(
        previous: StarLineState?,
        current: StarLineState,
        observedAtEpochSeconds: Long = Instant.now().epochSecond,
        sourceLabel: String = "CarSmartLock"
    ): List<VehicleHistoryEvent> {
        if (previous == null || current.isCachedResponse) return emptyList()

        val result = mutableListOf<VehicleHistoryEvent>()
        val eventTime = current.updatedAtEpochSeconds ?: current.stateUpdatedAtEpochSeconds ?: observedAtEpochSeconds

        fun transition(title: String, before: Boolean?, after: Boolean?, trueText: String, falseText: String) {
            if (before == null || after == null || before == after) return
            val detail = if (after) trueText else falseText
            result += VehicleHistoryEvent(
                id = UUID.randomUUID().toString(),
                occurredAtEpochSeconds = eventTime,
                source = sourceLabel,
                title = title,
                detail = detail
            )
        }

        transition("Охрана", previous.isArmed, current.isArmed, "Охрана включена", "Охрана выключена")
        transition("Состояние тревоги", previous.alarmTriggered, current.alarmTriggered, "В ответе блока отмечена тревога", "Флаг тревоги сброшен")
        transition("Двигатель", previous.engineRunning, current.engineRunning, "Двигатель работает", "Двигатель не работает")
        transition("Зажигание", previous.ignitionOn, current.ignitionOn, "Зажигание включено", "Зажигание выключено")
        transition("Автозапуск", previous.remoteStartActive, current.remoteStartActive, "Автозапуск активен", "Автозапуск не активен")
        transition("Двери", previous.anyDoorOpen, current.anyDoorOpen, "Открыта одна или несколько дверей", "Двери закрыты")
        transition("Дверь водителя", previous.driverDoorOpen, current.driverDoorOpen, "Дверь водителя открыта", "Дверь водителя закрыта")
        transition("Передняя пассажирская дверь", previous.frontPassengerDoorOpen, current.frontPassengerDoorOpen, "Передняя пассажирская дверь открыта", "Передняя пассажирская дверь закрыта")
        transition("Задняя левая дверь", previous.rearLeftDoorOpen, current.rearLeftDoorOpen, "Задняя левая дверь открыта", "Задняя левая дверь закрыта")
        transition("Задняя правая дверь", previous.rearRightDoorOpen, current.rearRightDoorOpen, "Задняя правая дверь открыта", "Задняя правая дверь закрыта")
        transition("Капот", previous.hoodOpen, current.hoodOpen, "Капот открыт", "Капот закрыт")
        transition("Багажник", previous.trunkOpen, current.trunkOpen, "Багажник открыт", "Багажник закрыт")
        transition("Режим антиограбления", previous.hijackMode, current.hijackMode, "Режим включён", "Режим выключен")
        transition(
            "Напряжение аккумулятора",
            previous.systemExtraState?.lowVoltageWarning,
            current.systemExtraState?.lowVoltageWarning,
            "Блок передал предупреждение о низком напряжении",
            "Предупреждение о низком напряжении снято"
        )

        val oldFlags = previous.alarmFlags
        val newFlags = current.alarmFlags
        if (oldFlags != null && newFlags != null) {
            fun sensor(title: String, before: Boolean?, after: Boolean?) {
                if (before != true && after == true) {
                    result += VehicleHistoryEvent(
                        id = UUID.randomUUID().toString(),
                        occurredAtEpochSeconds = eventTime,
                        source = "$sourceLabel · датчики",
                        title = title,
                        detail = "Флаг появился в последнем полученном состоянии alarm_state"
                    )
                }
            }
            sensor("Датчик удара · высокий уровень", oldFlags.shockHigh, newFlags.shockHigh)
            sensor("Датчик удара · низкий уровень", oldFlags.shockLow, newFlags.shockLow)
            sensor("Датчик наклона", oldFlags.tilt, newFlags.tilt)
            sensor("Флаг датчика двери", oldFlags.door, newFlags.door)
            sensor("Флаг датчика капота", oldFlags.hood, newFlags.hood)
            sensor("Флаг датчика багажника", oldFlags.trunk, newFlags.trunk)
            sensor("Флаг антиограбления", oldFlags.hijack, newFlags.hijack)
            sensor("Флаг движения", oldFlags.moving, newFlags.moving)
        }
        return result
    }
}
