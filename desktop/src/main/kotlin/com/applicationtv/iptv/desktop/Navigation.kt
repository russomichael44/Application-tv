package com.applicationtv.iptv.desktop

import androidx.compose.runtime.mutableStateListOf
import com.applicationtv.iptv.data.ContentType
import com.applicationtv.iptv.data.StreamItem

/**
 * Un dossier ouvert : favoris, tout le contenu (id null), ou une catégorie du fournisseur.
 * [query] : recherche déjà saisie à l'ouverture.
 */
data class Folder(val id: String?, val name: String, val favorites: Boolean = false, val query: String = "")

sealed interface Screen {
    data object Playlists : Screen
    data class PlaylistEdit(val id: String?) : Screen
    data object Home : Screen
    data object Settings : Screen
    data class Categories(val type: ContentType) : Screen
    data class Streams(val type: ContentType, val folder: Folder) : Screen
    data class Movie(val item: StreamItem) : Screen
    data class Series(val item: StreamItem) : Screen
    data class Player(val items: List<PlayItem>, val index: Int, val fromBeginning: Boolean = false) : Screen
}

/** Pile des écrans (retour avec Échap ou la flèche en haut à gauche). */
class Navigator(start: Screen) {

    class Entry(val id: Int, val screen: Screen)

    private var nextId = 0
    val stack = mutableStateListOf(Entry(nextId++, start))

    /** Appelé quand un écran est fermé définitivement (pour oublier son état). */
    var onRemoved: (Int) -> Unit = {}

    val current: Entry get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun go(screen: Screen) {
        stack.add(Entry(nextId++, screen))
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        onRemoved(stack.removeAt(stack.lastIndex).id)
        return true
    }

    /** Remplace toute la pile par [screen] (ex. après le choix d'une playlist). */
    fun resetTo(screen: Screen) {
        val old = stack.toList()
        stack.clear()
        stack.add(Entry(nextId++, screen))
        old.forEach { onRemoved(it.id) }
    }
}
