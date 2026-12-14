package com.piks.android.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.floor

/**
 * Navigation chrome for the current window, following the Material 3 window size classes:
 * phones keep the bottom bar; tablets get a navigation rail (medium width, 600–839dp) or a
 * permanent navigation drawer (expanded width, ≥ 840dp).
 */
enum class PiksShellLayout { BOTTOM_BAR, RAIL, PERMANENT_DRAWER }

private const val TABLET_MIN_SMALLEST_WIDTH_DP = 600
private const val EXPANDED_MIN_WIDTH_DP = 840

/** Shared height of the top bar and the sidebar header so their bottom borders form one line. */
val PiksHeaderHeight = 58.dp

/**
 * Top inset covering both the mobile status bar and Android tablet desktop/windowed mode's
 * window title bar (`captionBar`), matching Material's `PermanentDrawerSheet` top inset exactly.
 */
@Composable
fun Modifier.piksTopBarPadding(): Modifier =
    windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))

/** Widest common phone in portrait; wider windows add grid columns instead of enlarging tiles. */
private const val PHONE_REFERENCE_WIDTH_DP = 440f
private const val MAX_GRID_COLUMNS = 16

@Composable
fun currentPiksShellLayout(): PiksShellLayout {
    val config = LocalConfiguration.current
    return when {
        config.smallestScreenWidthDp < TABLET_MIN_SMALLEST_WIDTH_DP -> PiksShellLayout.BOTTOM_BAR
        config.screenWidthDp >= EXPANDED_MIN_WIDTH_DP -> PiksShellLayout.PERMANENT_DRAWER
        else -> PiksShellLayout.RAIL
    }
}

/**
 * Column count that keeps tiles about as large as on a phone: [baseColumns] on phone-width
 * windows, proportionally more on tablets and landscape.
 */
fun adaptiveGridColumns(baseColumns: Int, availableWidthDp: Float): Int {
    val scaled = floor(availableWidthDp * baseColumns / PHONE_REFERENCE_WIDTH_DP).toInt()
    return scaled.coerceIn(baseColumns, maxOf(baseColumns, MAX_GRID_COLUMNS))
}

/** Width of the main content pane (window minus the tablet rail or sidebar), provided by the app shell. */
val LocalPiksContentWidth = compositionLocalOf { Dp.Unspecified }

/** Columns the photo grid really shows for [baseColumns] in the current main pane (for labels and previews). */
@Composable
fun effectiveGridColumns(baseColumns: Int): Int {
    val width = LocalPiksContentWidth.current
    return if (width.isSpecified) adaptiveGridColumns(baseColumns, width.value) else baseColumns
}

/** [GridCells.Fixed]-style equal columns whose count follows [adaptiveGridColumns]. */
class PiksAdaptiveGridCells(private val baseColumns: Int) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = adaptiveGridColumns(baseColumns, availableSize.toDp().value)
        val gridSize = availableSize - spacing * (count - 1)
        val slotSize = gridSize / count
        val remaining = gridSize % count
        return List(count) { slotSize + if (it < remaining) 1 else 0 }
    }

    override fun equals(other: Any?): Boolean = other is PiksAdaptiveGridCells && other.baseColumns == baseColumns

    override fun hashCode(): Int = baseColumns
}
