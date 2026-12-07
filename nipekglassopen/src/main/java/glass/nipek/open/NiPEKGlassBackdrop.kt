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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

/**
 * Shared state connecting a background source ([Modifier.nipekGlassSource] or [NiPEKGlassBackdrop])
 * to one or more NiPEK Glass surfaces ([Modifier.nipekGlass], [NiPEKGlassSurface], [NiPEKGlassButton], etc.).
 */
@Stable
class NiPEKGlassState internal constructor(
    internal val sourceLayer: GraphicsLayer
) {
    internal var sourcePositionInWindow by mutableStateOf<Offset?>(null)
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
    private var positionInWindow: Offset? = null

    fun updateState(newState: NiPEKGlassState) {
        clearSource()
        state = newState
    }

    override fun onDetach() {
        clearSource()
        positionInWindow = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        positionInWindow = if (coordinates.size.width > 0 && coordinates.size.height > 0) {
            coordinates.localToWindow(Offset.Zero).takeIf { it.x.isFinite() && it.y.isFinite() }
        } else {
            null
        }
        if (state.recordedSource === this) {
            state.sourcePositionInWindow = positionInWindow
        }
    }

    override fun ContentDrawScope.draw() {
        if (state.isRecordingSource) {
            drawContent()
            return
        }
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated || size.width <= 0f || size.height <= 0f) {
            if (size.width <= 0f || size.height <= 0f) clearSource()
            drawContent()
            return
        }
        state.isRecordingSource = true
        try {
            state.sourceLayer.record {
                this@draw.drawContent()
            }
        } finally {
            state.isRecordingSource = false
        }
        state.recordedSource = this@NiPEKGlassSourceNode
        state.sourcePositionInWindow = positionInWindow
        drawLayer(state.sourceLayer)
    }

    private fun clearSource() {
        if (state.recordedSource === this) {
            state.recordedSource = null
            state.sourcePositionInWindow = null
        }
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
