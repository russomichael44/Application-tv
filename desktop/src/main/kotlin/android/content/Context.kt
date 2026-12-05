package android.content

import java.io.File

/**
 * Équivalent Windows (minimal) du Context Android, pour le code partagé avec l'application
 * Android : les réglages sont enregistrés dans des fichiers du dossier [dir].
 */
open class Context(private val dir: File) {

    private val stores = HashMap<String, SharedPreferences>()

    @Synchronized
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        stores.getOrPut(name) { FileSharedPreferences(File(dir, "$name.properties")) }

    companion object {
        const val MODE_PRIVATE = 0
    }
}
