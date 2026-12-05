# Les bibliothèques utilisées (OkHttp, Media3, Coil, Compose) fournissent
# leurs propres règles. Seuls quelques avertissements optionnels sont ignorés.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Décodeur FFmpeg chargé par réflexion par DefaultRenderersFactory.
-keep class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer { <init>(...); }
-keep class androidx.media3.decoder.ffmpeg.FfmpegLibrary { *; }

# Configuration Chromecast, déclarée dans le manifeste (chargée par son nom).
-keep class com.applicationtv.iptv.player.CastOptionsProvider { *; }
