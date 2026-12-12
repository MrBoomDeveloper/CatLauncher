package com.mrboomdev.catlauncher.data

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.mrboomdev.catlauncher.CatApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LauncherAppearance(
    /** Multiplier applied to app label text. */
    val fontScale: Float = 1f,
    /** Size of an app icon in dp. */
    val iconSizeDp: Float = 56f,
    /** 0 = circle, 100 = square without rounded corners. */
    val iconShapePercent: Int = 0
)

class LauncherPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _appearance = MutableStateFlow(read())
    val appearance = _appearance.asStateFlow()

    fun setFontScale(value: Float) = update(
        _appearance.value.copy(
            fontScale = value.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        )
    )

    fun setIconSize(value: Float) = update(
        _appearance.value.copy(
            iconSizeDp = value.coerceIn(MIN_ICON_SIZE, MAX_ICON_SIZE)
        )
    )

    fun setIconShapePercent(value: Int) = update(
        _appearance.value.copy(
            iconShapePercent = value.coerceIn(MIN_SHAPE_PERCENT, MAX_SHAPE_PERCENT)
        )
    )

    private fun update(value: LauncherAppearance) {
        if(value == _appearance.value) {
            return
        }

        _appearance.value = value

        prefs.edit()
            .putFloat(KEY_FONT_SCALE, value.fontScale)
            .putFloat(KEY_ICON_SIZE, value.iconSizeDp)
            .putInt(KEY_ICON_SHAPE_PERCENT, value.iconShapePercent)
            .remove(LEGACY_KEY_ICON_SHAPE)
            .apply()
    }

    private fun read(): LauncherAppearance {
        return LauncherAppearance(
            fontScale = prefs.getFloat(KEY_FONT_SCALE, 1f)
                .coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),

            iconSizeDp = prefs.getFloat(KEY_ICON_SIZE, 56f)
                .coerceIn(MIN_ICON_SIZE, MAX_ICON_SIZE),

            iconShapePercent = readShapePercent()
        )
    }

    private fun readShapePercent(): Int {
        if(prefs.contains(KEY_ICON_SHAPE_PERCENT)) {
            return prefs.getInt(KEY_ICON_SHAPE_PERCENT, MIN_SHAPE_PERCENT)
                .coerceIn(MIN_SHAPE_PERCENT, MAX_SHAPE_PERCENT)
        }

        // Migrate the old Circle/Rounded/Square preference
        return when(prefs.getString(LEGACY_KEY_ICON_SHAPE, null)) {
            // Old "Rounded" was a 30% corner radius of the side, which is 40%
            // on this circle-to-square scale
            "Rounded" -> 40
            "Square" -> MAX_SHAPE_PERCENT
            else -> MIN_SHAPE_PERCENT
        }
    }

    companion object {
        const val MIN_FONT_SCALE = 0.8f
        const val MAX_FONT_SCALE = 1.5f
        const val MIN_ICON_SIZE = 40f
        const val MAX_ICON_SIZE = 96f
        const val MIN_SHAPE_PERCENT = 0
        const val MAX_SHAPE_PERCENT = 100

        private const val PREFS_NAME = "launcher_appearance"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_ICON_SIZE = "icon_size"
        private const val KEY_ICON_SHAPE_PERCENT = "icon_shape_percent"
        private const val LEGACY_KEY_ICON_SHAPE = "icon_shape"
    }
}

@Composable
fun currentLauncherPreferences(): LauncherPreferences {
    val context = LocalContext.current.applicationContext

    return remember(context) {
        (context as? CatApplication)?.preferences ?: LauncherPreferences(context)
    }
}
