package dev.aldoborrero.peke.data.model

import androidx.annotation.IntRange

/** Legacy filter values embedded in [PlaybackEffect] for Room schema compatibility. */
data class VideoFilter(
    val rotation: Int = 0,
    @param:IntRange(0, 200) val brightness: Int = COLOR_DEFAULT,
    @param:IntRange(0, 200) val contrast: Int = COLOR_DEFAULT,
    @param:IntRange(0, 200) val saturation: Int = COLOR_DEFAULT,
    @param:IntRange(0, 360) val hue: Int = HUE_DEFAULT,
    @param:IntRange(0, 200) val red: Int = COLOR_DEFAULT,
    @param:IntRange(0, 200) val green: Int = COLOR_DEFAULT,
    @param:IntRange(0, 200) val blue: Int = COLOR_DEFAULT,
    @param:IntRange(0, 250) val blur: Int = 0,
) {
    companion object {
        const val COLOR_DEFAULT = 100
        const val HUE_DEFAULT = 0
    }
}
