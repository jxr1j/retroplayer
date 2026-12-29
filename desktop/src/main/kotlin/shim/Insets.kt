@file:Suppress("PackageDirectoryMismatch", "UnusedReceiverParameter")

package androidx.compose.foundation.layout

/** Eine Bildschirmtastatur, die Platz wegnimmt, gibt es am Computer nicht. */
val WindowInsets.Companion.isImeVisible: Boolean get() = false
