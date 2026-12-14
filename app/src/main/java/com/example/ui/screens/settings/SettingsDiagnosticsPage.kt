package com.example.ui.screens.settings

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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.network.CanvasRepository
import com.example.data.network.PlaybackTestPingResult
import com.example.data.network.PlaybackTrackerDiagnostics
import com.example.data.repository.YouTubeSyncDiagnostics
import com.example.model.CanvasDiagnosticReport
import com.example.model.SonoraSettings
import com.example.player.SonoraPlaybackBridge
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.SonoraSuccess
import com.example.ui.viewmodel.SonoraViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun SettingsDiagnosticsPage(
    viewModel: SonoraViewModel? = null,
    settings: SonoraSettings,
    accent: Color,
    bottomContentPadding: Dp
) {
    val context = LocalContext.current
    val palette = LocalSonoraPalette.current
    val scope = rememberCoroutineScope()

    val ytSyncDiag by (viewModel?.youtubeSyncDiagnostics?.collectAsState()
        ?: remember { mutableStateOf(YouTubeSyncDiagnostics()) })
    val pendingLikeOpsCount by (viewModel?.pendingLikeOpsCount?.collectAsState()
        ?: remember { mutableIntStateOf(0) })
    val trackerDiag by (viewModel?.playbackTrackerDiagnostics?.collectAsState()
        ?: remember { mutableStateOf(PlaybackTrackerDiagnostics()) })
    val isSyncingYt by (viewModel?.isSyncingYt?.collectAsState()
        ?: remember { mutableStateOf(false) })
    val transitionEntries by SonoraPlaybackBridge.transitionDiagnostics.collectAsState()
    val liveAudioTelemetry by SonoraPlaybackBridge.liveTelemetry.collectAsState()

    var isSendingTestPing by remember { mutableStateOf(false) }
    var testPingResult by remember { mutableStateOf<PlaybackTestPingResult?>(null) }

    var titleInput by remember { mutableStateOf("Style (Taylor's Version)") }
    var artistInput by remember { mutableStateOf("Taylor Swift") }
    var albumInput by remember { mutableStateOf("1989 (Taylor's Version)") }
    var isRunning by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<CanvasDiagnosticReport?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_diagnostics_page"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            SettingsSectionTitle("Sincronización con YouTube Music")
            SettingsGroupCard(
                modifier = Modifier
                    .settingsCardEntrance(0)
                    .testTag("diag_ytm_sync_card"),
                accentGlow = Color(0xFFFF2D55)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()) }
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

                    val lastHistoryLabel = if (ytSyncDiag.lastHistorySyncAtMs > 0L) {
                        dateFmt.format(Date(ytSyncDiag.lastHistorySyncAtMs))
                    } else {
                        "Nunca"
                    }
                    val sigLabel = when {
                        trackerDiag.signatureTimestampValid && trackerDiag.signatureTimestamp != null ->
                            "Válido (${trackerDiag.signatureTimestamp})"
                        trackerDiag.signatureTimestamp != null ->
                            "Revisar (${trackerDiag.signatureTimestamp})"
                        else -> "Sin obtener aún"
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsIconTile(icon = Icons.Rounded.Sync, tileColor = Color(0xFFFF2D55))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Historial y Me gusta de YouTube Music",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (settings.ytHistoryTrackingEnabled) {
                                    "Registro automático de reproducciones activo"
                                } else {
                                    "Registro de reproducciones desactivado"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = palette.hairline)
                    DiagnosticKvRow("Última sincronización de historial", lastHistoryLabel)
                    DiagnosticKvRow("Canciones nuevas añadidas", "${ytSyncDiag.lastHistoryInsertedCount}")
                    DiagnosticKvRow("Operaciones de Me gusta pendientes", "$pendingLikeOpsCount")
                    DiagnosticKvRow("signatureTimestamp", sigLabel)
                    if (trackerDiag.clientVersion.isNotBlank()) {
                        DiagnosticKvRow("Cliente WEB_REMIX", trackerDiag.clientVersion)
                    }
                    if (!ytSyncDiag.lastHistoryError.isNullOrBlank()) {
                        Text(
                            text = "Error historial: ${ytSyncDiag.lastHistoryError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF453A)
                        )
                    }
                    if (!ytSyncDiag.lastLikeError.isNullOrBlank()) {
                        Text(
                            text = "Error Me gusta: ${ytSyncDiag.lastLikeError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF453A)
                        )
                    }
                    if (!trackerDiag.lastWarning.isNullOrBlank()) {
                        Text(
                            text = "Aviso tracker: ${trackerDiag.lastWarning}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB300)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel?.syncYouTubeHistoryAndLikesNow() },
                            enabled = viewModel != null && !isSyncingYt,
                            border = BorderStroke(0.5.dp, palette.hairline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("diag_sync_yt_now_button")
                        ) {
                            Text(
                                text = if (isSyncingYt) "Sincronizando..." else "Sincronizar ahora",
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                val vm = viewModel ?: return@Button
                                if (isSendingTestPing) return@Button
                                isSendingTestPing = true
                                scope.launch {
                                    testPingResult = vm.sendTestPlaybackPing()
                                    isSendingTestPing = false
                                }
                            },
                            enabled = viewModel != null && !isSendingTestPing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.buttonAccent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("diag_send_test_ping_button")
                        ) {
                            Text(
                                text = if (isSendingTestPing) "Enviando..." else "Ping de prueba",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = "Usa \"Ping de prueba\" mientras suena una canción de YouTube para verificar /player y videostats con la canción actual.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary
                    )

                    testPingResult?.let { res ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (res.success) SonoraSuccess.copy(alpha = 0.15f) else Color(0xFFFF453A).copy(alpha = 0.15f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${if (res.success) "OK" else "Error"} (HTTP ${res.httpCode}): ${res.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (trackerDiag.recentPings.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Últimos ${trackerDiag.recentPings.size} pings (Logcat: YTHistory)",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.elevated)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            trackerDiag.recentPings.forEach { ping ->
                                val stsTag = if (ping.signatureTimestampValid) "sts OK" else "sts N/D"
                                val codeColor = if (ping.httpCode in 200..299) SonoraSuccess else Color(0xFFFF453A)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${timeFmt.format(Date(ping.timestampMs))} · ${ping.pingType.label} · ${ping.trackTitle.ifBlank { ping.videoId }}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${ping.httpCode} · $stsTag",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = codeColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        item {
            SettingsSectionTitle("Transiciones de audio (últimas 20)")
            SettingsGroupCard(
                modifier = Modifier
                    .settingsCardEntrance(1)
                    .testTag("diag_audio_transitions_card"),
                accentGlow = Color(0xFF5856D6)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsIconTile(icon = Icons.Rounded.GraphicEq, tileColor = Color(0xFF5856D6))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Motor de transiciones (Logcat: Transition)",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Sesión única · Offload desactivado · PCM 16-bit (sin Float)",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = palette.hairline)
                    DiagnosticKvRow(
                        "AudioSessionId actual",
                        liveAudioTelemetry.audioSessionId.takeIf { it > 0 }?.toString() ?: "--"
                    )
                    DiagnosticKvRow(
                        "Salida actual",
                        "${liveAudioTelemetry.codec} · ${if (liveAudioTelemetry.sampleRateHz > 0) "${liveAudioTelemetry.sampleRateHz} Hz" else "--"}"
                    )
                    DiagnosticKvRow("Transiciones registradas", "${transitionEntries.size} / 20")

                    if (transitionEntries.isEmpty()) {
                        Text(
                            text = "Reproduce o cambia de canción para registrar aquí las últimas 20 transiciones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            transitionEntries.take(20).forEach { entry ->
                                val outRate = if (entry.outputSampleRateHz > 0) "${entry.outputSampleRateHz} Hz" else "--"
                                val inRate = if (entry.incomingSampleRateHz > 0) "${entry.incomingSampleRateHz} Hz" else "--"
                                val skipLabel = when {
                                    !entry.skipSilenceConfigured -> "Apagado"
                                    entry.skipSilenceReenabledAfter4s -> "Diferido 4s → Reactivado"
                                    !entry.skipSilenceActiveAtStart -> "Pausado 4s iniciales"
                                    else -> "Activo"
                                }
                                val hasIssue = entry.audioSessionChanged ||
                                    entry.effectsRecreated ||
                                    entry.underrunCount > 0 ||
                                    !entry.sinkErrorDetail.isNullOrBlank()

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.elevated)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${timeFmt.format(Date(entry.timestampMs))} · ${entry.reason} · ${entry.trackTitle}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (hasIssue) Color(0xFFFFB300) else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Salida: ${entry.outputCodec} ($outRate) → Nueva: ${entry.incomingCodec} ($inRate)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = palette.textSecondary
                                    )
                                    Text(
                                        text = "Sesión #${entry.audioSessionId} · Cambió: ${if (entry.audioSessionChanged) "SÍ" else "NO"} · Efectos recreados: ${if (entry.effectsRecreated) "SÍ" else "NO"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = if (entry.audioSessionChanged || entry.effectsRecreated) Color(0xFFFFB300) else palette.textSecondary
                                    )
                                    Text(
                                        text = "skipSilence: $skipLabel · Vel ${"%.2fx".format(entry.playbackSpeed)} · Tono ${"%.2fx".format(entry.playbackPitch)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = palette.textSecondary
                                    )
                                    if (entry.underrunCount > 0 || !entry.sinkErrorDetail.isNullOrBlank()) {
                                        val errParts = buildList {
                                            if (entry.underrunCount > 0) {
                                                add("Underruns: ${entry.underrunCount} (${entry.lastUnderrunDetail.orEmpty()})")
                                            }
                                            if (!entry.sinkErrorDetail.isNullOrBlank()) {
                                                add("SinkError: ${entry.sinkErrorDetail}")
                                            }
                                        }.joinToString(" · ")
                                        Text(
                                            text = errParts,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = Color(0xFFFF453A)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        item {
            SettingsSectionTitle("Prueba de portada animada")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(2),
                accentGlow = Color(0xFF30D158)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsIconTile(icon = Icons.Rounded.BugReport, tileColor = Color(0xFF30D158))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Probar portada animada",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Consulta Apple Music web, puntuación de candidatos, albumId y claves editorialVideo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Título") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = palette.hairline,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedLabelColor = accent,
                            unfocusedLabelColor = palette.textSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diag_title_input")
                    )

                    OutlinedTextField(
                        value = artistInput,
                        onValueChange = { artistInput = it },
                        label = { Text("Artista") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = palette.hairline,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedLabelColor = accent,
                            unfocusedLabelColor = palette.textSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diag_artist_input")
                    )

                    OutlinedTextField(
                        value = albumInput,
                        onValueChange = { albumInput = it },
                        label = { Text("Álbum (opcional)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = palette.hairline,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedLabelColor = accent,
                            unfocusedLabelColor = palette.textSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diag_album_input")
                    )

                    Button(
                        onClick = {
                            if (isRunning) return@Button
                            isRunning = true
                            scope.launch {
                                report = runCatching {
                                    CanvasRepository.runDiagnostic(
                                        title = titleInput.trim(),
                                        artist = artistInput.trim(),
                                        album = albumInput.trim().ifBlank { null },
                                        context = context,
                                        spotifyCanvasEnabled = settings.spotifyCanvasEnabled
                                    )
                                }.getOrNull()
                                isRunning = false
                            }
                        },
                        enabled = !isRunning && titleInput.isNotBlank() && artistInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.buttonAccent,
                            contentColor = palette.onAccent
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("diag_run_canvas_test_button")
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(
                                color = palette.onAccent,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Consultando...")
                        } else {
                            Text("Probar portada animada")
                        }
                    }
                }
            }
        }

        val currentReport = report
        if (currentReport != null) {
            item {
                Spacer(Modifier.height(16.dp))
                SettingsSectionTitle("Resultado de la prueba")
                SettingsGroupCard(
                    modifier = Modifier
                        .settingsCardEntrance(3)
                        .testTag("diag_report_card"),
                    accentGlow = accent
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val expLabel = currentReport.tokenExpiresAtEpochSec?.let { epoch ->
                            val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                            "${df.format(Date(epoch * 1000L))} ($epoch)"
                        } ?: "N/D"
                        val statusTitle = currentReport.resolvedArtwork?.menuStatusLabel(preferPortrait = true)
                            ?: "Sin portada animada"

                        Text(
                            text = statusTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (currentReport.resolvedArtwork != null) SonoraSuccess else accent
                        )
                        if (!currentReport.failureReason.isNullOrBlank()) {
                            Text(
                                text = "Motivo: ${currentReport.failureReason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }

                        HorizontalDivider(color = palette.hairline)

                        DiagnosticKvRow("Token Apple", currentReport.tokenStatus)
                        DiagnosticKvRow("Expira", expLabel)
                        DiagnosticKvRow("Storefront", currentReport.storefront)
                        DiagnosticKvRow("Término", currentReport.searchTerm)
                        DiagnosticKvRow("Album ID", currentReport.selectedAlbumId ?: "N/D")
                        DiagnosticKvRow(
                            "editorialVideo",
                            currentReport.editorialKeysFound.joinToString(", ").ifBlank { "Ninguna" }
                        )

                        if (currentReport.sanitizedUrls.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "URLs detectadas",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary
                            )
                            currentReport.sanitizedUrls.forEach { url ->
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = palette.textSecondary
                                )
                            }
                        }

                        if (currentReport.candidates.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Candidatos (${currentReport.candidates.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary
                            )
                            currentReport.candidates.forEachIndexed { idx, cand ->
                                val scoreStr = if (cand.score == Int.MIN_VALUE) "DESCARTADO" else "pts ${cand.score}"
                                val reasonStr = cand.rejectedReason?.let { " · $it" }.orEmpty()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surface)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${cand.title} — ${cand.artist}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "${cand.album ?: "Sin álbum"} · albumId=${cand.appleAlbumId ?: "-"} · $scoreStr$reasonStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        }

                        if (currentReport.steps.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Registro (Logcat tag: Canvas)",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.elevated)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                currentReport.steps.forEach { step ->
                                    Text(
                                        text = "• $step",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun DiagnosticKvRow(label: String, value: String) {
    val palette = LocalSonoraPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
