package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AccountSessionEntity
import com.example.data.network.YouTubeMusicClient
import com.example.model.BrowseCard
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.Track
import com.example.player.DjLiveState
import com.example.player.PlaybackUiState
import com.example.ui.components.BrowseCardItem
import com.example.ui.components.ErrorStateGlass
import com.example.ui.components.GlassCard
import com.example.ui.components.SonoraArtwork
import com.example.ui.components.SonoraLogoGlassBadge
import com.example.ui.components.TrackRowItem
import com.example.ui.components.sonoraLiquidGlassSurface
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraAccentSecondary
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.SonoraSuccess
import com.example.ui.theme.SonoraTextPrimary
import com.example.ui.theme.SonoraTextSecondary
import com.example.ui.theme.SonoraTheme
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    homeState: UiState<List<HomeShelf>>,
    homeChips: List<HomeFilterChip> = emptyList(),
    personalizedShelves: List<HomeShelf>,
    suggestedSongSet: List<Track>,
    ytPlaylists: List<BrowseCard>,
    recentTracks: List<Track>,
    mostPlayedTracks: List<Track>,
    accountSession: AccountSessionEntity?,
    likedCount: Int = 0,
    playbackState: PlaybackUiState,
    djLiveState: DjLiveState,
    autoMixEnabled: Boolean,
    isHomeFeedReady: Boolean = true,
    isRefreshing: Boolean,
    bottomContentPadding: Dp,
    scrollToTopTrigger: Int = 0,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSelectHomeChip: (HomeFilterChip) -> Unit = {},
    onOpenAuth: () -> Unit,
    onSyncLibrary: () -> Unit,
    onSignOut: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenLikedSongs: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenSpotifyImport: () -> Unit,
    onStartDjLive: () -> Unit,
    onOpenVoiceDj: () -> Unit,
    onSwitchDjVibe: () -> Unit,
    onStopDjLive: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit = { tracks -> if (tracks.isNotEmpty()) onPlayTrack(tracks.first(), tracks) },
    onPlayAutoMixSet: (List<Track>) -> Unit,
    onOpenCard: (BrowseCard) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val accent = LocalSonoraAccent.current
    val accentSecondary = LocalSonoraAccentSecondary.current
    val pullState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    var showProfileMenu by remember { mutableStateOf(false) }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    val activeChips = remember(homeChips) {
        homeChips.ifEmpty { YouTubeMusicClient.defaultHomeFilterChips(selectedTitle = "Todo") }
    }

    var cachedSuccessShelves by remember { mutableStateOf<List<HomeShelf>>(emptyList()) }
    LaunchedEffect(homeState) {
        val loaded = (homeState as? UiState.Success)?.data
        if (loaded != null) {
            cachedSuccessShelves = loaded
        }
    }
    val rawHomeShelves = (homeState as? UiState.Success)?.data ?: cachedSuccessShelves

    val alreadyShownVideoIds = remember(suggestedSongSet, personalizedShelves, rawHomeShelves) {
        buildSet {
            suggestedSongSet.forEach { add(it.videoId) }
            personalizedShelves.flatMap { it.tracks }.forEach { add(it.videoId) }
            rawHomeShelves.flatMap { it.tracks }.forEach { add(it.videoId) }
        }
    }
    val rawUniqueRecentTracks = remember(recentTracks, alreadyShownVideoIds) {
        recentTracks.filter { it.videoId !in alreadyShownVideoIds }
    }
    val recentClaimedIds = remember(rawUniqueRecentTracks, alreadyShownVideoIds) {
        alreadyShownVideoIds + rawUniqueRecentTracks.take(12).map { it.videoId }
    }
    val rawUniqueMostPlayed = remember(mostPlayedTracks, recentClaimedIds) {
        mostPlayedTracks.filter { it.videoId !in recentClaimedIds }
    }

    // Throttle visible shelf updates to max 1 visual refresh every 2 seconds per shelf.
    val uniqueRecentTracks = rememberThrottledShelfState(
        value = rawUniqueRecentTracks,
        isEmptyValue = { it.isEmpty() }
    )
    val throttledSuggested = rememberThrottledShelfState(
        value = suggestedSongSet,
        isEmptyValue = { it.isEmpty() }
    )
    val throttledPersonalized = rememberThrottledShelfState(
        value = personalizedShelves,
        isEmptyValue = { it.isEmpty() }
    )
    val throttledHomeShelves = rememberThrottledShelfState(
        value = rawHomeShelves,
        isEmptyValue = { it.isEmpty() }
    )
    val uniqueMostPlayed = rememberThrottledShelfState(
        value = rawUniqueMostPlayed,
        isEmptyValue = { it.isEmpty() }
    )
    val feedRevealAlpha by animateFloatAsState(
        targetValue = if (isHomeFeedReady) 1f else 0f,
        animationSpec = tween(durationMillis = 400),
        label = "home_feed_reveal_alpha"
    )
    val itemFadeInSpec = tween<Float>(durationMillis = 300)
    val itemFadeOutSpec = tween<Float>(durationMillis = 200)
    val itemPlacementSpec = spring<androidx.compose.ui.unit.IntOffset>(stiffness = Spring.StiffnessMediumLow)

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_pull_to_refresh"),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isRefreshing,
                containerColor = Color(0xCC1D1D28),
                color = accent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
            )
        }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen"),
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            // 1. Apple Music-inspired Clean Bold Header & Profile Popover
            item(key = "home_header", contentType = "header") {
                YtmHomeHeader(
                    accountSession = accountSession,
                    accent = accent,
                    showProfileMenu = showProfileMenu,
                    onShowProfileMenu = { showProfileMenu = it },
                    onOpenAuth = onOpenAuth,
                    onSyncLibrary = onSyncLibrary,
                    onSignOut = onSignOut,
                    onOpenLibrary = onOpenLibrary,
                    onOpenSpotifyImport = onOpenSpotifyImport,
                    onOpenSettings = onOpenSettings
                )
            }

            // 2. Mood & Activity Filter Chips Strip
            item(key = "home_chips", contentType = "chips") {
                MoodChipsStrip(
                    chips = activeChips,
                    accent = accent,
                    onSelectChip = onSelectHomeChip
                )
                Spacer(Modifier.height(14.dp))
            }

            // 2b. "Tus Me gusta" quick-access card
            item(key = "home_liked_card", contentType = "liked_card") {
                LikedSongsQuickAccessCard(
                    likedCount = likedCount,
                    accent = accent,
                    onClick = onOpenLikedSongs
                )
                Spacer(Modifier.height(14.dp))
            }

            if (!isHomeFeedReady) {
                item(key = "home_initial_skeleton", contentType = "skeleton") {
                    HomeFeedSkeletonPlaceholder(
                        modifier = Modifier.animateItem(
                            fadeInSpec = itemFadeInSpec,
                            fadeOutSpec = itemFadeOutSpec,
                            placementSpec = itemPlacementSpec
                        )
                    )
                }
            } else {
                // 3. "Volver a escuchar" (Listen Again) clean square tiles (deduped from Quick Picks / Personalized)
                if (uniqueRecentTracks.isNotEmpty()) {
                    item(key = "home_listen_again", contentType = "listen_again") {
                        Column(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .heightIn(min = 196.dp)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        ) {
                            SectionTitleHeader(
                                eyebrow = "TU HISTORIAL",
                                title = "Volver a escuchar",
                                accent = accent
                            )
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(uniqueRecentTracks.take(12), key = { "recent_${it.videoId}" }) { track ->
                                    ListenAgainTile(
                                        track = track,
                                        isPlayingCurrent = playbackState.currentTrack?.videoId == track.videoId,
                                        accent = accent,
                                        onClick = { onPlayTrack(track, uniqueRecentTracks) },
                                        onMoreClick = { onTrackMore(track) },
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = itemFadeInSpec,
                                            fadeOutSpec = itemFadeOutSpec,
                                            placementSpec = itemPlacementSpec
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                        }
                    }
                }

                // 4. "Selección rápida" (Quick Picks) — YTM 4-row swipeable horizontal columns
                if (throttledSuggested.isNotEmpty()) {
                    item(key = "home_quick_picks", contentType = "quick_picks") {
                        Column(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .heightIn(min = 240.dp)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        ) {
                            QuickPicksSection(
                                tracks = throttledSuggested,
                                playbackState = playbackState,
                                accent = accent,
                                autoMixEnabled = autoMixEnabled,
                                isRefreshing = isRefreshing,
                                onRefresh = onRefresh,
                                onPlayTrack = onPlayTrack,
                                onPlayAll = onPlayAll,
                                onPlayAutoMixSet = onPlayAutoMixSet,
                                onTrackMore = onTrackMore
                            )
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }

                // 5. "Para ti hoy" Featured Hero Carousel
                val heroCards = throttledHomeShelves
                    .flatMap { it.items }
                    .take(5)
                if (throttledSuggested.isNotEmpty() || heroCards.isNotEmpty()) {
                    item(key = "home_para_ti_carousel", contentType = "hero_carousel") {
                        Column(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .heightIn(min = 300.dp)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        ) {
                            ParaTiCarousel(
                                suggestedSongSet = throttledSuggested,
                                heroCards = heroCards,
                                accent = accent,
                                accentSecondary = accentSecondary,
                                onPlayAutoMixSet = onPlayAutoMixSet,
                                onOpenCard = onOpenCard
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }

                // 6. Compact Sonora DJ Live Interactive Card
                item(key = "home_dj_live", contentType = "dj_live") {
                    Column(
                        modifier = Modifier
                            .alpha(feedRevealAlpha)
                            .animateItem(
                                fadeInSpec = itemFadeInSpec,
                                fadeOutSpec = itemFadeOutSpec,
                                placementSpec = itemPlacementSpec
                            )
                    ) {
                        DjLiveHomeCard(
                            djLiveState = djLiveState,
                            accent = accent,
                            onStartDjLive = onStartDjLive,
                            onOpenVoiceDj = onOpenVoiceDj,
                            onSwitchDjVibe = onSwitchDjVibe,
                            onStopDjLive = onStopDjLive
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }

                // 7. Personalized & YTM Home Shelves
                if (throttledPersonalized.isNotEmpty()) {
                    items(
                        items = throttledPersonalized.mapIndexed { idx, shelf -> idx to shelf },
                        key = { (idx, shelf) -> "personalized_${idx}_${shelf.title}" },
                        contentType = { (_, shelf) -> if (shelf.title == "Mixes para ti") "mixes_shelf" else "ytm_shelf" }
                    ) { (_, shelf) ->
                        Box(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        ) {
                            if (shelf.title == "Mixes para ti" && shelf.tracks.isNotEmpty()) {
                                MixesParaTiShelf(
                                    shelf = shelf,
                                    accent = accent,
                                    onPlayMix = { track -> onPlayTrack(track, emptyList()) },
                                    onTrackMore = onTrackMore
                                )
                            } else {
                                YtmShelfBlock(
                                    shelf = shelf,
                                    playbackState = playbackState,
                                    accent = accent,
                                    onPlayTrack = onPlayTrack,
                                    onOpenCard = onOpenCard,
                                    onTrackMore = onTrackMore
                                )
                            }
                        }
                    }
                }

                if (homeState is UiState.Error && throttledHomeShelves.isEmpty()) {
                    item(key = "home_error_state", contentType = "error") {
                        ErrorStateGlass(
                            message = homeState.message,
                            onRetry = onRetry,
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        )
                    }
                } else if (throttledHomeShelves.isEmpty() && homeState is UiState.Loading) {
                    item(key = "home_loading_skeleton", contentType = "skeleton") {
                        HomeFeedSkeletonPlaceholder(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        )
                    }
                } else if (throttledHomeShelves.isNotEmpty()) {
                    items(
                        items = throttledHomeShelves.mapIndexed { idx, shelf -> idx to shelf },
                        key = { (idx, shelf) -> "ytm_${idx}_${shelf.title}" },
                        contentType = { "ytm_shelf" }
                    ) { (_, shelf) ->
                        Box(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        ) {
                            YtmShelfBlock(
                                shelf = shelf,
                                playbackState = playbackState,
                                accent = accent,
                                onPlayTrack = onPlayTrack,
                                onOpenCard = onOpenCard,
                                onTrackMore = onTrackMore
                            )
                        }
                    }
                }

                // 8. Synced YTM Playlists
                if (accountSession != null && ytPlaylists.isNotEmpty()) {
                    item(key = "home_yt_playlists", contentType = "yt_playlists") {
                        Column(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .heightIn(min = 180.dp)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        ) {
                            Spacer(Modifier.height(6.dp))
                            SectionTitleHeader(
                                eyebrow = "TU CUENTA DE YOUTUBE MUSIC",
                                title = "Tus playlists sincronizadas",
                                accent = accent
                            )
                            Spacer(Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(ytPlaylists.take(12), key = { "home_ytpl_${it.id}" }) { card ->
                                    BrowseCardItem(
                                        card = card,
                                        onClick = { onOpenCard(card) },
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = itemFadeInSpec,
                                            fadeOutSpec = itemFadeOutSpec,
                                            placementSpec = itemPlacementSpec
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }

                // 9. Most Played Summary (excluding tracks already featured above)
                if (uniqueMostPlayed.isNotEmpty()) {
                    item(key = "home_most_played", contentType = "most_played") {
                        Column(
                            modifier = Modifier
                                .alpha(feedRevealAlpha)
                                .animateItem(
                                    fadeInSpec = itemFadeInSpec,
                                    fadeOutSpec = itemFadeOutSpec,
                                    placementSpec = itemPlacementSpec
                                )
                        ) {
                            Spacer(Modifier.height(4.dp))
                            SectionTitleHeader(
                                eyebrow = "TU RESUMEN PERSONAL",
                                title = "Tus más escuchadas",
                                accent = accent
                            )
                            Spacer(Modifier.height(8.dp))
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("home_most_played_card"),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                val topSix = uniqueMostPlayed.take(6)
                                Column(modifier = Modifier.padding(6.dp)) {
                                    topSix.forEachIndexed { idx, track ->
                                        TrackRowItem(
                                            track = track,
                                            isPlayingCurrent = playbackState.currentTrack?.videoId == track.videoId,
                                            isActuallyPlaying = playbackState.isPlaying,
                                            showDivider = idx < topSix.lastIndex,
                                            onClick = { onPlayTrack(track, uniqueMostPlayed) },
                                            onMoreClick = { onTrackMore(track) }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }

                // 10. Spotify Import Banner placed below primary music discovery
                item(key = "home_spotify_banner", contentType = "spotify_banner") {
                    Column(
                        modifier = Modifier
                            .alpha(feedRevealAlpha)
                            .animateItem(
                                fadeInSpec = itemFadeInSpec,
                                fadeOutSpec = itemFadeOutSpec,
                                placementSpec = itemPlacementSpec
                            )
                    ) {
                        SpotifyImportHomeBanner(onOpenSpotifyImport = onOpenSpotifyImport)
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun YtmHomeHeader(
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
    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        Image(
            painter = painterResource(R.drawable.img_hero_listening),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.colorMatrix(
                ColorMatrix().apply { setToSaturation(0.0f) }
            ),
            modifier = Modifier
                .matchParentSize()
                .alpha(0.14f)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                            Color.Transparent
                        )
                    )
                )
        )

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
                    val avatarRim = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.50f),
                            Color.White.copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.30f)
                        )
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { onShowProfileMenu(true) }
                            .testTag("home_profile_menu_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .sonoraLiquidGlassSurface(
                                    shape = CircleShape,
                                    blurRadius = 14.dp,
                                    refractionHeight = 6.dp,
                                    refractionAmount = 10.dp,
                                    surfaceAlpha = 0.46f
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
                                    tint = if (accountSession != null) SonoraSuccess else SonoraTextPrimary,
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
                                    .border(1.5.dp, Color(0xFF0A0A0E), CircleShape)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showProfileMenu,
                        onDismissRequest = { onShowProfileMenu(false) },
                        containerColor = Color(0xEB181824),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(
                            0.9.dp,
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.40f),
                                    Color.White.copy(alpha = 0.12f)
                                )
                            )
                        ),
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
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape),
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
                                        tint = if (accountSession != null) SonoraSuccess else SonoraTextPrimary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = accountSession?.accountName ?: "Modo Invitado",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SonoraTextPrimary,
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
                                    color = if (accountSession != null) SonoraSuccess else SonoraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.10f),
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
                                    color = SonoraTextPrimary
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
                                text = { Text("Sincronizar biblioteca", color = SonoraTextPrimary) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        tint = SonoraTextPrimary
                                    )
                                },
                                onClick = {
                                    onShowProfileMenu(false)
                                    onSyncLibrary()
                                },
                                modifier = Modifier.testTag("profile_menu_sync")
                            )
                            DropdownMenuItem(
                                text = { Text("Cerrar sesión", color = accent) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = null,
                                        tint = accent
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
                            text = { Text("Mi biblioteca", color = SonoraTextPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = SonoraTextPrimary
                                )
                            },
                            onClick = {
                                onShowProfileMenu(false)
                                onOpenLibrary()
                            },
                            modifier = Modifier.testTag("profile_menu_library")
                        )

                        DropdownMenuItem(
                            text = { Text("Importar de Spotify", color = SonoraTextPrimary) },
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
                            color = Color.White.copy(alpha = 0.10f),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Ajustes y calidad de audio",
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraTextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Ajustes",
                                    tint = accent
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

            Column {
                Text(
                    text = "Inicio",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = SonoraTextPrimary
                )
                Text(
                    text = if (accountSession != null) {
                        val firstName = accountSession.accountName.trim().substringBefore(" ")
                        if (firstName.isNotEmpty()) "Hola, $firstName" else "Hola"
                    } else {
                        "Para ti"
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_greeting_text")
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

@Composable
private fun MoodChipsStrip(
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
        items(chips, key = { "chip_${it.title}" }) { chip ->
            val selected = chip.isSelected
            Surface(
                onClick = { onSelectChip(chip) },
                shape = RoundedCornerShape(50),
                color = if (selected) palette.elevated else palette.surface,
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("home_mood_chip_${chip.title}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = chip.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) accent else SonoraTextPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitleHeader(
    eyebrow: String?,
    title: String,
    accent: Color
) {
    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
        if (!eyebrow.isNullOrBlank()) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = SonoraTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = SonoraTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListenAgainTile(
    track: Track,
    isPlayingCurrent: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .width(142.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMoreClick()
                }
            )
            .padding(2.dp)
            .testTag("recent_card_${track.videoId}")
    ) {
        SonoraArtwork(
            url = track.artworkUrl,
            contentDescription = track.title,
            modifier = Modifier.size(138.dp),
            cornerRadius = 11.dp
        )
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isPlayingCurrent) accent else SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .size(28.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("recent_card_more_${track.videoId}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Más opciones para ${track.title}",
                    tint = SonoraTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickPicksSection(
    tracks: List<Track>,
    playbackState: PlaybackUiState,
    accent: Color,
    autoMixEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onPlayAutoMixSet: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "PARA EMPEZAR RADIO",
                style = MaterialTheme.typography.labelSmall,
                color = SonoraTextSecondary
            )
            Text(
                text = "Selección rápida",
                style = MaterialTheme.typography.headlineMedium,
                color = SonoraTextPrimary
            )
        }
        IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_refresh_suggestions_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Actualizar sugerencias",
                tint = SonoraTextSecondary
            )
        }
    }

    Spacer(Modifier.height(6.dp))
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("home_suggested_set_card"),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val palette = LocalSonoraPalette.current
                Surface(
                    onClick = { onPlayAll(tracks) },
                    shape = RoundedCornerShape(50),
                    color = palette.elevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("play_suggested_set_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radio,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Iniciar radio (${tracks.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = SonoraTextPrimary
                        )
                    }
                }

                Surface(
                    onClick = { onPlayAutoMixSet(tracks) },
                    shape = RoundedCornerShape(50),
                    color = if (autoMixEnabled) accent.copy(alpha = 0.22f) else palette.elevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_suggested_automix_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (autoMixEnabled) accent else SonoraTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "AutoMix",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (autoMixEnabled) Color.White else SonoraTextSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            AnimatedContent(
                targetState = tracks.take(16),
                transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
                contentKey = { list -> list.joinToString(",") { it.videoId } },
                label = "quick_picks_content"
            ) { currentTracks ->
                YtmMultiColumnTrackPager(
                    tracks = currentTracks,
                    playbackState = playbackState,
                    accent = accent,
                    onPlayTrack = { track -> onPlayTrack(track, currentTracks) },
                    onTrackMore = onTrackMore
                )
            }
        }
    }
}

@Composable
private fun YtmMultiColumnTrackPager(
    tracks: List<Track>,
    playbackState: PlaybackUiState,
    accent: Color = LocalSonoraAccent.current,
    onPlayTrack: (Track) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val pages = remember(tracks) { tracks.chunked(4) }
    if (pages.size <= 1) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            tracks.forEachIndexed { idx, track ->
                TrackRowItem(
                    track = track,
                    isPlayingCurrent = playbackState.currentTrack?.videoId == track.videoId,
                    isActuallyPlaying = playbackState.isPlaying,
                    indexLabel = "${idx + 1}",
                    showDivider = idx < tracks.lastIndex,
                    onClick = { onPlayTrack(track) },
                    onMoreClick = { onTrackMore(track) }
                )
            }
        }
    } else {
        val pagerState = rememberPagerState(pageCount = { pages.size })
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 6.dp),
                pageSpacing = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_picks_horizontal_pager")
            ) { pageIndex ->
                val pageTracks = pages[pageIndex]
                Column(modifier = Modifier.fillMaxWidth()) {
                    pageTracks.forEachIndexed { rowIdx, track ->
                        TrackRowItem(
                            track = track,
                            isPlayingCurrent = playbackState.currentTrack?.videoId == track.videoId,
                            isActuallyPlaying = playbackState.isPlaying,
                            showDivider = rowIdx < pageTracks.lastIndex,
                            onClick = { onPlayTrack(track) },
                            onMoreClick = { onTrackMore(track) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { idx ->
                    val selected = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = if (selected) 14.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (selected) accent else Color.White.copy(alpha = 0.24f))
                    )
                }
            }
        }
    }
}

@Composable
private fun LikedSongsQuickAccessCard(
    likedCount: Int,
    accent: Color,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("home_liked_songs_card"),
        shape = RoundedCornerShape(18.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(accent, accent.copy(alpha = 0.52f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tus Me gusta",
                    style = MaterialTheme.typography.titleMedium,
                    color = SonoraTextPrimary
                )
                Text(
                    text = if (likedCount > 0) "$likedCount canciones guardadas" else "Tu biblioteca de favoritas",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonoraTextSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Abrir Tus Me gusta",
                tint = SonoraTextSecondary
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MixesParaTiShelf(
    shelf: HomeShelf,
    accent: Color,
    onPlayMix: (Track) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier = Modifier.padding(vertical = 10.dp)) {
        SectionTitleHeader(
            eyebrow = shelf.subtitle,
            title = shelf.title,
            accent = accent
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(shelf.tracks, key = { "artist_mix_${it.videoId}" }) { track ->
                val artistLabel = track.artist.substringBefore(",").trim().ifBlank { track.title }
                Column(
                    modifier = Modifier
                        .width(146.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { onPlayMix(track) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTrackMore(track)
                            }
                        )
                        .padding(2.dp)
                        .testTag("home_mix_card_${track.videoId}")
                ) {
                    Box(modifier = Modifier.size(142.dp)) {
                        SonoraArtwork(
                            url = track.artworkUrl,
                            contentDescription = "Mix de $artistLabel",
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 14.dp
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                        )
                        IconButton(
                            onClick = { onTrackMore(track) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(30.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("home_mix_card_more_${track.videoId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Más opciones para Mix de $artistLabel",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "MIX",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "Mix de $artistLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = SonoraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Radio personalizada",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ParaTiCarousel(
    suggestedSongSet: List<Track>,
    heroCards: List<BrowseCard>,
    accent: Color,
    accentSecondary: Color,
    onPlayAutoMixSet: (List<Track>) -> Unit,
    onOpenCard: (BrowseCard) -> Unit
) {
    Column {
        SectionTitleHeader(
            eyebrow = "CURADO PARA HOY",
            title = "Para ti hoy",
            accent = accent
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.testTag("home_hero_carousel")
        ) {
            if (suggestedSongSet.isNotEmpty()) {
                item(key = "hero_mix_set") {
                    val lead = suggestedSongSet.first()
                    ParaTiHeroArtCard(
                        artworkUrl = lead.artworkUrl,
                        eyebrow = "MIX DEL DÍA",
                        title = lead.title,
                        subtitle = "${suggestedSongSet.size} temas • Fundido listo",
                        eyebrowColor = accent,
                        onClick = { onPlayAutoMixSet(suggestedSongSet) }
                    )
                }
            }
            items(heroCards, key = { "hero_card_${it.id}" }) { card ->
                ParaTiHeroArtCard(
                    artworkUrl = card.artworkUrl,
                    eyebrow = "DESTACADO",
                    title = card.title,
                    subtitle = card.subtitle,
                    eyebrowColor = Color.White.copy(alpha = 0.78f),
                    onClick = { onOpenCard(card) }
                )
            }
        }
    }
}

@Composable
private fun ParaTiHeroArtCard(
    artworkUrl: String,
    eyebrow: String,
    title: String,
    subtitle: String,
    eyebrowColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(236.dp)
            .height(276.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        SonoraArtwork(
            url = artworkUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 20.dp
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.16f),
                        1.0f to Color.Black.copy(alpha = 0.86f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = eyebrowColor,
                maxLines = 1
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DjLiveHomeCard(
    djLiveState: DjLiveState,
    accent: Color,
    onStartDjLive: () -> Unit,
    onOpenVoiceDj: () -> Unit,
    onSwitchDjVibe: () -> Unit,
    onStopDjLive: () -> Unit
) {
    val djTransition = rememberInfiniteTransition(label = "dj_home_orb")
    val orbPulse = djTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "orb_pulse"
    ).value

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("home_dj_live_card"),
        shape = RoundedCornerShape(18.dp),
        onClick = { if (!djLiveState.isActive) onStartDjLive() else onSwitchDjVibe() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val palette = LocalSonoraPalette.current
            Box(
                modifier = Modifier
                    .size((40f * if (djLiveState.isActive) orbPulse else 1f).dp)
                    .clip(CircleShape)
                    .background(palette.elevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "DJ Sony",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (djLiveState.isActive) "DJ Sony • ${djLiveState.segmentTitle}" else "DJ Sony • Mezcla por voz",
                    style = MaterialTheme.typography.titleMedium,
                    color = SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        djLiveState.isLoading -> "DJ Sony está armando tu sesión..."
                        !djLiveState.aiError.isNullOrBlank() -> djLiveState.aiError
                        djLiveState.isActive && djLiveState.spokenCaption.isNotBlank() -> djLiveState.spokenCaption
                        !djLiveState.aiNotice.isNullOrBlank() -> djLiveState.aiNotice
                        else -> "Pídele un artista, género o ambiente por voz"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!djLiveState.aiError.isNullOrBlank()) Color(0xFFFF8A80) else SonoraTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onOpenVoiceDj,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("home_dj_voice_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Hablar con DJ Sony",
                    tint = accent
                )
            }
            if (djLiveState.isActive) {
                IconButton(
                    onClick = onSwitchDjVibe,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_dj_switch_vibe")
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = "Cambiar vibra", tint = Color.White)
                }
                IconButton(
                    onClick = onStopDjLive,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_dj_stop")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Detener DJ Sony", tint = accent)
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = palette.elevated
                ) {
                    Text(
                        text = "Iniciar",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun YtmShelfBlock(
    shelf: HomeShelf,
    playbackState: PlaybackUiState,
    accent: Color,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenCard: (BrowseCard) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    Column(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .heightIn(min = 180.dp)
    ) {
        SectionTitleHeader(
            eyebrow = shelf.subtitle,
            title = shelf.title,
            accent = accent
        )
        Spacer(Modifier.height(8.dp))

        if (shelf.tracks.isNotEmpty()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                AnimatedContent(
                    targetState = shelf.tracks.take(16),
                    transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
                    contentKey = { list -> list.joinToString(",") { it.videoId } },
                    label = "shelf_tracks_${shelf.title}"
                ) { displayTracks ->
                    Box(modifier = Modifier.padding(vertical = 6.dp)) {
                        if (displayTracks.size >= 5 || shelf.isQuickPicks) {
                            YtmMultiColumnTrackPager(
                                tracks = displayTracks,
                                playbackState = playbackState,
                                onPlayTrack = { track -> onPlayTrack(track, shelf.tracks) },
                                onTrackMore = onTrackMore
                            )
                        } else {
                            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                                displayTracks.forEachIndexed { idx, track ->
                                    TrackRowItem(
                                        track = track,
                                        isPlayingCurrent = playbackState.currentTrack?.videoId == track.videoId,
                                        isActuallyPlaying = playbackState.isPlaying,
                                        showDivider = idx < displayTracks.lastIndex,
                                        onClick = { onPlayTrack(track, shelf.tracks) },
                                        onMoreClick = { onTrackMore(track) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (shelf.items.isNotEmpty()) {
            if (shelf.tracks.isNotEmpty()) Spacer(Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(shelf.items, key = { "${shelf.title}_${it.id}" }) { card ->
                    BrowseCardItem(
                        card = card,
                        onClick = { onOpenCard(card) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(300),
                            fadeOutSpec = tween(200),
                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotifyImportHomeBanner(
    onOpenSpotifyImport: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .testTag("home_spotify_import_banner"),
        shape = RoundedCornerShape(18.dp),
        onClick = onOpenSpotifyImport
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryAdd,
                contentDescription = null,
                tint = Color(0xFF1DB954),
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Importar playlists de Spotify",
                    style = MaterialTheme.typography.titleMedium,
                    color = SonoraTextPrimary
                )
                Text(
                    text = "Trae tus playlists con un enlace y escúchalas sin anuncios",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonoraTextSecondary
                )
            }
        }
    }
}

@Composable
private fun <T> rememberThrottledShelfState(
    value: T,
    minIntervalMs: Long = 2000L,
    isEmptyValue: (T) -> Boolean
): T {
    var displayed by remember { mutableStateOf(value) }
    var lastCommitMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(value) {
        if (displayed == value) return@LaunchedEffect
        val now = System.currentTimeMillis()
        // Commit immediately on initial non-empty reveal, otherwise coalesce to max 1 update / 2 s.
        val isInitialReveal = isEmptyValue(displayed) && !isEmptyValue(value)
        val elapsed = now - lastCommitMs
        if (isInitialReveal || lastCommitMs == 0L || elapsed >= minIntervalMs) {
            displayed = value
            lastCommitMs = now
        } else {
            delay((minIntervalMs - elapsed).coerceAtLeast(16L))
            displayed = value
            lastCommitMs = System.currentTimeMillis()
        }
    }
    return displayed
}

@Composable
private fun HomeFeedSkeletonPlaceholder(modifier: Modifier = Modifier) {
    val palette = LocalSonoraPalette.current
    val transition = rememberInfiniteTransition(label = "home_skeleton_shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            palette.surface.copy(alpha = 0.65f),
            Color.White.copy(alpha = 0.11f),
            palette.surface.copy(alpha = 0.65f)
        ),
        start = Offset(shift - 260f, 0f),
        end = Offset(shift + 260f, 220f)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_skeleton_placeholder"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(shimmerBrush)
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(180.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(shimmerBrush)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Column(modifier = Modifier.width(136.dp)) {
                        Box(
                            modifier = Modifier
                                .size(136.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(shimmerBrush)
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush)
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(shimmerBrush)
                        )
                    }
                }
            }
        }

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(shimmerBrush)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.68f)
                                    .height(13.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(shimmerBrush)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.42f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(shimmerBrush)
                            )
                        }
                    }
                }
            }
        }
    }
}

