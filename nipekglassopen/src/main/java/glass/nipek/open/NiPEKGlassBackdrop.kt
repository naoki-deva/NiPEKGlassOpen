package glass.nipek.open

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize

/**
 * Shared state connecting a background source ([Modifier.nipekGlassSource] or [NiPEKGlassBackdrop])
 * to one or more NiPEK Glass surfaces ([Modifier.nipekGlass], [NiPEKGlassSurface], [NiPEKGlassButton], etc.).
 */
@Stable
class NiPEKGlassState internal constructor(
    internal val sourceLayer: GraphicsLayer
) {
    internal var sourcePositionInWindow by mutableStateOf(Offset.Zero)
    internal var sourceSize by mutableStateOf(IntSize.Zero)
    internal var hasRecordedFrame by mutableStateOf(false)

    // Written without read observation by the source; read by glass surfaces to re-sample updates.
    internal val frameTicket = mutableLongStateOf(0L)

    // Guard against accidental recursive capture if a glass element is nested inside its own source.
    internal var isRecordingSource: Boolean = false

    internal fun markSourceUpdated() {
        val next = Snapshot.withoutReadObservation { frameTicket.longValue + 1L }
        Snapshot.withoutReadObservation {
            frameTicket.longValue = next
        }
    }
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
 */
fun Modifier.nipekGlassSource(state: NiPEKGlassState): Modifier = this
    .onGloballyPositioned { coords ->
        state.sourcePositionInWindow = coords.positionInWindow()
        state.sourceSize = coords.size
    }
    .drawWithContent {
        if (state.isRecordingSource) {
            drawContent()
            return@drawWithContent
        }
        state.isRecordingSource = true
        try {
            state.sourceLayer.record {
                this@drawWithContent.drawContent()
            }
            state.hasRecordedFrame = true
        } finally {
            state.isRecordingSource = false
        }
        drawLayer(state.sourceLayer)
        state.markSourceUpdated()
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
 *
 * Developers can build complete NiPEK Glass screens in a few lines:
 * ```kotlin
 * NiPEKGlassBackdrop(
 *     background = { MyWallpaperOrGradient() }
 * ) {
 *     NiPEKGlassButton(onClick = {}, height = 52.dp, frost = 12f) {
 *         Text("Continue")
 *     }
 * }
 * ```
 */
@Composable
fun NiPEKGlassBackdrop(
    modifier: Modifier = Modifier,
    state: NiPEKGlassState = rememberNiPEKGlassState(),
    defaultSpec: NiPEKGlassSpec = NiPEKGlassSpec.Default,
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
