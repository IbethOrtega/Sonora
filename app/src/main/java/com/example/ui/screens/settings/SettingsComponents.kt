package com.example.ui.screens.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppIconVariant
import com.example.model.GlassStyle
import com.example.ui.components.GlassCard
import com.example.ui.components.SonoraIosSwitch
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraGlassStyle
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.applyAccentBrightness
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

fun Modifier.settingsCardEntrance(index: Int = 0): Modifier = composed {
    val performanceMode = LocalPerformanceMode.current
    if (performanceMode) return@composed this

    val progress = remember(index) { Animatable(0f) }
    LaunchedEffect(index) {
        val staggerMs = (index.coerceIn(0, 8) * 32L)
        if (staggerMs > 0L) delay(staggerMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
        )
    }
    val p = progress.value
    this.graphicsLayer {
        alpha = p
        translationY = (1f - p) * 22f
        val s = 0.965f + (0.035f * p)
        scaleX = s
        scaleY = s
    }
}

@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    accentGlow: Color? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val palette = LocalSonoraPalette.current
    val glassStyle = LocalSonoraGlassStyle.current
    val shape = RoundedCornerShape(24.dp)
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = shape,
        borderWidth = 0.65.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (glassStyle == GlassStyle.LIQUID) {
                        Modifier.drawBehind {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (palette.isDark) 0.055f else 0.35f),
                                        Color.Transparent
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.45f
                                )
                            )
                            if (accentGlow != null) {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accentGlow.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.12f, size.height * 0.15f),
                                        radius = size.width * 0.72f
                                    )
                                )
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun SettingsSectionTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    val accent = LocalSonoraPalette.current.accentOnSurface
    Row(
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.85f))
        )
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                letterSpacing = 1.05.sp
            ),
            color = LocalSonoraPalette.current.textSecondary
        )
    }
}

@Composable
fun SettingsHairlineDivider(
    startPadding: Dp = 16.dp,
    endPadding: Dp = 16.dp
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startPadding, end = endPadding),
        thickness = 0.5.dp,
        color = LocalSonoraPalette.current.hairline
    )
}

@Composable
fun SettingsIconTile(
    icon: ImageVector,
    tileColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp
) {
    val topHighlight = remember(tileColor) { lerp(tileColor, Color.White, 0.24f) }
    val bottomShade = remember(tileColor) { lerp(tileColor, Color.Black, 0.20f) }
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(topHighlight, tileColor, bottomShade)
                )
            )
            .border(0.6.dp, Color.White.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun SettingsBentoCard(
    icon: ImageVector,
    tileColor: Color,
    title: String,
    subtitle: String,
    valueText: String? = null,
    badgeText: String? = null,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "bento_card_scale"
    )
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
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
                            tileColor.copy(alpha = if (palette.isDark) 0.20f else 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.16f),
                        radius = size.width * 0.95f
                    )
                )
            }
            .border(
                BorderStroke(0.75.dp, palette.hairline),
                shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(14.dp)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconTile(
                    icon = icon,
                    tileColor = tileColor,
                    size = 40.dp,
                    iconSize = 21.dp
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.20f),
                        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.accentOnSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(palette.controlFill.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Abrir $title",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!valueText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.elevated.copy(alpha = 0.85f),
                    border = BorderStroke(0.5.dp, palette.hairline)
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsMenuCard(
    icon: ImageVector,
    tileColor: Color,
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    badgeText: String? = null,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "menu_card_scale"
    )
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(palette.surface)
            .drawBehind {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            tileColor.copy(alpha = if (palette.isDark) 0.13f else 0.08f),
                            Color.Transparent
                        ),
                        startX = 0f,
                        endX = size.width * 0.48f
                    )
                )
            }
            .border(BorderStroke(0.65.dp, palette.hairline), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 13.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconTile(
                icon = icon,
                tileColor = tileColor,
                size = 38.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accent.copy(alpha = 0.22f),
                            border = BorderStroke(0.5.dp, accent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.accentOnSurface,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!valueText.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = palette.elevated,
                    border = BorderStroke(0.5.dp, palette.hairline)
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.controlFill.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Abrir $title",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
fun SettingsSwitchCard(
    icon: ImageVector,
    tileColor: Color,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "switch_card_scale"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = if (checked) tileColor.copy(alpha = 0.55f) else palette.hairline,
        animationSpec = tween(240),
        label = "switch_card_border"
    )
    val animatedGlowAlpha by animateFloatAsState(
        targetValue = if (checked) (if (palette.isDark) 0.16f else 0.10f) else 0f,
        animationSpec = tween(240),
        label = "switch_card_glow"
    )
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(palette.surface)
            .drawBehind {
                if (animatedGlowAlpha > 0.005f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                tileColor.copy(alpha = animatedGlowAlpha),
                                Color.Transparent
                            ),
                            startX = 0f,
                            endX = size.width * 0.75f
                        )
                    )
                }
            }
            .border(BorderStroke(0.8.dp, animatedBorderColor), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconTile(
                icon = icon,
                tileColor = tileColor,
                size = 38.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            SonoraIosSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(tag)
            )
        }
    }
}

