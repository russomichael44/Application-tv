package com.applicationtv.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Type de connexion choisi sur l'écran d'accueil. */
enum class LoginMode(val label: String) {
    XTREAM("Xtream Codes"),
    M3U("Lien M3U"),
}

enum class PlayerChoice(val label: String) {
    INTERNAL("Lecteur intégré"),
    EXTERNAL("Lecteur externe (VLC, MX Player…)"),
}

/** Contenus lus avec le lecteur externe (les autres restent dans le lecteur intégré). */
enum class ExternalScope(val label: String) {
    ALL("Tout : direct, films et séries"),
    VOD("Films et séries seulement"),
    LIVE("Chaînes en direct seulement"),
    ;

    fun includes(isLive: Boolean): Boolean = when (this) {
        ALL -> true
        VOD -> !isLive
        LIVE -> isLive
    }
}

enum class LiveFormat(val label: String) {
    TS("MPEG-TS (.ts) – recommandé"),
    HLS("HLS (.m3u8)"),
}

enum class BufferSize(val label: String) {
    LOW("Faible – démarrage rapide"),
    NORMAL("Normale"),
    HIGH("Élevée – connexion instable"),
}

enum class AspectMode(val label: String, val shortLabel: String) {
    FIT("Adapter à l'écran (format d'origine)", "Original"),
    FILL("Étirer sur tout l'écran", "Étiré"),
    ZOOM("Zoomer (remplit l'écran, recadre les bords)", "Zoom"),
    RATIO_16_9("Forcer en 16:9", "16:9"),
    RATIO_4_3("Forcer en 4:3", "4:3"),
}

/** Thème (couleurs du fond d'écran et des listes). */
enum class BackgroundTheme(val label: String) {
    NUIT("Bleu nuit"),
    NOIR("Noir intense"),
    OCEAN("Océan"),
    VIOLET("Violet"),
    FORET("Forêt"),
    CREPUSCULE("Coucher de soleil"),
    ROUGE("Rouge cinéma"),
    ARDOISE("Gris ardoise"),
}

/** Taille du texte dans les menus et les listes. */
enum class TextSize(val label: String, val scale: Float) {
    NORMAL("Normale", 1.0f),
    LARGE("Grande", 1.15f),
    XLARGE("Très grande", 1.3f),
}

enum class AudioLanguage(val label: String, val code: String?) {
    AUTO("Automatique", null),
    FRENCH("Français", "fr"),
    ENGLISH("Anglais", "en"),
}

enum class FolderSort(val label: String) {
    PROVIDER("Ordre du fournisseur"),
    ALPHABETICAL("Alphabétique (A → Z)"),
}

enum class ItemSort(val label: String) {
    PROVIDER("Ordre du fournisseur"),
    ALPHABETICAL("Alphabétique (A → Z)"),
    RECENT("Ajouts récents d'abord"),
}

/** Tous les réglages modifiables depuis l'écran « Paramètres ». */
data class Preferences(
    val player: PlayerChoice = PlayerChoice.INTERNAL,
    /** Application du lecteur externe (ex. « org.videolan.vlc ») ; null : choisir à chaque lecture. */
    val externalPlayer: String? = null,
    val externalScope: ExternalScope = ExternalScope.ALL,
    val liveFormat: LiveFormat = LiveFormat.TS,
    val buffer: BufferSize = BufferSize.NORMAL,
    val aspect: AspectMode = AspectMode.FIT,
    val audioLanguage: AudioLanguage = AudioLanguage.AUTO,
    val subtitles: Boolean = false,
    val resume: Boolean = true,
    val autoNext: Boolean = true,
    val folderSort: FolderSort = FolderSort.PROVIDER,
    val itemSort: ItemSort = ItemSort.PROVIDER,
    val hideAdult: Boolean = false,
    val theme: BackgroundTheme = BackgroundTheme.NUIT,
    val textSize: TextSize = TextSize.NORMAL,
)

/**
 * Une playlist enregistrée : un compte Xtream Codes (serveur, identifiant,
 * mot de passe) ou un lien M3U. Plusieurs playlists peuvent être enregistrées ;
 * une seule est active à la fois.
 */
