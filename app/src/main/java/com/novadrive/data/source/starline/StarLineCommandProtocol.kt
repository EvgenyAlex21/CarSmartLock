package com.novadrive.data.source.starline

/** Wire shape accepted by the StarLine set_param endpoint. */
data class StarLineWireCommand(
    val type: String,
    val valueField: String,
    val value: Int
)

/**
 * Resolves commands only when the selected A97 advertises the matching alias.
 * API capability IDs in data.functions are deliberately never accepted here.
 */
object StarLineCommandProtocol {
    fun resolveArmCommand(targetArmed: Boolean, advertisedKeys: Set<String>): StarLineWireCommand? {
        return if (targetArmed) {
            when {
                "arm_start" in advertisedKeys || "arm" in advertisedKeys ->
                    StarLineWireCommand(type = "arm", valueField = "arm", value = 1)
                else -> null
            }
        } else {
            when {
                "arm_stop" in advertisedKeys ->
                    StarLineWireCommand(type = "arm_stop", valueField = "arm_stop", value = 1)
                "arm" in advertisedKeys ->
                    StarLineWireCommand(type = "arm", valueField = "arm", value = 0)
                else -> null
            }
        }
    }

    /**
     * Resolve the engine action against the aliases advertised by this device.
     * StarLine 2's own CommandsViewModel uses `ign` as the engine on/off toggle
     * (its toggle state is derived from DeviceState.engine). Dedicated aliases
     * are preferred when the selected A97 exposes them. The separate
     * `ign_start_nn` action is intentionally excluded because the official app
     * requires a user-selected `minutes` parameter before posting it.
     */
    fun resolveEngineCommand(command: StarLineCommand, advertisedKeys: Set<String>): StarLineWireCommand? =
        when (command) {
            StarLineCommand.START_ENGINE -> when {
                "ign_start" in advertisedKeys -> StarLineWireCommand("ign_start", "ign_start", 1)
                "ign" in advertisedKeys -> StarLineWireCommand("ign", "ign", 1)
                else -> null
            }
            StarLineCommand.STOP_ENGINE -> when {
                "ign_stop" in advertisedKeys -> StarLineWireCommand("ign_stop", "ign_stop", 1)
                "ign" in advertisedKeys -> StarLineWireCommand("ign", "ign", 0)
                else -> null
            }
            else -> null
        }

    fun supportsEngineStart(advertisedKeys: Set<String>): Boolean =
        "ign_start" in advertisedKeys || "ign" in advertisedKeys

    fun supportsEngineStop(advertisedKeys: Set<String>): Boolean =
        "ign_stop" in advertisedKeys || "ign" in advertisedKeys

    /**
     * Maps A97 controls shown in the device-scoped controls catalogue to the
     * documented set_param wire shape: {"type": alias, alias: value}.
     * Every action is gated by the selected device's advertised alias.
     */
    fun resolveActionCommand(command: StarLineCommand, advertisedKeys: Set<String>): StarLineWireCommand? {
        val definition = when (command) {
            StarLineCommand.ARM_QUIET -> when {
                "arm_start_quiet" in advertisedKeys -> Triple("arm_start_quiet", 1, "arm_start_quiet")
                "arm_quiet" in advertisedKeys -> Triple("arm_quiet", 1, "arm_quiet")
                else -> null
            }
            StarLineCommand.DISARM_QUIET -> when {
                "arm_stop_quiet" in advertisedKeys -> Triple("arm_stop_quiet", 1, "arm_stop_quiet")
                "arm_quiet" in advertisedKeys -> Triple("arm_quiet", 0, "arm_quiet")
                else -> null
            }
            StarLineCommand.HORN_AND_LIGHTS -> Triple("poke", 1, "poke")
            StarLineCommand.UPDATE_POSITION -> Triple("update_position", 1, "update_position")
            StarLineCommand.SERVICE_MODE_ENABLE -> Triple("valet", 1, "valet")
            StarLineCommand.SERVICE_MODE_DISABLE -> Triple("valet", 0, "valet")
            StarLineCommand.HANDS_FREE_ENABLE -> Triple("hfree", 1, "hfree")
            StarLineCommand.HANDS_FREE_DISABLE -> Triple("hfree", 0, "hfree")
            StarLineCommand.DISARM_TRUNK -> Triple("disarm_trunk", 1, "disarm_trunk")
            StarLineCommand.PANIC -> Triple("panic", 1, "panic")
            StarLineCommand.GET_SIM_BALANCE -> Triple("getbalance", 1, "getbalance")
            else -> null
        } ?: return null

        val (alias, value, valueField) = definition
        return if (alias in advertisedKeys) {
            StarLineWireCommand(type = alias, valueField = valueField, value = value)
        } else null
    }

    fun requiredAlias(command: StarLineCommand): String? = when (command) {
        StarLineCommand.START_ENGINE -> "ign_start или штатный переключатель ign"
        StarLineCommand.STOP_ENGINE -> "ign_stop или штатный переключатель ign"
        StarLineCommand.ARM_QUIET -> "arm_start_quiet или arm_quiet"
        StarLineCommand.DISARM_QUIET -> "arm_stop_quiet или arm_quiet"
        StarLineCommand.HORN_AND_LIGHTS -> "poke"
        StarLineCommand.UPDATE_POSITION -> "update_position"
        StarLineCommand.SERVICE_MODE_ENABLE, StarLineCommand.SERVICE_MODE_DISABLE -> "valet"
        StarLineCommand.HANDS_FREE_ENABLE, StarLineCommand.HANDS_FREE_DISABLE -> "hfree"
        StarLineCommand.DISARM_TRUNK -> "disarm_trunk"
        StarLineCommand.PANIC -> "panic"
        StarLineCommand.GET_SIM_BALANCE -> "getbalance"
        else -> null
    }
}
