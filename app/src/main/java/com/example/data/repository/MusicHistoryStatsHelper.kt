package com.example.data.repository

import com.example.data.local.HourlyBucketSqlRow
import com.example.data.local.RecentTrackEntity
import com.example.data.local.TopTrackSqlRow
import com.example.model.AlbumPlayStat
import com.example.model.ArtistPlayStat
import com.example.model.GenrePlayStat
import com.example.model.HistoryDayGroup
import com.example.model.HourlyListeningStat
import com.example.model.ListeningHistoryEntry
import com.example.model.ListeningStatsSummary
import com.example.model.MonthlyListeningStat
import com.example.model.StatsPeriod
import com.example.model.Track
import com.example.model.TrackPlayStat
import com.example.model.YouTubeHistorySection
import com.example.model.resolveTrackDurationMs
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object MusicHistoryStatsHelper {

    const val HISTORY_DEDUP_WINDOW_MS: Long = 30L * 60_000L
    const val HISTORY_DEFAULT_DURATION_MS: Long = 210_000L
    const val MAX_LIKE_RETRY_ATTEMPTS: Int = 5

    private val SPANISH_LOCALE = Locale("es", "ES")
    private val DAY_LABEL_FORMATTER = DateTimeFormatter.ofPattern("d 'de' MMM yyyy", SPANISH_LOCALE)
    private val MONTH_LABEL_FORMATTER = DateTimeFormatter.ofPattern("MMM", SPANISH_LOCALE)

    fun periodCutoffMs(
        period: StatsPeriod,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        return when (period) {
            StatsPeriod.TODAY -> Instant.ofEpochMilli(nowMs)
                .atZone(zoneId)
                .toLocalDate()
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
            StatsPeriod.WEEK -> nowMs - 7L * 86_400_000L
            StatsPeriod.MONTH -> nowMs - 30L * 86_400_000L
            StatsPeriod.YEAR -> nowMs - 365L * 86_400_000L
            StatsPeriod.ALL -> 0L
        }
    }

    fun currentMonthStartMs(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        return Instant.ofEpochMilli(nowMs)
            .atZone(zoneId)
            .toLocalDate()
            .withDayOfMonth(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
    }

    fun computeStreaksFromDayStrings(
        dayKeysAsc: List<String>,
        today: LocalDate = LocalDate.now()
    ): Pair<Int, Int> {
        val uniqueDays = dayKeysAsc
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .filter { !it.isAfter(today) }
            .distinct()
            .sorted()
        if (uniqueDays.isEmpty()) return 0 to 0

        var longest = 1
        var runLength = 1
        for (i in 1 until uniqueDays.size) {
            if (uniqueDays[i - 1].plusDays(1) == uniqueDays[i]) {
                runLength++
                if (runLength > longest) longest = runLength
            } else {
                runLength = 1
            }
        }

        val lastDay = uniqueDays.last()
        val current = if (lastDay == today || lastDay == today.minusDays(1)) {
            runLength
        } else {
            0
        }
        return current to longest
    }

    fun inferTopGenres(topTrackRows: List<TopTrackSqlRow>): List<GenrePlayStat> {
        if (topTrackRows.isEmpty()) return emptyList()
        val countsByGenre = linkedMapOf<String, Int>()
        var totalAssignedPlays = 0
        for (row in topTrackRows) {
            val plays = row.playCount.coerceAtLeast(1)
            val genre = classifyGenre(row.artist, row.title, row.album)
            countsByGenre[genre] = (countsByGenre[genre] ?: 0) + plays
            totalAssignedPlays += plays
        }
        if (totalAssignedPlays <= 0) return emptyList()
        return countsByGenre.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (genre, count) ->
                GenrePlayStat(
                    genre = genre,
                    totalPlays = count,
                    shareFraction = count.toFloat() / totalAssignedPlays.toFloat()
                )
            }
    }

    private fun classifyGenre(artist: String, title: String, album: String?): String {
        val text = "$artist $title ${album.orEmpty()}".lowercase()
        return when {
            listOf(
                "bad bunny", "karol g", "feid", "rauw alejandro", "j balvin", "daddy yankee",
                "ozuna", "anuel", "myke towers", "farruko", "maluma", "jhayco", "tainy",
                "quevedo", "bizarrap", "nicki nicole", "duki", "weight", "reggaeton", "reggaetón",
                "urbano", "perreo", "dembow", "trap latino"
            ).any { text.contains(it) } -> "Urbano y Reggaetón"

            listOf(
                "daft punk", "calvin harris", "david guetta", "tiesto", "tiësto", "avicii",
                "martin garrix", "fred again", "disclosure", "kaytranada", "kavinsky", "m83",
                "justice", "skrillex", "electronic", "electrónica", "house", "techno", "edm",
                "dance", "synthpop", "remix", "club"
            ).any { text.contains(it) } -> "Electrónica y Dance"

            listOf(
                "taylor swift", "dua lipa", "ariana grande", "olivia rodrigo", "sabrina carpenter",
                "billie eilish", "harry styles", "katy perry", "lady gaga", "selena gomez",
                "miley cyrus", "bruno mars", "ed sheeran", "the weeknd", "pop"
            ).any { text.contains(it) } -> "Pop Global"

            listOf(
                "arctic monkeys", "soda stereo", "coldplay", "radiohead", "nirvana", "queen",
                "the strokes", "tame impala", "foo fighters", "red hot chili", "oasis",
                "linkin park", "gorillaz", "anna of the north", "rock", "indie", "alt",
                "grunge", "punk", "metal"
            ).any { text.contains(it) } -> "Rock y Alternativo"

            listOf(
                "kendrick lamar", "drake", "kanye", "travis scott", "eminem", "j. cole",
                "post malone", "21 savage", "snoop dogg", "metro boomin", "hip hop", "rap", "trap"
            ).any { text.contains(it) } -> "Hip Hop y Rap"

            listOf(
                "frank ocean", "sza", "daniel caesar", "steve lacy", "alicia keys",
                "usher", "beyonce", "beyoncé", "r&b", "soul", "neo soul"
            ).any { text.contains(it) } -> "R&B y Soul"

            listOf(
                "peso pluma", "luis miguel", "juanes", "shakira", "natalia lafourcade",
                "julión", "carin león", "corrido", "salsa", "cumbia", "bachata", "bolero", "regional"
            ).any { text.contains(it) } -> "Latina y Regional"

            listOf(
                "bts", "blackpink", "newjeans", "stray kids", "twice", "seventeen",
                "yoasobi", "ado", "k-pop", "kpop", "j-pop"
            ).any { text.contains(it) } -> "K-Pop y J-Pop"

            else -> "Pop y Variado"
        }
    }

    fun buildHourlyDistribution(hourlyRows: List<HourlyBucketSqlRow>): List<HourlyListeningStat> {
        val byHour = hourlyRows.associateBy { it.hourOfDay.coerceIn(0, 23) }
        return (0..23).map { hour ->
            val row = byHour[hour]
            HourlyListeningStat(
                hour = hour,
                playCount = row?.playCount ?: 0,
                estimatedMinutes = (row?.totalMs ?: 0L) / 60_000L
            )
        }
    }

    fun groupHistoryEntriesByDay(
        entries: List<ListeningHistoryEntry>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): List<HistoryDayGroup> {
        if (entries.isEmpty()) return emptyList()
        val sorted = entries.sortedByDescending { it.playedAtMs }
        val grouped = sorted.groupBy { entry ->
            Instant.ofEpochMilli(entry.playedAtMs).atZone(zoneId).toLocalDate()
        }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (date, dayEntries) ->
                val dayLabel = when (date) {
                    today -> "Hoy"
                    today.minusDays(1) -> "Ayer"
                    else -> DAY_LABEL_FORMATTER.format(date)
                }
                HistoryDayGroup(
                    dayKey = date.toString(),
                    dayLabel = dayLabel,
                    entries = dayEntries
                )
            }
    }

    fun computeStatsSummaryForHistory(
        entries: List<ListeningHistoryEntry>,
        period: StatsPeriod = StatsPeriod.ALL,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): ListeningStatsSummary {
        val cutoff = periodCutoffMs(period, nowMs, zoneId)
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val filtered = entries.filter { entry ->
            entry.playedAtMs >= cutoff && (period != StatsPeriod.TODAY ||
                Instant.ofEpochMilli(entry.playedAtMs).atZone(zoneId).toLocalDate() == today)
        }
        if (filtered.isEmpty()) {
            return ListeningStatsSummary(period = period)
        }

        fun effectiveMs(entry: ListeningHistoryEntry): Long = when {
            entry.listenedMs > 0L -> entry.listenedMs
            entry.track.durationMs > 0L -> entry.track.durationMs
            else -> HISTORY_DEFAULT_DURATION_MS
        }

        var totalListenedMs = 0L
        val trackCounts = linkedMapOf<String, Int>()
        val trackSamples = linkedMapOf<String, Track>()
        val artistCounts = linkedMapOf<String, Int>()
        val artistMs = linkedMapOf<String, Long>()
        val albumCounts = linkedMapOf<String, Int>()
        val albumMs = linkedMapOf<String, Long>()
        val albumArt = linkedMapOf<String, String>()
        val albumIds = linkedMapOf<String, String?>()
        val hourCounts = IntArray(24)
        val dayOfWeekCounts = IntArray(8)
        val monthCounts = linkedMapOf<YearMonth, Int>()
        val monthMs = linkedMapOf<YearMonth, Long>()
        val dayStrings = mutableSetOf<String>()

        for (entry in filtered) {
            val ms = effectiveMs(entry)
            totalListenedMs += ms

            val vid = entry.track.videoId
            if (vid.isNotBlank()) {
                trackCounts[vid] = (trackCounts[vid] ?: 0) + 1
                trackSamples.putIfAbsent(vid, entry.track)
            }

            val artist = entry.track.artist.trim()
            if (artist.isNotBlank()) {
                artistCounts[artist] = (artistCounts[artist] ?: 0) + 1
                artistMs[artist] = (artistMs[artist] ?: 0L) + ms
            }

            val album = entry.track.album?.trim().orEmpty()
            if (album.isNotBlank()) {
                albumCounts[album] = (albumCounts[album] ?: 0) + 1
                albumMs[album] = (albumMs[album] ?: 0L) + ms
                if (album !in albumArt && entry.track.artworkUrl.isNotBlank()) {
                    albumArt[album] = entry.track.artworkUrl
                }
                if (album !in albumIds && !entry.track.albumId.isNullOrBlank()) {
                    albumIds[album] = entry.track.albumId
                }
            }

            if (entry.playedAtMs > 0L) {
                val zdt = Instant.ofEpochMilli(entry.playedAtMs).atZone(zoneId)
                hourCounts[zdt.hour]++
                dayOfWeekCounts[zdt.dayOfWeek.value]++
                dayStrings.add(zdt.toLocalDate().toString())
                val ym = YearMonth.from(zdt)
                monthCounts[ym] = (monthCounts[ym] ?: 0) + 1
                monthMs[ym] = (monthMs[ym] ?: 0L) + ms
            }
        }

        val (currentStreak, longestStreak) = computeStreaksFromDayStrings(
            dayKeysAsc = dayStrings.sorted(),
            today = today
        )

        val peakHour = hourCounts.indices.maxByOrNull { hourCounts[it] }?.takeIf { hourCounts[it] > 0 }
        val peakDayOfWeek = (1..7).maxByOrNull { dayOfWeekCounts[it] }?.takeIf { dayOfWeekCounts[it] > 0 }

        val topTracks = trackCounts.entries
            .sortedByDescending { it.value }
            .take(10)
            .mapNotNull { (vid, count) ->
                trackSamples[vid]?.let { TrackPlayStat(track = it, playCount = count) }
            }

        val topArtists = artistCounts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { artistMs[it.key] ?: 0L }
            )
            .take(8)
            .map { (artist, count) ->
                ArtistPlayStat(
                    artist = artist,
                    totalPlays = count,
                    estimatedMinutes = (artistMs[artist] ?: 0L) / 60_000L
                )
            }

        val topAlbums = albumCounts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { albumMs[it.key] ?: 0L }
            )
            .take(6)
            .map { (album, count) ->
                AlbumPlayStat(
                    album = album,
                    albumId = albumIds[album],
                    artworkUrl = albumArt[album].orEmpty(),
                    totalPlays = count,
                    estimatedMinutes = (albumMs[album] ?: 0L) / 60_000L
                )
            }

        val currentYm = YearMonth.from(today)
        val monthlyHours = (5 downTo 0).map { offset ->
            val ym = currentYm.minusMonths(offset.toLong())
            val ms = monthMs[ym] ?: 0L
            val mins = ms / 60_000L
            val rawLabel = MONTH_LABEL_FORMATTER.format(ym.atDay(1)).trimEnd('.')
            MonthlyListeningStat(
                yearMonthKey = ym.toString(),
                label = rawLabel.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(SPANISH_LOCALE) else ch.toString()
                },
                hours = mins / 60f,
                minutes = mins,
                playCount = monthCounts[ym] ?: 0
            )
        }

        return ListeningStatsSummary(
            totalPlays = filtered.size,
            uniqueTracks = trackSamples.size,
            estimatedMinutes = totalListenedMs / 60_000L,
            topTracks = topTracks,
            topArtists = topArtists,
            totalListenedMs = totalListenedMs,
            topAlbums = topAlbums,
            peakHour = peakHour,
            peakDayOfWeek = peakDayOfWeek,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            monthlyHours = monthlyHours,
            period = period
        )
    }

    fun computeLikeBackoffMs(attemptAfterFailure: Int): Long {
        val shift = (attemptAfterFailure - 1).coerceIn(0, 6)
        return 1_000L shl shift
    }

    fun sectionDayBounds(
        sectionTitle: String,
        sectionIndex: Int,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val norm = sectionTitle.trim().lowercase(SPANISH_LOCALE)
        val daysAgo = when {
            norm.contains("hoy") || norm.contains("today") -> 0L
            norm.contains("ayer") || norm.contains("yesterday") -> 1L
            norm.contains("esta semana") || norm.contains("this week") -> 2L.coerceAtLeast(sectionIndex.toLong())
            norm.contains("semana pasada") || norm.contains("last week") -> 7L
            norm.contains("este mes") || norm.contains("this month") -> 14L
            else -> sectionIndex.toLong().coerceAtLeast(0L)
        }
        val targetDate = today.minusDays(daysAgo)
        val dayStartMs = targetDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEndMs = if (daysAgo == 0L) {
            nowMs
        } else {
            minOf(
                nowMs,
                targetDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            )
        }
        return dayStartMs to maxOf(dayStartMs, dayEndMs)
    }

    fun resolveStepDurationMs(track: Track): Long {
        if (track.durationMs > 0L) return track.durationMs
        return resolveTrackDurationMs(track)
    }

    fun calculateSectionPlayedTimestamps(
        sections: List<YouTubeHistorySection>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<RecentTrackEntity> {
        val out = mutableListOf<RecentTrackEntity>()
        val seenIds = mutableSetOf<String>()
        sections.forEachIndexed { sectionIndex, section ->
            val (minMs, maxMs) = sectionDayBounds(section.title, sectionIndex, nowMs, zoneId)
            var cursorMs = maxMs
            section.tracks.forEachIndexed { idx, track ->
                if (track.videoId.isBlank() || !seenIds.add(track.videoId)) return@forEachIndexed
                if (idx > 0) {
                    val prevDuration = resolveStepDurationMs(section.tracks[idx - 1]).coerceAtLeast(1_000L)
                    cursorMs = (cursorMs - prevDuration).coerceIn(minMs, maxMs)
                }
                out.add(
                    RecentTrackEntity(
                        videoId = track.videoId,
                        title = track.title,
                        artist = track.artist,
                        artistId = track.artistId,
                        album = track.album,
                        albumId = track.albumId,
                        artworkUrl = track.artworkUrl,
                        durationText = track.durationText,
                        durationMs = track.durationMs,
                        playedAt = cursorMs,
                        playCount = 1
                    )
                )
            }
        }
        return out
    }

    fun prepareRecentTrackBatchUpserts(
        candidates: List<RecentTrackEntity>,
        existingById: Map<String, RecentTrackEntity>,
        nowMs: Long
    ): List<RecentTrackEntity> {
        val upserts = mutableListOf<RecentTrackEntity>()
        for (cand in candidates) {
            if (cand.videoId.isBlank()) continue
            val existing = existingById[cand.videoId]
            if (existing == null) {
                upserts.add(cand.copy(playCount = cand.playCount.coerceAtLeast(1)))
            } else {
                val withinDedupWindow = nowMs - existing.playedAt in 0L until HISTORY_DEDUP_WINDOW_MS
                if (!withinDedupWindow && cand.playedAt > existing.playedAt) {
                    upserts.add(
                        cand.copy(
                            playCount = existing.playCount.coerceAtLeast(1)
                        )
                    )
                }
            }
        }
        return upserts
    }
}
