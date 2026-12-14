package com.example.ui.screens.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.UpdatePrefs
import com.example.ui.components.SonoraLiquidModalSheet
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.SonoraSuccess
import com.example.ui.viewmodel.SonoraViewModel
import com.example.ui.viewmodel.UpdateCheckUiState
import java.security.MessageDigest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAboutPage(
    viewModel: SonoraViewModel,
    updateCheckState: UpdateCheckUiState,
    updatePrefs: UpdatePrefs,
    accent: Color,
    bottomContentPadding: Dp,
    onStatusBanner: (String) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val palette = LocalSonoraPalette.current
    var showLicensesSheet by remember { mutableStateOf(false) }

    val aboutTitle = stringResource(R.string.about_section_title)
    val appVersion = "Sonora Music • v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE})"
    val creatorText = stringResource(R.string.about_creator)
    val githubButtonLabel = stringResource(R.string.about_github_button)
    val githubUrl = stringResource(R.string.about_github_url)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_about_page"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            SettingsSectionTitle(aboutTitle)
            SettingsGroupCard(
                modifier = Modifier
                    .settingsCardEntrance(0)
                    .testTag("settings_about_card"),
                accentGlow = accent
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconTile(icon = Icons.Rounded.Info, tileColor = accent)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val signingShortSha1 = remember(context) {
                                runCatching {
                                    val pkgName = context.packageName
                                    val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                        val info = context.packageManager.getPackageInfo(
                                            pkgName,
                                            PackageManager.GET_SIGNING_CERTIFICATES
                                        )
                                        info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                                    } else {
                                        @Suppress("DEPRECATION")
                                        val info = context.packageManager.getPackageInfo(
                                            pkgName,
                                            PackageManager.GET_SIGNATURES
                                        )
                                        @Suppress("DEPRECATION")
                                        info.signatures?.firstOrNull()?.toByteArray()
                                    }
                                    sigBytes?.let { bytes ->
                                        MessageDigest.getInstance("SHA-1")
                                            .digest(bytes)
                                            .take(6)
                                            .joinToString(":") { "%02X".format(it) }
                                    }
                                }.getOrNull()
                            }
                            Text(
                                text = appVersion + (signingShortSha1?.let { " • Firma: $it" } ?: ""),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Las actualizaciones con la misma firma se instalan encima sin desinstalar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    SettingsHairlineDivider(0.dp)
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconTile(icon = Icons.Rounded.Person, tileColor = Color(0xFF5856D6))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = creatorText,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary
                            )
                            Text(
                                text = "IbethOrtega/Sonora",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    SettingsHairlineDivider(0.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.SystemUpdate,
                        tileColor = accent,
                        title = "Buscar actualizaciones al abrir",
                        subtitle = "Revisa como máximo una vez cada 6 horas",
                        checked = updatePrefs.autoCheckOnLaunch,
                        tag = "about_auto_check_updates_switch",
                        onCheckedChange = { viewModel.setAutoCheckUpdates(it) }
                    )
                    SettingsHairlineDivider(62.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Wifi,
                        tileColor = Color(0xFF0A84FF),
                        title = "Descargar solo con Wi-Fi",
                        subtitle = "Pregunta antes si estás usando datos móviles",
                        checked = updatePrefs.wifiOnlyDownload,
                        tag = "about_wifi_only_updates_switch",
                        onCheckedChange = { viewModel.setUpdateWifiOnly(it) }
                    )
                    SettingsHairlineDivider(0.dp)
                    Spacer(Modifier.height(12.dp))

                    when (val upd = updateCheckState) {
                        is UpdateCheckUiState.UpdateAvailable -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SonoraSuccess.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Nueva versión disponible: ${upd.release.releaseName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = { viewModel.openUpdateDialog() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SonoraSuccess,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("about_open_update_dialog_button")
                                    ) {
                                        Text("Ver actualización")
                                    }
                                }
                            }
                        }
                        is UpdateCheckUiState.UpToDate -> {
                            Text(
                                text = "Tienes la versión más reciente (${upd.currentVersion})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonoraSuccess,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        is UpdateCheckUiState.Error -> {
                            Text(
                                text = upd.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        else -> Unit
                    }

                    Button(
                        onClick = { viewModel.checkForUpdates() },
                        enabled = updateCheckState !is UpdateCheckUiState.Checking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.buttonAccent,
                            contentColor = palette.onAccent
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("about_check_updates_button")
                    ) {
                        if (updateCheckState is UpdateCheckUiState.Checking) {
                            CircularProgressIndicator(
                                color = palette.onAccent,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Buscando...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Buscar actualizaciones", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            runCatching { uriHandler.openUri(githubUrl) }
                                .onFailure { onStatusBanner("No se pudo abrir el enlace del repositorio") }
                        },
                        border = BorderStroke(0.5.dp, palette.hairline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("about_github_button")
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = palette.accentOnSurface, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(githubButtonLabel, color = palette.textPrimary, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Legal y atribuciones")
            SettingsGroupCard(modifier = Modifier.settingsCardEntrance(1)) {
                SettingsActionRow(
                    icon = Icons.Rounded.Description,
                    tileColor = Color(0xFF636366),
                    title = "Licencias de código abierto",
                    subtitle = "Kyant0/backdrop (Apache 2.0), Media3, Jetpack Compose y más",
                    tag = "about_licenses_button",
                    onClick = { showLicensesSheet = true }
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showLicensesSheet) {
        SonoraLiquidModalSheet(onDismissRequest = { showLicensesSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Licencias de código abierto",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                val licenses = listOf(
                    "Kyant0/backdrop (AndroidLiquidGlass)" to "Licencia Apache 2.0 — Efectos de cristal líquido y refracción para Jetpack Compose.",
                    "AndroidX Media3 (ExoPlayer)" to "Licencia Apache 2.0 — Motor de reproducción de audio, caché y sesión multimedia.",
                    "Jetpack Compose & Palette" to "Licencia Apache 2.0 — Interfaz declarativa y extracción cromática de carátulas.",
                    "Coil" to "Licencia Apache 2.0 — Carga y caché asíncrona de imágenes.",
                    "NewPipeExtractor" to "Licencia GPLv3 — Extracción de metadatos y flujos multimedia."
                )
                licenses.forEach { (lib, desc) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surface)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = lib,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
