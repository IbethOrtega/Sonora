package com.example.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AccountSessionEntity
import com.example.model.HomeFilterChip
import com.example.ui.components.GlassCard
import com.example.ui.components.SonoraLogoGlassBadge
import com.example.ui.components.sonoraLiquidGlassSurface
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.SonoraSuccess
import com.example.ui.theme.SonoraTheme

@Composable
internal fun YtmHomeHeader(
    accountSession: AccountSessionEntity?,
    accent: Color,
    showProfileMenu: Boolean,
    onShowProfileMenu: (Boolean) -> Unit,
    onOpenAuth: () -> Unit,
    onSyncLibrary: () -> Unit,
    onSignOut: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSpotifyImport: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val performanceMode = LocalPerformanceMode.current
    val palette = LocalSonoraPalette.current
    val glowPulse = if (performanceMode) {
        0.14f
    } else {
        val transition = rememberInfiniteTransition(label = "home_header_glow")
        val value by transition.animateFloat(
            initialValue = 0.10f,
            targetValue = 0.20f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "home_header_glow_alpha"
        )
        value
    }

    val profileInteraction = remember { MutableInteractionSource() }
    val profilePressed by profileInteraction.collectIsPressedAsState()
    val profileScale by animateFloatAsState(
        targetValue = if (profilePressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "home_profile_scale"
    )

    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!performanceMode) {
            Image(
                painter = painterResource(R.drawable.img_hero_listening),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = ColorFilter.colorMatrix(
                    ColorMatrix().apply { setToSaturation(0.0f) }
                ),
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (palette.isDark) 0.14f else 0.08f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = glowPulse),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.84f, size.height * 0.22f),
                                radius = size.width * 0.85f
                            )
                        )
                    }
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                if (palette.isDark) Color.Black.copy(alpha = 0.22f)
                                else palette.background.copy(alpha = 0.35f),
                                palette.background.copy(alpha = 0.68f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SonoraLogoGlassBadge()

                Box {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .graphicsLayer {
                                scaleX = profileScale
                                scaleY = profileScale
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = profileInteraction,
                                indication = LocalIndication.current
                            ) { onShowProfileMenu(true) }
                            .testTag("home_profile_menu_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .sonoraLiquidGlassSurface(
                                    shape = CircleShape,
                                    blurRadius = if (performanceMode) 0.dp else 14.dp,
                                    refractionHeight = 6.dp,
                                    refractionAmount = 10.dp,
                                    surfaceAlpha = 0.48f
                                )
                                .border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.55f),
                                            palette.hairline
                                        )
                                    ),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (accountSession != null && accountSession.avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = accountSession.avatarUrl,
                                    contentDescription = "Perfil de ${accountSession.accountName}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = "Perfil y ajustes",
                                    tint = if (accountSession != null) SonoraSuccess else palette.textPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        if (accountSession != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(3.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(SonoraSuccess)
                                    .border(1.5.dp, palette.background, CircleShape)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showProfileMenu,
                        onDismissRequest = { onShowProfileMenu(false) },
                        containerColor = palette.elevated,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(0.8.dp, palette.hairline),
                        modifier = Modifier
                            .width(268.dp)
                            .testTag("home_profile_popover_menu")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.controlFill)
                                    .border(0.8.dp, palette.hairline, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (accountSession != null && accountSession.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = accountSession.avatarUrl,
                                        contentDescription = accountSession.accountName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = null,
                                        tint = if (accountSession != null) SonoraSuccess else palette.textPrimary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = accountSession?.accountName ?: "Modo Invitado",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (accountSession != null) {
                                        accountSession.accountHandle.ifBlank { "Cuenta de Google conectada" }
                                    } else {
                                        "Conecta tu perfil de Google"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (accountSession != null) SonoraSuccess else palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(
                            color = palette.hairline,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (accountSession == null) {
                                        "Iniciar sesión con Google"
                                    } else {
                                        "Cambiar perfil de Google"
                                    },
                                    color = palette.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = accent
                                )
                            },
                            onClick = {
                                onShowProfileMenu(false)
                                onOpenAuth()
                            },
                            modifier = Modifier.testTag("profile_menu_switch_account")
                        )

                        if (accountSession != null) {
                            DropdownMenuItem(
                                text = { Text("Sincronizar biblioteca", color = palette.textPrimary) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        tint = palette.textPrimary
                                    )
                                },
                                onClick = {
                                    onShowProfileMenu(false)
                                    onSyncLibrary()
                                },
                                modifier = Modifier.testTag("profile_menu_sync")
                            )
                            DropdownMenuItem(
                                text = { Text("Cerrar sesión", color = palette.accentOnSurface) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = null,
                                        tint = palette.accentOnSurface
                                    )
                                },
                                onClick = {
                                    onShowProfileMenu(false)
                                    onSignOut()
                                },
                                modifier = Modifier.testTag("profile_menu_signout")
                            )
                        }

                        DropdownMenuItem(
                            text = { Text("Mi biblioteca", color = palette.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = palette.textPrimary
                                )
                            },
                            onClick = {
                                onShowProfileMenu(false)
                                onOpenLibrary()
                            },
                            modifier = Modifier.testTag("profile_menu_library")
                        )

                        DropdownMenuItem(
                            text = { Text("Importar de Spotify", color = palette.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryAdd,
                                    contentDescription = null,
                                    tint = Color(0xFF1DB954)
                                )
                            },
                            onClick = {
                                onShowProfileMenu(false)
                                onOpenSpotifyImport()
                            },
                            modifier = Modifier.testTag("profile_menu_spotify")
                        )

                        HorizontalDivider(
                            color = palette.hairline,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Ajustes y calidad de audio",
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Ajustes",
                                    tint = palette.accentOnSurface
                                )
                            },
                            onClick = {
                                onShowProfileMenu(false)
                                onOpenSettings()
                            },
                            modifier = Modifier.testTag("profile_menu_settings_button")
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Inicio",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp
                    ),
                    color = palette.textPrimary
                )
                Text(
                    text = if (accountSession != null) {
                        val firstName = accountSession.accountName.trim().substringBefore(" ")
                        if (firstName.isNotEmpty()) "Hola, $firstName" else "Hola"
                    } else {
                        "Para ti"
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_greeting_text")
                )
            }
        }
    }
}

