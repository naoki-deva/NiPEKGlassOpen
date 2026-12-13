package glass.nipek.open

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.os.IBinder
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireView
import androidx.compose.ui.platform.InspectorInfo

/**
 * Shared state connecting a background source ([Modifier.nipekGlassSource] or [NiPEKGlassBackdrop])
 * to one or more NiPEK Glass surfaces ([Modifier.nipekGlass], [NiPEKGlassSurface], [NiPEKGlassButton], etc.).
 */
@Stable
class NiPEKGlassState internal constructor(
    internal val sourceLayer: GraphicsLayer
) {
    internal var sourceGeometry by mutableStateOf<GlassGeometry?>(null)
    internal var isRecordingSource: Boolean = false
    internal var recordedSource: Modifier.Node? = null
}

/**
 * CompositionLocal providing the nearest [NiPEKGlassState] from [NiPEKGlassBackdrop] or [NiPEKGlassProvider].
 */
val LocalNiPEKGlassState = compositionLocalOf<NiPEKGlassState?> { null }

/**
 * CompositionLocal providing a default screen-level [NiPEKGlassSpec] (for example, to unify
 * `lightAngle` across all glass components on a screen as required by the NiPEK Glass guidelines).
 */
val LocalNiPEKGlassSpec = compositionLocalOf { NiPEKGlassSpec.Default }

/**
 * Creates and remembers a [NiPEKGlassState] backed by a hardware [GraphicsLayer].
 */
@Composable
fun rememberNiPEKGlassState(): NiPEKGlassState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { NiPEKGlassState(layer) }
}

/**
 * Marks this composable as the optical background source for NiPEK Glass surfaces referencing [state].
 * Use a single source per state.
 */
fun Modifier.nipekGlassSource(state: NiPEKGlassState): Modifier =
    this then NiPEKGlassSourceElement(state)

private data class NiPEKGlassSourceElement(
    val state: NiPEKGlassState
) : ModifierNodeElement<NiPEKGlassSourceNode>() {
    override fun create(): NiPEKGlassSourceNode = NiPEKGlassSourceNode(state)
    override fun update(node: NiPEKGlassSourceNode) {
        node.updateState(state)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nipekGlassSource"
        properties["state"] = state
    }
}

private class NiPEKGlassSourceNode(
    private var state: NiPEKGlassState
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private val geometryReader = GlassGeometryReader()
    private var geometry: GlassGeometry? = null

    fun updateState(newState: NiPEKGlassState) {
        clearSource()
        state = newState
    }

    override fun onDetach() {
        clearSource()
        geometry = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        geometry = geometryReader.read(coordinates, requireView().windowToken, geometry)
        if (state.recordedSource === this) state.sourceGeometry = geometry
    }

    override fun ContentDrawScope.draw() {
        if (state.isRecordingSource) {
            drawContent()
            return
        }
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated || size.width <= 0f || size.height <= 0f) {
            clearSource()
            drawContent()
            return
        }
        state.isRecordingSource = true
        try {
            traceGlass("NiPEKGlass.recordComposeSource") {
                state.sourceLayer.record { this@draw.drawContent() }
            }
        } finally {
            state.isRecordingSource = false
        }
        state.recordedSource = this@NiPEKGlassSourceNode
        state.sourceGeometry = geometry
        drawLayer(state.sourceLayer)
    }

    private fun clearSource() {
        if (state.recordedSource === this) {
            state.recordedSource = null
            state.sourceGeometry = null
        }
    }
}

/** A snapshot is retained only when placement changes. It never retains LayoutCoordinates. */
internal class GlassGeometry(
    val window: IBinder,
    val x: Float,
    val y: Float,
    val toScreen: Matrix? = null,
    val fromScreen: Matrix? = null
)

internal class GlassGeometryReader {
    private val scratch = Matrix()
    private val inverse = Matrix()
    private val product = Matrix()

    fun read(coordinates: LayoutCoordinates, window: IBinder?, previous: GlassGeometry?): GlassGeometry? {
        if (window == null || !coordinates.isAttached ||
            coordinates.size.width <= 0 || coordinates.size.height <= 0
        ) return null
        scratch.reset()
        coordinates.transformToScreen(scratch)
        val m = scratch.values
        if (!m.all(Float::isFinite)) return null
        if (m[0] == 1f && m[5] == 1f && m[10] == 1f && m[15] == 1f &&
            m[1] == 0f && m[2] == 0f && m[3] == 0f && m[4] == 0f && m[6] == 0f &&
            m[7] == 0f && m[8] == 0f && m[9] == 0f && m[11] == 0f && m[14] == 0f
        ) {
            return if (previous?.window == window && previous.toScreen == null &&
                previous.x == m[12] && previous.y == m[13]
            ) previous else GlassGeometry(window, m[12], m[13])
        }
        if (previous?.window == window && previous.toScreen?.values?.contentEquals(m) == true) return previous

        inverse.setFrom(scratch)
        inverse.invert()
        if (!inverse.values.all(Float::isFinite)) return null
        // A singular matrix leaves Compose's inverse unchanged.
        product.setFrom(scratch)
        product *= inverse
        if (!product.values[0].isFinite() || kotlin.math.abs(product.values[0] - 1f) > 0.01f ||
            kotlin.math.abs(product.values[5] - 1f) > 0.01f
        ) return null
        return GlassGeometry(window, m[12], m[13], Matrix(m.copyOf()), Matrix(inverse.values.copyOf()))
    }
}

/**
 * Provides [state] and [defaultSpec] to all descendant composables via [LocalNiPEKGlassState] and
 * [LocalNiPEKGlassSpec].
 */
@Composable
fun NiPEKGlassProvider(
    state: NiPEKGlassState = rememberNiPEKGlassState(),
    defaultSpec: NiPEKGlassSpec = LocalNiPEKGlassSpec.current,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalNiPEKGlassState provides state,
        LocalNiPEKGlassSpec provides defaultSpec,
        content = content
    )
}

/**
 * Convenient container that captures [background] into a shared [NiPEKGlassState] and renders
 * [content] above it with [LocalNiPEKGlassState] automatically provided.
 */
@Composable
fun NiPEKGlassBackdrop(
    modifier: Modifier = Modifier,
    state: NiPEKGlassState = rememberNiPEKGlassState(),
    defaultSpec: NiPEKGlassSpec = LocalNiPEKGlassSpec.current,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    CompositionLocalProvider(
        LocalNiPEKGlassState provides state,
        LocalNiPEKGlassSpec provides defaultSpec
    ) {
        Box(modifier = modifier) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .nipekGlassSource(state),
                content = background
            )
            content()
        }
    }
}
