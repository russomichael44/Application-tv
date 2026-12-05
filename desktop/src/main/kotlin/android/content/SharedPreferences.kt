package android.content

import java.io.File
import java.io.IOException
import java.util.Properties

/** Équivalent Windows des SharedPreferences Android (sous-ensemble utilisé par TVPro). */
interface SharedPreferences {
    fun getString(key: String, defValue: String?): String?
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun contains(key: String): Boolean
    val all: Map<String, *>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}

/** Réglages enregistrés dans un fichier « .properties » (écriture atomique). */
class FileSharedPreferences(private val file: File) : SharedPreferences {

    private val values = HashMap<String, String>()

    init {
        if (file.isFile) {
            try {
                val properties = Properties()
                file.reader(Charsets.UTF_8).use { properties.load(it) }
                properties.stringPropertyNames().forEach { values[it] = properties.getProperty(it) }
            } catch (e: IOException) {
                // fichier illisible : on repart de zéro
            }
        }
    }

    @Synchronized
    override fun getString(key: String, defValue: String?): String? = values[key] ?: defValue

    @Synchronized
    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key]?.toBooleanStrictOrNull() ?: defValue

    @Synchronized
    override fun getInt(key: String, defValue: Int): Int = values[key]?.toIntOrNull() ?: defValue

    @Synchronized
    override fun getLong(key: String, defValue: Long): Long = values[key]?.toLongOrNull() ?: defValue

    @Synchronized
    override fun contains(key: String): Boolean = values.containsKey(key)

    override val all: Map<String, *>
        @Synchronized get() = HashMap(values)

    override fun edit(): SharedPreferences.Editor = FileEditor()

    @Synchronized
    private fun commitChanges(changes: Map<String, String?>, clear: Boolean): Boolean {
        if (clear) values.clear()
        changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
        return try {
            file.parentFile?.mkdirs()
            val properties = Properties()
            values.forEach { (key, value) -> properties.setProperty(key, value) }
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writer(Charsets.UTF_8).use { properties.store(it, null) }
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
            true
        } catch (e: IOException) {
            false
        }
    }

    private inner class FileEditor : SharedPreferences.Editor {
        private val changes = LinkedHashMap<String, String?>()
        private var clear = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor = set(key, value)
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = set(key, value.toString())
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = set(key, value.toString())
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = set(key, value.toString())
        override fun remove(key: String): SharedPreferences.Editor = set(key, null)

        override fun clear(): SharedPreferences.Editor {
            clear = true
            return this
        }

        override fun apply() {
            commit()
        }

        private fun set(key: String, value: String?): SharedPreferences.Editor {
            changes[key] = value
            return this
        }
        override fun commit(): Boolean = commitChanges(changes, clear)
    }
}
