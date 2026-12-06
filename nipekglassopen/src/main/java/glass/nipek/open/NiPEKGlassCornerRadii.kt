package glass.nipek.open

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.min

/**
 * Resolved corner radii in pixels packed in the order expected by the AGSL rounded-box SDF:
 * `(topRight, bottomRight, topLeft, bottomLeft)`.
 */
internal data class NiPEKCornerRadiiPx(
    val topRight: Float,
    val bottomRight: Float,
    val topLeft: Float,
    val bottomLeft: Float
) {
    companion object {
        val Zero = NiPEKCornerRadiiPx(0f, 0f, 0f, 0f)

        fun uniform(radiusPx: Float, size: Size): NiPEKCornerRadiiPx {
            val maxR = min(size.width, size.height) * 0.5f
            val r = radiusPx.coerceIn(0f, maxR.coerceAtLeast(0f))
            return NiPEKCornerRadiiPx(r, r, r, r)
        }

        fun resolve(
            shape: Shape,
            size: Size,
            density: Density,
            layoutDirection: LayoutDirection
        ): NiPEKCornerRadiiPx {
            if (size.width <= 0f || size.height <= 0f) return Zero
            if (shape === RectangleShape) return Zero

            if (shape is CornerBasedShape) {
                val topStart = shape.topStart.toPx(size, density)
                val topEnd = shape.topEnd.toPx(size, density)
                val bottomEnd = shape.bottomEnd.toPx(size, density)
                val bottomStart = shape.bottomStart.toPx(size, density)

                val tl: Float
                val tr: Float
                val br: Float
                val bl: Float
                if (layoutDirection == LayoutDirection.Ltr) {
                    tl = topStart
                    tr = topEnd
                    br = bottomEnd
                    bl = bottomStart
                } else {
                    tl = topEnd
                    tr = topStart
                    br = bottomStart
                    bl = bottomEnd
                }

                val maxR = min(size.width, size.height) * 0.5f
                return NiPEKCornerRadiiPx(
                    topRight = tr.coerceIn(0f, maxR),
                    bottomRight = br.coerceIn(0f, maxR),
                    topLeft = tl.coerceIn(0f, maxR),
                    bottomLeft = bl.coerceIn(0f, maxR)
                )
            }

            // Fallback gentle rounding if a custom non-CornerBasedShape is used.
            return Zero
        }
    }
}