data class Playlist(
    val id: String,
    val name: String,
    val mode: LoginMode,
    val server: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
) {
    val credentials: Credentials get() = Credentials(server, username, password)

    /** Ex. « Xtream Codes · pro.ipcover.lol · michel » ou « Lien M3U · exemple.com ». */
    val description: String
        get() = when (mode) {
            LoginMode.XTREAM -> listOf(mode.label, hostOf(server), username)
            LoginMode.M3U -> listOf(mode.label, hostOf(m3uUrl))
        }.filter { it.isNotBlank() }.joinToString(" · ")

    companion object {
        fun hostOf(url: String): String =
            url.trim().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':')

        /** Nom proposé quand l'utilisateur n'en saisit pas. */
        fun defaultName(mode: LoginMode, server: String, username: String, m3uUrl: String): String = when (mode) {
            LoginMode.XTREAM -> listOf(username.trim(), hostOf(server)).filter { it.isNotEmpty() }.joinToString(" · ")
            LoginMode.M3U -> hostOf(m3uUrl).ifEmpty { "Liste M3U" }
        }.ifEmpty { "Ma playlist" }
    }
}

class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // Observables par l'interface : un changement de thème ou de playlist s'applique tout de suite.
    private val playlistsState = mutableStateOf<List<Playlist>>(emptyList())
    private val activeIdState = mutableStateOf<String?>(null)
    private val preferencesState = mutableStateOf(Preferences())

    init {
        migrateLegacyLogin()
        playlistsState.value = readPlaylists()
        activeIdState.value = prefs.getString(KEY_ACTIVE, null)
        preferencesState.value = readPreferences()
    }

    // ------------------------------------------------------------------ Playlists

    val playlists: List<Playlist> get() = playlistsState.value

    /** Playlist utilisée actuellement (null : aucune choisie). */
    val activePlaylist: Playlist? get() = activeIdState.value?.let { id -> playlists.firstOrNull { it.id == id } }

    val isLoggedIn: Boolean get() = activePlaylist != null
    val loginMode: LoginMode get() = activePlaylist?.mode ?: LoginMode.XTREAM
    val m3uUrl: String get() = activePlaylist?.m3uUrl.orEmpty()
    val username: String get() = activePlaylist?.username.orEmpty()
    val credentials: Credentials get() = activePlaylist?.credentials ?: Credentials(DEFAULT_SERVER, "", "")

    /** Ajoute la playlist, ou la remplace si elle existe déjà (même id). */
    fun savePlaylist(playlist: Playlist) {
        val list = playlists.toMutableList()
        val index = list.indexOfFirst { it.id == playlist.id }
        if (index >= 0) list[index] = playlist else list.add(playlist)
        writePlaylists(list)
    }

    fun removePlaylist(id: String) {
        writePlaylists(playlists.filterNot { it.id == id })
        if (activeIdState.value == id) setActive(null)
    }

    fun setActive(id: String?) {
        prefs.edit().putString(KEY_ACTIVE, id).apply()
        activeIdState.value = id
    }

    fun newPlaylistId(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    private fun readPlaylists(): List<Playlist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Playlist(
                    id = o.getString("id"),
                    name = o.optString("name"),
                    mode = LoginMode.entries.firstOrNull { it.name == o.optString("mode") } ?: LoginMode.XTREAM,
                    server = o.optString("server"),
                    username = o.optString("username"),
                    password = o.optString("password"),
                    m3uUrl = o.optString("m3u"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writePlaylists(list: List<Playlist>) {
        val array = JSONArray()
        list.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("mode", it.mode.name)
                    .put("server", it.server)
                    .put("username", it.username)
                    .put("password", it.password)
                    .put("m3u", it.m3uUrl),
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
        playlistsState.value = list
    }

    /** Reprend la connexion enregistrée par les versions précédentes (une seule playlist). */
    private fun migrateLegacyLogin() {
        if (prefs.contains(KEY_PLAYLISTS)) return
        val server = prefs.getString(KEY_SERVER, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_SERVER
        val user = prefs.getString(KEY_USER, "").orEmpty()
        val pass = prefs.getString(KEY_PASS, "").orEmpty()
        val m3u = prefs.getString(KEY_M3U, "").orEmpty()
        val list = buildList {
            if (user.isNotEmpty() && pass.isNotEmpty()) {
                add(Playlist(LEGACY_XTREAM, Playlist.defaultName(LoginMode.XTREAM, server, user, ""), LoginMode.XTREAM, server, user, pass))
            }
            if (m3u.isNotBlank()) {
                add(Playlist(LEGACY_M3U, Playlist.defaultName(LoginMode.M3U, "", "", m3u), LoginMode.M3U, m3uUrl = m3u))
            }
        }
        val wasM3u = prefs.getString(KEY_MODE, null) == LoginMode.M3U.name
        val active = list.firstOrNull { (it.mode == LoginMode.M3U) == wasM3u } ?: list.firstOrNull()
        writePlaylists(list)
        prefs.edit()
            .putString(KEY_ACTIVE, active?.id)
            .remove(KEY_SERVER).remove(KEY_USER).remove(KEY_PASS).remove(KEY_MODE).remove(KEY_M3U)
            .apply()
    }

    // ------------------------------------------------------------------ Réglages

    var preferences: Preferences
        get() = preferencesState.value
        set(p) {
            prefs.edit()
                .putString("player", p.player.name)
                .putString("external_player", p.externalPlayer)
                .putString("external_scope", p.externalScope.name)
                .putString("live_format", p.liveFormat.name)
                .putString("buffer", p.buffer.name)
                .putString("aspect", p.aspect.name)
                .putString("audio_language", p.audioLanguage.name)
                .putBoolean("subtitles", p.subtitles)
                .putBoolean("resume", p.resume)
                .putBoolean("auto_next", p.autoNext)
                .putString("folder_sort", p.folderSort.name)
                .putString("item_sort", p.itemSort.name)
                .putBoolean("hide_adult", p.hideAdult)
                .putString("theme", p.theme.name)
                .putString("text_size", p.textSize.name)
                .apply()
            preferencesState.value = p
        }

    private fun readPreferences(): Preferences {
        val d = Preferences()
        return Preferences(
            player = enumPref("player", d.player),
            externalPlayer = prefs.getString("external_player", null)?.takeIf { it.isNotBlank() },
            externalScope = enumPref("external_scope", d.externalScope),
            liveFormat = enumPref("live_format", d.liveFormat),
            buffer = enumPref("buffer", d.buffer),
            aspect = enumPref("aspect", d.aspect),
            audioLanguage = enumPref("audio_language", d.audioLanguage),
            subtitles = prefs.getBoolean("subtitles", d.subtitles),
            resume = prefs.getBoolean("resume", d.resume),
            autoNext = prefs.getBoolean("auto_next", d.autoNext),
            folderSort = enumPref("folder_sort", d.folderSort),
            itemSort = enumPref("item_sort", d.itemSort),
            hideAdult = prefs.getBoolean("hide_adult", d.hideAdult),
            theme = enumPref("theme", d.theme),
            textSize = enumPref("text_size", d.textSize),
        )
    }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E {
        val name = prefs.getString(key, null) ?: return default
        return enumValues<E>().firstOrNull { it.name == name } ?: default
    }

    companion object {
        /** Adresse du serveur utilisée par défaut. */
        const val DEFAULT_SERVER = "http://pro.ipcover.lol:8080/"

        /** Playlists reprises des versions précédentes (leurs favoris sont conservés). */
        const val LEGACY_XTREAM = "legacy-xtream"
        const val LEGACY_M3U = "legacy-m3u"

        /**
         * Préfixe des favoris et positions de lecture d'une playlist :
         * chaque playlist garde les siens.
         */
        fun storagePrefix(playlistId: String?): String = when (playlistId) {
            null, LEGACY_XTREAM -> ""
            LEGACY_M3U -> "m3u_"
            else -> "pl_${playlistId}_"
        }

        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_ACTIVE = "active_playlist"

        // Anciennes clés (avant les playlists multiples)
        private const val KEY_SERVER = "server"
        private const val KEY_USER = "username"
        private const val KEY_PASS = "password"
        private const val KEY_MODE = "login_mode"
        private const val KEY_M3U = "m3u_url"
    }
}
