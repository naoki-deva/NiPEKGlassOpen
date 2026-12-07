package glass.nipek.open

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val NavSizeSpring = spring<Dp>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
private val NavIndicatorSpring = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)

/** A destination and its accessible name. The icon receives the visual selection state. */
@Immutable
data class NiPEKGlassNavItem(
    val label: String,
    val contentDescription: String = label,
    val icon: @Composable (selected: Boolean) -> Unit
)

/**
 * Appearance and interaction settings for the three-layer bar. By default the base inherits
 * [LocalNiPEKGlassSpec] and the selected layer uses the same light with more frost.
 */
@Immutable
data class NiPEKGlassNavigationBarStyle(
    val baseSpec: NiPEKGlassSpec? = null,
    val selectedSpec: NiPEKGlassSpec? = null,
    val shape: Shape = CircleShape,
    val indicatorShape: Shape = CircleShape,
    val tabWidth: Dp = 64.dp,
    val expandedTabWidth: Dp = 84.dp,
    val height: Dp = 60.dp,
    val expandedHeight: Dp = 74.dp,
    val contentPadding: PaddingValues = PaddingValues(4.dp),
    val contentColor: Color = Color.Unspecified,
    val unselectedContentColor: Color = Color.Unspecified,
    val labelStyle: TextStyle = TextStyle(fontSize = 11.sp),
    val showLabels: Boolean = false,
    val expandOnLongPress: Boolean = true,
    val reduceMotion: Boolean = false
)

/** Compact bar for one to five destinations, with tap and long-press navigation. */
@Composable
fun NiPEKGlassNavigationBar(
    items: List<NiPEKGlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = 60.dp,
    expandedHeight: Dp = 74.dp,
    weight: Float = NiPEKGlassDefaults.WEIGHT,
    baseFrost: Float = NiPEKGlassDefaults.FROST,
    activeFrost: Float = 26f,
    lightAngle: Float = LocalNiPEKGlassSpec.current.lightAngle,
    contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto
) {
    val base = LocalNiPEKGlassSpec.current.copy(
        lightAngle = lightAngle,
        weight = weight,
        frost = baseFrost,
        contrastMode = contrastMode
    )
    NiPEKGlassNavigationBar(
        items = items,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        style = NiPEKGlassNavigationBarStyle(
            baseSpec = base,
            selectedSpec = base.copy(frost = activeFrost, weight = (weight * 1.25f).coerceAtMost(2f)),
            height = height,
            expandedHeight = expandedHeight
        ),
        modifier = modifier,
        state = state
    )
}

/**
 * The caller owns [selectedIndex]. Taps and completed long-press drags invoke [onSelect].
 * The active pill follows the pointer during the drag and returns to the committed selection
 * when the gesture is canceled.
 */
