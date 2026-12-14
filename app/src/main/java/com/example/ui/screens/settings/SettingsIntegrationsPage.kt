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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.SonoraSettings
import com.example.ui.components.SonoraIosSwitch
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.viewmodel.SonoraViewModel

@Composable
fun SettingsIntegrationsPage(
    viewModel: SonoraViewModel,
    settings: SonoraSettings,
    accent: Color,
    bottomContentPadding: Dp,
    onStatusBanner: (String) -> Unit
) {
    val palette = LocalSonoraPalette.current
    var lbToken by remember(settings.listenBrainzToken) { mutableStateOf(settings.listenBrainzToken) }
    var lbBusy by remember { mutableStateOf(false) }

    var lfmUser by remember(settings.lastFmUsername) { mutableStateOf(settings.lastFmUsername) }
    var lfmPass by remember { mutableStateOf("") }
    var lfmApiKey by remember(settings.lastFmApiKey) { mutableStateOf(settings.lastFmApiKey) }
    var lfmApiSecret by remember(settings.lastFmApiSecret) { mutableStateOf(settings.lastFmApiSecret) }
    var lfmBusy by remember { mutableStateOf(false) }

    var discordToken by remember(settings.discordToken) { mutableStateOf(settings.discordToken) }
    var discordBusy by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        focusedLabelColor = accent,
        cursorColor = accent,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        unfocusedBorderColor = palette.hairline,
        focusedContainerColor = palette.elevated,
        unfocusedContainerColor = palette.elevated
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_integrations_page"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            SettingsSectionTitle("ListenBrainz Scrobbler")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(0),
                accentGlow = Color(0xFFEB743B)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.listenBrainzUsername.isNotBlank()) {
                                    "Conectado como ${settings.listenBrainzUsername}"
                                } else {
                                    "ListenBrainz"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Registra automáticamente tus reproducciones",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        if (settings.listenBrainzToken.isNotBlank()) {
                            SonoraIosSwitch(
                                checked = settings.listenBrainzEnabled,
                                onCheckedChange = { viewModel.setListenBrainzEnabled(it) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = lbToken,
                        onValueChange = { lbToken = it },
                        label = { Text("Token de usuario (User Token)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("lb_token_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                lbBusy = true
                                viewModel.connectListenBrainz(lbToken) { res ->
                                    lbBusy = false
                                    res.onSuccess { user ->
                                        onStatusBanner("ListenBrainz conectado ($user)")
                                    }.onFailure { err ->
                                        onStatusBanner(err.localizedMessage ?: "No se pudo validar el token")
                                    }
                                }
                            },
                            enabled = !lbBusy && lbToken.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.buttonAccent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("lb_connect_button")
                        ) {
                            if (lbBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.onAccent)
                            } else {
                                Text("Validar y conectar")
                            }
                        }
                        if (settings.listenBrainzToken.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.disconnectListenBrainz()
                                    lbToken = ""
                                    onStatusBanner("ListenBrainz desconectado")
                                },
                                border = BorderStroke(0.5.dp, accent.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Quitar", color = accent)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        item {
            SettingsSectionTitle("Last.fm AudioScrobbler")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(1),
                accentGlow = Color(0xFFD51007)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.lastFmSessionKey.isNotBlank()) {
                                    "Sesión activa: ${settings.lastFmUsername}"
                                } else {
                                    "Last.fm Scrobbler"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Envía «Escuchando ahora» y scrobbles oficiales",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        if (settings.lastFmSessionKey.isNotBlank()) {
                            SonoraIosSwitch(
                                checked = settings.lastFmEnabled,
                                onCheckedChange = { viewModel.setLastFmEnabled(it) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = lfmUser,
                        onValueChange = { lfmUser = it },
                        label = { Text("Usuario de Last.fm") },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("lfm_user_input")
                    )
                    OutlinedTextField(
                        value = lfmPass,
                        onValueChange = { lfmPass = it },
                        label = { Text("Contraseña") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("lfm_pass_input")
                    )
                    OutlinedTextField(
                        value = lfmApiKey,
                        onValueChange = { lfmApiKey = it },
                        label = { Text("API Key de Last.fm") },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("lfm_apikey_input")
                    )
                    OutlinedTextField(
                        value = lfmApiSecret,
                        onValueChange = { lfmApiSecret = it },
                        label = { Text("API Secret de Last.fm") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("lfm_secret_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                lfmBusy = true
                                viewModel.connectLastFm(lfmUser, lfmPass, lfmApiKey, lfmApiSecret) { res ->
                                    lfmBusy = false
                                    res.onSuccess { resolved ->
                                        lfmPass = ""
                                        onStatusBanner("Last.fm conectado como $resolved")
                                    }.onFailure { err ->
                                        onStatusBanner(err.localizedMessage ?: "Error al autenticar en Last.fm")
                                    }
                                }
                            },
                            enabled = !lfmBusy && lfmUser.isNotBlank() && lfmPass.isNotBlank() && lfmApiKey.isNotBlank() && lfmApiSecret.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.buttonAccent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("lfm_connect_button")
                        ) {
                            if (lfmBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.onAccent)
                            } else {
                                Text("Conectar Last.fm")
                            }
                        }
                        if (settings.lastFmSessionKey.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.disconnectLastFm()
                                    onStatusBanner("Last.fm desconectado")
                                },
                                border = BorderStroke(0.5.dp, accent.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Quitar", color = palette.accentOnSurface)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        item {
            SettingsSectionTitle("Discord Rich Presence")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(2),
                accentGlow = Color(0xFF5865F2)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.discordUsername.isNotBlank()) {
                                    "Conectado como ${settings.discordUsername}"
                                } else {
                                    "Presencia «Escuchando Sonora»"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Muestra en vivo tu canción en Discord Gateway",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        if (settings.discordToken.isNotBlank()) {
                            SonoraIosSwitch(
                                checked = settings.discordRpcEnabled,
                                onCheckedChange = { viewModel.setDiscordRpcEnabled(it) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = discordToken,
                        onValueChange = { discordToken = it },
                        label = { Text("Token de sesión de Discord") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("discord_token_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                discordBusy = true
                                viewModel.connectDiscord(discordToken) { res ->
                                    discordBusy = false
                                    res.onSuccess { name ->
                                        onStatusBanner("Discord RPC listo ($name)")
                                    }.onFailure { err ->
                                        onStatusBanner(err.localizedMessage ?: "Discord rechazó el token")
                                    }
                                }
                            },
                            enabled = !discordBusy && discordToken.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.buttonAccent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("discord_connect_button")
                        ) {
                            if (discordBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.onAccent)
                            } else {
                                Text("Conectar Discord")
                            }
                        }
                        if (settings.discordToken.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.disconnectDiscord()
                                    discordToken = ""
                                    onStatusBanner("Discord RPC desconectado")
                                },
                                border = BorderStroke(0.5.dp, accent.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Quitar", color = palette.accentOnSurface)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
