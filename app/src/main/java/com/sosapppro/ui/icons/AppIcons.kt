package com.sosapppro.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

object AppIcons {
    /** Rounded handset outline with a short earpiece, shared by all device indicators. */
    val Phone: ImageVector by lazy {
        ImageVector.Builder(
            name = "App.Phone",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 256f,
            viewportHeight = 256f
        ).apply {
            addPath(
                pathData = addPathNodes("M88,20H168A24,24,0,0,1,192,44V212A24,24,0,0,1,168,236H88A24,24,0,0,1,64,212V44A24,24,0,0,1,88,20Z"),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 8f
            )
            addPath(
                pathData = addPathNodes("M118,38H138"),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 8f,
                strokeLineCap = StrokeCap.Round
            )
        }.build()
    }
}
