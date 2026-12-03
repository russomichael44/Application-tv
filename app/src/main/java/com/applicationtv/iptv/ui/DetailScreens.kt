package com.applicationtv.iptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.Episode
import com.applicationtv.iptv.data.PlaybackProgress
import com.applicationtv.iptv.data.SeriesDetails
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.data.VodInfo
import com.applicationtv.iptv.player.Playback

// ======================================================================= Film

@Composable
fun MovieDetailScreen(movieId: String, onBack: () -> Unit) {
    val app = IptvApplication.instance
    val context = LocalContext.current
    val cached = remember(movieId) { app.repository.findCached(ContentType.MOVIE, movieId) }
    val load = rememberLoadable(movieId) { app.repository.vodInfo(movieId) }
    val info = (load.state as? LoadState.Ready<VodInfo>)?.data

    val name = info?.name?.takeIf { it.isNotBlank() } ?: cached?.name ?: ""
    val extension = info?.extension ?: cached?.extension
    val poster = info?.poster ?: cached?.image
    val progressKey = PlaybackProgress.movieKey(movieId)
    app.progress.version.intValue // rafraîchit l'écran au retour du lecteur
    val resumeAt = if (app.settings.preferences.resume) app.progress.resumePosition(progressKey) else null
    val favoriteItem = cached ?: StreamItem(
        type = ContentType.MOVIE, id = movieId, name = name, image = poster, categoryId = null,
        num = 0, added = 0, rating = info?.rating, extension = extension,
    )
    val isFavorite = app.favorites.isFavorite(ContentType.MOVIE, movieId)
    val playFocus = remember { FocusRequester() }

    fun play(fromBeginning: Boolean) {
        val item = Playback.movieItem(movieId, name, extension, info?.url ?: cached?.url)
        Playback.start(context, listOf(item), 0, fromBeginning)
    }

    if (load.state is LoadState.Loading && cached == null) {
        LoadingBox()
        return
    }
    if (load.state is LoadState.Error && cached == null) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Film", onBack = onBack)
            ErrorBox((load.state as LoadState.Error).message, load.retry)
        }
        return
    }

    LaunchedEffect(Unit) { playFocus.requestFocusSafely() }

    DetailLayout(
        backdrop = info?.backdrop ?: poster,
        poster = poster,
        title = name,
        onBack = onBack,
        meta = listOfNotNull(
            info?.releaseDate?.take(4),
            info?.genre,
            info?.duration?.let { formatDuration(it) },
            formatRating(info?.rating ?: cached?.rating)?.let { "★ $it" },
        ),
        plot = info?.plot,
        credits = listOfNotNull(
            info?.director?.let { "Réalisation : $it" },
            info?.cast?.let { "Avec : $it" },
        ),
        loading = load.state is LoadState.Loading,
        buttons = {
            if (resumeAt != null) {
                ActionButton(
                    "Reprendre (${formatClock(resumeAt)})",
                    Icons.Filled.PlayArrow,
                    { play(fromBeginning = false) },
                    primary = true,
                    focusRequester = playFocus,
                )
                ActionButton("Depuis le début", Icons.Filled.Replay, { play(fromBeginning = true) })
            } else {
                ActionButton(
                    "Lire",
                    Icons.Filled.PlayArrow,
                    { play(fromBeginning = true) },
                    primary = true,
                    focusRequester = playFocus,
                )
            }
            FavoriteButton(isFavorite) { app.favorites.toggle(favoriteItem) }
        },
    )
}

// ======================================================================= Série

@Composable
fun SeriesDetailScreen(seriesId: String, onBack: () -> Unit) {
    val app = IptvApplication.instance
    val context = LocalContext.current
    val cached = remember(seriesId) { app.repository.findCached(ContentType.SERIES, seriesId) }
    val load = rememberLoadable(seriesId) { app.repository.seriesInfo(seriesId) }

    when (val state = load.state) {
        LoadState.Loading -> LoadingBox("Chargement des épisodes…")
        is LoadState.Error -> Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = cached?.name ?: "Série", onBack = onBack)
            ErrorBox(state.message, load.retry)
        }
        is LoadState.Ready -> {
            val series = state.data.let { s ->
                if (s.name.isBlank() && cached != null) s.copy(name = cached.name) else s
            }
            SeriesContent(
                series = series,
                cached = cached,
                onBack = onBack,
                onPlay = { index ->
                    Playback.start(context, Playback.episodeItems(series), index)
                },
            )
        }
    }
}

