package io.github.jxr1j.retroplayer.playback

import kotlinx.serialization.Serializable

/** Die Designs zur Auswahl. Die Namen der Einträge stehen in den gespeicherten Einstellungen und bleiben darum gleich. */
@Serializable
enum class Design(val label: String) {
    ORIGINAL("Original"),
    KPOP("K-Pop"),
    ACDC("ACDC"),
    ANIME("Anime"),
    BELLO("Bello"),
    BELLO_WINTER("Bello Winter"),
    TIGER("Stubentiger"),
}
