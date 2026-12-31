package com.chimeragaming.thorboot

import kotlin.math.roundToInt

enum class VideoEnding { INTERRUPT, LOOP, HOLD_LAST, FINISH }

/** Lays out a video as boot animation parts. See [ImagePlan] for why the second part matters. */
data class VideoPlan(val frames: Int, val fps: Int, val ending: VideoEnding) {
    val seconds get() = frames.toDouble() / fps

    // The player keeps every frame of a repeating part in graphics memory, uncompressed.
    fun loopBytes(width: Int, height: Int) = if (ending == VideoEnding.LOOP) frames.toLong() * width * height * 4 else 0

    fun folder(frame: Int) = when (ending) {
        VideoEnding.INTERRUPT, VideoEnding.LOOP -> if (frame == 0) "part0" else "part1"
        VideoEnding.HOLD_LAST, VideoEnding.FINISH -> "part0"
    }

    fun description(width: Int, height: Int) = Description(
        width,
        height,
        fps,
        when (ending) {
            VideoEnding.INTERRUPT -> listOf(Part('c', 1, 0, "part0"), Part('p', 1, 0, "part1"))
            VideoEnding.LOOP -> listOf(Part('c', 1, 0, "part0"), Part('p', 0, 0, "part1"))
            VideoEnding.HOLD_LAST -> listOf(Part('c', 1, 0, "part0"), Part('p', 0, 0, "part1"))
            VideoEnding.FINISH -> listOf(Part('c', 1, 0, "part0"))
        },
    )

    /** 1 is full brightness. Half a second at each end, or less for a short clip. */
    fun brightness(frame: Int, fadeIn: Boolean, fadeOut: Boolean): Float {
        if (ending == VideoEnding.LOOP) return 1f
        val length = minOf(fps / 2, frames / 3)
        if (fadeIn && frame < length) return frame.toFloat() / length
        val left = frames - 1 - frame
        if (fadeOut && ending != VideoEnding.HOLD_LAST && left < length) return left.toFloat() / length
        return 1f
    }

    companion object {
        const val MAX_FPS = 60

        fun create(sourceSeconds: Double, speed: Double, fps: Int, ending: VideoEnding) =
            VideoPlan(maxOf(2, (sourceSeconds / speed * fps).roundToInt()), fps, ending)
    }
}
