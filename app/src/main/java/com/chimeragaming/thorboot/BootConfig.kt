package com.chimeragaming.thorboot

/** What the next start will use. */
data class BootConfig(val skipAnimation: Boolean, val displayFix: Boolean, val otherModule: Boolean) {
    val isStock get() = !skipAnimation && !displayFix && !otherModule

    fun key() = listOf(skipAnimation, displayFix, otherModule).joinToString("") { if (it) "1" else "0" }

    companion object {
        fun fromKey(key: String): BootConfig? =
            if (key.length == 3 && key.all { it == '0' || it == '1' }) {
                BootConfig(key[0] == '1', key[1] == '1', key[2] == '1')
            } else {
                null
            }
    }
}

data class DeviceState(
    val bootId: String,
    val model: String,
    val firmware: String,
    val sdk: Int,
    val config: BootConfig,
    val guardTripped: Boolean,
    val bootMillis: Long?,
) {
    val supported get() = model == "AYN Thor" && sdk == 33

    companion object {
        fun parse(output: String): DeviceState? {
            val values = output.lines().mapNotNull { line ->
                val at = line.indexOf('=')
                if (at > 0) line.substring(0, at) to line.substring(at + 1).trim() else null
            }.toMap()
            val bootId = values["boot_id"]?.takeIf { it.isNotEmpty() } ?: return null
            return DeviceState(
                bootId = bootId,
                model = values["model"].orEmpty(),
                firmware = values["firmware"].orEmpty(),
                sdk = values["sdk"]?.toIntOrNull() ?: 0,
                config = BootConfig(
                    skipAnimation = values["animation"] == Scripts.ANIMATION,
                    displayFix = values["fix"] == "1",
                    otherModule = values["other"] == "1",
                ),
                guardTripped = values["guard"] == "1",
                bootMillis = values["boot_ms"]?.toLongOrNull(),
            )
        }
    }
}