@Composable
private fun SeriesContent(
    series: SeriesDetails,
    cached: StreamItem?,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
) {
    val app = IptvApplication.instance
    app.progress.version.intValue
    val seasons = series.seasons.ifEmpty { listOf(1) }
    var chosenSeason by rememberSaveable { mutableIntStateOf(seasons.first()) }
    val selectedSeason = if (chosenSeason in seasons) chosenSeason else seasons.first()
    val episodes = series.episodes.filter { it.season == selectedSeason }
    val playFocus = remember { FocusRequester() }
    val isFavorite = app.favorites.isFavorite(ContentType.SERIES, series.id)
    val favoriteItem = cached ?: StreamItem(
        type = ContentType.SERIES, id = series.id, name = series.name, image = series.cover,
        categoryId = null, num = 0, added = 0, rating = series.rating, extension = null,
    )

    // Épisode à lancer avec le bouton principal : celui en cours, ou le suivant.
    val all = series.episodes
    val lastWatched = all.indexOfLast { app.progress.fraction(PlaybackProgress.episodeKey(it.id)) != null }
    val (targetIndex, targetLabel) = when {
        all.isEmpty() -> -1 to "Aucun épisode"
        lastWatched < 0 -> 0 to "Lire ${Playback.episodeCode(all[0])}"
        app.progress.resumePosition(PlaybackProgress.episodeKey(all[lastWatched].id)) != null ->
            lastWatched to "Reprendre ${Playback.episodeCode(all[lastWatched])}"
        lastWatched < all.lastIndex -> (lastWatched + 1) to "Suivant : ${Playback.episodeCode(all[lastWatched + 1])}"
        else -> 0 to "Revoir ${Playback.episodeCode(all[0])}"
    }

    LaunchedEffect(Unit) { playFocus.requestFocusSafely() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item {
            DetailHeader(
                backdrop = series.backdrop ?: series.cover ?: cached?.image,
                poster = series.cover ?: cached?.image,
                title = series.name,
                onBack = onBack,
                meta = listOfNotNull(
                    series.releaseDate?.take(4),
                    series.genre,
                    "${seasons.size} saison${if (seasons.size > 1) "s" else ""}",
                    formatRating(series.rating ?: cached?.rating)?.let { "★ $it" },
                ),
                plot = series.plot,
                credits = listOfNotNull(series.cast?.let { "Avec : $it" }),
                loading = false,
                buttons = {
                    if (targetIndex >= 0) {
                        ActionButton(
                            targetLabel,
                            Icons.Filled.PlayArrow,
                            { onPlay(targetIndex) },
                            primary = true,
                            focusRequester = playFocus,
                        )
                    }
                    FavoriteButton(isFavorite) { app.favorites.toggle(favoriteItem) }
                },
            )
        }
        if (seasons.size > 1) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(seasons) { season ->
                        val selected = season == selectedSeason
                        FocusCard(
                            onClick = { chosenSeason = season },
                            modifier = Modifier.height(44.dp),
                            shape = RoundedCornerShape(22.dp),
                            color = if (selected) LocalPalette.current.accent else MaterialTheme.colorScheme.surfaceVariant,
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Saison $season",
                                modifier = Modifier.padding(horizontal = 18.dp),
                                color = Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
        item {
            SectionTitle(
                "Saison $selectedSeason · ${episodes.size} épisode${if (episodes.size > 1) "s" else ""}",
                Modifier.padding(horizontal = 32.dp),
            )
        }
        items(episodes) { episode ->
            EpisodeRow(
                episode = episode,
                progress = app.progress.fraction(PlaybackProgress.episodeKey(episode.id)),
                onClick = { onPlay(all.indexOf(episode)) },
            )
        }
    }
}

@Composable
private fun EpisodeRow(episode: Episode, progress: Float?, onClick: () -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 6.dp),
        focusScale = 1.02f,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(150.dp)) {
                RemoteImage(
                    url = episode.image,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clipRounded(6),
                    fallbackText = "É${episode.number}",
                )
                if (progress != null) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${episode.number}. ${episode.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                episode.duration?.let {
                    Text(
                        formatDuration(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                episode.plot?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ======================================================================= Mise en page commune

@Composable
private fun DetailLayout(
    backdrop: String?,
    poster: String?,
    title: String,
    onBack: () -> Unit,
    meta: List<String>,
    plot: String?,
    credits: List<String>,
    loading: Boolean,
    buttons: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        DetailHeader(backdrop, poster, title, onBack, meta, plot, credits, loading, buttons)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHeader(
    backdrop: String?,
    poster: String?,
    title: String,
    onBack: () -> Unit,
    meta: List<String>,
    plot: String?,
    credits: List<String>,
    loading: Boolean,
    buttons: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        // Image de fond assombrie
        RemoteImage(
            url = backdrop,
            modifier = Modifier
                .matchParentSize(),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            LocalPalette.current.backgroundBottom.copy(alpha = 0.75f),
                            LocalPalette.current.backgroundBottom,
                        ),
                    ),
                ),
        )
        Column {
            ScreenHeader(title = "", onBack = onBack)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 600.dp
                // Téléphone en paysage : écran large mais peu haut, affiche plus petite.
                val shortScreen = LocalConfiguration.current.screenHeightDp < 480
                val posterWidth: Dp = when {
                    !wide -> 120.dp
                    shortScreen -> 140.dp
                    else -> 210.dp
                }
                val posterImage = @Composable {
                    RemoteImage(
                        url = poster,
                        modifier = Modifier
                            .width(posterWidth)
                            .aspectRatio(2f / 3f)
                            .clipRounded(12),
                        fallbackText = title,
                    )
                }
                val titleBlock = @Composable {
                    Text(
                        title,
                        style = when {
                            !wide -> MaterialTheme.typography.headlineSmall
                            shortScreen -> MaterialTheme.typography.headlineMedium
                            else -> MaterialTheme.typography.headlineLarge
                        },
                        fontWeight = FontWeight.Bold,
                    )
                    if (meta.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            meta.joinToString("  ·  "),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val buttonRow = @Composable {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        buttons()
                    }
                }
                if (wide) {
                    Row(
                        modifier = Modifier.padding(start = 32.dp, end = 32.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        posterImage()
                        Spacer(Modifier.width(28.dp))
                        Column(Modifier.weight(1f)) {
                            titleBlock()
                            Spacer(Modifier.height(18.dp))
                            buttonRow()
                            DetailTexts(plot, credits, loading)
                        }
                    }
                } else {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            posterImage()
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) { titleBlock() }
                        }
                        Spacer(Modifier.height(18.dp))
                        buttonRow()
                        DetailTexts(plot, credits, loading)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailTexts(plot: String?, credits: List<String>, loading: Boolean) {
    Spacer(Modifier.height(18.dp))
    if (loading) {
        Text("Chargement des informations…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!plot.isNullOrBlank()) {
        Text(plot, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
    }
    credits.forEach {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun FavoriteButton(isFavorite: Boolean, onClick: () -> Unit) {
    ActionButton(
        if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
        if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
        onClick,
        iconTint = AppColors.Gold,
    )
}

/** « 01:52:00 » → « 1 h 52 », « 5400 » (secondes) → « 1 h 30 ». */
internal fun formatDuration(raw: String): String {
    val parts = raw.split(':').mapNotNull { it.trim().toIntOrNull() }
    val totalMinutes = when {
        parts.size == 3 -> parts[0] * 60 + parts[1]
        parts.size == 2 -> parts[0]
        parts.size == 1 && raw.trim().all { it.isDigit() } -> parts[0] / 60
        else -> return raw
    }
    if (totalMinutes <= 0) return raw
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h ${m.toString().padStart(2, '0')}"
    }
}

internal fun formatClock(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
    else "$m:${s.toString().padStart(2, '0')}"
}