@Composable
fun NiPEKGlassNavigationBar(
    items: List<NiPEKGlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    style: NiPEKGlassNavigationBarStyle,
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null
) {
    require(items.size in 1..5) { "NiPEKGlassNavigationBar supports 1 to 5 items (got ${items.size})." }

    val selected = selectedIndex.coerceIn(items.indices)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    val motion = nipekMotionEnabled(style.reduceMotion)
    var fingerInRoot by remember { mutableFloatStateOf(Float.NaN) }
    var rowLeftInRoot by remember { mutableFloatStateOf(0f) }

    val dragging by remember { derivedStateOf { !fingerInRoot.isNaN() } }
    val expanded = style.showLabels || dragging
    val tabWidth = maxOf(48.dp, if (expanded) style.expandedTabWidth else style.tabWidth)
    val targetWidth = tabWidth * items.size +
        style.contentPadding.calculateLeftPadding(direction) + style.contentPadding.calculateRightPadding(direction)
    val labelStyle = LocalTextStyle.current.merge(style.labelStyle)
    val labelFontHeight = with(density) {
        if (labelStyle.fontSize.isSp) labelStyle.fontSize.toDp() else 11.sp.toDp()
    }
    val compactHeight = maxOf(48.dp, style.height)
    val expandedHeight = maxOf(style.expandedHeight, compactHeight) +
        (labelFontHeight - 11.dp).coerceAtLeast(0.dp)
    val targetHeight = if (expanded) expandedHeight else compactHeight
    val width = animateDpAsState(targetWidth, if (motion) NavSizeSpring else snap(), label = "nipek_nav_width")
    val height = animateDpAsState(targetHeight, if (motion) NavSizeSpring else snap(), label = "nipek_nav_height")
    val committedIndex by animateFloatAsState(
        selected.toFloat(), if (motion) NavIndicatorSpring else snap(), label = "nipek_nav_indicator"
    )
    val baseSpec = style.baseSpec ?: LocalNiPEKGlassSpec.current
    val selectedSpec = style.selectedSpec ?: baseSpec.copy(frost = 26f, weight = baseSpec.weight * 1.25f)
    val selectedColor = resolveNiPEKContentColor(style.contentColor, baseSpec.contrastMode)
    val unselectedColor = style.unselectedContentColor.takeUnless { it == Color.Unspecified }
        ?: selectedColor.copy(alpha = selectedColor.alpha * 0.78f)

    NiPEKGlassSurface(
        spec = baseSpec,
        modifier = modifier.then(remember(width, height) { NavigationBarSize(width, height) }),
        state = state,
        shape = style.shape,
        contentPadding = style.contentPadding
    ) {
        var gestures = Modifier.onGloballyPositioned { coordinates ->
            rowLeftInRoot = coordinates.localToRoot(Offset.Zero).x
        }
        if (style.expandOnLongPress) {
            gestures = gestures.pointerInput(items.size, direction) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    try {
                        fingerInRoot = rowLeftInRoot + longPress.position.x
                        // Intercept only after the hold, leaving short taps and keyboard/AT to selectable.
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == longPress.id } ?: break
                            if (change.isConsumed) break
                            val x = change.position.x
                            fingerInRoot = rowLeftInRoot + x
                            change.consume()
                            if (!change.pressed) {
                                val index = tabPosition(x, size.width.toFloat(), items.size, direction)
                                    .roundToInt()
                                latestOnSelect(index)
                                break
                            }
                        }
                    } finally {
                        fingerInRoot = Float.NaN
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().then(gestures)) {
            val slotWidth = maxWidth / items.size
            val widthPx = with(density) { maxWidth.toPx() }
            val count = items.size
            val dragIndex by remember(widthPx, count, direction) {
                derivedStateOf {
                    if (fingerInRoot.isNaN()) Float.NaN
                    else tabPosition(fingerInRoot - rowLeftInRoot, widthPx, count, direction)
                }
            }
            val previewIndex by remember(selected, widthPx, count, direction) {
                derivedStateOf { if (dragIndex.isNaN()) selected else dragIndex.roundToInt() }
            }

            NiPEKGlassSurface(
                spec = selectedSpec,
                modifier = Modifier.offset {
                    val position = if (dragIndex.isNaN()) committedIndex else dragIndex
                    IntOffset((position * slotWidth.toPx()).roundToInt(), 0)
                }.width(slotWidth).fillMaxHeight(),
                state = state,
                shape = style.indicatorShape
            ) {}

            Row(
                modifier = Modifier.fillMaxSize().selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val tabColor = if (index == previewIndex) selectedColor else unselectedColor
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(selected = index == selected, role = Role.Tab, onClick = { latestOnSelect(index) })
                            .semantics { contentDescription = item.contentDescription },
                        contentAlignment = Alignment.Center
                    ) {
                        CompositionLocalProvider(LocalContentColor provides tabColor) {
                            Column(
                                modifier = Modifier.clearAndSetSemantics {},
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                            ) {
                                item.icon(index == previewIndex)
                                AnimatedVisibility(
                                    visible = expanded,
                                    enter = if (motion) fadeIn() else EnterTransition.None,
                                    exit = if (motion) fadeOut() else ExitTransition.None
                                ) {
                                    BasicText(
                                        text = item.label,
                                        style = labelStyle.copy(color = style.labelStyle.color.takeUnless {
                                            it == Color.Unspecified
                                        } ?: tabColor),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Read the spring values during measurement. Intrinsic-size parents can query the same
// dimensions directly without measuring the bar's subcomposed content.
private class NavigationBarSize(
    val width: State<Dp>,
    val height: State<Dp>
) : LayoutModifier {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(
            Constraints.fixed(
                constraints.constrainWidth(width.value.roundToPx()),
                constraints.constrainHeight(height.value.roundToPx())
            )
        )
        return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) =
        width.value.roundToPx()
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) =
        width.value.roundToPx()
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) =
        height.value.roundToPx()
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) =
        height.value.roundToPx()
}

private fun tabPosition(x: Float, width: Float, count: Int, direction: LayoutDirection): Float {
    if (width <= 0f) return 0f
    val fromStart = if (direction == LayoutDirection.Rtl) width - x else x
    return (fromStart / width * count - 0.5f).coerceIn(0f, (count - 1).toFloat())
}
