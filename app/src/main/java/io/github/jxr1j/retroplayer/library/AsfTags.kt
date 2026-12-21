package io.github.jxr1j.retroplayer.library

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Liest Tags aus WMA-Dateien (ASF). Android selbst kann das nicht auf jedem Gerät. */
object AsfTags {
    private const val HEADER = "3026b2758e66cf11a6d900aa0062ce6c"
    private const val CONTENT = "3326b2758e66cf11a6d900aa0062ce6c"
    private const val EXTENDED_CONTENT = "40a4d0d207e3d21197f000a0c95ea850"
    private const val FILE_PROPERTIES = "a1dcab8c47a9cf118ee400c00c205365"
    private const val MAX_HEADER = 32L * 1024 * 1024

    /** `null`, wenn es keine ASF-Datei ist oder der Kopf beschädigt ist. */
    fun read(stream: InputStream): Tags? = try {
        val input = DataInputStream(stream)
        val start = ByteArray(30).also(input::readFully).little()
        if (start.guid() != HEADER) return null
        val size = start.getLong() - 30
        if (size !in 24..MAX_HEADER) return null
        parse(ByteArray(size.toInt()).also(input::readFully).little())
    } catch (_: EOFException) {
        null
    }

    private fun parse(header: ByteBuffer): Tags {
        var tags = Tags()
        while (header.remaining() >= 24) {
            val id = header.guid()
            val size = header.getLong() - 24
            if (size !in 0..header.remaining()) break
            val body = header.slice().order(ByteOrder.LITTLE_ENDIAN).also { it.limit(size.toInt()) }
            header.position(header.position() + size.toInt())
            tags = try {
                when (id) {
                    CONTENT -> content(body, tags)
                    EXTENDED_CONTENT -> extended(body, tags)
                    FILE_PROPERTIES -> duration(body, tags)
                    else -> tags
                }
            } catch (_: RuntimeException) {
                tags // Ein beschädigter Abschnitt soll die übrigen nicht mitreissen.
            }
        }
        return tags
    }

    private fun content(body: ByteBuffer, tags: Tags): Tags {
        val titleSize = body.unsignedShort()
        val artistSize = body.unsignedShort()
        repeat(3) { body.unsignedShort() }
        return tags.copy(title = body.text(titleSize), artist = body.text(artistSize))
    }

    private fun extended(body: ByteBuffer, start: Tags): Tags {
        var tags = start
        repeat(body.unsignedShort()) {
            val name = body.text(body.unsignedShort()).orEmpty()
            val type = body.unsignedShort()
            val size = body.unsignedShort()
            val value = body.slice().order(ByteOrder.LITTLE_ENDIAN).also { it.limit(size) }
            body.position(body.position() + size)
            fun text() = if (type == 0) value.text(size) else if (size >= 4) value.getInt().toString() else null
            when (name) {
                "WM/AlbumTitle" -> tags = tags.copy(album = text())
                "WM/AlbumArtist" -> tags = tags.copy(albumArtist = text())
                "WM/TrackNumber" -> tags = tags.copy(number = leadingNumber(text()))
                "WM/PartOfSet" -> tags = tags.copy(disc = leadingNumber(text()))
            }
        }
        return tags
    }

    private fun duration(body: ByteBuffer, tags: Tags): Tags {
        body.position(40)
        val playMs = body.getLong() / 10_000
        body.getLong()
        val prerollMs = body.getLong()
        return tags.copy(durationMs = (playMs - prerollMs).coerceAtLeast(0))
    }

    private fun ByteArray.little() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)

    private fun ByteBuffer.guid() = ByteArray(16).also { get(it) }.joinToString("") { "%02x".format(it) }

    private fun ByteBuffer.unsignedShort() = getShort().toInt() and 0xFFFF

    private fun ByteBuffer.text(size: Int): String? =
        ByteArray(size).also { get(it) }.toString(Charsets.UTF_16LE).trimEnd('\u0000').trim().ifEmpty { null }
}

/** «3», «3/12» und «03» ergeben 3, alles andere 0. */
fun leadingNumber(text: String?): Int = text?.trim()?.takeWhile { it in '0'..'9' }?.toIntOrNull() ?: 0
