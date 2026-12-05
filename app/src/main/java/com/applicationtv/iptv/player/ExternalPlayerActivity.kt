package com.applicationtv.iptv.player

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.data.PlaybackProgress

/**
 * Écran invisible qui ouvre la vidéo dans le lecteur externe choisi (VLC…),
 * puis, au retour, mémorise la position atteinte et enchaîne l'épisode suivant.
 */
class ExternalPlayerActivity : ComponentActivity() {

    private val app get() = IptvApplication.instance

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        onPlayerClosed(result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Écran recréé pendant que le lecteur externe est ouvert : son résultat arrivera ici.
        if (savedInstanceState != null) return
        launchCurrent()
    }

    private fun launchCurrent() {
        val item = PlayerQueue.items.getOrNull(PlayerQueue.index) ?: return finish()
        val prefs = app.settings.preferences
        val fromBeginning = PlayerQueue.startFromBeginning
        PlayerQueue.startFromBeginning = false
        val resumeAt = if (!item.isLive && prefs.resume && !fromBeginning) {
            item.progressKey?.let { app.progress.resumePosition(it) }
        } else {
            null
        }

        val packageName = ExternalPlayers.chosenPackage(this, prefs.externalPlayer)
        if (packageName == null && ExternalPlayers.installed(this).isEmpty()) {
            fallBackToInternal("Aucun lecteur externe installé : lecture avec le lecteur intégré.")
            return
        }
        try {
            launcher.launch(ExternalPlayers.intentFor(item, packageName, resumeAt))
        } catch (e: ActivityNotFoundException) {
            fallBackToInternal("Impossible d'ouvrir le lecteur externe : lecture avec le lecteur intégré.")
        }
    }

    private fun fallBackToInternal(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        startActivity(Intent(this, PlayerActivity::class.java))
        finish()
    }

    /** Le lecteur externe est fermé : position de reprise et épisode suivant. */
    private fun onPlayerClosed(data: Intent?) {
        val item = PlayerQueue.items.getOrNull(PlayerQueue.index)
        val extras = data?.extras
        if (item == null || item.isLive || extras == null) {
            finish()
            return
        }

        @Suppress("DEPRECATION")
        fun number(vararg keys: String): Long? = keys.firstNotNullOfOrNull { (extras.get(it) as? Number)?.toLong() }

        // VLC : extra_position / extra_duration ; MX Player et Just Player : position / duration.
        val duration = number("extra_duration", "duration")?.takeIf { it > 0 }
        val endBy = extras.getString("end_by")
        val position = if (endBy == "playback_completion") duration else number("extra_position", "position")
        val key = item.progressKey
        if (key != null && position != null && duration != null) app.progress.save(key, position, duration)

        val finished = endBy == "playback_completion" ||
            (endBy == null && position != null && duration != null && position >= duration * PlaybackProgress.WATCHED_RATIO)
        if (finished && app.settings.preferences.autoNext && PlayerQueue.index < PlayerQueue.items.lastIndex) {
            PlayerQueue.index++
            launchCurrent()
        } else {
            finish()
        }
    }
}
