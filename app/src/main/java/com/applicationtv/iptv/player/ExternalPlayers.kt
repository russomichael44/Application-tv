package com.applicationtv.iptv.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.Toast

/** Une application capable de lire des vidéos (VLC, MX Player…). */
class ExternalApp(val packageName: String, val label: String, val icon: Drawable?)

/** Lecteurs vidéo externes : détection, installation et lancement. */
object ExternalPlayers {

    const val VLC = "org.videolan.vlc"
    const val MX_PLAYER = "com.mxtech.videoplayer.ad"
    const val MX_PLAYER_PRO = "com.mxtech.videoplayer.pro"
    const val JUST_PLAYER = "com.brouken.player"

    /** Lecteurs proposés à l'installation (application → nom affiché). */
    val suggested = listOf(VLC to "VLC", MX_PLAYER to "MX Player", JUST_PLAYER to "Just Player")

    /** Lecteurs vidéo installés sur l'appareil (sans cette application). */
    fun installed(context: Context, withIcons: Boolean = false): List<ExternalApp> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("http://exemple.com/video.mp4"), "video/*")
        @Suppress("DEPRECATION")
        val activities = try {
            pm.queryIntentActivities(probe, 0)
        } catch (e: Exception) {
            emptyList()
        }
        return activities
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .map { info ->
                ExternalApp(
                    packageName = info.packageName,
                    label = appLabel(context, info.packageName) ?: info.loadLabel(pm).toString(),
                    icon = if (withIcons) runCatching { pm.getApplicationIcon(info.packageName) }.getOrNull() else null,
                )
            }
            .sortedWith(compareBy({ it.packageName != VLC }, { it.label.lowercase() }))
    }

    fun isInstalled(context: Context, packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun appLabel(context: Context, packageName: String): String? = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** Le lecteur choisi s'il est toujours installé, sinon null (choix au moment de lire). */
    fun chosenPackage(context: Context, preferred: String?): String? =
        preferred?.takeIf { isInstalled(context, it) }

    /** Ouvre la fiche de l'application dans la boutique (Play Store, Amazon Appstore…). */
    fun openStore(context: Context, packageName: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(web)
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(context, "Aucune boutique d'applications sur cet appareil.", Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * Intention pour lire [item] dans le lecteur [packageName]
     * (null : l'utilisateur choisit l'application).
     */
    fun intentFor(item: PlayItem, packageName: String?, resumeAt: Long?): Intent {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(item.url), "video/*")
            .putExtra("title", item.title)
            // MX Player et Just Player renvoient la position atteinte à la fermeture.
            .putExtra("return_result", true)
        if (packageName != null) intent.setPackage(packageName)
        if (resumeAt != null && resumeAt > 0) {
            if (packageName == VLC) {
                intent.putExtra("position", resumeAt)
                intent.putExtra("from_start", false)
            } else {
                intent.putExtra("position", resumeAt.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
        }
        return if (packageName == null) Intent.createChooser(intent, "Lire avec…") else intent
    }
}
