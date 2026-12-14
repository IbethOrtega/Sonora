package com.example.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SpotifyCanvasCredentialsStore
import com.example.data.network.CanvasRepository
import com.example.model.AccentPreset
import com.example.model.AppIconVariant
import com.example.model.CardSurfaceStyle
import com.example.model.GlassStyle
import com.example.model.PlayerBackdropStyle
import com.example.model.SonoraSettings
import com.example.model.ThemeMode
import com.example.ui.components.SonoraLiquidModalSheet
import com.example.ui.player.PlayerStylePreference
import com.example.ui.player.TurntablePreferencesStore
import com.example.ui.player.createTurntableBlurRenderEffect
import com.example.ui.player.turntableBackdropBlurDp
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.resolveButtonOnAccent
import com.example.ui.viewmodel.SonoraViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsAppearancePage(
    viewModel: SonoraViewModel,
    settings: SonoraSettings,
    accent: Color,
    bottomContentPadding: Dp,
    onStatusBanner: (String) -> Unit
) {
    val context = LocalContext.current
    val palette = LocalSonoraPalette.current
    var showSpotifySetupSheet by remember { mutableStateOf(false) }
    var hasSpotifyCookie by remember {
        mutableStateOf(SpotifyCanvasCredentialsStore.hasSpDc(context))
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_appearance_page"),
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        item {
            SettingsSectionTitle("Modo de tema y colores adaptables")
            SettingsGroupCard(
                modifier = Modifier
                    .settingsCardEntrance(0)
                    .testTag("settings_theme_mode_card"),
                accentGlow = accent
            ) {
                ThemeMode.entries.forEachIndexed { idx, mode ->
                    SettingsRadioOptionRow(
                        title = mode.label,
                        subtitle = mode.description,
                        selected = settings.themeMode == mode,
                        accent = accent,
                        tag = "theme_mode_${mode.name}",
                        onClick = { viewModel.setThemeMode(mode) }
                    )
                    SettingsHairlineDivider()
                }
                SettingsSwitchRow(
                    icon = Icons.Rounded.ColorLens,
                    tileColor = Color(0xFF0A84FF),
                    title = "Color dinámico",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Extrae los colores del sistema (Material You)"
                    } else {
                        "Disponible en Android 12 o superior"
                    },
                    checked = settings.dynamicColorEnabled,
                    tag = "switch_dynamic_color",
                    onCheckedChange = { enabled ->
                        viewModel.setDynamicColorEnabled(enabled)
                        if (enabled && settings.artworkAccentEnabled) {
                            viewModel.setArtworkAccentEnabled(false)
                        }
                    }
                )
                SettingsHairlineDivider(62.dp)
                SettingsSwitchRow(
                    icon = Icons.Rounded.Album,
                    tileColor = Color(0xFFFF2D55),
                    title = "Color de la portada",
                    subtitle = "Adapta los acentos al color de la canción actual",
                    checked = settings.artworkAccentEnabled,
                    tag = "switch_artwork_accent",
                    onCheckedChange = { enabled ->
                        viewModel.setArtworkAccentEnabled(enabled)
                        if (enabled && settings.dynamicColorEnabled) {
                            viewModel.setDynamicColorEnabled(false)
                        }
                    }
                )
            }
            Spacer(Modifier.height(18.dp))
        }

        item {
            SettingsSectionTitle("Color de acento")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(1),
                accentGlow = accent
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Tono principal",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Aplica acento a bordes, íconos, controles deslizantes y botones sin saturar el fondo",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = !settings.dynamicColorEnabled &&
                                !settings.artworkAccentEnabled &&
                                settings.customAccentHex == null &&
                                settings.accentPreset == preset
                            val swatchColor = Color(preset.primaryHex)
                            val (_, swatchCheckTint) = remember(swatchColor) {
                                resolveButtonOnAccent(swatchColor)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.setAccentPreset(preset) }
                                    .padding(4.dp)
                                    .testTag("accent_swatch_${preset.name}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, palette.textPrimary, CircleShape)
                                            else Modifier.border(0.5.dp, palette.hairline, CircleShape)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = preset.label,
                                            tint = swatchCheckTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = preset.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) palette.textPrimary else palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Selector de color libre (tono y brillo)",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    ColorSpectrumSlider(
                        currentColor = palette.accent,
                        onColorSelected = { chosen ->
                            val hexLong = chosen.toArgb().toLong() and 0xFFFFFFFFL
                            viewModel.setCustomAccentHex(hexLong)
                        },
                        brightness = settings.customAccentBrightness,
                        onBrightnessChange = { b ->
                            if (settings.customAccentHex == null) {
                                val baseHex = (palette.accent.toArgb().toLong() and 0xFFFFFFFFL)
                                viewModel.setCustomAccentHex(baseHex)
                            }
                            viewModel.setCustomAccentBrightness(b)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_color_spectrum_slider")
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Superficie de tarjetas y menús")
            SettingsGroupCard(
                modifier = Modifier
                    .settingsCardEntrance(2)
                    .testTag("settings_card_surface_card")
            ) {
                CardSurfaceStyle.entries.forEachIndexed { idx, style ->
                    SettingsRadioOptionRow(
                        title = style.label,
                        subtitle = style.description,
                        selected = settings.cardSurfaceStyle == style,
                        accent = accent,
                        tag = "card_surface_${style.name}",
                        onClick = { viewModel.setCardSurfaceStyle(style) }
                    )
                    if (idx < CardSurfaceStyle.entries.lastIndex) SettingsHairlineDivider()
                }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Ícono de la aplicación")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(3),
                accentGlow = Color(0xFF0A84FF)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Elige el estilo del ícono de Sonora",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(AppIconVariant.entries, key = { it.name }) { variant ->
                            val selected = settings.appIconVariant == variant
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(74.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        viewModel.setAppIconVariant(variant)
                                        applyAppIconVariantSafely(context, variant)
                                        onStatusBanner("Ícono cambiado a ${variant.label}")
                                    }
                                    .padding(4.dp)
                                    .testTag("app_icon_option_${variant.name}")
                            ) {
                                SwaveAppIconPreview(
                                    variant = variant,
                                    modifier = Modifier
                                        .size(62.dp)
                                        .then(
                                            if (selected) Modifier.border(2.dp, palette.textPrimary, RoundedCornerShape(16.dp))
                                            else Modifier
                                        )
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = variant.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (selected) palette.textPrimary else palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            TurntablePlayerSettingsCard(accent = accent)
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Reproductor, rendimiento y cristal líquido")
            SettingsGroupCard(
                modifier = Modifier.settingsCardEntrance(5),
                accentGlow = Color(0xFFAF52DE)
            ) {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Bolt,
                        tileColor = Color(0xFF30D158),
                        title = "Modo rendimiento",
                        subtitle = "Reduce desenfoques y animaciones en pantallas de Inicio y paneles para mayor fluidez",
                        checked = settings.performanceMode,
                        tag = "switch_performance_mode",
                        onCheckedChange = { viewModel.setPerformanceMode(it) }
                    )
                    SettingsHairlineDivider(62.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.MotionPhotosAuto,
                        tileColor = Color(0xFFFF2D55),
                        title = "Portadas animadas en reproductor",
                        subtitle = "Muestra portadas animadas oficiales de Apple Music",
                        checked = settings.animatedArtworkEnabled,
                        tag = "switch_animated_artwork",
                        onCheckedChange = { viewModel.setAnimatedArtworkEnabled(it) }
                    )
                    if (settings.animatedArtworkEnabled) {
                        SettingsHairlineDivider(62.dp)
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Wifi,
                            tileColor = Color(0xFF0A84FF),
                            title = "Canvas con datos móviles",
                            subtitle = "Permite portadas animadas fuera de Wi-Fi",
                            checked = settings.animatedArtworkMobileData,
                            tag = "switch_animated_artwork_mobile_data",
                            onCheckedChange = { viewModel.setAnimatedArtworkMobileData(it) }
                        )
                        SettingsHairlineDivider(58.dp)
                        SettingsSwitchRow(
                            icon = Icons.Rounded.VisibilityOff,
                            tileColor = Color(0xFF32ADE6),
                            title = "Ocultar controles automáticamente",
                            subtitle = "Oculta los controles tras 5 s cuando hay portada animada reproduciéndose",
                            checked = settings.autoHidePlayerControls,
                            tag = "switch_auto_hide_controls",
                            onCheckedChange = { viewModel.setAutoHidePlayerControls(it) }
                        )
                        SettingsHairlineDivider(58.dp)
                        SettingsSwitchRow(
                            icon = Icons.Rounded.AutoAwesome,
                            tileColor = Color(0xFF1DB954),
                            title = "Spotify Canvas (experimental)",
                            subtitle = if (hasSpotifyCookie) {
                                "Respaldo opcional con tu cookie sp_dc configurada"
                            } else {
                                "Usa tu sesión de Spotify de forma no oficial; bajo tu propio riesgo"
                            },
                            checked = settings.spotifyCanvasEnabled,
                            tag = "switch_spotify_canvas",
                            onCheckedChange = { enabled ->
                                viewModel.setSpotifyCanvasEnabled(enabled)
                                if (enabled && !hasSpotifyCookie) {
                                    showSpotifySetupSheet = true
                                }
                            }
                        )
                        SettingsHairlineDivider(58.dp)
                        SettingsActionRow(
                            icon = Icons.Rounded.Key,
                            tileColor = Color(0xFF1DB954),
                            title = "Configurar cookie de Spotify (sp_dc)",
                            subtitle = "Almacenada cifrada localmente con EncryptedSharedPreferences",
                            valueText = if (hasSpotifyCookie) "Guardada" else "Sin configurar",
                            tag = "action_configure_spotify_canvas",
                            onClick = { showSpotifySetupSheet = true }
                        )
                    }
                    SettingsHairlineDivider(58.dp)
                    SettingsSwitchRow(
                        icon = Icons.Rounded.AutoAwesome,
                        tileColor = Color(0xFFAF52DE),
                        title = "Cristal líquido",
                        subtitle = "Refracción en barras, mini reproductor y hojas (Android 12+)",
                        checked = settings.liquidGlassEnabled,
                        tag = "switch_liquid_glass",
                        onCheckedChange = { viewModel.setLiquidGlassEnabled(it) }
                    )
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Fondo del reproductor")
            SettingsGroupCard(modifier = Modifier.settingsCardEntrance(6)) {
                    PlayerBackdropStyle.entries.forEachIndexed { idx, style ->
                        SettingsRadioOptionRow(
                            title = style.label,
                            subtitle = style.description,
                            selected = settings.playerBackdropStyle == style,
                            accent = accent,
                            tag = "backdrop_style_${style.name}",
                            onClick = { viewModel.setPlayerBackdropStyle(style) }
                        )
                        if (idx < PlayerBackdropStyle.entries.lastIndex) SettingsHairlineDivider()
                    }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            SettingsSectionTitle("Estilo de superficie")
            SettingsGroupCard(modifier = Modifier.settingsCardEntrance(7)) {
                    GlassStyle.entries.forEachIndexed { idx, style ->
                        SettingsRadioOptionRow(
                            title = style.label,
                            subtitle = style.description,
                            selected = settings.glassStyle == style,
                            accent = accent,
                            tag = "glass_style_${style.name}",
                            onClick = { viewModel.setGlassStyle(style) }
                        )
                        if (idx < GlassStyle.entries.lastIndex) SettingsHairlineDivider()
                    }
            }
            Spacer(Modifier.height(18.dp))
        }
    }

    if (showSpotifySetupSheet) {
        var cookieInput by remember { mutableStateOf("") }
        SonoraLiquidModalSheet(onDismissRequest = { showSpotifySetupSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Spotify Canvas (experimental)",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = "Aviso: esta opción usa tu sesión de Spotify de forma no oficial; bajo tu propio riesgo. Tu cookie sp_dc se cifra en este dispositivo y nunca se registra ni se incluye en copias de seguridad.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                OutlinedTextField(
                    value = cookieInput,
                    onValueChange = { cookieInput = it },
                    label = { Text("Cookie sp_dc") },
                    placeholder = { Text(if (hasSpotifyCookie) "Ya hay una cookie cifrada guardada" else "Pega aquí el valor de sp_dc") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = palette.hairline,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedLabelColor = accent,
                        unfocusedLabelColor = palette.textSecondary,
                        focusedPlaceholderColor = palette.textTertiary,
                        unfocusedPlaceholderColor = palette.textTertiary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spotify_spdc_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hasSpotifyCookie) {
                        OutlinedButton(
                            onClick = {
                                SpotifyCanvasCredentialsStore.clearSpDc(context)
                                hasSpotifyCookie = false
                                cookieInput = ""
                                onStatusBanner("Cookie sp_dc eliminada")
                                showSpotifySetupSheet = false
                            },
                            border = BorderStroke(0.5.dp, palette.hairline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Borrar", color = palette.textPrimary)
                        }
                    }
                    Button(
                        onClick = {
                            val trimmed = cookieInput.trim()
                            if (trimmed.isNotBlank()) {
                                SpotifyCanvasCredentialsStore.saveSpDc(context, trimmed)
                                hasSpotifyCookie = true
                                viewModel.setSpotifyCanvasEnabled(true)
                                CanvasRepository.clearCache()
                                onStatusBanner("Cookie sp_dc cifrada y guardada")
                                showSpotifySetupSheet = false
                            } else {
                                onStatusBanner("Ingresa un valor válido para sp_dc")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.buttonAccent,
                            contentColor = palette.onAccent
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("spotify_spdc_save_button")
                    ) {
                        Text("Guardar")
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
fun TurntablePlayerSettingsCard(accent: Color) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val palette = LocalSonoraPalette.current
    val turntableSettings by TurntablePreferencesStore.observe(context).collectAsStateWithLifecycle()

    Spacer(Modifier.height(18.dp))
    SettingsSectionTitle("Estilo del reproductor")
    SettingsGroupCard(
        modifier = Modifier
            .settingsCardEntrance(4)
            .testTag("turntable_settings_card"),
        accentGlow = Color(0xFF5E5CE6)
    ) {
            PlayerStylePreference.entries.forEachIndexed { idx, style ->
                SettingsRadioOptionRow(
                    title = style.label,
                    subtitle = style.description,
                    selected = turntableSettings.playerStyle == style,
                    accent = accent,
                    tag = "player_style_${style.name}",
                    onClick = { TurntablePreferencesStore.setPlayerStyle(context, style) }
                )
                if (idx < PlayerStylePreference.entries.lastIndex) SettingsHairlineDivider()
            }

            if (turntableSettings.playerStyle == PlayerStylePreference.TURNTABLE) {
                SettingsHairlineDivider()

                val blurPercent = turntableSettings.backdropBlurPercent
                val blurDp = turntableBackdropBlurDp(blurPercent)
                val blurPx = with(density) { blurDp.dp.toPx() }
                val blurEffect = remember(blurPercent, blurPx) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        createTurntableBlurRenderEffect(blurPercent, blurPx)?.asComposeRenderEffect()
                    } else null
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF5E5CE6)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BlurOn,
                                contentDescription = "Desenfoque del fondo",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Desenfoque del fondo",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (blurPercent == 0) {
                                    "0% · Imagen nítida sin desenfoque"
                                } else {
                                    "$blurPercent% · ${"%.1f".format(blurDp)} dp"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0E1320))
                            .border(0.5.dp, palette.hairline, RoundedCornerShape(16.dp))
                            .testTag("turntable_blur_live_preview"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val scale = if (blurPercent > 0) 1.0f + (blurPercent / 100f) * 0.14f else 1.0f
                                    scaleX = scale
                                    scaleY = scale
                                    renderEffect = blurEffect
                                }
                        ) {
                            Image(
                                painter = painterResource(R.drawable.img_album_fallback),
                                contentDescription = "Vista previa de desenfoque del fondo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                accent.copy(alpha = 0.35f),
                                                Color.Transparent,
                                                Color(0xFF5E5CE6).copy(alpha = 0.30f)
                                            )
                                        )
                                    )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.25f))
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.img_album_fallback),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0A0A0E))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                                )
                            }
                            Column {
                                Text(
                                    text = "Vista previa en vivo",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                                Text(
                                    text = if (blurPercent == 0) "Fondo nítido (0%)" else "Desenfoque $blurPercent%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Slider(
                        value = blurPercent.toFloat(),
                        onValueChange = { value ->
                            TurntablePreferencesStore.setBackdropBlurPercent(context, value.roundToInt())
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = palette.controlFill
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slider_turntable_backdrop_blur")
                    )
                }

                SettingsHairlineDivider(58.dp)
                SettingsSwitchRow(
                    icon = Icons.Rounded.MotionPhotosAuto,
                    tileColor = Color(0xFFFF375F),
                    title = "Fondo animado",
                    subtitle = "Usa una versión suavizada de la portada animada como fondo",
                    checked = turntableSettings.animatedBackdropEnabled,
                    tag = "switch_turntable_animated_backdrop",
                    onCheckedChange = { TurntablePreferencesStore.setAnimatedBackdropEnabled(context, it) }
                )
                SettingsHairlineDivider(58.dp)
                SettingsSwitchRow(
                    icon = Icons.AutoMirrored.Rounded.RotateRight,
                    tileColor = Color(0xFFAF52DE),
                    title = "Girar el disco",
                    subtitle = "El brillo y los surcos giran suavemente al reproducir mientras la portada queda fija",
                    checked = turntableSettings.spinVinylOnPlay,
                    tag = "switch_turntable_spin_vinyl",
                    onCheckedChange = { TurntablePreferencesStore.setSpinVinylOnPlay(context, it) }
                )
                SettingsHairlineDivider(58.dp)
                SettingsSwitchRow(
                    icon = Icons.Rounded.GraphicEq,
                    tileColor = Color(0xFF0A84FF),
                    title = "Mostrar brazo",
                    subtitle = "Brazo metálico animado que se apoya sobre el disco al reproducir",
                    checked = turntableSettings.showTonearm,
                    tag = "switch_turntable_show_tonearm",
                    onCheckedChange = { TurntablePreferencesStore.setShowTonearm(context, it) }
                )
                SettingsHairlineDivider(58.dp)
                SettingsSwitchRow(
                    icon = Icons.Rounded.WaterDrop,
                    tileColor = Color(0xFF32ADE6),
                    title = "Cristal líquido en el reproductor",
                    subtitle = "Controles traslúcidos que refractan el fondo del reproductor",
                    checked = turntableSettings.liquidGlassInPlayerEnabled,
                    tag = "switch_turntable_liquid_glass",
                    onCheckedChange = { TurntablePreferencesStore.setLiquidGlassInPlayerEnabled(context, it) }
                )
                SettingsHairlineDivider(58.dp)
                SettingsSwitchRow(
                    icon = Icons.Rounded.Waves,
                    tileColor = Color(0xFF30D158),
                    title = "Barra de progreso en onda",
                    subtitle = "Trazo ondulado animado mientras la canción está en reproducción",
                    checked = turntableSettings.wavyProgressBarEnabled,
                    tag = "switch_turntable_wavy_progress",
                    onCheckedChange = { TurntablePreferencesStore.setWavyProgressBarEnabled(context, it) }
                )
            }
        }
    }
