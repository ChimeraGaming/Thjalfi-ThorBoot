package com.chimeragaming.thorboot

/**
 * What the next start will use. The animation is a file name from [Scripts.DIR], or null for stock.
 * The bottom one is a file name from [BottomScripts.DIR], or null when both screens show the same.
 */
data class BootConfig(val animation: String?, val displayFix: Boolean, val otherAnimation: Boolean, val bottom: String? = null) {
    val isStock get() = animation == null && !displayFix && !otherAnimation && bottom == null
    val skipAnimation get() = animation == Scripts.BLANK
    val showsOwn get() = bottom != null || (animation != null && !skipAnimation)

    fun key() = "${animation ?: "stock"}:${if (displayFix) 1 else 0}:${if (otherAnimation) 1 else 0}${bottom?.let { ":$it" }.orEmpty()}"

    companion object {
        val STOCK = BootConfig(null, displayFix = false, otherAnimation = false)

        fun fromKey(key: String): BootConfig? {
            val parts = key.split(':')
            if (parts.size !in 3..4) return null
            return BootConfig(parts[0].takeIf { it != "stock" }, parts[1] == "1", parts[2] == "1", parts.getOrNull(3))
        }
    }
}

enum class Logo { STOCK, HIDDEN, UNKNOWN }

data class DeviceState(
    val bootId: String,
    val model: String,
    val firmware: String,
    val sdk: Int,
    val config: BootConfig,
    val guardTripped: Boolean,
    val bootMillis: Long?,
    val logo: Logo,
) {
    val supported get() = model == "AYN Thor" && sdk == 33

    companion object {
        fun parse(output: String): DeviceState? {
            val values = output.lines().mapNotNull { line ->
                val at = line.indexOf('=')
                if (at > 0) line.substring(0, at) to line.substring(at + 1).trim() else null
            }.toMap()
            val bootId = values["boot_id"]?.takeIf { it.isNotEmpty() } ?: return null
            val path = values["animation"].orEmpty()
            val ours = path.startsWith(Scripts.DIR + "/")
            return DeviceState(
                bootId = bootId,
                model = values["model"].orEmpty(),
                firmware = values["firmware"].orEmpty(),
                sdk = values["sdk"]?.toIntOrNull() ?: 0,
                config = BootConfig(
                    animation = if (ours) path.substringAfterLast('/') else null,
                    displayFix = values["fix"] == "1",
                    otherAnimation = values["other"] == "1" || (path.isNotEmpty() && !ours),
                    bottom = values["bottom"],
                ),
                guardTripped = values["guard"] == "1",
                bootMillis = values["boot_ms"]?.toLongOrNull(),
                logo = when (values["logo"]) {
                    "stock" -> Logo.STOCK
                    "hidden" -> Logo.HIDDEN
                    else -> Logo.UNKNOWN
                },
            )
        }
    }
}
