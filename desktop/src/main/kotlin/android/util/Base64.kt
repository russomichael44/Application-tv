package android.util

/** Équivalent Windows de android.util.Base64 (décodage seulement). */
object Base64 {
    const val DEFAULT = 0

    /** Ignore les retours à la ligne et espaces, comme le décodeur Android. */
    fun decode(str: String, flags: Int): ByteArray = java.util.Base64.getMimeDecoder().decode(str)
}
