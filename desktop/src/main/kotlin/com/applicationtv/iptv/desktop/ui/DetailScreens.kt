package com.applicationtv.iptv.desktop.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.data.Episode
import com.applicationtv.iptv.data.PlaybackProgress
import com.applicationtv.iptv.data.SeriesDetails
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.data.VodInfo
import com.applicationtv.iptv.desktop.Desktop
import com.applicationtv.iptv.desktop.PlayItem
import com.applicationtv.iptv.desktop.Playback

/** Fiche d'un film : affiche, résumé, lecture ou reprise. */
@Composable
fun MovieScreen(item: StreamItem, onBack: (() -> Unit)?, onPlay: (PlayItem, Boolean) -> Unit) {
    val load = rememberLoad(item.id) { Desktop.repository.vodInfo(item.id) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = item.name, subtitle = "Film", onBack = onBack) { FavoriteButton(item) }
        when (val state = load.state) {
            Load.Loading -> LoadingBox()
            // Sans fiche détaillée, le film reste lisible.
            is Load.Failed -> MovieDetails(item, null, onPlay)
            is Load.Ready -> MovieDetails(item, state.value, onPlay)
        }
    }
}

@Composable
private fun MovieDetails(item: StreamItem, info: VodInfo?, onPlay: (PlayItem, Boolean) -> Unit) {
    val key = PlaybackProgress.movieKey(item.id)
    Desktop.progress.version.intValue // relu après la lecture
    val resumeAt = if (Desktop.settings.preferences.resume) Desktop.progress.resumePosition(key) else null
    val playItem = Playback.movieItem(item.id, info?.name ?: item.name, info?.extension ?: item.extension, info?.url ?: item.url)

    Box(Modifier.fillMaxSize()) {
        info?.backdrop?.let { backdrop ->
            NetImage(backdrop, Modifier.fillMaxSize().graphicsLayer(alpha = 0.16f), ContentScale.Crop, 1280)
        }
        Row(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 40.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Box(Modifier.width(260.dp).height(390.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF))) {
                NetImage(info?.poster ?: item.image, Modifier.fillMaxSize(), ContentScale.Crop, 520, Icons.Filled.Movie)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(info?.name ?: item.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                val facts = listOfNotNull(info?.releaseDate, info?.duration, info?.genre, (info?.rating ?: item.rating)?.let { "★ $it" })
                    .filter { it.isNotBlank() }
                if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), color = AppColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (resumeAt != null) {
                        ActionButton("Reprendre à ${formatTime(resumeAt)}", Icons.Filled.PlayArrow, { onPlay(playItem, false) })
                        ActionButton("Depuis le début", Icons.Filled.Replay, { onPlay(playItem, true) }, primary = false)
                    } else {
                        ActionButton("Lecture", Icons.Filled.PlayArrow, { onPlay(playItem, true) })
                    }
                }
                info?.plot?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                info?.director?.takeIf { it.isNotBlank() }?.let { InfoLine("Réalisation", it) }
                info?.cast?.takeIf { it.isNotBlank() }?.let { InfoLine("Avec", it) }
                if (info == null) Text("Résumé indisponible.", color = AppColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text("$label : ", fontWeight = FontWeight.Bold)
        Text(value, color = AppColors.TextSecondary)
    }
}

/** Fiche d'une série : saisons et épisodes. */
@Composable
fun SeriesScreen(item: StreamItem, onBack: (() -> Unit)?, onPlay: (List<PlayItem>, Int) -> Unit) {
    val load = rememberLoad(item.id) { Desktop.repository.seriesInfo(item.id) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = item.name, subtitle = "Série", onBack = onBack) { FavoriteButton(item) }
        when (val state = load.state) {
            Load.Loading -> LoadingBox()
            is Load.Failed -> ErrorBox(state.message, load.retry)
            is Load.Ready -> SeriesDetailsView(item, state.value, onPlay)
        }
    }
}

@Composable
private fun SeriesDetailsView(item: StreamItem, series: SeriesDetails, onPlay: (List<PlayItem>, Int) -> Unit) {
    Desktop.progress.version.intValue // relu après la lecture
    val episodes = series.episodes
    if (episodes.isEmpty()) {
        EmptyBox("Aucun épisode disponible pour cette série.")
        return
    }
    fun play(episode: Episode) = onPlay(Playback.episodeItems(series), episodes.indexOf(episode).coerceAtLeast(0))

    // Épisode à reprendre, sinon le premier pas encore vu.
    val next = episodes.firstOrNull { Desktop.progress.resumePosition(PlaybackProgress.episodeKey(it.id)) != null }
        ?: episodes.firstOrNull { Desktop.progress.fraction(PlaybackProgress.episodeKey(it.id)) == null }
        ?: episodes.first()
    val seasons = series.seasons.ifEmpty { episodes.map { it.season }.distinct() }
    var season by rememberSaveable { mutableIntStateOf(next.season) }
    val shown = episodes.filter { it.season == season }

    Box(Modifier.fillMaxSize()) {
        (series.backdrop ?: series.cover)?.let { NetImage(it, Modifier.fillMaxSize().graphicsLayer(alpha = 0.14f), ContentScale.Crop, 1280) }
        Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 24.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(
                modifier = Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.width(300.dp).height(420.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF))) {
                    NetImage(series.cover ?: item.image, Modifier.fillMaxSize(), ContentScale.Crop, 600, Icons.Filled.VideoLibrary)
                }
                val resume = Desktop.progress.resumePosition(PlaybackProgress.episodeKey(next.id))
                ActionButton(
                    (if (resume != null) "Reprendre " else "Lire ") + Playback.episodeCode(next),
                    Icons.Filled.PlayArrow,
                    { play(next) },
                    Modifier.fillMaxWidth(),
                )
                val facts = listOfNotNull(series.releaseDate, series.genre, series.rating?.let { "★ $it" }).filter { it.isNotBlank() }
                if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), color = AppColors.TextSecondary)
                series.plot?.takeIf { it.isNotBlank() }?.let { Text(it) }
                series.cast?.takeIf { it.isNotBlank() }?.let { InfoLine("Avec", it) }
                Spacer(Modifier.height(24.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                    items(seasons) { number ->
                        val selected = number == season
                        val palette = LocalPalette.current
                        HoverCard(
                            onClick = { season = number },
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) palette.accent else MaterialTheme.colorScheme.surface,
                            hoverColor = if (selected) palette.accentHover else palette.cardHigh,
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Saison $number",
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                val listState = rememberLazyListState()
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(end = 16.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(shown) { episode -> EpisodeRow(series, episode) { play(episode) } }
                    }
                    VerticalScrollbar(adapter = rememberScrollbarAdapter(listState), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(series: SeriesDetails, episode: Episode, onClick: () -> Unit) {
    val fraction = Desktop.progress.fraction(PlaybackProgress.episodeKey(episode.id))
    HoverCard(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(150.dp).height(84.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x22FFFFFF))) {
                NetImage(episode.image ?: series.backdrop ?: series.cover, Modifier.fillMaxSize(), ContentScale.Crop, 300, Icons.Filled.PlayArrow)
                if (fraction != null && fraction > 0f) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color(0x55000000),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${Playback.episodeCode(episode)} · ${episode.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                episode.duration?.takeIf { it.isNotBlank() }?.let { Text(it, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall) }
                episode.plot?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.Filled.PlayArrow, contentDescription = "Lire", modifier = Modifier.size(32.dp))
        }
    }
}
