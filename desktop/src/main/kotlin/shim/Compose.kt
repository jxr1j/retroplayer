@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter

// Bilder gehören nur zu den anderen Designs der Android-App. «Original» kommt ohne aus, darum gibt es hier keine.

@Composable
fun painterResource(id: Int): Painter = error("Diese Version hat keine Bilder")

@Composable
fun ImageBitmap.Companion.imageResource(id: Int): ImageBitmap = error("Diese Version hat keine Bilder")
