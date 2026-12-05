package android.net

/** Équivalent Windows de android.net.Uri (encodage des parties d'adresse seulement). */
class Uri private constructor() {
    companion object {
        private const val ALLOWED = "_-!.~'()*"

        /** Encode comme Android : lettres, chiffres et « _-!.~'()* » restent tels quels. */
        fun encode(s: String): String = buildString {
            s.toByteArray(Charsets.UTF_8).forEach { byte ->
                val c = (byte.toInt() and 0xFF).toChar()
                if (c.isAsciiLetterOrDigit() || c in ALLOWED) {
                    append(c)
                } else {
                    append('%').append("%02X".format(byte.toInt() and 0xFF))
                }
            }
        }

        private fun Char.isAsciiLetterOrDigit() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'
    }
}
