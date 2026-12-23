package io.github.jxr1j.retroplayer

import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Speichert einen Wert als JSON. Ein Absturz beim Schreiben lässt immer die vorherige Fassung intakt. */
class JsonFile<T>(file: File, private val serializer: KSerializer<T>) {
    private val atomicFile = AtomicFile(file)
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** Der gespeicherte Wert oder `null`, wenn es keinen gibt oder er unlesbar ist. */
    @Synchronized
    fun read(): T? = try {
        json.decodeFromString(serializer, atomicFile.readFully().decodeToString())
    } catch (_: FileNotFoundException) {
        null
    } catch (e: IOException) {
        Log.w(TAG, "Nicht lesbar: ${atomicFile.baseFile}", e)
        null
    } catch (e: SerializationException) {
        Log.w(TAG, "Beschädigt: ${atomicFile.baseFile}", e)
        null
    }

    @Synchronized
    fun write(value: T) {
        val stream = try {
            atomicFile.startWrite()
        } catch (e: IOException) {
            Log.e(TAG, "Nicht schreibbar: ${atomicFile.baseFile}", e)
            return
        }
        try {
            stream.write(json.encodeToString(serializer, value).encodeToByteArray())
            atomicFile.finishWrite(stream)
        } catch (e: IOException) {
            atomicFile.failWrite(stream)
            Log.e(TAG, "Speichern fehlgeschlagen: ${atomicFile.baseFile}", e)
        }
    }

    private companion object {
        const val TAG = "JsonFile"
    }
}
