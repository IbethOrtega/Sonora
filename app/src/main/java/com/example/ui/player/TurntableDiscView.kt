package com.example.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.CanvasArtwork
import com.example.model.Track
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.CoverGradientSpec
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.TabularTimerTextStyle
import com.example.ui.theme.computeDynamicCanvasColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val DecelerationEasing = CubicBezierEasing(0.18f, 0.72f, 0.32f, 1.0f)
private const val VINYL_DEGREES_PER_SECOND = 18f // 360 deg / 20s

@Composable
fun TurntableDiscView(
    track: Track,
    canvasArtwork: CanvasArtwork?,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    coverGradient: CoverGradientSpec,
    isPlaying: Boolean,
    isPlayerActive: Boolean,
    animatedArtworkEnabled: Boolean,
    allowMobileData: Boolean,
    spinVinylOnPlay: Boolean,
    showTonearm: Boolean,
    motionDirection: PlayerMotionDirection,
    reducedMotion: Boolean,
    onSeekTo: (Long) -> Unit,
    onActiveVideoStateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isPreviewMode: Boolean = false,
    previewHasAnimatedCover: Boolean = false
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isLifecycleStarted = true
                Lifecycle.Event.ON_STOP -> isLifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val livePosMs by positionMsFlow.collectAsStateWithLifecycle()
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val liveFraction = (livePosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val progressFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else livePosMs

    // Vinyl spin physics: 1 turn per 20s while playing, smooth 600ms deceleration when paused
    val spinAnim = remember { Animatable(0f) }
    val shouldSpin = isPlaying && spinVinylOnPlay && isLifecycleStarted && !reducedMotion
    var wasSpinning by remember { mutableStateOf(false) }
    LaunchedEffect(shouldSpin, reducedMotion) {
        if (reducedMotion) {
            wasSpinning = false
            return@LaunchedEffect
        }
        if (shouldSpin) {
            wasSpinning = true
            val startDeg = spinAnim.value % 360f
            spinAnim.snapTo(startDeg)
            spinAnim.animateTo(
                targetValue = startDeg + 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 20_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
        } else if (wasSpinning) {
            wasSpinning = false
            // Smooth 600ms deceleration coast when pausing
            val currentDeg = spinAnim.value % 360f
            spinAnim.snapTo(currentDeg)
            spinAnim.animateTo(
                targetValue = currentDeg + 5.4f,
                animationSpec = tween(durationMillis = 600, easing = DecelerationEasing)
            )
        }
    }

    val tonearmLiftShadow by animateDpAsState(
        targetValue = if (isPlaying) 4.dp else 10.dp,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 400, easing = FastOutSlowInEasing),
        label = "tonearm_lift_shadow"
    )
    val tonearmTargetDeg = if (isPlaying) 21f + (progressFraction * 9f) else -5f
    val tonearmAngleDeg by animateFloatAsState(
        targetValue = tonearmTargetDeg,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 400, easing = FastOutSlowInEasing),
        label = "tonearm_swing_angle"
    )

    Column(
        modifier = modifier.testTag("turntable_disc_section"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.weight(1f, fill = false),
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            // ~80% of available width, clamped so disc + 22dp ring never overflow compact portrait viewports
            val discDiameter: Dp = remember(maxWidth, maxHeight) {
                val widthTarget = maxWidth * 0.80f
                val heightBudget = (maxHeight - 22.dp).coerceAtLeast(36.dp)
                minOf(widthTarget, heightBudget).coerceIn(36.dp, 360.dp)
            }
            val ringDiameter: Dp = discDiameter + 22.dp

            val ringRadiusPx = with(density) { (ringDiameter / 2f).toPx() }
            val discRadiusPx = with(density) { (discDiameter / 2f).toPx() }

            fun angleFractionFromOffset(offset: Offset, boxSizePx: Int): Float? {
                val cx = boxSizePx / 2f
                val cy = boxSizePx / 2f
                val dx = offset.x - cx
                val dy = offset.y - cy
                val dist = hypot(dx, dy)
                // Accept touch along the outer disc rim & progress ring band
                if (dist < discRadiusPx * 0.72f || dist > ringRadiusPx + with(density) { 28.dp.toPx() }) {
                    return null
                }
                val rawDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                val cwFromTop = ((rawDeg + 90f) + 360f) % 360f
                return (cwFromTop / 360f).coerceIn(0f, 1f)
            }

            Box(
                modifier = Modifier
                    .size(ringDiameter)
                    .pointerInput(safeDuration, ringRadiusPx, discRadiusPx) {
                        detectTapGestures { offset ->
                            val frac = angleFractionFromOffset(offset, size.width) ?: return@detectTapGestures
                            onSeekTo((frac * safeDuration).toLong())
                        }
                    }
                    .pointerInput(safeDuration, ringRadiusPx, discRadiusPx) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val frac = angleFractionFromOffset(startOffset, size.width)
                                if (frac != null) {
                                    isScrubbing = true
                                    scrubFraction = frac
                                }
                            },
                            onDrag = { change, _ ->
                                if (isScrubbing) {
                                    change.consume()
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dx = change.position.x - cx
                                    val dy = change.position.y - cy
                                    val rawDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                                    scrubFraction = (((rawDeg + 90f) + 360f) % 360f / 360f).coerceIn(0f, 1f)
                                }
                            },
                            onDragEnd = {
                                if (isScrubbing) {
                                    onSeekTo((scrubFraction * safeDuration).toLong())
                                    isScrubbing = false
                                }
                            },
                            onDragCancel = {
                                isScrubbing = false
                            }
                        )
                    }
                    .semantics {
                        contentDescription = "Disco tocadiscos y anillo de progreso"
                    }
                    .testTag("turntable_progress_ring"),
                contentAlignment = Alignment.Center
            ) {
                // 1. Soft drop shadow underneath the disc + Circular Progress Ring + Glowing Knob
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val ringRadius = (size.minDimension / 2f) - 8.dp.toPx()
                    val discRadius = discRadiusPx.coerceAtMost(ringRadius - 10.dp.toPx())

                    // Soft projected drop shadow below the disc
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.56f),
                                Color.Black.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(center.x, center.y + 12.dp.toPx()),
                            radius = discRadius * 1.12f
                        ),
                        center = Offset(center.x, center.y + 12.dp.toPx()),
                        radius = discRadius * 1.12f
                    )

                    // Thin background track ring
                    val strokePx = if (isScrubbing) 4.5.dp.toPx() else 3.dp.toPx()
                    drawCircle(
                        color = coverGradient.trackBarTint,
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = strokePx)
                    )

                    // Active gradient sweep progress arc starting at 12 o'clock (-90°)
                    val sweep = (progressFraction * 360f).coerceIn(0f, 360f)
                    if (sweep > 0.5f) {
                        rotate(degrees = -90f, pivot = center) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        coverGradient.artistTint.copy(alpha = 0.72f),
                                        coverGradient.progressTint,
                                        coverGradient.activeStarTint,
                                        coverGradient.progressTint
                                    ),
                                    center = center
                                ),
                                startAngle = 0f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                                size = Size(ringRadius * 2f, ringRadius * 2f),
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Glowing knob at the current progress tip
                    val knobAngleRad = ((progressFraction * 360f) - 90f) * (PI / 180.0)
                    val knobCenter = Offset(
                        x = center.x + (ringRadius * cos(knobAngleRad)).toFloat(),
                        y = center.y + (ringRadius * sin(knobAngleRad)).toFloat()
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                coverGradient.activeStarTint.copy(alpha = 0.62f),
                                coverGradient.activeStarTint.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = knobCenter,
                            radius = if (isScrubbing) 14.dp.toPx() else 11.dp.toPx()
                        ),
                        center = knobCenter,
                        radius = if (isScrubbing) 14.dp.toPx() else 11.dp.toPx()
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (isScrubbing) 5.5.dp.toPx() else 4.2.dp.toPx(),
                        center = knobCenter
                    )
                }

                // 2. Full-Cover Disc (100% surface filled with static cover or square animated video, NEVER rotating)
                Box(
                    modifier = Modifier
                        .size(discDiameter)
                        .clip(CircleShape)
                        .testTag("turntable_vinyl_disc"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("turntable_full_cover_surface"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPreviewMode) {
                            Image(
                                painter = painterResource(R.drawable.img_album_fallback),
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (previewHasAnimatedCover) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    coverGradient.activeStarTint.copy(alpha = 0.28f)
                                                )
                                            )
                                        )
                                )
                            }
                        } else {
                            PlayerSkipMotion(
                                targetState = track,
                                direction = motionDirection,
                                reducedMotion = reducedMotion,
                                modifier = Modifier.fillMaxSize()
                            ) { animTrack ->
                                CanvasArtworkPlayer(
                                    track = animTrack,
                                    canvasArtwork = if (animTrack.videoId == track.videoId) canvasArtwork else null,
                                    animatedArtworkEnabled = animatedArtworkEnabled,
                                    allowMobileData = allowMobileData,
                                    preferPortrait = false, // Prefer motionDetailSquare; vertical crops center cleanly
                                    isPlaying = isPlaying,
                                    isPlayerActive = isPlayerActive,
                                    ambientPrimary = coverGradient.topColor,
                                    showStaticFallback = true,
                                    cornerRadius = 0.dp,
                                    showBorder = false,
                                    showShadow = false,
                                    fadeBottomFraction = 0f,
                                    pauseDarkenAlpha = 0f,
                                    circularClip = true,
                                    onActiveVideoStateChanged = { ready ->
                                        if (animTrack.videoId == track.videoId) {
                                            onActiveVideoStateChanged(ready)
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    // 3. Rotating Vinyl Overlay ONLY (fine 3%-6% concentric grooves + conical specular sheen)
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = spinAnim.value % 360f }
                            .testTag("turntable_rotating_grooves_overlay")
                    ) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension / 2f
                        val innerStart = (radius * 0.14f).coerceAtLeast(14.dp.toPx())
                        val outerEnd = (radius - 4.dp.toPx()).coerceAtLeast(innerStart + 8f)

                        // Fine concentric vinyl grooves (3% to 6% white) over the cover
                        val grooveCount = 24
                        val grooveSpan = (outerEnd - innerStart).coerceAtLeast(1f)
                        for (i in 1..grooveCount) {
                            val t = i.toFloat() / grooveCount.toFloat()
                            val r = innerStart + grooveSpan * t
                            val alpha = when {
                                i % 6 == 0 -> 0.06f
                                i % 2 == 0 -> 0.045f
                                else -> 0.03f
                            }
                            drawCircle(
                                color = Color.White.copy(alpha = alpha),
                                radius = r,
                                center = center,
                                style = Stroke(width = 0.7.dp.toPx())
                            )
                        }

                        // Soft conical specular sheen rotating over the cover
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colorStops = arrayOf(
                                    0.00f to Color.Transparent,
                                    0.10f to Color.White.copy(alpha = 0.11f),
                                    0.22f to Color.Transparent,
                                    0.50f to Color.Transparent,
                                    0.60f to Color.White.copy(alpha = 0.11f),
                                    0.72f to Color.Transparent,
                                    1.00f to Color.Transparent
                                ),
                                center = center
                            ),
                            radius = radius - 1.dp.toPx(),
                            center = center
                        )
                    }

                    // 4. Non-rotating thin dark outer rim + upper glass rim highlight
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)

                        // Thin dark outer rim
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.56f),
                            radius = radius - 1.dp.toPx(),
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.14f),
                            radius = radius - 0.6.dp.toPx(),
                            center = center,
                            style = Stroke(width = 0.75.dp.toPx())
                        )

                        // Upper specular reflection arc
                        drawArc(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.34f),
                                    Color.White.copy(alpha = 0.20f),
                                    Color.Transparent
                                )
                            ),
                            startAngle = 210f,
                            sweepAngle = 120f,
                            useCenter = false,
                            topLeft = Offset(1.5.dp.toPx(), 1.5.dp.toPx()),
                            size = Size((radius - 1.5.dp.toPx()) * 2f, (radius - 1.5.dp.toPx()) * 2f),
                            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // 5. Small metallic center spindle hole
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFFE7EBF3).copy(alpha = 0.85f),
                                        Color(0xFF7D8391).copy(alpha = 0.85f),
                                        Color(0xFFD5DAE5).copy(alpha = 0.85f)
                                    )
                                )
                            )
                            .border(0.75.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            .testTag("turntable_spindle_hole"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0A0A0E))
                                .border(0.5.dp, Color.Black.copy(alpha = 0.70f), CircleShape)
                        )
                    }
                }

                // 6. Optional Turntable Tonearm drawn via Canvas (400 ms smooth swing play/pause)
                if (showTonearm) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("turntable_tonearm")
                    ) {
                        val pivot = Offset(x = size.width * 0.90f, y = size.height * 0.14f)
                        val shadowShift = tonearmLiftShadow.toPx() * 0.45f
                        val armLen = size.minDimension * 0.46f
                        val counterLen = size.minDimension * 0.085f

                        rotate(degrees = tonearmAngleDeg, pivot = pivot) {
                            val elbow = Offset(pivot.x - armLen * 0.06f, pivot.y + armLen * 0.68f)
                            val tip = Offset(elbow.x - armLen * 0.20f, elbow.y + armLen * 0.30f)
                            val counterEnd = Offset(pivot.x + counterLen * 0.06f, pivot.y - counterLen)

                            val shadowPath = Path().apply {
                                moveTo(counterEnd.x, counterEnd.y + shadowShift)
                                lineTo(pivot.x, pivot.y + shadowShift)
                                lineTo(elbow.x, elbow.y + shadowShift)
                                lineTo(tip.x, tip.y + shadowShift)
                            }
                            drawPath(
                                path = shadowPath,
                                color = Color.Black.copy(alpha = if (isPlaying) 0.40f else 0.26f),
                                style = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round)
                            )

                            // Counterweight cylinder behind pivot
                            drawLine(
                                color = Color(0xFF565B68),
                                start = pivot,
                                end = counterEnd,
                                strokeWidth = 8.dp.toPx(),
                                cap = StrokeCap.Round
                            )

                            // Metallic tonearm tube
                            val armPath = Path().apply {
                                moveTo(pivot.x, pivot.y)
                                lineTo(elbow.x, elbow.y)
                                lineTo(tip.x, tip.y)
                            }
                            drawPath(
                                path = armPath,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFFE9EDF5),
                                        Color(0xFF9EA6B8),
                                        Color(0xFFDDE3EE)
                                    ),
                                    start = pivot,
                                    end = tip
                                ),
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                            )

                            // Headshell + stylus accent at tip
                            drawLine(
                                color = Color(0xFF2B2E38),
                                start = Offset(
                                    x = elbow.x + (tip.x - elbow.x) * 0.56f,
                                    y = elbow.y + (tip.y - elbow.y) * 0.56f
                                ),
                                end = tip,
                                strokeWidth = 7.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = coverGradient.activeStarTint,
                                radius = 2.6.dp.toPx(),
                                center = tip
                            )
                        }

                        // Gimbal pivot base ring
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.45f),
                            radius = 15.dp.toPx(),
                            center = Offset(pivot.x, pivot.y + 2.dp.toPx())
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF555B68), Color(0xFF23262E)),
                                center = pivot,
                                radius = 14.dp.toPx()
                            ),
                            radius = 14.dp.toPx(),
                            center = pivot
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.25f),
                            radius = 13.5.dp.toPx(),
                            center = pivot,
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawCircle(
                            color = Color(0xFFDDE3EE),
                            radius = 4.5.dp.toPx(),
                            center = pivot
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Timestamp readout directly beneath the turntable ring ("2:36 / 4:48")
        Text(
            text = "${formatTimeMs(displayPosMs)} / ${formatTimeMs(safeDuration)}",
            style = TabularTimerTextStyle,
            color = coverGradient.artistTint.copy(alpha = 0.90f),
            modifier = Modifier
                .padding(bottom = 2.dp)
                .testTag("turntable_time_readout")
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0810, widthDp = 390, heightDp = 440)
@Composable
private fun TurntablePlayingStaticPreview() {
    SonoraTheme {
        val pos = remember { MutableStateFlow(156_000L) }
        val gradient = remember { computeDynamicCanvasColors(0xFF3E6C9C.toInt()) }
        TurntableDiscView(
            track = Track(videoId = "p1", title = "Style (Taylor's Version)", artist = "Taylor Swift", album = "1989 (Taylor's Version)"),
            canvasArtwork = null,
            positionMsFlow = pos,
            durationMs = 288_000L,
            coverGradient = gradient,
            isPlaying = true,
            isPlayerActive = true,
            animatedArtworkEnabled = false,
            allowMobileData = true,
            spinVinylOnPlay = true,
            showTonearm = true,
            motionDirection = PlayerMotionDirection.NEXT,
            reducedMotion = false,
            onSeekTo = {},
            onActiveVideoStateChanged = {},
            isPreviewMode = true,
            previewHasAnimatedCover = false
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0810, widthDp = 390, heightDp = 440)
@Composable
private fun TurntablePausedStaticPreview() {
    SonoraTheme {
        val pos = remember { MutableStateFlow(82_000L) }
        val gradient = remember { computeDynamicCanvasColors(0xFF8C3E5A.toInt()) }
        TurntableDiscView(
            track = Track(videoId = "p2", title = "Cruel Summer", artist = "Taylor Swift", album = "Lover"),
            canvasArtwork = null,
            positionMsFlow = pos,
            durationMs = 178_000L,
            coverGradient = gradient,
            isPlaying = false,
            isPlayerActive = true,
            animatedArtworkEnabled = false,
            allowMobileData = true,
            spinVinylOnPlay = true,
            showTonearm = true,
            motionDirection = PlayerMotionDirection.NEXT,
            reducedMotion = false,
            onSeekTo = {},
            onActiveVideoStateChanged = {},
            isPreviewMode = true,
            previewHasAnimatedCover = false
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0810, widthDp = 390, heightDp = 440)
@Composable
private fun TurntablePlayingAnimatedPreview() {
    SonoraTheme {
        val pos = remember { MutableStateFlow(114_000L) }
        val gradient = remember { computeDynamicCanvasColors(0xFF28748C.toInt()) }
        TurntableDiscView(
            track = Track(videoId = "p3", title = "Blinding Lights", artist = "The Weeknd", album = "After Hours"),
            canvasArtwork = null,
            positionMsFlow = pos,
            durationMs = 200_000L,
            coverGradient = gradient,
            isPlaying = true,
            isPlayerActive = true,
            animatedArtworkEnabled = true,
            allowMobileData = true,
            spinVinylOnPlay = true,
            showTonearm = true,
            motionDirection = PlayerMotionDirection.NEXT,
            reducedMotion = false,
            onSeekTo = {},
            onActiveVideoStateChanged = {},
            isPreviewMode = true,
            previewHasAnimatedCover = true
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0810, widthDp = 390, heightDp = 440)
@Composable
private fun TurntablePausedAnimatedPreview() {
    SonoraTheme {
        val pos = remember { MutableStateFlow(45_000L) }
        val gradient = remember { computeDynamicCanvasColors(0xFF4C5982.toInt()) }
        TurntableDiscView(
            track = Track(videoId = "p4", title = "Midnight Rain", artist = "Taylor Swift", album = "Midnights"),
            canvasArtwork = null,
            positionMsFlow = pos,
            durationMs = 174_000L,
            coverGradient = gradient,
            isPlaying = false,
            isPlayerActive = true,
            animatedArtworkEnabled = true,
            allowMobileData = true,
            spinVinylOnPlay = true,
            showTonearm = true,
            motionDirection = PlayerMotionDirection.NEXT,
            reducedMotion = false,
            onSeekTo = {},
            onActiveVideoStateChanged = {},
            isPreviewMode = true,
            previewHasAnimatedCover = true
        )
    }
}
