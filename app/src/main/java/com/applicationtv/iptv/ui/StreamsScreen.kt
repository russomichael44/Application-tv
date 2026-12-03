package com.applicationtv.iptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.Catalog
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.StreamItem
import com.applicationtv.iptv.player.Playback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Contenu d'un dossier : liste de chaînes, ou grille d'affiches pour les films et séries. */
@Composable
fun StreamsScreen(
    type: ContentType,
    folderId: String,
    folderName: String,
    onOpenItem: (StreamItem) -> Unit,
    onBack: () -> Unit,
) {
    val app = IptvApplication.instance
    val context = LocalContext.current
    val prefs = remember { app.settings.preferences }
    var query by rememberSaveable { mutableStateOf("") }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    // Les favoris se lisent directement (mis à jour dès qu'on ajoute/retire une étoile).
    val load: Loadable<List<StreamItem>> = if (folderId == FOLDER_FAVORITES) {
        val favorites = app.favorites.list(type)
        val sortedFavorites = remember(favorites, prefs) { Catalog.sortItems(favorites, prefs.itemSort) }
        Loadable(LoadState.Ready(sortedFavorites)) {}
    } else {
        rememberLoadable(type, folderId) {
            val items = if (folderId == FOLDER_ALL) {
                val all = app.repository.streams(type, null)
                if (prefs.hideAdult) {
                    val hidden = app.repository.categories(type)
                        .filter { Catalog.isAdult(it.name) }
                        .map { it.id }
                        .toSet()
                    all.filter { it.categoryId !in hidden }
                } else {
                    all
                }
            } else {
                app.repository.streams(type, folderId)
            }
            // Le tri (parfois sur des dizaines de milliers d'éléments) se fait hors de l'écran.
            withContext(Dispatchers.Default) { Catalog.sortItems(items, prefs.itemSort) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        val ready = load.state as? LoadState.Ready<List<StreamItem>>
        ScreenHeader(
            title = folderName,
            subtitle = "${type.label}${ready?.let { " · ${it.data.size} éléments" } ?: ""}",
            onBack = onBack,
            actions = {
                if (folderId != FOLDER_FAVORITES) {
                    RefreshButton {
                        app.repository.clearCache(type)
                        load.retry()
                    }
                }
            },
        )
        SearchField(value = query, onValueChange = { query = it }, placeholder = "Rechercher dans « $folderName »")

        when (val state = load.state) {
            LoadState.Loading -> LoadingBox()
            is LoadState.Error -> ErrorBox(state.message, load.retry)
            is LoadState.Ready -> {
                val sorted = state.data
                val needle = Catalog.normalize(query.trim())
                val searchable = remember(sorted) { lazy { sorted.map { Catalog.normalize(it.name) } } }
                val shown = remember(sorted, needle) {
                    if (needle.isEmpty()) {
                        sorted
                    } else {
                        val names = searchable.value
                        sorted.filterIndexed { i, _ -> names[i].contains(needle) }
                    }
                }
                if (shown.isEmpty()) {
                    EmptyBox(
                        when {
                            query.isNotBlank() -> "Aucun résultat pour « $query »."
                            folderId == FOLDER_FAVORITES -> "Aucun favori pour le moment."
                            else -> "Ce dossier est vide."
                        },
                    )
                } else {
                    LaunchedEffect(Unit) { focus.requestFocusSafely() }
                    val requesterFor = { index: Int -> if (needle.isEmpty() && index == lastIndex) focus else null }
                    if (type == ContentType.LIVE) {
                        ChannelList(
                            channels = shown,
                            requesterFor = requesterFor,
                            onPlay = { index ->
                                if (needle.isEmpty()) lastIndex = index
                                Playback.start(context, Playback.liveItems(shown), index)
                            },
                        )
                    } else {
                        PosterGrid(
                            items = shown,
                            requesterFor = requesterFor,
                            onOpen = { index ->
                                if (needle.isEmpty()) lastIndex = index
                                onOpenItem(shown[index])
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelList(
    channels: List<StreamItem>,
    requesterFor: (Int) -> FocusRequester?,
    onPlay: (Int) -> Unit,
) {
    val app = IptvApplication.instance
    val listState = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Grand écran (TV, tablette) : textes et logos plus grands.
        // Téléphone en paysage : lignes plus compactes pour voir plus de chaînes.
        val large = maxWidth >= 600.dp && LocalConfiguration.current.screenHeightDp >= 480
        val nameStyle = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
        val logoWidth = if (large) 96.dp else 72.dp
        val logoHeight = if (large) 60.dp else 48.dp
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(channels) { index, channel ->
                val favorite = app.favorites.isFavorite(ContentType.LIVE, channel.id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FocusCard(
                        onClick = { onPlay(index) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = if (large) 84.dp else 72.dp),
                        focusRequester = requesterFor(index),
                        focusScale = 1.02f,
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (channel.num > 0) {
                                Text(
                                    channel.num.toString(),
                                    modifier = Modifier.widthIn(min = if (large) 56.dp else 40.dp),
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = nameStyle,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            // Logo sur un fond clair : les logos sombres restent visibles.
                            RemoteImage(
                                url = channel.image,
                                modifier = Modifier
                                    .size(width = logoWidth, height = logoHeight)
                                    .clipRounded(8),
                                contentScale = ContentScale.Fit,
                                fallbackText = channel.name,
                                placeholderColor = Color.White.copy(alpha = 0.14f),
                            )
                            Spacer(Modifier.width(16.dp))
                            Text(
                                channel.name,
                                modifier = Modifier.weight(1f),
                                style = nameStyle,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FocusCard(
                        onClick = { app.favorites.toggle(channel) },
                        modifier = Modifier
                            .width(if (large) 76.dp else 60.dp)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                            tint = if (favorite) AppColors.Gold else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterGrid(
    items: List<StreamItem>,
    requesterFor: (Int) -> FocusRequester?,
    onOpen: (Int) -> Unit,
) {
    val gridState = rememberLazyGridState()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(items) { index, item ->
            PosterCard(item, requesterFor(index)) { onOpen(index) }
        }
    }
}

@Composable
private fun PosterCard(item: StreamItem, focusRequester: FocusRequester?, onClick: () -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        focusRequester = focusRequester,
        focusScale = 1.07f,
    ) {
        Column {
            Box {
                RemoteImage(
                    url = item.image,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f),
                    fallbackText = item.name,
                )
                formatRating(item.rating)?.let { rating ->
                    Text(
                        "★ $rating",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        color = AppColors.Gold,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                item.name,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Note affichable (ex. « 7.4 »), ou null si absente. */
internal fun formatRating(raw: String?): String? {
    val value = raw?.replace(',', '.')?.toDoubleOrNull() ?: return null
    if (value <= 0.0) return null
    return if (value == Math.floor(value)) value.toInt().toString() else String.format(java.util.Locale.ROOT, "%.1f", value)
}
