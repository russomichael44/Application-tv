package com.applicationtv.iptv.data

import android.content.Context

/** Type de connexion choisi sur l'écran d'accueil. */
enum class LoginMode(val label: String) {
    XTREAM("Xtream Codes"),
    M3U("Lien M3U"),
}

enum class PlayerChoice(val label: String) {
    INTERNAL("Lecteur intégré"),
    EXTERNAL("Lecteur externe (VLC, MX Player…)"),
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

enum class AspectMode(val label: String) {
    FIT("Adapter à l'écran"),
    FILL("Étirer"),
    ZOOM("Zoomer (recadrer)"),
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
)

class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_SERVER
        set(value) = prefs.edit().putString(KEY_SERVER, value.trim()).apply()

    val username: String get() = prefs.getString(KEY_USER, "") ?: ""
    val password: String get() = prefs.getString(KEY_PASS, "") ?: ""

    val loginMode: LoginMode get() = enumPref(KEY_MODE, LoginMode.XTREAM)

    /** Lien de la liste M3U (mode « Lien M3U »). */
    var m3uUrl: String
        get() = prefs.getString(KEY_M3U, "") ?: ""
        set(value) = prefs.edit().putString(KEY_M3U, value.trim()).apply()

    val isLoggedIn: Boolean
        get() = when (loginMode) {
            LoginMode.XTREAM -> username.isNotEmpty() && password.isNotEmpty()
            LoginMode.M3U -> m3uUrl.isNotEmpty()
        }

    val credentials: Credentials get() = Credentials(serverUrl, username, password)

    fun saveXtream(server: String, username: String, password: String) {
        prefs.edit()
            .putString(KEY_MODE, LoginMode.XTREAM.name)
            .putString(KEY_SERVER, server.trim())
            .putString(KEY_USER, username)
            .putString(KEY_PASS, password)
            .apply()
    }

    fun saveM3u(url: String) {
        prefs.edit()
            .putString(KEY_MODE, LoginMode.M3U.name)
            .putString(KEY_M3U, url.trim())
            .apply()
    }

    /** Déconnexion : le mot de passe et le lien M3U sont oubliés (l'identifiant et le serveur restent pré-remplis). */
    fun logout() {
        prefs.edit().remove(KEY_PASS).remove(KEY_M3U).apply()
    }

    var preferences: Preferences
        get() {
            val d = Preferences()
            return Preferences(
                player = enumPref("player", d.player),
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
            )
        }
        set(p) {
            prefs.edit()
                .putString("player", p.player.name)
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
                .apply()
        }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E {
        val name = prefs.getString(key, null) ?: return default
        return enumValues<E>().firstOrNull { it.name == name } ?: default
    }

    companion object {
        /** Adresse du serveur utilisée par défaut. */
        const val DEFAULT_SERVER = "http://pro.ipcover.lol:8080/"

        private const val KEY_SERVER = "server"
        private const val KEY_USER = "username"
        private const val KEY_PASS = "password"
        private const val KEY_MODE = "login_mode"
        private const val KEY_M3U = "m3u_url"
    }
}
