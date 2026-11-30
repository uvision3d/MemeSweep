package com.uvision3d.memesweep.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Runde Linien-Icons im Kash-Stil (24er-Raster, 2,2er Strich, runde Enden). */
object KashIcons {
    private fun line(name: String, vararg paths: String, width: Float = 2.2f): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) {
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Trash = line("Trash", "M4 7h16", "M9 7V4h6v3", "M6 7l1 13h10l1-13")
    val Search = line("Search", "M17 11a6 6 0 1 1-12 0a6 6 0 1 1 12 0", "M20 20l-4.5-4.5")
    val Book = line(
        "Book",
        "M2.5 5.5C5.5 4.5 9 4.7 12 7c3-2.3 6.5-2.5 9.5-1.5v13c-3-1-6.5-.8-9.5 1.5-3-2.3-6.5-2.5-9.5-1.5z",
        "M12 7v13",
    )
    val Settings = line(
        "Settings",
        "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0",
        "M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1",
    )
    val Refresh = line("Refresh", "M20 12a8 8 0 1 1-2.3-5.6", "M20 4v5h-5")
    val Back = line("Back", "M15 6l-6 6 6 6", width = 2.6f)
    val Chevron = line("Chevron", "M9 6l6 6-6 6", width = 2.4f)
}
