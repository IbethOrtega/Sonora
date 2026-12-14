package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AudioQuality
import com.example.model.EqPreset
import com.example.model.SonoraSettings
import com.example.player.SonoraPlaybackBridge
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.viewmodel.SonoraViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAudioQualityPage(
    viewModel: SonoraViewModel,
    settings: SonoraSettings,
    sleepTimerRemainingSec: Int?,
    sleepAfterCurrentTrack: Boolean,
    accent: Color,
    bottomContentPadding: Dp,
    onStatusBanner: (String) -> Unit
) {
    val palette = LocalSonoraPalette.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_audio_quality_page"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            SettingsSectionTitle("Inmersión y mezcla inteligente")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(0),
                accentGlow = Color(0xFF5856D6)
            ) {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.SurroundSound,
                        tileColor = Color(0xFF5856D6),
                        title = "Dolby Atmos",
                        subtitle = "Sonido multidimensional y claridad vocal",
                        checked = settings.dolbyAtmosEnabled,
                        tag = "switch_dolby_atmos",
                        onCheckedChange = { viewModel.setDolbyAtmosEnabled(it) }
                    )
                    SettingsHairlineDivider(62.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.SpatialAudio,
                        tileColor = Color(0xFF0A84FF),
                        title = "Audio Espacial",
                        subtitle = "Proyección acústica 360° en tiempo real",
                        checked = settings.spatialAudioEnabled,
                        tag = "switch_spatial_audio",
                        onCheckedChange = { viewModel.setSpatialAudioEnabled(it) }
                    )
                    SettingsHairlineDivider(62.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.AutoAwesome,
                        tileColor = Color(0xFFFF2D55),
                        title = "Mezcla Automática (AutoMix)",
                        subtitle = "Calcula el punto óptimo de cruce entre pistas",
                        checked = settings.autoMixEnabled,
                        tag = "switch_automix_enabled",
                        onCheckedChange = { viewModel.setAutoMixEnabled(it) }
                    )

                    if (settings.autoMixEnabled) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Duración del cruce (AutoMix)",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = if (settings.autoMixOverlapSeconds == 0) {
                                            "Automático según ritmo y energía"
                                        } else {
                                            "Entra ${settings.autoMixOverlapSeconds}s antes del final"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = accent
                                    )
                                }
                                FilterChip(
                                    selected = settings.autoMixOverlapSeconds == 0,
                                    onClick = { viewModel.setAutoMixOverlapSeconds(0) },
                                    label = { Text("Automático") },
                                    border = null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.24f),
                                        selectedLabelColor = palette.textPrimary,
                                        containerColor = palette.elevated,
                                        labelColor = palette.textSecondary
                                    ),
                                    modifier = Modifier.testTag("automix_auto_chip")
                                )
                            }
                            Slider(
                                value = if (settings.autoMixOverlapSeconds == 0) 6f else settings.autoMixOverlapSeconds.toFloat(),
                                onValueChange = { viewModel.setAutoMixOverlapSeconds(it.roundToInt().coerceIn(2, 12)) },
                                valueRange = 2f..12f,
                                steps = 9,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = palette.controlFill
                                ),
                                modifier = Modifier.testTag("automix_overlap_slider")
                            )
                        }
                    }

                    SettingsHairlineDivider(16.dp)

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Fundido (Crossfade)",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = when {
                                        settings.crossfadeSeconds < 0 -> "Automático inteligente por canción"
                                        settings.crossfadeSeconds == 0 -> "Apagado"
                                        else -> "Entra suave ${settings.crossfadeSeconds}s antes de terminar"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (settings.crossfadeSeconds != 0) palette.accentOnSurface else palette.textSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = settings.crossfadeSeconds == 0,
                                    onClick = { viewModel.setCrossfadeSeconds(0) },
                                    label = { Text("Off") },
                                    border = null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = palette.controlFill,
                                        selectedLabelColor = palette.textPrimary,
                                        containerColor = palette.elevated,
                                        labelColor = palette.textSecondary
                                    ),
                                    modifier = Modifier.testTag("crossfade_off_chip")
                                )
                                FilterChip(
                                    selected = settings.crossfadeSeconds < 0,
                                    onClick = { viewModel.setCrossfadeSeconds(-1) },
                                    label = { Text("Auto") },
                                    border = null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.24f),
                                        selectedLabelColor = palette.textPrimary,
                                        containerColor = palette.elevated,
                                        labelColor = palette.textSecondary
                                    ),
                                    modifier = Modifier.testTag("crossfade_auto_chip")
                                )
                            }
                        }
                        Slider(
                            value = if (settings.crossfadeSeconds <= 0) 0f else settings.crossfadeSeconds.toFloat(),
                            onValueChange = { viewModel.setCrossfadeSeconds(it.roundToInt().coerceIn(0, 12)) },
                            valueRange = 0f..12f,
                            steps = 11,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = palette.controlFill
                            ),
                            modifier = Modifier.testTag("crossfade_seconds_slider")
                        )
                    }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Calidad en Wi-Fi y descargas")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(1),
                accentGlow = Color(0xFF0A84FF)
            ) {
                    AudioQuality.entries.forEachIndexed { idx, quality ->
                        SettingsRadioOptionRow(
                            title = quality.label,
                            subtitle = quality.description,
                            selected = settings.wifiAudioQuality == quality,
                            accent = accent,
                            tag = "wifi_quality_option_${quality.name}",
                            onClick = { viewModel.setWifiAudioQuality(quality) }
                        )
                        if (idx < AudioQuality.entries.lastIndex) SettingsHairlineDivider()
                    }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Calidad con datos móviles")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(2),
                accentGlow = accent
            ) {
                    AudioQuality.entries.forEachIndexed { idx, quality ->
                        SettingsRadioOptionRow(
                            title = quality.label,
                            subtitle = quality.description,
                            selected = settings.mobileAudioQuality == quality,
                            accent = accent,
                            tag = "mobile_quality_option_${quality.name}",
                            onClick = { viewModel.setMobileAudioQuality(quality) }
                        )
                        if (idx < AudioQuality.entries.lastIndex) SettingsHairlineDivider()
                    }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Ecualizador y reproducción")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(3),
                accentGlow = Color(0xFFFF9500)
            ) {
                    val route = SonoraPlaybackBridge.activeAudioRoute.collectAsState().value
                    Text(
                        text = "Perfil activo: ${route.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
                    )
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Equalizer,
                        tileColor = Color(0xFFFF9500),
                        title = "Ecualizador de audio",
                        subtitle = "Ajusta frecuencias por salida de audio",
                        checked = settings.eqEnabled,
                        tag = "switch_eq_enabled",
                        onCheckedChange = { viewModel.setEqEnabled(it) }
                    )

                    if (settings.eqEnabled) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EqPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = settings.eqPreset == preset,
                                        onClick = { viewModel.setEqPreset(preset) },
                                        label = { Text(preset.label) },
                                        border = null,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accent.copy(alpha = 0.24f),
                                            selectedLabelColor = palette.textPrimary,
                                            containerColor = palette.elevated,
                                            labelColor = palette.textSecondary
                                        ),
                                        modifier = Modifier.testTag("eq_preset_${preset.name}")
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Refuerzo de graves", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                Text("${settings.bassBoostStrength / 10}%", style = MaterialTheme.typography.labelLarge, color = palette.accentOnSurface)
                            }
                            Slider(
                                value = settings.bassBoostStrength.toFloat(),
                                onValueChange = { viewModel.setBassBoostStrength(it.toInt()) },
                                valueRange = 0f..1000f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = palette.controlFill
                                ),
                                modifier = Modifier.testTag("bass_boost_slider")
                            )
                        }
                    }

                    SettingsHairlineDivider(58.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VolumeUp,
                        tileColor = Color(0xFF34C759),
                        title = "Normalizador de volumen",
                        subtitle = "Equilibra la potencia entre canciones",
                        checked = settings.normalizeVolume,
                        tag = "switch_normalize_volume",
                        onCheckedChange = { viewModel.setNormalizeVolume(it) }
                    )
                    SettingsHairlineDivider(58.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Radio,
                        tileColor = Color(0xFFAF52DE),
                        title = "Radio automática",
                        subtitle = "Agrega música relacionada al terminar la cola",
                        checked = settings.autoplayRadio,
                        tag = "switch_autoplay_radio",
                        onCheckedChange = { viewModel.setAutoplayRadio(it) }
                    )
                    SettingsHairlineDivider(58.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.HistoryToggleOff,
                        tileColor = Color(0xFF32ADE6),
                        title = "Saltar silencios",
                        subtitle = "Recorta pausas largas automáticamente",
                        checked = settings.skipSilence,
                        tag = "switch_skip_silence",
                        onCheckedChange = { viewModel.setSkipSilence(it) }
                    )
                    SettingsHairlineDivider(58.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.MusicNote,
                        tileColor = Color(0xFFFF375F),
                        title = "Modo solo música",
                        subtitle = "Prioriza audio de estudio sobre videoclips",
                        checked = settings.audioOnlyPreference,
                        tag = "switch_audio_only_pref",
                        onCheckedChange = { viewModel.setAudioOnlyPreference(it) }
                    )
                    SettingsHairlineDivider(16.dp)

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SettingsIconTile(icon = Icons.Rounded.Speed, tileColor = Color(0xFF636366))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "Velocidad y tono",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = palette.textPrimary
                                )
                            }
                            if (abs(settings.playbackSpeed - 1.0f) > 0.02f || abs(settings.playbackPitch - 1.0f) > 0.02f) {
                                TextButton(onClick = { viewModel.resetSpeedAndPitch() }) {
                                    Text("Restablecer", color = palette.accentOnSurface)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Velocidad", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            Text("${"%.2f".format(settings.playbackSpeed)}×", style = MaterialTheme.typography.labelLarge, color = palette.accentOnSurface)
                        }
                        Slider(
                            value = settings.playbackSpeed,
                            onValueChange = { viewModel.setPlaybackSpeed((it * 20f).roundToInt() / 20f) },
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = palette.controlFill
                            ),
                            modifier = Modifier.testTag("settings_speed_slider")
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tono (Pitch)", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            Text("${"%.2f".format(settings.playbackPitch)}×", style = MaterialTheme.typography.labelLarge, color = palette.accentOnSurface)
                        }
                        Slider(
                            value = settings.playbackPitch,
                            onValueChange = { viewModel.setPlaybackPitch((it * 20f).roundToInt() / 20f) },
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = palette.controlFill
                            ),
                            modifier = Modifier.testTag("settings_pitch_slider")
                        )
                    }

                    SettingsHairlineDivider(16.dp)

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SettingsIconTile(icon = Icons.Rounded.Bedtime, tileColor = Color(0xFF5856D6))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "Temporizador de apagado",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = palette.textPrimary
                                )
                            }
                            if (sleepTimerRemainingSec != null) {
                                Text(
                                    text = "%d:%02d".format(sleepTimerRemainingSec / 60, sleepTimerRemainingSec % 60),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.accentOnSurface
                                )
                            } else if (sleepAfterCurrentTrack) {
                                Text(
                                    text = "Al terminar pista",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accentOnSurface
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val timerOptions = listOf(null to "Desactivado", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min")
                            timerOptions.forEach { (minutes, label) ->
                                val isSelected = minutes == null && sleepTimerRemainingSec == null && !sleepAfterCurrentTrack
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        viewModel.setSleepTimer(minutes)
                                        if (minutes == null) viewModel.setSleepAfterCurrentTrack(false)
                                        onStatusBanner(
                                            if (minutes == null) "Temporizador desactivado"
                                            else "La música se pausará en $minutes minutos"
                                        )
                                    },
                                    label = { Text(label) },
                                    border = null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.24f),
                                        selectedLabelColor = palette.textPrimary,
                                        containerColor = palette.elevated,
                                        labelColor = palette.textSecondary
                                    ),
                                    modifier = Modifier.testTag("sleep_chip_${minutes ?: 0}")
                                )
                            }
                            FilterChip(
                                selected = sleepAfterCurrentTrack,
                                onClick = {
                                    val next = !sleepAfterCurrentTrack
                                    viewModel.setSleepAfterCurrentTrack(next)
                                    onStatusBanner(
                                        if (next) "Se pausará al terminar la canción actual"
                                        else "Temporizador al finalizar canción desactivado"
                                    )
                                },
                                label = { Text("Al terminar canción") },
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.24f),
                                    selectedLabelColor = palette.textPrimary,
                                    containerColor = palette.elevated,
                                    labelColor = palette.textSecondary
                                ),
                                modifier = Modifier.testTag("sleep_chip_after_track")
                            )
                        }
                    }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
