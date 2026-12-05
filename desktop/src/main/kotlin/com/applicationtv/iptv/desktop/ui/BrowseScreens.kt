package com.applicationtv.iptv.desktop.ui

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.data.Catalog
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.data.PlaybackProgress
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.desktop.Desktop
import com.applicationtv.iptv.desktop.Folder
import com.applicationtv.iptv.desktop.PlayItem
import com.applicationtv.iptv.desktop.Playback

private fun ContentType.icon(): ImageVector = when (this) {
    ContentType.LIVE -> Icons.Filled.LiveTv
    ContentType.MOVIE -> Icons.Filled.Movie
    ContentType.SERIES -> Icons.Filled.Movie
}

/** Les dossiers (catégories) d'une rubrique, plus « Favoris » et « Tout afficher ». */
@Composable
fun CategoriesScreen(type: ContentType, onBack: (() -> Unit)?, onOpenFolder: (Folder) -> Unit) {
    val prefs = Desktop.settings.preferences
    var query by rememberSaveable { mutableStateOf("") }
    val load = rememberLoad(type, Desktop.settings.activePlaylist?.id) { Desktop.repository.categories(type) }
    val favoritesCount = Desktop.favorites.list(type).size

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = type.label, subtitle = "Choisissez un dossier", onBack = onBack) {
            SearchField(query, { query = it }, "Rechercher un dossier", Modifier.width(340.dp))
        }
        when (val state = load.state) {
            Load.Loading -> LoadingBox(
                if (Desktop.settings.loginMode == LoginMode.M3U) "Téléchargement de la liste…" else "Chargement des dossiers…",
            )
            is Load.Failed -> ErrorBox(state.message, load.retry)
            is Load.Ready -> {
                val search = query.trim()
                val folders = remember(state.value, search, prefs.folderSort, prefs.hideAdult) {
                    val wanted = Catalog.normalize(search)
                    Catalog.sortFolders(state.value, prefs.folderSort)
                        .filter { !prefs.hideAdult || !Catalog.isAdult(it.name) }
                        .filter { wanted.isEmpty() || Catalog.normalize(it.name).contains(wanted) }
                }
                val gridState = rememberLazyGridState()
                Box(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(260.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (search.isEmpty()) {
                            item {
                                FolderCard("Favoris", "$favoritesCount", Icons.Filled.Star, AppColors.Gold) {
                                    onOpenFolder(Folder(null, "Favoris", favorites = true))
                                }
                            }
                            item {
                                FolderCard("Tout afficher", null, Icons.Filled.GridView, MaterialTheme.colorScheme.primary) {
                                    onOpenFolder(Folder(null, "Tout afficher"))
                                }
                            }
                        } else {
                            item {
                                FolderCard("Rechercher « $search » partout", null, Icons.Filled.Search, MaterialTheme.colorScheme.primary) {
                                    onOpenFolder(Folder(null, "Recherche", query = search))
                                }
                            }
                        }
                        itemsIndexed(folders) { _, folder ->
                            FolderCard(folder.name, null, Icons.Filled.Folder, MaterialTheme.colorScheme.primary) {
                                onOpenFolder(Folder(folder.id, folder.name))
                            }
                        }
                    }
                    VerticalScrollbar(
                        adapter = rememberScrollbarAdapter(gridState),
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderCard(name: String, badge: String?, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    HoverCard(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp), contentAlignment = Alignment.CenterStart) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (badge != null) {
                Text(
                    badge,
                    modifier = Modifier
                        .background(Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Contenu d'un dossier : liste de chaînes, ou affiches des films et séries. */
@Composable
fun StreamsScreen(
    type: ContentType,
    folder: Folder,
    onBack: (() -> Unit)?,
    onOpenItem: (StreamItem) -> Unit,
    onPlay: (List<PlayItem>, Int) -> Unit,
) {
    val prefs = Desktop.settings.preferences
    var query by rememberSaveable { mutableStateOf(folder.query) }
    val load = rememberLoad(type, folder.id, folder.favorites, Desktop.settings.activePlaylist?.id) {
        if (folder.favorites) emptyList() else Desktop.repository.streams(type, folder.id)
    }
    // Les favoris sont lus directement : la liste se met à jour quand on retire une étoile.
    val state: Load<List<StreamItem>> = if (folder.favorites) Load.Ready(Desktop.favorites.list(type)) else load.state

    Column(Modifier.fillMaxSize()) {
        val count = (state as? Load.Ready)?.value?.size
        ScreenHeader(
            title = folder.name,
            subtitle = type.label + (count?.let { " · $it élément(s)" } ?: ""),
            onBack = onBack,
        ) {
            SearchField(query, { query = it }, "Rechercher", Modifier.width(340.dp))
        }
        when (state) {
            Load.Loading -> LoadingBox()
            is Load.Failed -> ErrorBox(state.message, load.retry)
            is Load.Ready -> {
                val source = state.value
                val normalized = remember(source) { source.map { Catalog.normalize(it.name) } }
                val search = Catalog.normalize(query.trim())
                val items = remember(source, normalized, search, prefs.itemSort) {
                    val filtered = if (search.isEmpty()) source else source.filterIndexed { i, _ -> normalized[i].contains(search) }
                    Catalog.sortItems(filtered, prefs.itemSort)
                }
                when {
                    items.isEmpty() && folder.favorites -> EmptyBox("Aucun favori pour l'instant.\nCliquez sur l'étoile d'une chaîne, d'un film ou d'une série pour l'ajouter ici.")
                    items.isEmpty() -> EmptyBox(if (search.isEmpty()) "Ce dossier est vide." else "Aucun résultat pour « ${query.trim()} ».")
                    type == ContentType.LIVE -> ChannelList(items) { index -> onPlay(Playback.liveItems(items), index) }
                    else -> PosterGrid(items, onOpenItem)
                }
            }
        }
    }
}

@Composable
private fun ChannelList(channels: List<StreamItem>, onPlay: (Int) -> Unit) {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(channels) { index, channel ->
                HoverCard(onClick = { onPlay(index) }, modifier = Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.CenterStart) {
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (channel.num > 0) channel.num.toString() else "",
                            modifier = Modifier.width(44.dp),
                            color = AppColors.TextSecondary,
                            fontWeight = FontWeight.Bold,
                        )
                        Box(
                            Modifier.size(width = 72.dp, height = 46.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x22FFFFFF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            NetImage(channel.image, Modifier.fillMaxSize().padding(4.dp), ContentScale.Fit, 160, Icons.Filled.LiveTv)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            channel.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AppColors.TextSecondary)
                        FavoriteButton(channel)
                    }
                }
            }
        }
        VerticalScrollbar(adapter = rememberScrollbarAdapter(listState), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun PosterGrid(items: List<StreamItem>, onOpenItem: (StreamItem) -> Unit) {
    val gridState = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(170.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 4.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(items) { _, item ->
                PosterCard(item) { onOpenItem(item) }
            }
        }
        VerticalScrollbar(adapter = rememberScrollbarAdapter(gridState), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun PosterCard(item: StreamItem, onClick: () -> Unit) {
    HoverCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Color(0x22FFFFFF))) {
                NetImage(item.image, Modifier.fillMaxSize(), ContentScale.Crop, 360, item.type.icon())
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color(0x88000000), RoundedCornerShape(20.dp))) {
                    FavoriteButton(item)
                }
                if (item.type == ContentType.MOVIE) {
                    val fraction = Desktop.progress.fraction(PlaybackProgress.movieKey(item.id))
                    if (fraction != null && fraction > 0f) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color(0x55000000),
                        )
                    }
                }
            }
            Text(
                item.name,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Étoile : ajoute ou retire des favoris. */
@Composable
fun FavoriteButton(item: StreamItem) {
    val favorite = Desktop.favorites.isFavorite(item.type, item.id)
    IconButton(onClick = { Desktop.favorites.toggle(item) }) {
        Icon(
            if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            contentDescription = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
            tint = if (favorite) AppColors.Gold else Color.White,
        )
    }
}
