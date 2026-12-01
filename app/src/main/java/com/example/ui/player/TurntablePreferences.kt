package com.example.ui.player

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlayerStylePreference(
    val label: String,
    val description: String
) {
    TURNTABLE("Tocadiscos", "Vinilo giratorio con etiqueta animada y fondo desenfocado"),
    FULLSCREEN("Pantalla completa", "Portada animada a pantalla completa con degradado dinámico")
}

@Immutable
data class TurntableSettingsState(
    val playerStyle: PlayerStylePreference = PlayerStylePreference.TURNTABLE,
    val animatedBackdropEnabled: Boolean = true,
    val spinVinylOnPlay: Boolean = true,
    val showTonearm: Boolean = true,
    val wavyProgressBarEnabled: Boolean = false,
    val backdropBlurPercent: Int = 20,
    val liquidGlassInPlayerEnabled: Boolean = true
)

internal fun turntableBackdropBlurDp(blurPercent: Int): Float =
    (blurPercent.coerceIn(0, 100) * 0.4f)

internal fun turntableBackdropMaxVideoSize(blurPercent: Int): Pair<Int, Int> =
    if (blurPercent.coerceIn(0, 100) <= 30) 720 to 1280 else 360 to 640

object TurntablePreferencesStore {
    private const val PREFS_NAME = "sonora_turntable_prefs"
    private const val KEY_PLAYER_STYLE = "player_style"
    private const val KEY_ANIMATED_BACKDROP = "animated_backdrop_enabled"
    private const val KEY_SPIN_VINYL = "spin_vinyl_on_play"
    private const val KEY_SHOW_TONEARM = "show_tonearm"
    private const val KEY_WAVY_PROGRESS = "wavy_progress_bar"
    private const val KEY_BACKDROP_BLUR_PERCENT = "backdrop_blur_percent"
    private const val KEY_LIQUID_GLASS_IN_PLAYER = "liquid_glass_in_player"

    @Volatile
    private var loadedFromPrefs = false
    private val _state = MutableStateFlow(TurntableSettingsState())

    fun observe(context: Context): StateFlow<TurntableSettingsState> {
        ensureLoaded(context.applicationContext)
        return _state.asStateFlow()
    }

    fun current(context: Context): TurntableSettingsState {
        ensureLoaded(context.applicationContext)
        return _state.value
    }

    private fun ensureLoaded(appContext: Context) {
        if (loadedFromPrefs) return
        synchronized(this) {
            if (loadedFromPrefs) return
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val styleName = prefs.getString(KEY_PLAYER_STYLE, PlayerStylePreference.TURNTABLE.name)
            val style = PlayerStylePreference.entries.firstOrNull { it.name == styleName }
                ?: PlayerStylePreference.TURNTABLE
            _state.value = TurntableSettingsState(
                playerStyle = style,
                animatedBackdropEnabled = prefs.getBoolean(KEY_ANIMATED_BACKDROP, true),
                spinVinylOnPlay = prefs.getBoolean(KEY_SPIN_VINYL, true),
                showTonearm = prefs.getBoolean(KEY_SHOW_TONEARM, true),
                wavyProgressBarEnabled = prefs.getBoolean(KEY_WAVY_PROGRESS, false),
                backdropBlurPercent = prefs.getInt(KEY_BACKDROP_BLUR_PERCENT, 20).coerceIn(0, 100),
                liquidGlassInPlayerEnabled = prefs.getBoolean(KEY_LIQUID_GLASS_IN_PLAYER, true)
            )
            loadedFromPrefs = true
        }
    }

    fun setPlayerStyle(context: Context, style: PlayerStylePreference) {
        update(context) { it.copy(playerStyle = style) }
    }

    fun setAnimatedBackdropEnabled(context: Context, enabled: Boolean) {
        update(context) { it.copy(animatedBackdropEnabled = enabled) }
    }

    fun setSpinVinylOnPlay(context: Context, enabled: Boolean) {
        update(context) { it.copy(spinVinylOnPlay = enabled) }
    }

    fun setShowTonearm(context: Context, enabled: Boolean) {
        update(context) { it.copy(showTonearm = enabled) }
    }

    fun setWavyProgressBarEnabled(context: Context, enabled: Boolean) {
        update(context) { it.copy(wavyProgressBarEnabled = enabled) }
    }

    fun setBackdropBlurPercent(context: Context, percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        update(context) { it.copy(backdropBlurPercent = clamped) }
    }

    fun setLiquidGlassInPlayerEnabled(context: Context, enabled: Boolean) {
        update(context) { it.copy(liquidGlassInPlayerEnabled = enabled) }
    }

    private inline fun update(
        context: Context,
        transform: (TurntableSettingsState) -> TurntableSettingsState
    ) {
        val appContext = context.applicationContext
        ensureLoaded(appContext)
        val next = transform(_state.value)
        _state.value = next
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYER_STYLE, next.playerStyle.name)
            .putBoolean(KEY_ANIMATED_BACKDROP, next.animatedBackdropEnabled)
            .putBoolean(KEY_SPIN_VINYL, next.spinVinylOnPlay)
            .putBoolean(KEY_SHOW_TONEARM, next.showTonearm)
            .putBoolean(KEY_WAVY_PROGRESS, next.wavyProgressBarEnabled)
            .putInt(KEY_BACKDROP_BLUR_PERCENT, next.backdropBlurPercent)
            .putBoolean(KEY_LIQUID_GLASS_IN_PLAYER, next.liquidGlassInPlayerEnabled)
            .apply()
    }

    internal fun resetForTest(context: Context? = null) {
        synchronized(this) {
            loadedFromPrefs = false
            _state.value = TurntableSettingsState()
            context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.clear()
                ?.commit()
        }
    }
}
