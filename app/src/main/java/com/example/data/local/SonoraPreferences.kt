package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccentPreset
import com.example.model.AppIconVariant
import com.example.model.AudioOutputRoute
import com.example.model.AudioQuality
import com.example.model.CardSurfaceStyle
import com.example.model.DeviceEqProfile
import com.example.model.EqPreset
import com.example.model.GlassStyle
import com.example.model.PlayerBackdropStyle
import com.example.model.SonoraSettings
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sonora_settings")

data class UpdatePrefs(
    val autoCheckOnLaunch: Boolean = true,
    val wifiOnlyDownload: Boolean = true,
    val lastCheckAtMs: Long = 0L,
    val skippedTag: String = ""
)

class SonoraPreferences(private val context: Context) {

    internal val appContext: Context
        get() = context.applicationContext

    private val themeSyncPrefs by lazy {
        context.applicationContext.getSharedPreferences(THEME_SYNC_PREFS, Context.MODE_PRIVATE)
    }

    private object Keys {
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val WIFI_AUDIO_QUALITY = stringPreferencesKey("wifi_audio_quality")
        val MOBILE_AUDIO_QUALITY = stringPreferencesKey("mobile_audio_quality")
        val AUTOPLAY_RADIO = booleanPreferencesKey("autoplay_radio")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PLAYBACK_PITCH = floatPreferencesKey("playback_pitch")
        val AUDIO_ONLY_PREFERENCE = booleanPreferencesKey("audio_only_preference")
        val DOLBY_ATMOS_ENABLED = booleanPreferencesKey("dolby_atmos_enabled")
        val SPATIAL_AUDIO_ENABLED = booleanPreferencesKey("spatial_audio_enabled")
        val AUTOMIX_ENABLED = booleanPreferencesKey("automix_enabled")
        val AUTOMIX_OVERLAP_SECONDS = intPreferencesKey("automix_overlap_seconds")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val SMOOTH_SKIP_FADE = booleanPreferencesKey("smooth_skip_fade")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_ACCENT_HEX = longPreferencesKey("custom_accent_hex")
        val CUSTOM_ACCENT_BRIGHTNESS = floatPreferencesKey("custom_accent_brightness")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val ARTWORK_ACCENT_ENABLED = booleanPreferencesKey("artwork_accent_enabled")
        val CARD_SURFACE_STYLE = stringPreferencesKey("card_surface_style")
        val APP_ICON_VARIANT = stringPreferencesKey("app_icon_variant")
        val PERFORMANCE_MODE = booleanPreferencesKey("performance_mode")
        val ANIMATED_ARTWORK = booleanPreferencesKey("animated_artwork")
        val ANIMATED_ARTWORK_MOBILE_DATA = booleanPreferencesKey("animated_artwork_mobile_data")
        val AUTO_HIDE_PLAYER_CONTROLS = booleanPreferencesKey("auto_hide_player_controls")
        val SPOTIFY_CANVAS_ENABLED = booleanPreferencesKey("spotify_canvas_enabled")
        val PLAYER_BACKDROP_STYLE = stringPreferencesKey("player_backdrop_style")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
        val DEVICE_EQ_PROFILES_JSON = stringPreferencesKey("device_eq_profiles_json")
        val NORMALIZE_VOLUME = booleanPreferencesKey("normalize_volume")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val LYRICS_OFFSET_MS = longPreferencesKey("lyrics_offset_ms")
        val TRACK_LYRICS_OFFSETS_JSON = stringPreferencesKey("track_lyrics_offsets_json")
        val GLASS_STYLE = stringPreferencesKey("glass_style")
        val LIQUID_GLASS_ENABLED = booleanPreferencesKey("liquid_glass_enabled")

        val LISTENBRAINZ_ENABLED = booleanPreferencesKey("listenbrainz_enabled")
        val LISTENBRAINZ_TOKEN = stringPreferencesKey("listenbrainz_token")
        val LISTENBRAINZ_USERNAME = stringPreferencesKey("listenbrainz_username")

