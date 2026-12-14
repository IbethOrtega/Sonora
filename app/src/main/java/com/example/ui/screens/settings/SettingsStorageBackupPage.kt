package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.DownloadedTrackEntity
import com.example.model.SonoraSettings
import com.example.ui.viewmodel.SonoraViewModel

@Composable
fun SettingsStorageBackupPage(
    viewModel: SonoraViewModel,
    settings: SonoraSettings,
    downloadedTracks: List<DownloadedTrackEntity>,
    bottomContentPadding: Dp,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onStatusBanner: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_storage_page"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            SettingsSectionTitle("Descargas sin conexión")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(0),
                accentGlow = Color(0xFF0A84FF)
            ) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Wifi,
                    tileColor = Color(0xFF0A84FF),
                    title = "Descargar solo por Wi-Fi",
                    subtitle = "Evita consumo de datos móviles offline",
                    checked = settings.wifiOnlyDownloads,
                    tag = "switch_wifi_only_downloads",
                    onCheckedChange = { viewModel.setWifiOnlyDownloads(it) }
                )
                if (downloadedTracks.isNotEmpty()) {
                    SettingsHairlineDivider(62.dp)
                    val offlineMb = downloadedTracks.sumOf { it.fileSizeBytes } / (1024f * 1024f)
                    SettingsActionRow(
                        icon = Icons.Rounded.DeleteSweep,
                        tileColor = Color(0xFFFF3B30),
                        title = "Eliminar todas las descargas (${downloadedTracks.size})",
                        subtitle = "Libera %.1f MB de almacenamiento offline".format(offlineMb),
                        tag = "clear_offline_downloads_button",
                        onClick = {
                            viewModel.clearAllDownloads()
                            onStatusBanner("Descargas eliminadas")
                        }
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Copia de seguridad")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(1),
                accentGlow = Color(0xFF34C759)
            ) {
                SettingsActionRow(
                    icon = Icons.Rounded.Backup,
                    tileColor = Color(0xFF34C759),
                    title = "Exportar copia de seguridad (JSON)",
                    subtitle = "Guarda tus me gusta y playlists locales",
                    tag = "export_backup_button",
                    onClick = onExportBackup
                )
                SettingsHairlineDivider(62.dp)
                SettingsActionRow(
                    icon = Icons.Rounded.Restore,
                    tileColor = Color(0xFF5856D6),
                    title = "Restaurar copia de seguridad",
                    subtitle = "Importa playlists y canciones desde JSON",
                    tag = "import_backup_button",
                    onClick = onImportBackup
                )
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Caché e historial")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(2),
                accentGlow = Color(0xFFFF9500)
            ) {
                SettingsActionRow(
                    icon = Icons.Rounded.Cached,
                    tileColor = Color(0xFFFF9500),
                    title = "Limpiar caché de audio",
                    subtitle = "Fuerza la recarga de enlaces de reproducción",
                    tag = "clear_stream_cache_button",
                    onClick = {
                        viewModel.clearStreamCache()
                        onStatusBanner("Caché de enlaces de audio limpiada")
                    }
                )
                SettingsHairlineDivider(62.dp)
                val artCacheMb = remember(downloadedTracks.size) { viewModel.computeLocalArtCacheMb() }
                SettingsActionRow(
                    icon = Icons.Rounded.Image,
                    tileColor = Color(0xFF32ADE6),
                    title = "Limpiar caché de carátulas locales",
                    subtitle = "Espacio usado: %.2f MB".format(artCacheMb),
                    tag = "clear_local_art_cache_button",
                    onClick = {
                        viewModel.clearLocalArtCache()
                        onStatusBanner("Caché de carátulas locales limpiada")
                    }
                )
                SettingsHairlineDivider(62.dp)
                SettingsActionRow(
                    icon = Icons.Rounded.DeleteSweep,
                    tileColor = Color(0xFFFF375F),
                    title = "Borrar historial reciente",
                    subtitle = "Limpia las canciones escuchadas recientemente",
                    tag = "clear_play_history_button",
                    onClick = {
                        viewModel.clearPlaybackHistory()
                        onStatusBanner("Historial de reproducción eliminado")
                    }
                )
                SettingsHairlineDivider(62.dp)
                SettingsActionRow(
                    icon = Icons.Rounded.DeleteSweep,
                    tileColor = Color(0xFF636366),
                    title = "Borrar historial de búsqueda",
                    subtitle = "Elimina tus búsquedas guardadas",
                    tag = "clear_search_history_button",
                    onClick = {
                        viewModel.clearSearchHistory()
                        onStatusBanner("Historial de búsqueda eliminado")
                    }
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
