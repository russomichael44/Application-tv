package com.applicationtv.iptv.data

import android.util.JsonReader
import android.util.JsonToken

/**
 * Lecture JSON « tolérante » : les serveurs Xtream renvoient souvent des nombres
 * sous forme de texte (et inversement), des tableaux vides à la place d'objets, etc.
 * Toutes les valeurs simples sont donc conservées sous forme de chaîne.
 */
internal typealias JsonMap = Map<String, Any?>

internal fun JsonReader.readAny(): Any? = when (peek()) {
    JsonToken.BEGIN_OBJECT -> {
        val map = LinkedHashMap<String, Any?>()
        beginObject()
        while (hasNext()) {
            val name = nextName()
            map[name] = readAny()
        }
        endObject()
        map
    }
    JsonToken.BEGIN_ARRAY -> {
        val list = ArrayList<Any?>()
        beginArray()
        while (hasNext()) list.add(readAny())
        endArray()
        list
    }
    JsonToken.STRING, JsonToken.NUMBER -> nextString()
    JsonToken.BOOLEAN -> nextBoolean().toString()
    JsonToken.NULL -> {
        nextNull()
        null
    }
    else -> {
        skipValue()
        null
    }
}

/** Parcourt une liste d'objets sans tout charger en mémoire d'un coup. */
@Suppress("UNCHECKED_CAST")
internal fun JsonReader.forEachObject(action: (JsonMap) -> Unit) {
    when (peek()) {
        JsonToken.BEGIN_ARRAY -> {
            beginArray()
            while (hasNext()) {
                val value = readAny()
                if (value is Map<*, *>) action(value as JsonMap)
            }
            endArray()
        }
        // Certains serveurs renvoient un objet { "0": {...}, "1": {...} }
        JsonToken.BEGIN_OBJECT -> {
            beginObject()
            while (hasNext()) {
                nextName()
                val value = readAny()
                if (value is Map<*, *>) action(value as JsonMap)
            }
            endObject()
        }
        else -> skipValue()
    }
}

internal fun JsonMap.str(vararg keys: String): String? {
    for (key in keys) {
        val value = (this[key] as? String)?.trim()
        if (!value.isNullOrEmpty() && value != "null") return value
    }
    return null
}

internal fun JsonMap.int(vararg keys: String): Int? =
    str(*keys)?.toDoubleOrNull()?.toInt()

internal fun JsonMap.long(vararg keys: String): Long? =
    str(*keys)?.toDoubleOrNull()?.toLong()

@Suppress("UNCHECKED_CAST")
internal fun JsonMap.obj(key: String): JsonMap? = this[key] as? Map<String, Any?>

internal fun JsonMap.array(key: String): List<Any?>? = this[key] as? List<Any?>

/** Première image d'un champ qui peut être une chaîne ou un tableau de chaînes. */
internal fun JsonMap.firstImage(vararg keys: String): String? {
    for (key in keys) {
        when (val value = this[key]) {
            is String -> if (value.isNotBlank() && value != "null") return value.trim()
            is List<*> -> value.firstOrNull { it is String && it.isNotBlank() }?.let { return (it as String).trim() }
        }
    }
    return null
}
