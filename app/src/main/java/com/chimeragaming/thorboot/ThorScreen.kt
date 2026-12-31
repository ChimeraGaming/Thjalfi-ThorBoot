package com.chimeragaming.thorboot

/** Sizes are how Android sees the screens, turned the way the Thor is held. */
enum class ThorScreen(val title: Int, val width: Int, val height: Int) {
    TOP(R.string.top_screen, 1920, 1080),
    BOTTOM(R.string.bottom_screen, 1240, 1080),
    ;

    val ratio get() = width.toFloat() / height
}