@Composable
internal fun MoodChipsStrip(
    chips: List<HomeFilterChip>,
    accent: Color,
    onSelectChip: (HomeFilterChip) -> Unit
) {
    val palette = LocalSonoraPalette.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(top = 12.dp)
            .testTag("home_mood_chips")
    ) {
        items(chips, key = { "chip_${it.title}" }, contentType = { "mood_chip" }) { chip ->
            val selected = chip.isSelected
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (pressed) 0.94f else 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                label = "mood_chip_scale"
            )
            val containerColor by animateColorAsState(
                targetValue = if (selected) {
                    accent.copy(alpha = if (palette.isDark) 0.24f else 0.16f)
                } else {
                    palette.surface
                },
                animationSpec = tween(220),
                label = "mood_chip_bg"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) accent.copy(alpha = 0.62f) else palette.hairline,
                animationSpec = tween(220),
                label = "mood_chip_border"
            )
            val borderWidth by animateDpAsState(
                targetValue = if (selected) 1.dp else 0.6.dp,
                animationSpec = tween(220),
                label = "mood_chip_bw"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) palette.accentOnSurface else palette.textPrimary,
                animationSpec = tween(220),
                label = "mood_chip_text"
            )
            Surface(
                onClick = { onSelectChip(chip) },
                interactionSource = interactionSource,
                shape = RoundedCornerShape(50),
                color = containerColor,
                border = BorderStroke(borderWidth, borderColor),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .testTag("home_mood_chip_${chip.title}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 17.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = chip.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun LikedSongsQuickAccessCard(
    likedCount: Int,
    accent: Color,
    onClick: () -> Unit
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "liked_card_scale"
    )
    val tileTop = remember(palette.buttonAccent) { lerp(palette.buttonAccent, Color.White, 0.24f) }
    val tileBottom = remember(palette.buttonAccent) { lerp(palette.buttonAccent, Color.Black, 0.22f) }
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(palette.surface)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.buttonAccent.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.5f),
                        radius = size.width * 0.65f
                    )
                )
            }
            .border(BorderStroke(0.7.dp, palette.hairline), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .testTag("home_liked_songs_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(tileTop, palette.buttonAccent, tileBottom)
                        )
                    )
                    .border(0.6.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tus Me gusta",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary
                )
                Text(
                    text = if (likedCount > 0) "$likedCount canciones guardadas" else "Tu biblioteca de favoritas",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.controlFill.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Abrir Tus Me gusta",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun HomeRefreshErrorBanner(
    message: String,
    accent: Color,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSonoraPalette.current
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("home_refresh_error_banner"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(
                    text = "Reintentar",
                    color = palette.accentOnSurface,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cerrar aviso",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Preview(
    name = "YtmHomeHeader fontScale 1.3",
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF0A0A0E
)
@Composable
private fun YtmHomeHeaderLargeFontLongNamePreview() {
    SonoraTheme {
        YtmHomeHeader(
            accountSession = AccountSessionEntity(
                cookies = "preview_cookie",
                accountName = "Maximiliano Alejandro Hernández",
                accountHandle = "@maximiliano"
            ),
            accent = LocalSonoraAccent.current,
            showProfileMenu = false,
            onShowProfileMenu = {},
            onOpenAuth = {},
            onSyncLibrary = {},
            onSignOut = {},
            onOpenLibrary = {},
            onOpenSpotifyImport = {},
            onOpenSettings = {}
        )
    }
}
