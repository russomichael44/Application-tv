package com.applicationtv.iptv.player

/** Adresse et type des flux envoyés au Chromecast. */
object CastUrls {

    /**
     * Le Chromecast lit le HLS (.m3u8) mais pas le MPEG-TS brut (.ts) :
     * pour une chaîne en direct au format .ts, on demande la version .m3u8
     * (proposée par les serveurs Xtream).
     */
    fun castUrl(url: String, isLive: Boolean): String {
        val queryStart = url.indexOf('?').takeIf { it >= 0 } ?: url.length
        val path = url.substring(0, queryStart)
        val query = url.substring(queryStart)
        return if (isLive && path.endsWith(".ts", ignoreCase = true)) {
            path.dropLast(3) + ".m3u8" + query
        } else {
            url
        }
    }

    /** Type MIME d'après l'extension de l'adresse. */
    fun contentType(url: String, isLive: Boolean): String {
        val path = url.substringBefore('?')
        val extension = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return when (extension) {
            "m3u8", "m3u" -> "application/x-mpegURL"
            "mp4", "m4v", "mov" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "ts" -> "video/mp2t"
            else -> if (isLive) "video/mp2t" else "video/mp4"
        }
    }
}
