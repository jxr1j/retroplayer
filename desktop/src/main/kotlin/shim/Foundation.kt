@file:Suppress("PackageDirectoryMismatch", "UnusedReceiverParameter")

package androidx.compose.foundation

import androidx.compose.ui.Modifier

/** Wischgesten vom Bildschirmrand gibt es am Computer nicht. */
fun Modifier.systemGestureExclusion(): Modifier = this
