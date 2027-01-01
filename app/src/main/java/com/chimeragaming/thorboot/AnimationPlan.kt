package com.chimeragaming.thorboot

enum class Ending { FINISH, INTERRUPT, HOLD }

data class Part(val type: Char, val count: Int, val pause: Int, val folder: String)

data class Description(val width: Int, val height: Int, val fps: Int, val parts: List<Part>) {
    fun encode() = buildString {
        append("$width $height $fps\n")
        parts.forEach { append("${it.type} ${it.count} ${it.pause} ${it.folder}\n") }
    }

    /** How many frames always play, whether or not Android is ready. */
    fun fixedFrames(frames: List<Int>) = parts.withIndex().filter { (i, part) -> i == 0 || part.type == 'c' }
        .sumOf { (i, part) -> maxOf(part.count, 1).toLong() * (frames[i] + part.pause.toLong()) }

    /** What would go wrong at startup with an animation made elsewhere, or null. */
    fun problemOn(screen: ThorScreen, frames: List<Int>): String? {
        if (width != screen.width || height != screen.height) return "it is $width x $height, which does not fit this screen"
        if (screen == ThorScreen.BOTTOM) return null
        // The Thor's player keeps repeated frames in memory, and must finish these parts before Android can start.
        parts.forEachIndexed { i, part -> if (part.count != 1 && frames[i] > LOOP_FRAMES) return "it repeats more than $LOOP_FRAMES frames" }
        if (fixedFrames(frames) > fps * MAX_FIXED_SECONDS) return "it would hold up the start for more than $MAX_FIXED_SECONDS seconds"
        return null
    }

    companion object {
        // This many frames take about 1 GB at full size.
        const val LOOP_FRAMES = 120
        private const val MAX_FIXED_SECONDS = 60

        fun parse(text: String): Description? {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val head = lines.firstOrNull()?.split(Regex("\\s+"))?.map { it.toIntOrNull() ?: return null } ?: return null
            if (head.size < 3) return null
            val parts = lines.drop(1).map { line ->
                val f = line.split(Regex("\\s+"))
                if (f.size < 4 || f[0].length != 1) return null
                Part(f[0][0], f[1].toIntOrNull() ?: return null, f[2].toIntOrNull() ?: return null, f[3])
            }
            return Description(head[0], head[1], head[2], parts)
        }
    }
}

/**
 * Lays out a still image as boot animation parts.
 *
 * The Thor's player only notices that Android is ready during the second part, and only once that
 * part has run for a second. The first part always plays in full. An endless part anywhere else
 * holds up the start for 30 seconds, until Android gives up waiting.
 */
data class ImagePlan(val fadeInFrames: Int, val fadeOutFrames: Int, val description: Description) {
    companion object {
        const val FPS = 30
        private const val FADE = FPS / 2

        fun create(seconds: Double, ending: Ending, fadeIn: Boolean, fadeOut: Boolean, width: Int, height: Int): ImagePlan {
            val total = (seconds * FPS).toInt()
            val fade = minOf(FADE, total / 3)
            val opening = if (fadeIn) fade else 0
            val closing = if (fadeOut) fade else 0
            val still = total - opening - closing - 1
            val parts = buildList {
                when (ending) {
                    Ending.FINISH -> add(Part('c', 1, still, "part0"))
                    Ending.INTERRUPT -> {
                        add(Part('c', 1, 0, "part0"))
                        add(Part('p', still, 0, "part1"))
                    }
                    Ending.HOLD -> {
                        add(Part('c', 1, 0, "part0"))
                        add(Part('p', 0, 0, "part1"))
                    }
                }
                if (closing > 0) add(Part('c', 1, 0, "part$size"))
            }
            return ImagePlan(opening, closing, Description(width, height, FPS, parts))
        }
    }
}
