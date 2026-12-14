package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.SonoraSettings
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.viewmodel.SonoraViewModel

@Composable
fun SettingsLyricsPage(
    viewModel: SonoraViewModel,
    settings: SonoraSettings,
    accent: Color,
    bottomContentPadding: Dp,
    onStatusBanner: (String) -> Unit
) {
    val palette = LocalSonoraPalette.current
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val currentTrack = playbackState.currentTrack
    val offsetMs = settings.lyricsOffsetFor(currentTrack?.videoId)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_lyrics_page"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            SettingsSectionTitle("Sincronización de letras")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(0),
                accentGlow = accent
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (currentTrack != null) {
                            "Desfase para «${currentTrack.title}»"
                        } else {
                            "Desfase general de letras"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ajusta en pasos de 100 ms entre −2.0 s y +2.0 s si la letra va adelantada o atrasada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.adjustLyricsOffsetMs(-100L) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.5.dp, palette.hairline),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("lyrics_offset_minus_button")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Restar 100 ms", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("100 ms", color = palette.textPrimary)
                        }
                        Text(
                            text = if (offsetMs > 0) "+${offsetMs} ms" else "${offsetMs} ms",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (offsetMs == 0L) palette.textPrimary else palette.accentOnSurface,
                            modifier = Modifier.testTag("lyrics_offset_value_text")
                        )
                        OutlinedButton(
                            onClick = { viewModel.adjustLyricsOffsetMs(100L) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.5.dp, palette.hairline),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("lyrics_offset_plus_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Sumar 100 ms", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("100 ms", color = palette.textPrimary)
                        }
                    }
                    if (offsetMs != 0L) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                viewModel.resetLyricsOffsetMs()
                                onStatusBanner("Desfase de letras restablecido a 0 ms")
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Restablecer a 0 ms", color = palette.accentOnSurface)
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Proveedores y recarga")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(1),
                accentGlow = Color(0xFF32ADE6)
            ) {
                SettingsActionRow(
                    icon = Icons.Rounded.Refresh,
                    tileColor = Color(0xFF32ADE6),
                    title = "Recargar letras de la canción actual",
                    subtitle = if (currentTrack != null) {
                        "Consulta LRCLIB, KuGou, BetterLyrics y PaxSenix nuevamente"
                    } else {
                        "Reproduce una canción para actualizar sus letras"
                    },
                    tag = "settings_reload_lyrics_button",
                    onClick = {
                        viewModel.reloadCurrentLyrics()
                        onStatusBanner(
                            if (currentTrack != null) "Recargando letras para ${currentTrack.title}..."
                            else "No hay canción reproduciéndose"
                        )
                    }
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
