package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.semantics.SemanticsNode

/** The lowest a text field and a button may be, in dp: one line of words, and a button a finger can press. */
internal const val FIELD_FLOOR = 40f
internal const val BUTTON_FLOOR = 44f

/**
 * Why a node does not show whole between [top] and [bottom] (dp from the top of the window); null when it does. Being
 * inside is not enough: a field squeezed to nothing is inside too. So by its own size it is at least [floor] dp high,
 * and all of that height shows. One taller than the room itself (a long note) shows a quarter of the screen.
 */
internal fun shortfall(node: SemanticsNode, density: Float, floor: Float, top: Float, bottom: Float, quarter: Float = 568f / 4f): String? {
    val shows = node.boundsInRoot
    val real = node.size.height / density
    val shown = shows.height / density
    val high = if (real > bottom - top) shown >= quarter else shows.height + 1f >= node.size.height
    val fine = real >= floor && shown >= floor - 0.5f && high && shows.width + 1f >= node.size.width &&
        shows.top / density >= top - 0.5f && shows.bottom / density <= bottom + 0.5f
    return if (fine) null else "shows ${shown.toInt()} of ${real.toInt()} dp (at least ${floor.toInt()}), from " +
        "${(shows.top / density).toInt()} to ${(shows.bottom / density).toInt()} in ${top.toInt()} to ${bottom.toInt()}"
}
