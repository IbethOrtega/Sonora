package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.viewmodel.UpdateDialogUiState
import com.example.ui.viewmodel.UpdateInstallPhase

@Composable
fun InAppUpdateGlassDialog(
    state: UpdateDialogUiState,
    accent: Color,
    onUpdateNow: () -> Unit,
    onConfirmMobileData: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onLater: () -> Unit,
    onSkipVersion: () -> Unit
) {
    val palette = LocalSonoraPalette.current
    val uriHandler = LocalUriHandler.current
    val phase = state.phase
    val canDismissWithBack = phase !is UpdateInstallPhase.Verifying && phase !is UpdateInstallPhase.Installing

    BackHandler(enabled = canDismissWithBack) {
        onLater()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (phase is UpdateInstallPhase.Available ||
                    phase is UpdateInstallPhase.ConfirmMobileData ||
                    phase is UpdateInstallPhase.Error ||
                    phase is UpdateInstallPhase.SignatureMismatch
                ) {
                    onLater()
                }
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .sonoraLiquidGlassSurface(
                    shape = RoundedCornerShape(28.dp),
                    blurRadius = 8.dp,
                    surfaceAlpha = 0.72f,
                    fallbackAlphaTop = 0.72f,
                    fallbackAlphaBottom = 0.72f
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(22.dp)
                .testTag("in_app_update_glass_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompositionLocalProvider(LocalSonoraBackdrop provides null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nueva versión disponible",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Versión ${state.release.tagName} • Actual v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                val notesText = state.release.notes.trim().ifBlank {
                    "Mejoras de rendimiento, estabilidad y reproducción."
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp, max = 200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.elevated)
                        .border(0.5.dp, palette.hairline, RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(
                        text = notesText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                when (phase) {
                    UpdateInstallPhase.Available -> {
                        Button(
                            onClick = onUpdateNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.buttonAccent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_dialog_update_now")
                        ) {
                            Text("Actualizar ahora", fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, palette.hairline),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("update_dialog_later")
                            ) {
                                Text("Más tarde", color = palette.textPrimary)
                            }
                            TextButton(
                                onClick = onSkipVersion,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("update_dialog_skip")
                            ) {
                                Text("Omitir esta versión", color = palette.textSecondary, maxLines = 1)
                            }
                        }
                    }

                    UpdateInstallPhase.ConfirmMobileData -> {
                        Text(
                            text = "No estás conectado a Wi-Fi. ¿Deseas descargar la actualización usando datos móviles?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, palette.hairline),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Cancelar", color = palette.textPrimary)
                            }
                            Button(
                                onClick = onConfirmMobileData,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.buttonAccent,
                                    contentColor = palette.onAccent
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Continuar con datos")
                            }
                        }
                    }

                    is UpdateInstallPhase.Downloading -> {
                        if (phase.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { phase.progress },
                                color = accent,
                                trackColor = palette.controlFill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                            val downloadedMb = phase.downloadedBytes / (1024f * 1024f)
                            val totalMb = phase.totalBytes / (1024f * 1024f)
                            val pct = (phase.progress * 100).toInt().coerceIn(0, 100)
                            Text(
                                text = String.format("Descargando... %d%% (%.1f / %.1f MB)", pct, downloadedMb, totalMb),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        } else {
                            LinearProgressIndicator(
                                color = accent,
                                trackColor = palette.controlFill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                            val downloadedMb = phase.downloadedBytes / (1024f * 1024f)
                            Text(
                                text = String.format("Descargando... %.1f MB", downloadedMb),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelDownload,
                            border = BorderStroke(0.5.dp, palette.hairline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Cancelar descarga", color = palette.textPrimary)
                        }
                    }

                    UpdateInstallPhase.Verifying -> {
                        LinearProgressIndicator(
                            color = accent,
                            trackColor = palette.controlFill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "Verificando integridad y firma del paquete...",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }

                    UpdateInstallPhase.NeedsUnknownSourcesPermission -> {
                        Text(
                            text = "Sonora necesita permiso para instalar aplicaciones y aplicar la actualización.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, palette.hairline),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Más tarde", color = palette.textPrimary)
                            }
                            Button(
                                onClick = onOpenUnknownSourcesSettings,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.buttonAccent,
                                    contentColor = palette.onAccent
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Permitir")
                            }
                        }
                    }

                    UpdateInstallPhase.Installing,
                    UpdateInstallPhase.AwaitingSystemConfirm -> {
                        LinearProgressIndicator(
                            color = accent,
                            trackColor = palette.controlFill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = if (phase is UpdateInstallPhase.AwaitingSystemConfirm) {
                                "Confirma la instalación en la ventana de Android..."
                            } else {
                                "Preparando sesión de instalación..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }

                    is UpdateInstallPhase.SignatureMismatch -> {
                        Text(
                            text = "La firma no coincide, instálala manualmente desde GitHub",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, palette.hairline),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Cerrar", color = palette.textPrimary)
                            }
                            Button(
                                onClick = { runCatching { uriHandler.openUri(phase.releaseUrl) } },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.buttonAccent,
                                    contentColor = palette.onAccent
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Abrir GitHub")
                            }
                        }
                    }

                    is UpdateInstallPhase.Error -> {
                        Text(
                            text = phase.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onLater,
                                border = BorderStroke(0.5.dp, palette.hairline),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Cerrar", color = palette.textPrimary)
                            }
                            if (phase.allowRetry) {
                                Button(
                                    onClick = onUpdateNow,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.buttonAccent,
                                        contentColor = palette.onAccent
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Reintentar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
