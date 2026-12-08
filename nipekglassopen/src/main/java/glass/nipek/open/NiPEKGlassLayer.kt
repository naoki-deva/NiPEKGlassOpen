package glass.nipek.open

import androidx.compose.ui.geometry.Offset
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
    private var recordedOffset = Offset.Unspecified
    private var recordedSize = IntSize.Zero

    fun update(
        scope: DrawScope,
        state: NiPEKGlassState,
        sourceOffset: Offset,
        spec: NiPEKGlassSpec,
        cornerRadii: NiPEKCornerRadiiPx,
        isDark: Boolean
    ): Int = with(scope) {
        val pad = NiPEKGlassShaderEngine.computePaddingPx(spec, density)
        val paddedSize = paddedSize(size, pad)
        val recordOffset = Offset(pad - sourceOffset.x, pad - sourceOffset.y)
        val source = state.sourceLayer

        if (recordedSource !== source || recordedOffset != recordOffset || recordedSize != paddedSize) {
            layer.record(size = paddedSize) {
                translate(left = recordOffset.x, top = recordOffset.y) {
                    drawLayer(source)
                }
            }
            recordedSource = source
            recordedOffset = recordOffset
            recordedSize = paddedSize
        }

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
            isSystemDark = isDark
        )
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
            recordedSource = null
        }
    }

    private fun paddedSize(size: Size, pad: Int): IntSize = IntSize(
        ceil(size.width).toInt() + pad * 2,
        ceil(size.height).toInt() + pad * 2
    )
}
