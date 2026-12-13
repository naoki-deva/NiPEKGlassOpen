package glass.nipek.open

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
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
    val bottomLeft: Float,
    val topRightY: Float = topRight,
    val bottomRightY: Float = bottomRight,
    val topLeftY: Float = topLeft,
    val bottomLeftY: Float = bottomLeft,
    val usesPath: Boolean = false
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
            return fromOutline(shape.createOutline(size, layoutDirection, density), size)
        }

        fun fromOutline(outline: Outline, size: Size): NiPEKCornerRadiiPx {
            if (outline is Outline.Generic) return Zero.copy(usesPath = true)
            val rounded = (outline as? Outline.Rounded)?.roundRect ?: return Zero
            val maxX = size.width * 0.5f
            val maxY = size.height * 0.5f
            return NiPEKCornerRadiiPx(
                topRight = rounded.topRightCornerRadius.x.coerceIn(0f, maxX),
                bottomRight = rounded.bottomRightCornerRadius.x.coerceIn(0f, maxX),
                topLeft = rounded.topLeftCornerRadius.x.coerceIn(0f, maxX),
                bottomLeft = rounded.bottomLeftCornerRadius.x.coerceIn(0f, maxX),
                topRightY = rounded.topRightCornerRadius.y.coerceIn(0f, maxY),
                bottomRightY = rounded.bottomRightCornerRadius.y.coerceIn(0f, maxY),
                topLeftY = rounded.topLeftCornerRadius.y.coerceIn(0f, maxY),
                bottomLeftY = rounded.bottomLeftCornerRadius.y.coerceIn(0f, maxY)
            )
        }
    }
}
