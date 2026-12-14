package com.carsmartlock.data.history

import com.carsmartlock.data.source.starline.StarLineState
import com.carsmartlock.data.source.tenet.TenetIovVehicleState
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
        if (current.isCachedResponse) return emptyList()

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

        transition("Охрана", previous?.isArmed, current.isArmed, "Охрана включена", "Охрана выключена")
        val previousAlarm = previous?.alarmTriggered
        if (current.alarmTriggered == true && previousAlarm != true) {
            result += VehicleHistoryEvent(
                id = UUID.randomUUID().toString(),
                occurredAtEpochSeconds = eventTime,
                source = sourceLabel,
                title = "Состояние тревоги",
                detail = if (previousAlarm == null) {
                    "Флаг тревоги уже активен при первом подтверждённом чтении; точное время срабатывания неизвестно."
                } else {
                    "В ответе блока отмечена тревога."
                }
            )
        } else if (previousAlarm == true && current.alarmTriggered == false) {
            result += VehicleHistoryEvent(
                id = UUID.randomUUID().toString(),
                occurredAtEpochSeconds = eventTime,
                source = sourceLabel,
                title = "Состояние тревоги",
                detail = "Флаг тревоги сброшен."
            )
        }
        transition("Двигатель", previous?.engineRunning, current.engineRunning, "Двигатель работает", "Двигатель не работает")
        transition("Зажигание", previous?.ignitionOn, current.ignitionOn, "Зажигание включено", "Зажигание выключено")
        transition("Автозапуск", previous?.remoteStartActive, current.remoteStartActive, "Автозапуск активен", "Автозапуск не активен")
        transition("Двери", previous?.anyDoorOpen, current.anyDoorOpen, "Открыта одна или несколько дверей", "Двери закрыты")
        transition("Дверь водителя", previous?.driverDoorOpen, current.driverDoorOpen, "Дверь водителя открыта", "Дверь водителя закрыта")
        transition("Передняя пассажирская дверь", previous?.frontPassengerDoorOpen, current.frontPassengerDoorOpen, "Передняя пассажирская дверь открыта", "Передняя пассажирская дверь закрыта")
        transition("Задняя левая дверь", previous?.rearLeftDoorOpen, current.rearLeftDoorOpen, "Задняя левая дверь открыта", "Задняя левая дверь закрыта")
        transition("Задняя правая дверь", previous?.rearRightDoorOpen, current.rearRightDoorOpen, "Задняя правая дверь открыта", "Задняя правая дверь закрыта")
        transition("Капот", previous?.hoodOpen, current.hoodOpen, "Капот открыт", "Капот закрыт")
        transition("Багажник", previous?.trunkOpen, current.trunkOpen, "Багажник открыт", "Багажник закрыт")
        transition("Режим антиограбления", previous?.hijackMode, current.hijackMode, "Режим включён", "Режим выключен")
        transition(
            "Напряжение аккумулятора",
            previous?.systemExtraState?.lowVoltageWarning,
            current.systemExtraState?.lowVoltageWarning,
            "Блок передал предупреждение о низком напряжении",
            "Предупреждение о низком напряжении снято"
        )

        val oldFlags = previous?.alarmFlags
        val newFlags = current.alarmFlags
        if (newFlags != null) {
            val flagsEventTime = newFlags.updatedAtEpochSeconds ?: eventTime
            fun sensor(title: String, before: Boolean?, after: Boolean?) {
                // On the first read, an inactive flag is not an event and must not
                // be presented as a sensor reset. Record only active first reads
                // or an actual transition from a previously observed value.
                if (after == null || before == after || (before == null && !after)) return
                val detail = when {
                    after && before == null -> "Флаг уже активен при первом полученном состоянии alarm_state; точное время срабатывания неизвестно."
                    after -> "Флаг появился в последнем полученном состоянии alarm_state."
                    else -> "Флаг сброшен в последнем полученном состоянии alarm_state."
                }
                result += VehicleHistoryEvent(
                    id = UUID.randomUUID().toString(),
                    occurredAtEpochSeconds = flagsEventTime,
                    source = sourceLabel,
                    title = title,
                    detail = detail
                )
            }
            sensor("Дополнительный датчик · высокий уровень", oldFlags?.additionalHigh, newFlags.additionalHigh)
            sensor("Дополнительный датчик · низкий уровень", oldFlags?.additionalLow, newFlags.additionalLow)
            sensor("Датчик удара · высокий уровень", oldFlags?.shockHigh, newFlags.shockHigh)
            sensor("Датчик удара · низкий уровень", oldFlags?.shockLow, newFlags.shockLow)
            sensor("Датчик наклона", oldFlags?.tilt, newFlags.tilt)
            sensor("Флаг датчика двери", oldFlags?.door, newFlags.door)
            sensor("Флаг датчика капота", oldFlags?.hood, newFlags.hood)
            sensor("Флаг датчика багажника", oldFlags?.trunk, newFlags.trunk)
            sensor("Флаг антиограбления", oldFlags?.hijack, newFlags.hijack)
            sensor("Флаг движения", oldFlags?.moving, newFlags.moving)
            sensor("Флаг зажигания", oldFlags?.ignition, newFlags.ignition)
            sensor("Флаг ручного тормоза", oldFlags?.hbrakeFlag, newFlags.hbrakeFlag)
            sensor("Флаг стояночного тормоза", oldFlags?.pbrakeFlag, newFlags.pbrakeFlag)
        }
        return result
    }
}


