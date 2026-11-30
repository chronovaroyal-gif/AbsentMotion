package io.github.rustys90.motionforge.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Hand-drawn Material-style icons. The sandbox dependency mirror only stocks
 * `material-icons-core`, so the extended set (Undo, Redo, Save, FolderOpen,
 * LockOpen, Visibility, VisibilityOff, Pause) is recreated here as
 * clean-room vector paths — no extended-icons artifact needed.
 */
object AppIcons {

    val Pause: ImageVector = icon(
        "Pause",
        "M6 19h4V5H6v14zm8-14v14h4V5h-4z"
    )

    val Undo: ImageVector = icon(
        "Undo",
        "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 " +
            "3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 " +
            "11.03 17.15 8 12.5 8z"
    )

    val Redo: ImageVector = icon(
        "Redo",
        "M18.4 10.6C16.55 8.99 14.15 8 11.5 8c-4.65 0-8.58 3.03-9.96 " +
            "7.22L3.9 16a8.002 8.002 0 0 1 7.6-5.5c1.96 0 3.73.72 5.12 " +
            "1.88L13 16h9V7l-3.6 3.6z"
    )

    val Save: ImageVector = icon(
        "Save",
        "M17 3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 " +
            "2-2V7l-4-4zm-5 16c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 " +
            "3-1.34 3-3 3zm3-10H5V5h10v4z"
    )

    val FolderOpen: ImageVector = icon(
        "FolderOpen",
        "M20 6h-8l-2-2H4c-1.11 0-1.99.89-1.99 2L2 18c0 1.11.89 2 2 " +
            "2h16c1.11 0 2-.89 2-2V8c0-1.11-.89-2-2-2zm-1 8H5c-.55 " +
            "0-1-.45-1-1V9c0-.55.45-1 1-1h11l-2 2h5v4z"
    )

    val LockOpen: ImageVector = icon(
        "LockOpen",
        "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 " +
            "2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zM9 " +
            "6c0-1.66 1.34-3 3-3s3 1.34 3 3h-2c0-.55-.45-1-1-1s-1 " +
            ".45-1 1v2H9V6zm9 14H6V10h12v10zm-6-3c1.1 0 2-.9 2-2s-.9-2-2-2-2 " +
            ".9-2 2 .9 2 2 2z"
    )

    val Visibility: ImageVector = icon(
        "Visibility",
        "M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 " +
            "11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 " +
            "5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 " +
            "3 3-1.34 3-3-1.34-3-3-3z"
    )

    val VisibilityOff: ImageVector = icon(
        "VisibilityOff",
        "M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 " +
            "2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.77.29-4.05.82l1.46 " +
            "1.46C10.21 7.21 11.08 7 12 7zM2.71 3.16 1.39 4.47l2.91 2.91C2.95 " +
            "8.74 1.65 10.28 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42 " +
            ".42L19.73 22l1.32-1.32-18.34-18.35zM12 17c-2.76 0-5-2.24-5-5 " +
            "0-.77.18-1.5.49-2.14l1.57 1.57c-.03.11-.06.22-.06.37 0 1.66 1.34 3 " +
            "3 3 .35 0 .68-.07 1-.18l1.54 1.54C13.99 16.7 13.02 17 12 17z"
    )

    private fun icon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = SolidColor(Color.Black)
        ).build()
}
