package com.chimeragaming.thorboot

data class BootRecord(val bootId: String, val config: BootConfig, val millis: Long) {
    fun encode() = "$bootId ${config.key()} $millis"

    companion object {
        fun decode(line: String): BootRecord? {
            val parts = line.trim().split(' ')
            if (parts.size != 3) return null
            return BootRecord(
                parts[0],
                BootConfig.fromKey(parts[1]) ?: return null,
                parts[2].toLongOrNull() ?: return null,
            )
        }
    }
}

data class BootStats(val runs: Int, val average: Double, val best: Long, val worst: Long) {
    companion object {
        fun of(records: List<BootRecord>, config: BootConfig): BootStats? {
            val times = records.filter { it.config == config }.map { it.millis }
            if (times.isEmpty()) return null
            return BootStats(times.size, times.average(), times.min(), times.max())
        }
    }
}
