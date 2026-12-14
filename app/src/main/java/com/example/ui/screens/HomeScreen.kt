package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.example.data.local.AccountSessionEntity
import com.example.data.network.YouTubeMusicClient
import com.example.model.BrowseCard
import com.example.model.HomeFilterChip
import com.example.model.HomeShelf
import com.example.model.Track
import com.example.ui.components.BrowseCardItem
import com.example.ui.components.ErrorStateGlass
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackRowItem
import com.example.ui.screens.home.HomeFeedSkeletonPlaceholder
import com.example.ui.screens.home.HomeRefreshErrorBanner
import com.example.ui.screens.home.LikedSongsQuickAccessCard
import com.example.ui.screens.home.ListenAgainTile
import com.example.ui.screens.home.MixesParaTiShelf
import com.example.ui.screens.home.MoodChipsStrip
import com.example.ui.screens.home.ParaTiCarousel
import com.example.ui.screens.home.QuickPicksSection
import com.example.ui.screens.home.SectionTitleHeader
import com.example.ui.screens.home.SpotifyImportHomeBanner
import com.example.ui.screens.home.YtmHomeHeader
import com.example.ui.screens.home.YtmShelfBlock
import com.example.ui.screens.home.rememberThrottledShelfState
import com.example.ui.theme.LocalPerformanceMode
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.viewmodel.UiState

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
    activeTrackId: String? = null,
    isPlaybackPlaying: Boolean = false,
    autoMixEnabled: Boolean,
    isHomeFeedReady: Boolean = true,
    isRefreshing: Boolean,
    homeRefreshError: String? = null,
    bottomContentPadding: Dp,
    scrollToTopTrigger: Int = 0,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onDismissHomeError: () -> Unit = {},
    onSelectHomeChip: (HomeFilterChip) -> Unit = {},
    onOpenAuth: () -> Unit,
    onSyncLibrary: () -> Unit,
    onSignOut: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenLikedSongs: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenSpotifyImport: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit = { tracks -> if (tracks.isNotEmpty()) onPlayTrack(tracks.first(), tracks) },
    onPlayAutoMixSet: (List<Track>) -> Unit,
    onOpenCard: (BrowseCard) -> Unit,
    onTrackMore: (Track) -> Unit
) {
    val accent = LocalSonoraAccent.current
    val palette = LocalSonoraPalette.current
    val performanceMode = LocalPerformanceMode.current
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
    val rawHomeShelves = (homeState as? UiState.Success)?.data.orEmpty()

    val alreadyShownVideoIds by remember(suggestedSongSet, personalizedShelves, rawHomeShelves) {
        derivedStateOf {
            buildSet {
                suggestedSongSet.forEach { add(it.videoId) }
                personalizedShelves.flatMap { it.tracks }.forEach { add(it.videoId) }
                rawHomeShelves.flatMap { it.tracks }.forEach { add(it.videoId) }
            }
        }
    }
    val rawUniqueRecentTracks by remember(recentTracks, alreadyShownVideoIds) {
        derivedStateOf { recentTracks.filter { it.videoId !in alreadyShownVideoIds } }
    }
    val recentClaimedIds by remember(rawUniqueRecentTracks, alreadyShownVideoIds) {
        derivedStateOf { alreadyShownVideoIds + rawUniqueRecentTracks.take(12).map { it.videoId } }
    }
    val rawUniqueMostPlayed by remember(mostPlayedTracks, recentClaimedIds) {
        derivedStateOf { mostPlayedTracks.filter { it.videoId !in recentClaimedIds } }
    }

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

    val heroCards = remember(throttledHomeShelves) {
        throttledHomeShelves.flatMap { it.items }.take(5)
    }
    val indexedPersonalized = remember(throttledPersonalized) {
        throttledPersonalized.mapIndexed { idx, shelf -> idx to shelf }
    }
    val indexedHomeShelves = remember(throttledHomeShelves) {
        throttledHomeShelves.mapIndexed { idx, shelf -> idx to shelf }
    }

    val feedRevealAlpha by animateFloatAsState(
        targetValue = if (isHomeFeedReady) 1f else 0f,
        animationSpec = tween(durationMillis = if (performanceMode) 0 else 280),
        label = "home_feed_reveal_alpha"
    )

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
                containerColor = palette.elevated,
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

            item(key = "home_chips", contentType = "chips") {
                MoodChipsStrip(
                    chips = activeChips,
                    accent = accent,
                    onSelectChip = onSelectHomeChip
                )
                Spacer(Modifier.height(14.dp))
            }

            if (!homeRefreshError.isNullOrBlank()) {
                item(key = "home_refresh_error_banner", contentType = "error_banner") {
                    HomeRefreshErrorBanner(
                        message = homeRefreshError,
                        accent = accent,
                        onRetry = onRetry,
                        onDismiss = onDismissHomeError
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "home_liked_card", contentType = "liked_card") {
                Box(modifier = Modifier.homeSectionEntrance(0, performanceMode)) {
                    LikedSongsQuickAccessCard(
                        likedCount = likedCount,
                        accent = accent,
                        onClick = onOpenLikedSongs
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            if (!isHomeFeedReady) {
                item(key = "home_initial_skeleton", contentType = "skeleton") {
                    HomeFeedSkeletonPlaceholder(
                        modifier = homeMotionModifier(Modifier, performanceMode)
                    )
                }
            } else {
                if (uniqueRecentTracks.isNotEmpty()) {
                    item(key = "home_listen_again", contentType = "listen_again") {
                        val visibleRecents = remember(uniqueRecentTracks) { uniqueRecentTracks.take(12) }
                        Column(
                            modifier = homeMotionModifier(
                                Modifier
                                    .homeSectionEntrance(1, performanceMode)
                                    .alpha(feedRevealAlpha)
                                    .heightIn(min = 196.dp),
                                performanceMode
                            )
                        ) {
                            SectionTitleHeader(
                                eyebrow = "TU HISTORIAL",
                                title = "Volver a escuchar"
                            )
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = visibleRecents,
                                    key = { "recent_${it.videoId}" },
                                    contentType = { "recent_track" }
                                ) { track ->
                                    ListenAgainTile(
                                        track = track,
                                        isPlayingCurrent = activeTrackId == track.videoId,
                                        accent = accent,
                                        onClick = { onPlayTrack(track, uniqueRecentTracks) },
                                        onMoreClick = { onTrackMore(track) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                        }
                    }
                }

                if (throttledSuggested.isNotEmpty()) {
                    item(key = "home_quick_picks", contentType = "quick_picks") {
                        Column(
                            modifier = homeMotionModifier(
                                Modifier
                                    .homeSectionEntrance(2, performanceMode)
                                    .alpha(feedRevealAlpha)
                                    .heightIn(min = 240.dp),
                                performanceMode
                            )
                        ) {
                            QuickPicksSection(
                                tracks = throttledSuggested,
                                activeTrackId = activeTrackId,
                                isPlaybackPlaying = isPlaybackPlaying,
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

                if (throttledSuggested.isNotEmpty() || heroCards.isNotEmpty()) {
                    item(key = "home_para_ti_carousel", contentType = "hero_carousel") {
                        Column(
                            modifier = homeMotionModifier(
                                Modifier
                                    .homeSectionEntrance(3, performanceMode)
                                    .alpha(feedRevealAlpha)
                                    .heightIn(min = 300.dp),
                                performanceMode
                            )
                        ) {
                            ParaTiCarousel(
                                suggestedSongSet = throttledSuggested,
                                heroCards = heroCards,
                                accent = accent,
                                onPlayAutoMixSet = onPlayAutoMixSet,
                                onOpenCard = onOpenCard
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }

                if (indexedPersonalized.isNotEmpty()) {
                    items(
                        items = indexedPersonalized,
                        key = { (idx, shelf) -> "personalized_${idx}_${shelf.title}" },
                        contentType = { (_, shelf) -> if (shelf.title == "Mixes para ti") "mixes_shelf" else "ytm_shelf" }
                    ) { (_, shelf) ->
                        Box(
                            modifier = homeMotionModifier(
                                Modifier.alpha(feedRevealAlpha),
                                performanceMode
                            )
                        ) {
                            if (shelf.title == "Mixes para ti" && shelf.tracks.isNotEmpty()) {
                                MixesParaTiShelf(
                                    shelf = shelf,
                                    onPlayMix = { track -> onPlayTrack(track, emptyList()) },
                                    onTrackMore = onTrackMore
                                )
                            } else {
                                YtmShelfBlock(
                                    shelf = shelf,
                                    activeTrackId = activeTrackId,
                                    isPlaybackPlaying = isPlaybackPlaying,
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
                            modifier = homeMotionModifier(
                                Modifier.alpha(feedRevealAlpha),
                                performanceMode
                            )
                        )
                    }
                } else if (throttledHomeShelves.isEmpty() && homeState is UiState.Loading) {
                    item(key = "home_loading_skeleton", contentType = "skeleton") {
                        HomeFeedSkeletonPlaceholder(
                            modifier = homeMotionModifier(
                                Modifier.alpha(feedRevealAlpha),
                                performanceMode
                            )
                        )
                    }
                } else if (indexedHomeShelves.isNotEmpty()) {
                    items(
                        items = indexedHomeShelves,
                        key = { (idx, shelf) -> "ytm_${idx}_${shelf.title}" },
                        contentType = { "ytm_shelf" }
                    ) { (_, shelf) ->
                        Box(
                            modifier = homeMotionModifier(
                                Modifier.alpha(feedRevealAlpha),
                                performanceMode
                            )
                        ) {
                            YtmShelfBlock(
                                shelf = shelf,
                                activeTrackId = activeTrackId,
                                isPlaybackPlaying = isPlaybackPlaying,
                                onPlayTrack = onPlayTrack,
                                onOpenCard = onOpenCard,
                                onTrackMore = onTrackMore
                            )
                        }
                    }
                }

                if (accountSession != null && ytPlaylists.isNotEmpty()) {
                    item(key = "home_yt_playlists", contentType = "yt_playlists") {
                        val visiblePlaylists = remember(ytPlaylists) { ytPlaylists.take(12) }
                        Column(
                            modifier = homeMotionModifier(
                                Modifier
                                    .alpha(feedRevealAlpha)
                                    .heightIn(min = 180.dp),
                                performanceMode
                            )
                        ) {
                            Spacer(Modifier.height(6.dp))
                            SectionTitleHeader(
                                eyebrow = "TU CUENTA DE YOUTUBE MUSIC",
                                title = "Tus playlists sincronizadas"
                            )
                            Spacer(Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = visiblePlaylists,
                                    key = { "home_ytpl_${it.id}" },
                                    contentType = { "yt_playlist_card" }
                                ) { card ->
                                    BrowseCardItem(
                                        card = card,
                                        onClick = { onOpenCard(card) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }

                if (uniqueMostPlayed.isNotEmpty()) {
                    item(key = "home_most_played", contentType = "most_played") {
                        val topSix = remember(uniqueMostPlayed) { uniqueMostPlayed.take(6) }
                        Column(
                            modifier = homeMotionModifier(
                                Modifier.alpha(feedRevealAlpha),
                                performanceMode
                            )
                        ) {
                            Spacer(Modifier.height(4.dp))
                            SectionTitleHeader(
                                eyebrow = "TU RESUMEN PERSONAL",
                                title = "Tus más escuchadas"
                            )
                            Spacer(Modifier.height(8.dp))
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("home_most_played_card"),
                                shape = RoundedCornerShape(22.dp),
                                borderWidth = 0.65.dp
                            ) {
                                Column(modifier = Modifier.padding(6.dp)) {
                                    topSix.forEachIndexed { idx, track ->
                                        TrackRowItem(
                                            track = track,
                                            isPlayingCurrent = activeTrackId == track.videoId,
                                            isActuallyPlaying = isPlaybackPlaying,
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

                item(key = "home_spotify_banner", contentType = "spotify_banner") {
                    Column(
                        modifier = homeMotionModifier(
                            Modifier.alpha(feedRevealAlpha),
                            performanceMode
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

private fun Modifier.homeSectionEntrance(
    index: Int,
    performanceMode: Boolean
): Modifier = if (performanceMode) {
    this
} else {
    composed {
        val progress = remember(index) { Animatable(0f) }
        LaunchedEffect(index) {
            val staggerMs = (index.coerceIn(0, 5) * 36L)
            if (staggerMs > 0L) delay(staggerMs)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
        val p = progress.value
        this.graphicsLayer {
            alpha = p
            translationY = (1f - p) * 20f
            val s = 0.97f + (0.03f * p)
            scaleX = s
            scaleY = s
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyItemScope.homeMotionModifier(
    modifier: Modifier,
    performanceMode: Boolean
): Modifier = if (performanceMode) {
    modifier
} else {
    modifier.animateItem(
        fadeInSpec = tween(durationMillis = 260),
        fadeOutSpec = tween(durationMillis = 180),
        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
    )
}