@Composable
fun SettingsSubmenuRow(
    icon: ImageVector,
    tileColor: Color,
    title: String,
    valueText: String? = null,
    subtitle: String? = null,
    badgeText: String? = null,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.982f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "submenu_row_scale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(icon = icon, tileColor = tileColor)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.accentOnSurface,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!valueText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Abrir $title",
            tint = palette.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun SettingsSwitchRow(
    icon: ImageVector,
    tileColor: Color,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "switch_row_scale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(icon = icon, tileColor = tileColor)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        SonoraIosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
fun SettingsActionRow(
    icon: ImageVector,
    tileColor: Color,
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.982f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "action_row_scale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconTile(icon = icon, tileColor = tileColor)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
        if (!valueText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun SettingsRadioOptionRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalSonoraPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.982f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "radio_row_scale"
    )
    val rowBg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = if (palette.isDark) 0.11f else 0.08f) else Color.Transparent,
        animationSpec = tween(220),
        label = "radio_row_bg"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(rowBg)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 11.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = palette.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = scaleIn(spring(dampingRatio = 0.65f)) + fadeIn(tween(180)),
                exit = scaleOut(tween(140)) + fadeOut(tween(140))
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Seleccionado",
                        tint = palette.accentOnSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SwaveAppIconPreview(
    variant: AppIconVariant,
    modifier: Modifier = Modifier
) {
    val bgTopLeft = Color(variant.bgHex)
    val bgBottomRight = Color(
        red = bgTopLeft.red * 0.42f,
        green = bgTopLeft.green * 0.42f,
        blue = bgTopLeft.blue * 0.42f,
        alpha = 1f
    )
    val satTone = Color(variant.discHex)
    val lightTone = Color(variant.waveHex)
    Box(
        modifier = modifier.clip(RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = minOf(w, h)
            val center = Offset(w / 2f, h / 2f)

            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(bgTopLeft, bgBottomRight),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(satTone.copy(alpha = 0.16f), Color.Transparent),
                    center = center,
                    radius = minDim * 0.62f
                )
            )
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.04f), Color.Transparent),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.68f, h * 0.68f)
                )
            )

            val outerRadius = minDim * 0.35f
            val strokeW = minDim * 0.08f
            val ringCenterRadius = outerRadius - strokeW / 2f
            val innerRadius = outerRadius - strokeW
            val innerDiameter = innerRadius * 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.58f to Color.Transparent,
                        0.80f to satTone.copy(alpha = 0.28f),
                        0.93f to satTone.copy(alpha = 0.10f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius + minDim * 0.085f
                ),
                radius = outerRadius + minDim * 0.085f,
                center = center
            )

            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.095f),
                        Color.White.copy(alpha = 0.06f),
                        Color.White.copy(alpha = 0.02f)
                    ),
                    startY = center.y - innerRadius,
                    endY = center.y + innerRadius
                ),
                radius = innerRadius,
                center = center
            )
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)),
                    startY = center.y - innerRadius * 0.1f,
                    endY = center.y + innerRadius
                ),
                radius = innerRadius,
                center = center
            )

            drawCircle(
                color = Color.Black.copy(alpha = 0.24f),
                radius = ringCenterRadius,
                center = Offset(center.x, center.y + minDim * 0.01f),
                style = Stroke(width = strokeW)
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(lightTone, satTone),
                    start = Offset(center.x - outerRadius, center.y - outerRadius),
                    end = Offset(center.x + outerRadius, center.y + outerRadius)
                ),
                radius = ringCenterRadius,
                center = center,
                style = Stroke(width = strokeW)
            )

            val rimRadius = outerRadius - minDim * 0.008f
            drawArc(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.65f),
                        Color.White.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    startX = center.x - rimRadius,
                    endX = center.x + rimRadius
                ),
                startAngle = 205f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(center.x - rimRadius, center.y - rimRadius),
                size = Size(rimRadius * 2f, rimRadius * 2f),
                style = Stroke(width = maxOf(1f, minDim * 0.012f), cap = StrokeCap.Round)
            )

            val barRatios = floatArrayOf(0.30f, 0.50f, 0.72f, 1.00f, 0.72f, 0.50f, 0.30f)
            val maxBarH = innerDiameter * 0.60f
            val barW = minDim * (2.6f / 72f)
            val barSpacing = minDim * (4.2f / 72f)
            val cornerRadius = CornerRadius(barW / 2f, barW / 2f)

            barRatios.forEachIndexed { idx, ratio ->
                val bx = center.x + (idx - 3) * barSpacing
                val bh = maxBarH * ratio
                val top = center.y - bh / 2f
                val bot = center.y + bh / 2f
                val left = bx - barW / 2f

                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.20f),
                    topLeft = Offset(left, top + minDim * 0.009f),
                    size = Size(barW, bh),
                    cornerRadius = cornerRadius
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.90f),
                        0.42f to lightTone.copy(alpha = 0.92f),
                        1.0f to satTone,
                        startY = top,
                        endY = bot
                    ),
                    topLeft = Offset(left, top),
                    size = Size(barW, bh),
                    cornerRadius = cornerRadius
                )
                val hlW = barW * 0.42f
                val hlH = maxOf(barW, bh * 0.58f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.38f), Color.Transparent),
                        startY = top + barW * 0.2f,
                        endY = top + barW * 0.2f + hlH
                    ),
                    topLeft = Offset(bx - barW * 0.26f, top + barW * 0.2f),
                    size = Size(hlW, hlH),
                    cornerRadius = CornerRadius(hlW / 2f, hlW / 2f)
                )
            }

            drawRoundRect(
                color = Color.White.copy(alpha = 0.12f),
                topLeft = Offset(0.5f, 0.5f),
                size = Size(w - 1f, h - 1f),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                style = Stroke(width = 1f)
            )
        }
    }
}

