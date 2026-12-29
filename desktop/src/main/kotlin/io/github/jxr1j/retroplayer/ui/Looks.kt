package io.github.jxr1j.retroplayer.ui

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import io.github.jxr1j.retroplayer.playback.Design

private val WEIGHTS = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

@OptIn(ExperimentalTextApi::class)
val INTER = FontFamily(WEIGHTS.map { Font("font/inter.ttf", it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) })

private val ORIGINAL by lazy { Look() }

/** Am Computer gibt es nur das Original. */
@Suppress("UNUSED_PARAMETER")
fun lookOf(design: Design): Look = ORIGINAL
