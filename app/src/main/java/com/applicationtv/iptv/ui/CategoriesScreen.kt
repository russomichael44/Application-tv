package com.applicationtv.iptv.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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

/** Identifiants des dossiers « virtuels ». */
const val FOLDER_FAVORITES = "__favoris__"
const val FOLDER_ALL = "__tout__"

private data class FolderEntry(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val tint: Color,
    val count: Int? = null,
)

/**
 * Liste des dossiers d'une rubrique (TV en direct, Films ou Séries),
 * avec une recherche dans les dossiers et dans tout le contenu.
 */
@Composable
fun CategoriesScreen(
    type: ContentType,
    onOpenFolder: (id: String, name: String) -> Unit,
    onOpenItem: (StreamItem) -> Unit,
    onBack: () -> Unit,
) {
    val app = IptvApplication.instance
    val context = LocalContext.current
    val prefs = remember { app.settings.preferences }
    var query by rememberSaveable { mutableStateOf("") }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val gridState = rememberLazyGridState()

    val load = rememberLoadable(type) { app.repository.categories(type) }
    val searching = query.trim().length >= 2
    val searchLoad = if (searching) {
        rememberLoadable(type, "all") {
            val all = app.repository.streams(type, null)
            withContext(Dispatchers.Default) { all.map { it to Catalog.normalize(it.name) } }
        }
    } else {
        null
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = type.label,
            subtitle = "Choisissez un dossier",
            onBack = onBack,
            actions = {
                RefreshButton {
                    app.repository.clearCache(type)
                    load.retry()
                }
            },
        )
        SearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = when (type) {
                ContentType.LIVE -> "Rechercher une chaîne ou un dossier"
                ContentType.MOVIE -> "Rechercher un film ou un dossier"
                ContentType.SERIES -> "Rechercher une série ou un dossier"
            },
        )

        when (val state = load.state) {
            LoadState.Loading -> LoadingBox("Chargement des dossiers…")
            is LoadState.Error -> ErrorBox(state.message, load.retry)
            is LoadState.Ready -> {
                val categories = state.data
                val favoritesCount = app.favorites.list(type).size
                val primary = MaterialTheme.colorScheme.primary
                val visible = remember(categories, prefs) {
                    val filtered = if (prefs.hideAdult) categories.filterNot { Catalog.isAdult(it.name) } else categories
                    Catalog.sortFolders(filtered, prefs.folderSort)
                }
                val folders = buildList {
                    if (favoritesCount > 0) {
                        add(FolderEntry(FOLDER_FAVORITES, "Favoris", Icons.Filled.Star, AppColors.Gold, favoritesCount))
                    }
                    add(FolderEntry(FOLDER_ALL, "Tout afficher", Icons.Filled.Apps, primary))
                    visible.forEach { add(FolderEntry(it.id, it.name, Icons.Filled.Folder, folderTint(type))) }
                }
                val needle = Catalog.normalize(query.trim())
                val shownFolders = if (needle.isEmpty()) folders else folders.filter {
                    Catalog.normalize(it.name).contains(needle)
                }

                val hiddenCategoryIds = remember(categories, prefs) {
                    if (prefs.hideAdult) categories.filter { Catalog.isAdult(it.name) }.map { it.id }.toSet() else emptySet()
                }
                val searchState = searchLoad?.state
                val indexed = when (searchState) {
                    is LoadState.Ready -> searchState.data
                    else -> null
                }
                val results = remember(indexed, needle, hiddenCategoryIds) {
                    if (indexed == null || needle.length < 2) emptyList()
                    else indexed.asSequence()
                        .filter { (item, name) -> name.contains(needle) && item.categoryId !in hiddenCategoryIds }
                        .map { it.first }
                        .take(MAX_RESULTS)
                        .toList()
                }

                LaunchedEffect(Unit) { focus.requestFocusSafely() }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(320.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (searching) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SectionTitle("Dossiers (${shownFolders.size})")
                        }
                    }
                    itemsIndexed(shownFolders) { index, folder ->
                        FolderCard(
                            folder = folder,
                            focusRequester = if (!searching && index == lastIndex) focus else null,
                            onClick = {
                                if (!searching) lastIndex = index
                                onOpenFolder(folder.id, folder.name)
                            },
                        )
                    }
                    if (searching) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SectionTitle(
                                when (searchState) {
                                    is LoadState.Ready -> "Résultats dans tout le contenu (${results.size}${if (results.size >= MAX_RESULTS) "+" else ""})"
                                    is LoadState.Error -> "Recherche impossible : ${searchState.message}"
                                    else -> "Recherche dans tout le contenu…"
                                },
                            )
                        }
                        itemsIndexed(results) { index, item ->
                            ResultCard(item) {
                                if (item.type == ContentType.LIVE) {
                                    Playback.start(context, Playback.liveItems(results), index)
                                } else {
                                    onOpenItem(item)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_RESULTS = 300

private fun folderTint(type: ContentType) = when (type) {
    ContentType.LIVE -> AppColors.Live.first()
    ContentType.MOVIE -> AppColors.Movies.first()
    ContentType.SERIES -> AppColors.Series.first()
}

@Composable
private fun FolderCard(folder: FolderEntry, focusRequester: FocusRequester?, onClick: () -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp),
        focusRequester = focusRequester,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(folder.icon, contentDescription = null, tint = folder.tint, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                folder.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (folder.count != null) {
                Text(
                    folder.count.toString(),
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun ResultCard(item: StreamItem, onClick: () -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemoteImage(
                url = item.image,
                modifier = Modifier
                    .size(width = if (item.type == ContentType.LIVE) 72.dp else 40.dp, height = 56.dp)
                    .clipRounded(),
                contentScale = if (item.type == ContentType.LIVE) ContentScale.Fit else ContentScale.Crop,
                fallbackText = item.name,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal fun Modifier.clipRounded(radius: Int = 8): Modifier =
    this.then(Modifier.clip(RoundedCornerShape(radius.dp)))
