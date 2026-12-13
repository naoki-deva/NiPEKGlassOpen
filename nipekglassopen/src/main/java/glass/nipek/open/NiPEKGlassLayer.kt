package glass.nipek.open

import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil

/** Records the sampling geometry and keeps a live reference to the source display list. */
internal class NiPEKGlassLayer(
    private val layer: GraphicsLayer
) {
    private val renderCache = NiPEKGlassRenderCache()
    private var recordedSource: GraphicsLayer? = null
    private val sourceToSurface = Matrix()
    private val recordedTransform = Matrix()
    private val screenToSurface = Matrix()
    private var recordedSize = IntSize.Zero

    fun update(
        scope: DrawScope,
        state: NiPEKGlassState,
        sourceGeometry: GlassGeometry,
        surfaceGeometry: GlassGeometry,
        spec: NiPEKGlassSpec,
        cornerRadii: NiPEKCornerRadiiPx,
        isDark: Boolean,
        automaticForeground: Color = Color.Unspecified
    ): Int? = with(scope) {
        val pad = NiPEKGlassShaderEngine.computePaddingPx(spec, density)
        val paddedSize = paddedSize(size, pad)
        val source = state.sourceLayer
        val sourceTransform = sourceGeometry.toScreen
        val surfaceInverse = surfaceGeometry.fromScreen
        if (sourceTransform == null && surfaceInverse == null) {
            sourceToSurface.reset()
            sourceToSurface.translate(sourceGeometry.x - surfaceGeometry.x, sourceGeometry.y - surfaceGeometry.y)
        } else {
            if (sourceTransform != null) {
                sourceToSurface.setFrom(sourceTransform)
            } else {
                sourceToSurface.reset()
                sourceToSurface.translate(sourceGeometry.x, sourceGeometry.y)
            }
            if (surfaceInverse != null) {
                sourceToSurface *= surfaceInverse
            } else {
                screenToSurface.reset()
                screenToSurface.translate(-surfaceGeometry.x, -surfaceGeometry.y)
                sourceToSurface *= screenToSurface
            }
        }
        if (!sourceToSurface.values.all(Float::isFinite)) return null

        val effect = renderCache.getOrBuildComposeEffect(
            spec = spec,
            originX = pad.toFloat(),
            originY = pad.toFloat(),
            widthPx = size.width,
            heightPx = size.height,
            layerWidthPx = paddedSize.width.toFloat(),
            layerHeightPx = paddedSize.height.toFloat(),
            cornerRadii = cornerRadii,
            density = density,
            isSystemDark = isDark,
            automaticForeground = automaticForeground
        ) ?: return null

        if (recordedSource !== source || !recordedTransform.values.contentEquals(sourceToSurface.values) ||
            recordedSize != paddedSize
        ) {
            val m = sourceToSurface.values
            layer.record(size = paddedSize) {
                if (m[0] == 1f && m[5] == 1f && m[1] == 0f && m[4] == 0f &&
                    m[3] == 0f && m[7] == 0f && m[15] == 1f
                ) {
                    translate(left = pad + m[12], top = pad + m[13]) { drawLayer(source) }
                } else {
                    translate(left = pad.toFloat(), top = pad.toFloat()) {
                        drawContext.canvas.save()
                        try {
                            drawContext.canvas.concat(sourceToSurface)
                            drawLayer(source)
                        } finally {
                            drawContext.canvas.restore()
                        }
                    }
                }
            }
            recordedSource = source
            recordedTransform.setFrom(sourceToSurface)
            recordedSize = paddedSize
        }
        if (layer.renderEffect !== effect) {
            layer.renderEffect = effect
        }
        pad
    }

    fun draw(scope: DrawScope, pad: Int) = with(scope) {
        translate(left = -pad.toFloat(), top = -pad.toFloat()) {
            drawLayer(layer)
        }
    }

    fun clearSource(scope: DrawScope) = with(scope) {
        if (recordedSource != null) {
            // Drop the display-list dependency on a detached or replaced source.
            layer.record(size = IntSize(1, 1)) {}
            layer.renderEffect = null
            recordedSource = null
        }
    }

    private fun paddedSize(size: Size, pad: Int): IntSize = IntSize(
        ceil(size.width).toInt() + pad * 2,
        ceil(size.height).toInt() + pad * 2
    )
}