fun applyAppIconVariantSafely(context: Context, variant: AppIconVariant) {
    runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val mainComponent = ComponentName(pkg, "com.example.MainActivity")
        val aliases = AppIconVariant.entries.filter { it != AppIconVariant.EMERALD }
        if (variant == AppIconVariant.EMERALD) {
            pm.setComponentEnabledSetting(
                mainComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            aliases.forEach { entry ->
                runCatching {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, entry.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        } else {
            val targetExists = runCatching {
                pm.getActivityInfo(ComponentName(pkg, variant.aliasClassName), PackageManager.MATCH_DISABLED_COMPONENTS)
            }.isSuccess
            if (!targetExists) return@runCatching
            aliases.forEach { entry ->
                val state = if (entry == variant) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, entry.aliasClassName),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
            pm.setComponentEnabledSetting(
                mainComponent,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}

@Composable
fun ColorSpectrumSlider(
    currentColor: Color,
    onColorSelected: (Color) -> Unit,
    modifier: Modifier = Modifier,
    brightness: Float? = null,
    onBrightnessChange: ((Float) -> Unit)? = null
) {
    val palette = LocalSonoraPalette.current
    val spectrumColors = remember {
        listOf(
            Color(0xFFFF2D55),
            Color(0xFFFF6B4A),
            Color(0xFFFFB300),
            Color(0xFF30D158),
            Color(0xFF1DB954),
            Color(0xFF32D7E8),
            Color(0xFF0A84FF),
            Color(0xFF7B61FF),
            Color(0xFFBF5AF2),
            Color(0xFFFF375F)
        )
    }

    var widthPx by remember { mutableIntStateOf(1) }
    var brightnessWidthPx by remember { mutableIntStateOf(1) }
    val thumbSize = 24.dp
    val thumbSizePx = with(LocalDensity.current) { thumbSize.toPx() }
    val horizontalPadPx = with(LocalDensity.current) { 5.dp.toPx() }
    val initialFraction = remember(currentColor) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(currentColor.toArgb(), hsv)
        (hsv[0] / 360f).coerceIn(0f, 1f)
    }
    var thumbFraction by remember { mutableFloatStateOf(initialFraction) }
    LaunchedEffect(initialFraction) {
        thumbFraction = initialFraction
    }

    val activeBrightness = (brightness ?: 0.94f).coerceIn(0.35f, 0.98f)

    fun pickAt(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        thumbFraction = clamped
        val hue = clamped * 360f
        val hsvColor = Color.hsv(hue = hue, saturation = 0.85f, value = activeBrightness)
        onColorSelected(hsvColor)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(spectrumColors))
                .border(0.5.dp, palette.hairline, RoundedCornerShape(50))
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        pickAt(offset.x / widthPx.toFloat())
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        pickAt(change.position.x / widthPx.toFloat())
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val travelPx = (widthPx - thumbSizePx - horizontalPadPx * 2f).coerceAtLeast(0f)
            val offsetX = (horizontalPadPx + thumbFraction * travelPx).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX, 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(currentColor)
                    .border(2.5.dp, Color.White, CircleShape)
            )
        }

        if (brightness != null && onBrightnessChange != null) {
            val dimColor = applyAccentBrightness(currentColor, 0.35f)
            val brightColor = applyAccentBrightness(currentColor, 0.98f)
            val bFraction = ((activeBrightness - 0.35f) / (0.98f - 0.35f)).coerceIn(0f, 1f)
            fun pickBrightness(fraction: Float) {
                val clamped = fraction.coerceIn(0f, 1f)
                val target = 0.35f + clamped * (0.98f - 0.35f)
                onBrightnessChange(target)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Brillo del acento",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )
                    Text(
                        text = "${(bFraction * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentOnSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(dimColor, brightColor)))
                        .border(0.5.dp, palette.hairline, RoundedCornerShape(50))
                        .onSizeChanged { brightnessWidthPx = it.width.coerceAtLeast(1) }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                pickBrightness(offset.x / brightnessWidthPx.toFloat())
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                pickBrightness(change.position.x / brightnessWidthPx.toFloat())
                            }
                        }
                        .testTag("custom_accent_brightness_slider"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val bTravelPx = (brightnessWidthPx - thumbSizePx - horizontalPadPx * 2f).coerceAtLeast(0f)
                    val bOffsetX = (horizontalPadPx + bFraction * bTravelPx).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(bOffsetX, 0) }
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(applyAccentBrightness(currentColor, activeBrightness))
                            .border(2.5.dp, Color.White, CircleShape)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Desliza para elegir tono y brillo personalizados",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(currentColor)
                    .border(1.dp, palette.hairline, CircleShape)
            )
        }
    }
}
