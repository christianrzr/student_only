package com.zeo.studentassistant.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object MinawIcons {
    private fun vector(name: String, outline: String, detail: String = "", filled: Boolean = false): ImageVector {
        val ink = SolidColor(Color.Black)
        val builder = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f)
        fun add(data: String, fill: Boolean) {
            if (data.isNotEmpty()) builder.addPath(
                pathData = PathParser().parsePathString(data).toNodes(),
                fill = if (fill) ink else null, stroke = ink, strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
        add(outline, filled)
        add(detail, false)
        return builder.build()
    }

    fun home(filled: Boolean = false) = vector("Home", "M3 10 L12 3 L21 10 L21 20 L3 20 Z",
        if (filled) "" else "M9 20 L9 13 L15 13 L15 20", filled)
    fun inbox(filled: Boolean = false) = vector("Inbox", "M4 5 L20 5 L22 15 L22 20 L2 20 L2 15 Z",
        if (filled) "" else "M2 15 L8 15 L10 18 L14 18 L16 15 L22 15", filled)
    fun tasks(filled: Boolean = false) = vector("Tasks", "M5 3 L19 3 Q21 3 21 5 L21 19 Q21 21 19 21 L5 21 Q3 21 3 19 L3 5 Q3 3 5 3 Z",
        if (filled) "" else "M7 12 L10 15 L17 8", filled)
    fun notes(filled: Boolean = false) = vector("Notes", "M5 3 L19 3 L19 21 L5 21 Z",
        if (filled) "" else "M8 8 L16 8 M8 12 L16 12 M8 16 L13 16", filled)
    fun assistant(filled: Boolean = false) = vector("Assistant", "M12 2 L14.5 9.5 L22 12 L14.5 14.5 L12 22 L9.5 14.5 L2 12 L9.5 9.5 Z", filled = filled)
    val announcement = vector("Announcement", "M3 9 L9 9 L20 4 L20 18 L9 14 L3 14 Z", "M7 14 L9 20 L12 20")
    val assignment = vector("Assignment", "M5 4 L19 4 L19 21 L5 21 Z", "M8 9 L16 9 M8 13 L16 13 M8 17 L13 17")
    val material = vector("Material", "M3 5 L10 5 L12 7 L21 7 L21 20 L3 20 Z")
    val sync = vector("Sync", "", "M20 8 A9 9 0 0 0 4 10 M20 3 L20 8 L15 8 M4 16 A9 9 0 0 0 20 14 M4 21 L4 16 L9 16")
    val settings = vector("Settings", "M12 7 A5 5 0 1 1 12 17 A5 5 0 1 1 12 7 Z",
        "M12 2 L12 5 M12 19 L12 22 M2 12 L5 12 M19 12 L22 12 M5 5 L7 7 M17 17 L19 19 M5 19 L7 17 M17 7 L19 5")
    val empty = vector("Empty", "M3 9 L7 4 L17 4 L21 9 L21 20 L3 20 Z", "M3 12 L8 12 L10 15 L14 15 L16 12 L21 12")
    val mark = vector("Minaw", "M3 18 L3 6 L7 6 L12 13 L17 6 L21 6 L21 18 L17 18 L17 12 L12 19 L7 12 L7 18 Z", filled = true)
}
