package com.fahim.vehicleledger.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Minimal hand-authored vector icons — avoids pulling material-icons-extended (~2 MB saved).
 */
object LedgerIcons {

    val Plus: ImageVector by lazy {
        ImageVector.Builder("Plus", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }.build()
    }

    val Back: ImageVector by lazy {
        ImageVector.Builder("Back", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f)
            }
        }.build()
    }

    val Archive: ImageVector by lazy {
        ImageVector.Builder("Archive", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 9f); lineTo(3f, 9f); close()
                moveTo(5f, 9f); lineTo(5f, 19f); lineTo(19f, 19f); lineTo(19f, 9f)
                moveTo(10f, 13f); lineTo(14f, 13f)
            }
        }.build()
    }

    val Restore: ImageVector by lazy {
        ImageVector.Builder("Restore", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 6f, 18.7f)
                moveTo(3f, 7f); lineTo(3f, 12f); lineTo(8f, 12f)
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        ImageVector.Builder("Trash", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
                moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 7f)
                moveTo(10f, 11f); lineTo(10f, 16f)
                moveTo(14f, 11f); lineTo(14f, 16f)
            }
        }.build()
    }

    val Edit: ImageVector by lazy {
        ImageVector.Builder("Edit", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 20f); lineTo(21f, 20f)
                moveTo(16.5f, 3.5f); lineTo(20.5f, 7.5f); lineTo(8f, 20f); lineTo(4f, 20f); lineTo(4f, 16f); close()
            }
        }.build()
    }

    val ChevronDown: ImageVector by lazy {
        ImageVector.Builder("ChevronDown", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder("ChevronRight", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }.build()
    }

    val Lock: ImageVector by lazy {
        ImageVector.Builder("Lock", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 11f); lineTo(19f, 11f); lineTo(19f, 20f); lineTo(5f, 20f); close()
                moveTo(8f, 11f); lineTo(8f, 7f)
                arcTo(4f, 4f, 0f, false, true, 16f, 7f)
                lineTo(16f, 11f)
            }
        }.build()
    }

    val Target: ImageVector by lazy {
        ImageVector.Builder("Target", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f
            ) {
                moveTo(12f, 4f)
                arcTo(8f, 8f, 0f, true, true, 11.99f, 4f)
                close()
            }
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 9.2f)
                arcTo(2.8f, 2.8f, 0f, true, true, 11.99f, 9.2f)
                close()
            }
        }.build()
    }

    val Download: ImageVector by lazy {
        ImageVector.Builder("Download", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f); lineTo(12f, 15f)
                moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
                moveTo(5f, 19f); lineTo(19f, 19f)
            }
        }.build()
    }

    val Upload: ImageVector by lazy {
        ImageVector.Builder("Upload", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 15f); lineTo(12f, 4f)
                moveTo(7.5f, 8.5f); lineTo(12f, 4f); lineTo(16.5f, 8.5f)
                moveTo(5f, 19f); lineTo(19f, 19f)
            }
        }.build()
    }

    val Share: ImageVector by lazy {
        ImageVector.Builder("Share", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f) {
                moveTo(18f, 3.5f); arcTo(2.5f, 2.5f, 0f, true, true, 17.99f, 3.5f); close()
                moveTo(6f, 9.5f); arcTo(2.5f, 2.5f, 0f, true, true, 5.99f, 9.5f); close()
                moveTo(18f, 15.5f); arcTo(2.5f, 2.5f, 0f, true, true, 17.99f, 15.5f); close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(8.2f, 10.8f); lineTo(15.8f, 7.2f)
                moveTo(8.2f, 13.2f); lineTo(15.8f, 16.8f)
            }
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder("Settings", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f); lineTo(10f, 7f)
                moveTo(14f, 7f); lineTo(20f, 7f)
                moveTo(4f, 17f); lineTo(8f, 17f)
                moveTo(12f, 17f); lineTo(20f, 17f)
                moveTo(12f, 5f); arcTo(2f, 2f, 0f, true, true, 11.99f, 5f); close()
                moveTo(10f, 15f); arcTo(2f, 2f, 0f, true, true, 9.99f, 15f); close()
            }
        }.build()
    }

    val Cloud: ImageVector by lazy {
        ImageVector.Builder("Cloud", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 18.5f)
                lineTo(18f, 18.5f)
                arcTo(3.5f, 3.5f, 0f, false, false, 18.4f, 11.5f)
                arcTo(5.5f, 5.5f, 0f, false, false, 7.8f, 9.8f)
                arcTo(4f, 4f, 0f, false, false, 6.5f, 18.5f)
                close()
            }
        }.build()
    }

    val Sync: ImageVector by lazy {
        ImageVector.Builder("Sync", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, false, true, 6.3f, 17.6f)
                moveTo(4f, 12f)
                arcTo(8f, 8f, 0f, false, true, 17.7f, 6.4f)
                moveTo(17.7f, 3.5f); lineTo(17.7f, 6.4f); lineTo(14.8f, 6.4f)
                moveTo(6.3f, 20.5f); lineTo(6.3f, 17.6f); lineTo(9.2f, 17.6f)
            }
        }.build()
    }

    val Sun: ImageVector by lazy {
        ImageVector.Builder("Sun", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 8f); arcTo(4f, 4f, 0f, true, true, 11.99f, 8f); close()
                moveTo(12f, 2.5f); lineTo(12f, 4.5f)
                moveTo(12f, 19.5f); lineTo(12f, 21.5f)
                moveTo(2.5f, 12f); lineTo(4.5f, 12f)
                moveTo(19.5f, 12f); lineTo(21.5f, 12f)
                moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f)
                moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
                moveTo(5.3f, 18.7f); lineTo(6.7f, 17.3f)
                moveTo(17.3f, 6.7f); lineTo(18.7f, 5.3f)
            }
        }.build()
    }

    val Moon: ImageVector by lazy {
        ImageVector.Builder("Moon", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.5f, 14.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 9.5f, 3.5f)
                arcTo(6.8f, 6.8f, 0f, false, false, 20.5f, 14.5f)
                close()
            }
        }.build()
    }
}