        val LASTFM_ENABLED = booleanPreferencesKey("lastfm_enabled")
        val LASTFM_API_KEY = stringPreferencesKey("lastfm_api_key")
        val LASTFM_API_SECRET = stringPreferencesKey("lastfm_api_secret")
        val LASTFM_SESSION_KEY = stringPreferencesKey("lastfm_session_key")
        val LASTFM_USERNAME = stringPreferencesKey("lastfm_username")

        val DISCORD_RPC_ENABLED = booleanPreferencesKey("discord_rpc_enabled")
        val DISCORD_TOKEN = stringPreferencesKey("discord_token")
        val DISCORD_USERNAME = stringPreferencesKey("discord_username")

        val LOCAL_FOLDER_URIS = stringSetPreferencesKey("local_folder_uris")

        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val UPDATE_WIFI_ONLY = booleanPreferencesKey("update_wifi_only")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")

        val YT_HISTORY_TRACKING_ENABLED = booleanPreferencesKey("yt_history_tracking_enabled")
        val LAST_YT_HISTORY_SYNC_MS = longPreferencesKey("last_yt_history_sync_ms")
        val LAST_YT_LIKES_SYNC_MS = longPreferencesKey("last_yt_likes_sync_ms")
    }

    val updatePrefsFlow: Flow<UpdatePrefs> = context.dataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            UpdatePrefs(
                autoCheckOnLaunch = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
                wifiOnlyDownload = prefs[Keys.UPDATE_WIFI_ONLY] ?: true,
                lastCheckAtMs = (prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L).coerceAtLeast(0L),
                skippedTag = prefs[Keys.SKIPPED_UPDATE_TAG].orEmpty()
            )
        }

    suspend fun getUpdatePrefs(): UpdatePrefs = updatePrefsFlow.first()

    val settingsFlow: Flow<SonoraSettings> = context.dataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            val customHex = prefs[Keys.CUSTOM_ACCENT_HEX]?.takeIf { it != 0L }
            val legacyQuality = prefs[Keys.AUDIO_QUALITY]
                ?.let { name -> runCatching { AudioQuality.valueOf(name) }.getOrNull() }
                ?: AudioQuality.MAX
            val wifiQuality = prefs[Keys.WIFI_AUDIO_QUALITY]
                ?.let { name -> runCatching { AudioQuality.valueOf(name) }.getOrNull() }
                ?: legacyQuality
            val mobileQuality = prefs[Keys.MOBILE_AUDIO_QUALITY]
                ?.let { name -> runCatching { AudioQuality.valueOf(name) }.getOrNull() }
                ?: if (legacyQuality == AudioQuality.DATA_SAVER) AudioQuality.DATA_SAVER else AudioQuality.HIGH
            SonoraSettings(
                audioQuality = wifiQuality,
                wifiAudioQuality = wifiQuality,
                mobileAudioQuality = mobileQuality,
                autoplayRadio = prefs[Keys.AUTOPLAY_RADIO] ?: true,
                skipSilence = prefs[Keys.SKIP_SILENCE] ?: false,
                playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
                playbackPitch = (prefs[Keys.PLAYBACK_PITCH] ?: 1.0f).coerceIn(0.5f, 2.0f),
                audioOnlyPreference = prefs[Keys.AUDIO_ONLY_PREFERENCE] ?: false,
                dolbyAtmosEnabled = prefs[Keys.DOLBY_ATMOS_ENABLED] ?: false,
                spatialAudioEnabled = prefs[Keys.SPATIAL_AUDIO_ENABLED] ?: false,
                autoMixEnabled = prefs[Keys.AUTOMIX_ENABLED] ?: false,
                autoMixOverlapSeconds = (prefs[Keys.AUTOMIX_OVERLAP_SECONDS] ?: 0).let {
                    if (it <= 0) 0 else it.coerceIn(2, 12)
                },
                crossfadeSeconds = (prefs[Keys.CROSSFADE_SECONDS] ?: 0).let {
                    when {
                        it < 0 -> -1
                        it == 0 -> 0
                        else -> it.coerceIn(1, 12)
                    }
                },
                smoothSkipFadeEnabled = prefs[Keys.SMOOTH_SKIP_FADE] ?: true,
                accentPreset = prefs[Keys.ACCENT_PRESET]
                    ?.let { name -> runCatching { AccentPreset.valueOf(name) }.getOrNull() }
                    ?: AccentPreset.CRIMSON,
                customAccentHex = customHex,
                customAccentBrightness = (prefs[Keys.CUSTOM_ACCENT_BRIGHTNESS] ?: 0.85f).coerceIn(0.35f, 0.98f),
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { name -> runCatching { ThemeMode.valueOf(name) }.getOrNull() }
                    ?: ThemeMode.DARK,
                dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: false,
                artworkAccentEnabled = prefs[Keys.ARTWORK_ACCENT_ENABLED] ?: false,
                cardSurfaceStyle = prefs[Keys.CARD_SURFACE_STYLE]
                    ?.let { name -> runCatching { CardSurfaceStyle.valueOf(name) }.getOrNull() }
                    ?: CardSurfaceStyle.ACCENT_TINT,
                appIconVariant = prefs[Keys.APP_ICON_VARIANT]
                    ?.let { name -> runCatching { AppIconVariant.valueOf(name) }.getOrNull() }
                    ?: AppIconVariant.EMERALD,
                performanceMode = prefs[Keys.PERFORMANCE_MODE] ?: false,
                animatedArtworkEnabled = prefs[Keys.ANIMATED_ARTWORK] ?: true,
                animatedArtworkMobileData = prefs[Keys.ANIMATED_ARTWORK_MOBILE_DATA] ?: false,
                autoHidePlayerControls = prefs[Keys.AUTO_HIDE_PLAYER_CONTROLS] ?: true,
                spotifyCanvasEnabled = prefs[Keys.SPOTIFY_CANVAS_ENABLED] ?: false,
                playerBackdropStyle = prefs[Keys.PLAYER_BACKDROP_STYLE]
                    ?.let { name -> runCatching { PlayerBackdropStyle.valueOf(name) }.getOrNull() }
                    ?: PlayerBackdropStyle.DEFAULT,
                eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
                eqPreset = prefs[Keys.EQ_PRESET]
                    ?.let { name -> runCatching { EqPreset.valueOf(name) }.getOrNull() }
                    ?: EqPreset.FLAT,
                bassBoostStrength = (prefs[Keys.BASS_BOOST] ?: 0).coerceIn(0, 1000),
                deviceEqProfilesJson = prefs[Keys.DEVICE_EQ_PROFILES_JSON].orEmpty(),
                normalizeVolume = prefs[Keys.NORMALIZE_VOLUME] ?: false,
                wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
                lyricsOffsetMs = (prefs[Keys.LYRICS_OFFSET_MS] ?: 0L).coerceIn(-2_000L, 2_000L),
                trackLyricsOffsetsJson = prefs[Keys.TRACK_LYRICS_OFFSETS_JSON].orEmpty(),
                glassStyle = prefs[Keys.GLASS_STYLE]
                    ?.let { name -> runCatching { GlassStyle.valueOf(name) }.getOrNull() }
                    ?: GlassStyle.LIQUID,
                liquidGlassEnabled = prefs[Keys.LIQUID_GLASS_ENABLED] ?: true,
                listenBrainzEnabled = prefs[Keys.LISTENBRAINZ_ENABLED] ?: false,
                listenBrainzToken = prefs[Keys.LISTENBRAINZ_TOKEN].orEmpty(),
                listenBrainzUsername = prefs[Keys.LISTENBRAINZ_USERNAME].orEmpty(),
                lastFmEnabled = prefs[Keys.LASTFM_ENABLED] ?: false,
                lastFmApiKey = prefs[Keys.LASTFM_API_KEY].orEmpty(),
                lastFmApiSecret = prefs[Keys.LASTFM_API_SECRET].orEmpty(),
                lastFmSessionKey = prefs[Keys.LASTFM_SESSION_KEY].orEmpty(),
                lastFmUsername = prefs[Keys.LASTFM_USERNAME].orEmpty(),
                discordRpcEnabled = prefs[Keys.DISCORD_RPC_ENABLED] ?: false,
                discordToken = prefs[Keys.DISCORD_TOKEN].orEmpty(),
                discordUsername = prefs[Keys.DISCORD_USERNAME].orEmpty(),
                localFolderUris = prefs[Keys.LOCAL_FOLDER_URIS].orEmpty(),
                ytHistoryTrackingEnabled = prefs[Keys.YT_HISTORY_TRACKING_ENABLED] ?: true
            ).also { resolved ->
                syncThemeCache(
                    accentPreset = resolved.accentPreset,
                    customAccentHex = resolved.customAccentHex,
                    customAccentBrightness = resolved.customAccentBrightness,
                    themeMode = resolved.themeMode,
                    dynamicColorEnabled = resolved.dynamicColorEnabled,
                    artworkAccentEnabled = resolved.artworkAccentEnabled,
                    cardSurfaceStyle = resolved.cardSurfaceStyle,
                    glassStyle = resolved.glassStyle,
                    performanceMode = resolved.performanceMode
                )
            }
        }

    fun readInitialSettingsSnapshot(): SonoraSettings {
        val presetName = themeSyncPrefs.getString(SYNC_KEY_ACCENT_PRESET, null)
        val preset = presetName
            ?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() }
            ?: AccentPreset.CRIMSON
        val customHex = if (themeSyncPrefs.contains(SYNC_KEY_CUSTOM_ACCENT_HEX)) {
            themeSyncPrefs.getLong(SYNC_KEY_CUSTOM_ACCENT_HEX, 0L).takeIf { it != 0L }
        } else {
            null
        }
        val customBrightness = themeSyncPrefs.getFloat(SYNC_KEY_CUSTOM_ACCENT_BRIGHTNESS, 0.85f)
            .coerceIn(0.35f, 0.98f)
        val themeMode = themeSyncPrefs.getString(SYNC_KEY_THEME_MODE, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.DARK
        val dynamicColor = themeSyncPrefs.getBoolean(SYNC_KEY_DYNAMIC_COLOR, false)
        val artworkAccent = themeSyncPrefs.getBoolean(SYNC_KEY_ARTWORK_ACCENT, false)
        val cardSurface = themeSyncPrefs.getString(SYNC_KEY_CARD_SURFACE_STYLE, null)
            ?.let { runCatching { CardSurfaceStyle.valueOf(it) }.getOrNull() }
            ?: CardSurfaceStyle.ACCENT_TINT
        val glassStyle = themeSyncPrefs.getString(SYNC_KEY_GLASS_STYLE, null)
            ?.let { runCatching { GlassStyle.valueOf(it) }.getOrNull() }
            ?: GlassStyle.LIQUID
        val performanceMode = themeSyncPrefs.getBoolean(SYNC_KEY_PERFORMANCE_MODE, false)
        return SonoraSettings(
            accentPreset = preset,
            customAccentHex = customHex,
            customAccentBrightness = customBrightness,
            themeMode = themeMode,
            dynamicColorEnabled = dynamicColor,
            artworkAccentEnabled = artworkAccent,
            cardSurfaceStyle = cardSurface,
            glassStyle = glassStyle,
            performanceMode = performanceMode
        )
    }

    private fun syncThemeCache(
        accentPreset: AccentPreset? = null,
        customAccentHex: Long? = null,
        clearCustomAccent: Boolean = false,
        customAccentBrightness: Float? = null,
        themeMode: ThemeMode? = null,
        dynamicColorEnabled: Boolean? = null,
        artworkAccentEnabled: Boolean? = null,
        cardSurfaceStyle: CardSurfaceStyle? = null,
        glassStyle: GlassStyle? = null,
        performanceMode: Boolean? = null
    ) {
        val editor = themeSyncPrefs.edit()
        var dirty = false
        if (accentPreset != null) {
            editor.putString(SYNC_KEY_ACCENT_PRESET, accentPreset.name)
            dirty = true
        }
        if (clearCustomAccent) {
            editor.remove(SYNC_KEY_CUSTOM_ACCENT_HEX)
            dirty = true
        } else if (customAccentHex != null && customAccentHex != 0L) {
            editor.putLong(SYNC_KEY_CUSTOM_ACCENT_HEX, customAccentHex)
            dirty = true
        }
        if (customAccentBrightness != null) {
            editor.putFloat(SYNC_KEY_CUSTOM_ACCENT_BRIGHTNESS, customAccentBrightness.coerceIn(0.35f, 0.98f))
            dirty = true
        }
        if (themeMode != null) {
            editor.putString(SYNC_KEY_THEME_MODE, themeMode.name)
            dirty = true
        }
        if (dynamicColorEnabled != null) {
            editor.putBoolean(SYNC_KEY_DYNAMIC_COLOR, dynamicColorEnabled)
            dirty = true
        }
        if (artworkAccentEnabled != null) {
            editor.putBoolean(SYNC_KEY_ARTWORK_ACCENT, artworkAccentEnabled)
            dirty = true
        }
        if (cardSurfaceStyle != null) {
            editor.putString(SYNC_KEY_CARD_SURFACE_STYLE, cardSurfaceStyle.name)
            dirty = true
        }
        if (glassStyle != null) {
            editor.putString(SYNC_KEY_GLASS_STYLE, glassStyle.name)
            dirty = true
        }
        if (performanceMode != null) {
            editor.putBoolean(SYNC_KEY_PERFORMANCE_MODE, performanceMode)
            dirty = true
        }
        if (dirty) editor.apply()
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.dataStore.edit {
            it[Keys.AUDIO_QUALITY] = quality.name
            it[Keys.WIFI_AUDIO_QUALITY] = quality.name
        }
    }

    suspend fun setWifiAudioQuality(quality: AudioQuality) {
        context.dataStore.edit {
            it[Keys.WIFI_AUDIO_QUALITY] = quality.name
            it[Keys.AUDIO_QUALITY] = quality.name
        }
    }

    suspend fun setMobileAudioQuality(quality: AudioQuality) {
        context.dataStore.edit {
            it[Keys.MOBILE_AUDIO_QUALITY] = quality.name
        }
    }

    suspend fun setAutoplayRadio(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTOPLAY_RADIO] = enabled }
    }

    suspend fun setSkipSilence(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SKIP_SILENCE] = enabled }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setPlaybackPitch(pitch: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_PITCH] = pitch.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setAudioOnlyPreference(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUDIO_ONLY_PREFERENCE] = enabled }
    }

    suspend fun setDolbyAtmosEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DOLBY_ATMOS_ENABLED] = enabled }
    }

    suspend fun setSpatialAudioEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPATIAL_AUDIO_ENABLED] = enabled }
    }

    suspend fun setAutoMixEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTOMIX_ENABLED] = enabled }
    }

    suspend fun setAutoMixOverlapSeconds(seconds: Int) {
        val normalized = if (seconds <= 0) 0 else seconds.coerceIn(2, 12)
        context.dataStore.edit { it[Keys.AUTOMIX_OVERLAP_SECONDS] = normalized }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        val normalized = when {
            seconds < 0 -> -1
            seconds == 0 -> 0
            else -> seconds.coerceIn(1, 12)
        }
        context.dataStore.edit { it[Keys.CROSSFADE_SECONDS] = normalized }
    }

    suspend fun setSmoothSkipFadeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SMOOTH_SKIP_FADE] = enabled }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        syncThemeCache(accentPreset = preset, clearCustomAccent = true)
        context.dataStore.edit {
            it[Keys.ACCENT_PRESET] = preset.name
            it.remove(Keys.CUSTOM_ACCENT_HEX)
        }
    }

    suspend fun setCustomAccentHex(colorHex: Long) {
        syncThemeCache(customAccentHex = colorHex)
        context.dataStore.edit {
            it[Keys.CUSTOM_ACCENT_HEX] = colorHex
        }
    }

    suspend fun setCustomAccentBrightness(brightness: Float) {
        val clamped = brightness.coerceIn(0.35f, 0.98f)
        syncThemeCache(customAccentBrightness = clamped)
        context.dataStore.edit {
            it[Keys.CUSTOM_ACCENT_BRIGHTNESS] = clamped
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        syncThemeCache(themeMode = mode)
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        syncThemeCache(dynamicColorEnabled = enabled)
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
    }

    suspend fun setArtworkAccentEnabled(enabled: Boolean) {
        syncThemeCache(artworkAccentEnabled = enabled)
        context.dataStore.edit { it[Keys.ARTWORK_ACCENT_ENABLED] = enabled }
    }

    suspend fun setCardSurfaceStyle(style: CardSurfaceStyle) {
        syncThemeCache(cardSurfaceStyle = style)
        context.dataStore.edit { it[Keys.CARD_SURFACE_STYLE] = style.name }
    }

    suspend fun setAppIconVariant(variant: AppIconVariant) {
        context.dataStore.edit { it[Keys.APP_ICON_VARIANT] = variant.name }
    }

    suspend fun setPerformanceMode(enabled: Boolean) {
        syncThemeCache(performanceMode = enabled)
        context.dataStore.edit { it[Keys.PERFORMANCE_MODE] = enabled }
    }

    suspend fun setAnimatedArtworkEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANIMATED_ARTWORK] = enabled }
    }

    suspend fun setAnimatedArtworkMobileData(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANIMATED_ARTWORK_MOBILE_DATA] = enabled }
    }

    suspend fun setAutoHidePlayerControls(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_HIDE_PLAYER_CONTROLS] = enabled }
    }

    suspend fun setSpotifyCanvasEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPOTIFY_CANVAS_ENABLED] = enabled }
    }

    suspend fun setPlayerBackdropStyle(style: PlayerBackdropStyle) {
        context.dataStore.edit { it[Keys.PLAYER_BACKDROP_STYLE] = style.name }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    suspend fun setEqPreset(preset: EqPreset) {
        context.dataStore.edit { it[Keys.EQ_PRESET] = preset.name }
    }

    suspend fun setBassBoostStrength(strength: Int) {
        context.dataStore.edit { it[Keys.BASS_BOOST] = strength.coerceIn(0, 1000) }
    }

    suspend fun saveDeviceEqProfile(route: AudioOutputRoute, profile: DeviceEqProfile) {
        context.dataStore.edit { prefs ->
            val currentMap = parseDeviceEqProfiles(prefs[Keys.DEVICE_EQ_PROFILES_JSON].orEmpty()).toMutableMap()
            currentMap[route.name] = profile
            prefs[Keys.DEVICE_EQ_PROFILES_JSON] = eqJson.encodeToString(currentMap)
        }
    }

    companion object {
        const val UPDATE_CHECK_INTERVAL_MS: Long = 6L * 60L * 60L * 1000L
        private const val THEME_SYNC_PREFS = "sonora_theme_sync_cache"
        private const val SYNC_KEY_ACCENT_PRESET = "accent_preset"
        private const val SYNC_KEY_CUSTOM_ACCENT_HEX = "custom_accent_hex"
        private const val SYNC_KEY_CUSTOM_ACCENT_BRIGHTNESS = "custom_accent_brightness"
        private const val SYNC_KEY_THEME_MODE = "theme_mode"
        private const val SYNC_KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        private const val SYNC_KEY_ARTWORK_ACCENT = "artwork_accent_enabled"
        private const val SYNC_KEY_CARD_SURFACE_STYLE = "card_surface_style"
        private const val SYNC_KEY_GLASS_STYLE = "glass_style"
        private const val SYNC_KEY_PERFORMANCE_MODE = "performance_mode"

        private val eqJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun shouldRunAutomaticUpdateCheck(
            autoCheckEnabled: Boolean,
            lastCheckAtMs: Long,
            nowMs: Long
        ): Boolean {
            if (!autoCheckEnabled) return false
            if (lastCheckAtMs <= 0L) return true
            val elapsed = nowMs - lastCheckAtMs
            return elapsed >= UPDATE_CHECK_INTERVAL_MS
        }

        fun normalizeVersionTag(tag: String): String {
            return tag.trim().removePrefix("v").removePrefix("V").trim()
        }

        fun isTagSkipped(remoteTag: String, skippedTag: String): Boolean {
            val remote = normalizeVersionTag(remoteTag)
            val skipped = normalizeVersionTag(skippedTag)
            return remote.isNotEmpty() && skipped.isNotEmpty() && remote.equals(skipped, ignoreCase = true)
        }

        fun parseDeviceEqProfiles(raw: String): Map<String, DeviceEqProfile> {
            if (raw.isBlank()) return emptyMap()
            return runCatching {
                eqJson.decodeFromString<Map<String, DeviceEqProfile>>(raw)
            }.getOrDefault(emptyMap())
        }
        fun parseTrackLyricsOffsets(raw: String): Map<String, Long> {
            if (raw.isBlank()) return emptyMap()
            return runCatching {
                eqJson.decodeFromString<Map<String, Long>>(raw)
            }.getOrDefault(emptyMap())
        }
    }

    suspend fun setNormalizeVolume(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NORMALIZE_VOLUME] = enabled }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY_DOWNLOADS] = enabled }
    }

    suspend fun setLyricsOffsetMs(offsetMs: Long) {
        context.dataStore.edit { it[Keys.LYRICS_OFFSET_MS] = offsetMs.coerceIn(-2_000L, 2_000L) }
    }

    suspend fun setTrackLyricsOffsetMs(videoId: String, offsetMs: Long) {
        if (videoId.isBlank()) {
            setLyricsOffsetMs(offsetMs)
            return
        }
        val clamped = offsetMs.coerceIn(-2_000L, 2_000L)
        context.dataStore.edit { prefs ->
            val currentMap = parseTrackLyricsOffsets(prefs[Keys.TRACK_LYRICS_OFFSETS_JSON].orEmpty()).toMutableMap()
            if (clamped == 0L) {
                currentMap.remove(videoId)
            } else {
                currentMap[videoId] = clamped
                while (currentMap.size > 400) {
                    val oldestKey = currentMap.keys.firstOrNull() ?: break
                    currentMap.remove(oldestKey)
                }
            }
            prefs[Keys.TRACK_LYRICS_OFFSETS_JSON] = eqJson.encodeToString(currentMap)
        }
    }

    suspend fun setGlassStyle(style: GlassStyle) {
        syncThemeCache(glassStyle = style)
        context.dataStore.edit { it[Keys.GLASS_STYLE] = style.name }
    }

    suspend fun setLiquidGlassEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIQUID_GLASS_ENABLED] = enabled }
    }

    suspend fun saveListenBrainzCredentials(token: String, username: String, enabled: Boolean = true) {
        context.dataStore.edit {
            it[Keys.LISTENBRAINZ_TOKEN] = token.trim()
            it[Keys.LISTENBRAINZ_USERNAME] = username.trim()
            it[Keys.LISTENBRAINZ_ENABLED] = enabled && token.isNotBlank()
        }
    }

    suspend fun setListenBrainzEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LISTENBRAINZ_ENABLED] = enabled }
    }

    suspend fun clearListenBrainz() {
        context.dataStore.edit {
            it.remove(Keys.LISTENBRAINZ_TOKEN)
            it.remove(Keys.LISTENBRAINZ_USERNAME)
            it[Keys.LISTENBRAINZ_ENABLED] = false
        }
    }

    suspend fun saveLastFmCredentials(
        apiKey: String,
        apiSecret: String,
        sessionKey: String,
        username: String,
        enabled: Boolean = true
    ) {
        context.dataStore.edit {
            it[Keys.LASTFM_API_KEY] = apiKey.trim()
            it[Keys.LASTFM_API_SECRET] = apiSecret.trim()
            it[Keys.LASTFM_SESSION_KEY] = sessionKey.trim()
            it[Keys.LASTFM_USERNAME] = username.trim()
            it[Keys.LASTFM_ENABLED] = enabled && sessionKey.isNotBlank()
        }
    }

    suspend fun setLastFmEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LASTFM_ENABLED] = enabled }
    }

    suspend fun clearLastFm() {
        context.dataStore.edit {
            it.remove(Keys.LASTFM_API_KEY)
            it.remove(Keys.LASTFM_API_SECRET)
            it.remove(Keys.LASTFM_SESSION_KEY)
            it.remove(Keys.LASTFM_USERNAME)
            it[Keys.LASTFM_ENABLED] = false
        }
    }

    suspend fun saveDiscordCredentials(token: String, username: String, enabled: Boolean = true) {
        context.dataStore.edit {
            it[Keys.DISCORD_TOKEN] = token.trim()
            it[Keys.DISCORD_USERNAME] = username.trim()
            it[Keys.DISCORD_RPC_ENABLED] = enabled && token.isNotBlank()
        }
    }

    suspend fun setDiscordRpcEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DISCORD_RPC_ENABLED] = enabled }
    }

    suspend fun clearDiscord() {
        context.dataStore.edit {
            it.remove(Keys.DISCORD_TOKEN)
            it.remove(Keys.DISCORD_USERNAME)
            it[Keys.DISCORD_RPC_ENABLED] = false
        }
    }

    suspend fun addLocalFolderUri(treeUri: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LOCAL_FOLDER_URIS].orEmpty()
            prefs[Keys.LOCAL_FOLDER_URIS] = current + treeUri
        }
    }

    suspend fun removeLocalFolderUri(treeUri: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LOCAL_FOLDER_URIS].orEmpty()
            prefs[Keys.LOCAL_FOLDER_URIS] = current - treeUri
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    suspend fun setUpdateWifiOnly(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.UPDATE_WIFI_ONLY] = enabled
        }
    }

    suspend fun setLastUpdateCheckAtMs(timestampMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MS] = timestampMs.coerceAtLeast(0L)
        }
    }

    suspend fun setSkippedUpdateTag(tag: String) {
        context.dataStore.edit { prefs ->
            val trimmed = tag.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(Keys.SKIPPED_UPDATE_TAG)
            } else {
                prefs[Keys.SKIPPED_UPDATE_TAG] = trimmed
            }
        }
    }

    suspend fun setYtHistoryTrackingEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.YT_HISTORY_TRACKING_ENABLED] = enabled
        }
    }

    suspend fun getLastYtHistorySyncMs(): Long {
        val prefs = context.dataStore.data
            .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
            .first()
        return (prefs[Keys.LAST_YT_HISTORY_SYNC_MS] ?: 0L).coerceAtLeast(0L)
    }

    suspend fun setLastYtHistorySyncMs(timestampMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_YT_HISTORY_SYNC_MS] = timestampMs.coerceAtLeast(0L)
        }
    }

    suspend fun getLastYtLikesSyncMs(): Long {
        val prefs = context.dataStore.data
            .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
            .first()
        return (prefs[Keys.LAST_YT_LIKES_SYNC_MS] ?: 0L).coerceAtLeast(0L)
    }

    suspend fun setLastYtLikesSyncMs(timestampMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_YT_LIKES_SYNC_MS] = timestampMs.coerceAtLeast(0L)
        }
    }
}
