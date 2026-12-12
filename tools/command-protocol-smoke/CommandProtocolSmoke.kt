import com.carsmartlock.data.source.starline.StarLineCommandProtocol
import com.carsmartlock.data.source.starline.StarLineCommand
import com.carsmartlock.data.source.starline.StarLineWireCommand
import com.carsmartlock.data.source.starline.StarLineTimedEngineCommand

fun main() {
    // StarLine 2 advertises the action alias arm_start, but the current
    // independent Open API client sends the wire command as type=arm, arm=1.
    val arm = checkNotNull(StarLineCommandProtocol.resolveArmCommand(true, setOf("arm", "arm_start", "arm_stop")))
    check(arm.type == "arm")
    check(arm.valueField == "arm")
    check(arm.value == 1)

    // DISARM uses the explicit arm_stop wire command.
    val disarm = checkNotNull(StarLineCommandProtocol.resolveArmCommand(false, setOf("arm", "arm_start", "arm_stop")))
    check(disarm.type == "arm_stop")
    check(disarm.valueField == "arm_stop")
    check(disarm.value == 1)

    // Generic-only devices can still use the generic 1/0 state command.
    val genericArm = StarLineCommandProtocol.resolveArmCommand(true, setOf("arm"))
    check(genericArm?.type == "arm" && genericArm.valueField == "arm" && genericArm.value == 1)
    val genericDisarm = StarLineCommandProtocol.resolveArmCommand(false, setOf("arm"))
    check(genericDisarm?.type == "arm" && genericDisarm.valueField == "arm" && genericDisarm.value == 0)

    // A device that only declares an arm_stop action cannot be armed.
    check(StarLineCommandProtocol.resolveArmCommand(true, setOf("arm_stop")) == null)
    check(StarLineCommandProtocol.resolveArmCommand(false, emptySet()) == null)
    check(StarLineCommandProtocol.resolveArmCommand(false, setOf("arm_start")) == null)

    // `ign` can advertise an engine capability, but still maps to dedicated wire commands.
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign")) == StarLineWireCommand("ign_start", "ign_start", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign")) == StarLineWireCommand("ign_stop", "ign_stop", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign_start")) == StarLineWireCommand("ign_start", "ign_start", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.STOP_ENGINE, setOf("ign_stop")) == StarLineWireCommand("ign_stop", "ign_stop", 1))
    check(StarLineCommandProtocol.resolveEngineCommand(StarLineCommand.START_ENGINE, setOf("ign_start_nn")) == null)
    check(StarLineCommandProtocol.resolveTimedEngineStart(5, setOf("ign_start_nn")) == StarLineTimedEngineCommand("ign_start_nn", 5))
    check(StarLineCommandProtocol.resolveTimedEngineStart(60, setOf("ign_start_nn")) == StarLineTimedEngineCommand("ign_start_nn", 60))
    check(StarLineCommandProtocol.resolveTimedEngineStart(4, setOf("ign_start_nn")) == null)
    check(StarLineCommandProtocol.resolveTimedEngineStart(61, setOf("ign_start_nn")) == null)
    check(StarLineCommandProtocol.resolveTimedEngineStart(20, setOf("ign")) == null)

    // API feature IDs are not command aliases and must not unlock writes.
    val apiFunctionsOnly = setOf("adv_controls", "adv_guard", "adv_state", "events", "info", "obd_params", "position", "state", "tracking")
    check(StarLineCommandProtocol.resolveArmCommand(true, apiFunctionsOnly) == null)
    check(StarLineCommandProtocol.resolveArmCommand(false, apiFunctionsOnly) == null)

    println("STARLINE_TIMED_ENGINE_AND_ARM_DISARM_PROTOCOL_SMOKE_OK")
}
