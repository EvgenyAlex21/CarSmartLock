package com.novadrive.data.source.starline

/** Wire shape for a confirmed StarLine security action. */
data class StarLineWireCommand(
    val type: String,
    val valueField: String,
    val value: Int
)

/**
 * Resolves ARM/DISARM from the selected device's controls allow-list.
 *
 * The current public StarLine client implementation uses the generic `arm`
 * wire command for arming (type=arm, arm=1), while disarming is sent as the
 * explicit `arm_stop` command (type=arm_stop, arm_stop=1). The aliases
 * `arm_start` / `arm_stop` in the controls catalogue authorize the UI action;
 * they are not always the wire type. Generic arm=0 remains a conservative
 * fallback only when the device advertises `arm` but not `arm_stop`.
 *
 * API feature IDs from data.functions must never be passed as advertisedKeys.
 * This protocol is covered by local tests but still requires a live A97 test.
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
}
