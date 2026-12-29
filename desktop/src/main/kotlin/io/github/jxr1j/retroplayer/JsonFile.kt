package io.github.jxr1j.retroplayer

import android.util.Log
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Speichert einen Wert als JSON. Ein Absturz beim Schreiben lässt immer die vorherige Fassung intakt. */
class JsonFile<T>(private val file: File, private val serializer: KSerializer<T>) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** Der gespeicherte Wert oder `null`, wenn es keinen gibt oder er unlesbar ist. */
    @Synchronized
    fun read(): T? = try {
        json.decodeFromString(serializer, Files.readAllBytes(file.toPath()).decodeToString())
    } catch (_: NoSuchFileException) {
        null
    } catch (e: IOException) {
        Log.w("JsonFile", "Nicht lesbar: $file", e)
        null
    } catch (e: SerializationException) {
        Log.w("JsonFile", "Beschädigt: $file", e)
        null
    }

    @Synchronized
    fun write(value: T) {
        val fresh = File(file.path + ".neu")
        try {
            file.parentFile.mkdirs()
            FileOutputStream(fresh).use {
                it.write(json.encodeToString(serializer, value).encodeToByteArray())
                it.fd.sync()
            }
            Files.move(fresh.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (e: IOException) {
            Log.e("JsonFile", "Speichern fehlgeschlagen: $file", e)
            fresh.delete()
        }
    }
}
