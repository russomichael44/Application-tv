package android.util

import java.io.Closeable
import java.io.Reader
import com.google.gson.stream.JsonReader as GsonJsonReader

/** Équivalent Windows de android.util.JsonToken. */
enum class JsonToken { BEGIN_ARRAY, END_ARRAY, BEGIN_OBJECT, END_OBJECT, NAME, STRING, NUMBER, BOOLEAN, NULL, END_DOCUMENT }

/** Équivalent Windows de android.util.JsonReader (même fonctionnement, basé sur Gson). */
class JsonReader(input: Reader) : Closeable {

    private val reader = GsonJsonReader(input)

    var isLenient: Boolean
        get() = reader.isLenient
        set(value) {
            reader.isLenient = value
        }

    fun peek(): JsonToken = JsonToken.valueOf(reader.peek().name)
    fun beginObject() = reader.beginObject()
    fun endObject() = reader.endObject()
    fun beginArray() = reader.beginArray()
    fun endArray() = reader.endArray()
    fun hasNext(): Boolean = reader.hasNext()
    fun nextName(): String = reader.nextName()
    fun nextString(): String = reader.nextString()
    fun nextBoolean(): Boolean = reader.nextBoolean()
    fun nextInt(): Int = reader.nextInt()
    fun nextLong(): Long = reader.nextLong()
    fun nextDouble(): Double = reader.nextDouble()
    fun nextNull() = reader.nextNull()
    fun skipValue() = reader.skipValue()
    override fun close() = reader.close()
}