/**
 * Records only observed TENET IOV state transitions. The first active alarm is
 * marked as already active at first read; the SDK snapshot does not contain its
 * true activation time.
 */
object TenetIovHistoryDiff {
    fun between(
        previous: TenetIovVehicleState?,
        current: TenetIovVehicleState,
        sourceLabel: String = "CarSmartLock · TENET"
    ): List<VehicleHistoryEvent> {
        val result = mutableListOf<VehicleHistoryEvent>()
        val at = current.observedAt.epochSecond

        fun event(title: String, detail: String) {
            result += VehicleHistoryEvent(
                id = UUID.randomUUID().toString(),
                occurredAtEpochSeconds = at,
                source = sourceLabel,
                title = title,
                detail = detail
            )
        }
        fun transition(title: String, before: Boolean?, after: Boolean?, onText: String, offText: String) {
            if (before == null || after == null || before == after) return
            event(title, if (after) onText else offText)
        }

        if (current.alarm == true && previous?.alarm != true) {
            event(
                "Тревога TENET",
                if (previous?.alarm == null) {
                    "Флаг тревоги уже активен при первом чтении TENET IOV; точное время срабатывания неизвестно."
                } else {
                    "TENET IOV подтвердил активную тревогу."
                }
            )
        } else if (previous?.alarm == true && current.alarm == false) {
            event("Тревога TENET", "Флаг тревоги TENET сброшен.")
        }
        transition("Двигатель TENET", previous?.engineState, current.engineState, "Двигатель работает", "Двигатель остановлен")
        transition("Центральный замок TENET", previous?.doorsUnlocked, current.doorsUnlocked, "Двери разблокированы", "Двери заблокированы")
        transition("Охрана TENET", previous?.antiTheftMode, current.antiTheftMode, "Охрана включена", "Охрана выключена")
        transition("Передняя левая дверь TENET", previous?.frontLeftDoorOpen, current.frontLeftDoorOpen, "Передняя левая дверь открыта", "Передняя левая дверь закрыта")
        transition("Передняя правая дверь TENET", previous?.frontRightDoorOpen, current.frontRightDoorOpen, "Передняя правая дверь открыта", "Передняя правая дверь закрыта")
        transition("Задняя левая дверь TENET", previous?.rearLeftDoorOpen, current.rearLeftDoorOpen, "Задняя левая дверь открыта", "Задняя левая дверь закрыта")
        transition("Задняя правая дверь TENET", previous?.rearRightDoorOpen, current.rearRightDoorOpen, "Задняя правая дверь открыта", "Задняя правая дверь закрыта")
        transition("Капот TENET", previous?.hoodOpen, current.hoodOpen, "Капот открыт", "Капот закрыт")
        transition("Багажник TENET", previous?.trunkDoorOpen, current.trunkDoorOpen, "Багажник открыт", "Багажник закрыт")
        fun tireAlarm(title: String, before: Boolean?, after: Boolean?) {
            if (after == true && before != true) {
                event(
                    title,
                    if (before == null) "Предупреждение TPMS уже активно при первом чтении TENET IOV; точное время появления неизвестно."
                    else "TENET IOV подтвердил новое предупреждение TPMS."
                )
            } else if (before == true && after == false) {
                event(title, "Предупреждение TPMS снято по данным TENET IOV.")
            }
        }
        tireAlarm("Сигнал TPMS TENET · переднее левое колесо", previous?.leftFrontTireAlarm, current.leftFrontTireAlarm)
        tireAlarm("Сигнал TPMS TENET · переднее правое колесо", previous?.rightFrontTireAlarm, current.rightFrontTireAlarm)
        tireAlarm("Сигнал TPMS TENET · заднее левое колесо", previous?.leftRearTireAlarm, current.leftRearTireAlarm)
        tireAlarm("Сигнал TPMS TENET · заднее правое колесо", previous?.rightRearTireAlarm, current.rightRearTireAlarm)
        return result
    }
}
