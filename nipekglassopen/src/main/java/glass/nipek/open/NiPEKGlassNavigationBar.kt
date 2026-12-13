package glass.nipek.open

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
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

    val count = items.size
    val destinations = items.map { it.label to it.contentDescription }
    val selected = selectedIndex.coerceIn(items.indices)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    val motion = nipekMotionEnabled(style.reduceMotion)
    val highContrast = rememberGlassAccessibility().highContrast
    var fingerInWindow by remember { mutableStateOf(Offset.Unspecified) }
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragPreview by remember { mutableIntStateOf(-1) }
    var settleFrom by remember { mutableFloatStateOf(Float.NaN) }
    var completedDrags by remember { mutableIntStateOf(0) }

    val dragging by remember { derivedStateOf { fingerInWindow.isSpecified } }
    val expanded = style.showLabels || dragging
    val tabWidth = maxOf(48.dp, if (expanded) style.expandedTabWidth else style.tabWidth)
    val targetWidth = tabWidth * count +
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
    val animatedIndex = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected, motion, dragging, completedDrags) {
        if (dragging) return@LaunchedEffect
        val target = selected.toFloat()
        if (motion) {
            if (settleFrom.isFinite()) {
                // Keep the last drag position visible until the spring has the same starting value.
                animatedIndex.snapTo(settleFrom)
                settleFrom = Float.NaN
            }
            if (animatedIndex.value != target) animatedIndex.animateTo(target, NavIndicatorSpring)
        } else {
            animatedIndex.snapTo(target)
            settleFrom = Float.NaN
        }
    }
    val baseSpec = style.baseSpec ?: LocalNiPEKGlassSpec.current
    val selectedSpec = style.selectedSpec ?: baseSpec.copy(
        frost = maxOf(26f, baseSpec.frost.takeIf(Float::isFinite)?.plus(14f) ?: 26f),
        weight = baseSpec.weight * 1.25f
    )
    val baseColor = resolveNiPEKContentColor(style.contentColor, baseSpec, highContrast)
    val automaticContent = style.contentColor == Color.Unspecified &&
        NiPEKGlassShaderEngine.allowsAutomaticContrast(baseSpec)
    val selectedColor = if (highContrast) baseColor.copy(alpha = 1f) else baseColor
    val unselectedColor = if (highContrast) selectedColor else {
        style.unselectedContentColor.takeUnless { it == Color.Unspecified }
            ?: if (automaticContent) selectedColor else selectedColor.copy(alpha = selectedColor.alpha * 0.78f)
    }
    val selectionOutline = if (highContrast) Modifier.border(2.dp, selectedColor, style.indicatorShape) else Modifier

    NiPEKGlassSurface(
        spec = baseSpec,
        modifier = modifier.then(remember(width, height) { NavigationBarSize(width, height) }),
        state = state,
        shape = style.shape,
        contentColor = style.contentColor,
        contentPadding = style.contentPadding
    ) {
        val gestures = if (style.expandOnLongPress) {
            Modifier
                .onGloballyPositioned { coordinates ->
                    rowCoordinates = coordinates
                    val finger = fingerInWindow
                    if (finger.isSpecified) {
                        val localX = coordinates.windowToLocal(finger).x
                        dragPreview = tabPosition(localX, coordinates.size.width, count, direction).roundToInt()
                    }
                }
                .pointerInput(destinations, selected, direction) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                        val coordinates = rowCoordinates ?: return@awaitEachGesture
                        var position = tabPosition(longPress.position.x, size.width, count, direction)
                        try {
                            fingerInWindow = coordinates.localToWindow(longPress.position)
                            dragPreview = position.roundToInt()
                            // Intercept only after the hold so selectable still handles taps.
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == longPress.id } ?: break
                                if (change.isConsumed || event.changes.any { it.id != longPress.id && it.pressed }) break
                                fingerInWindow = coordinates.localToWindow(change.position)
                                position = tabPosition(change.position.x, size.width, count, direction)
                                dragPreview = position.roundToInt()
                                change.consume()
                                if (!change.pressed) {
                                    latestOnSelect(dragPreview)
                                    break
                                }
                            }
                        } finally {
                            // The bar can move or resize while the finger is stationary.
                            if (coordinates.isAttached && fingerInWindow.isSpecified) {
                                val localX = coordinates.windowToLocal(fingerInWindow).x
                                position = tabPosition(localX, coordinates.size.width, count, direction)
                            }
                            settleFrom = position
                            fingerInWindow = Offset.Unspecified
                            dragPreview = -1
                            completedDrags++
                        }
                    }
                }
        } else {
            Modifier
        }

        Box(Modifier.fillMaxSize().then(gestures)) {
            NiPEKGlassSurface(
                spec = selectedSpec,
                modifier = Modifier.layout { measurable, constraints ->
                    val barWidth = constraints.maxWidth
                    val barHeight = constraints.maxHeight
                    val slotWidth = barWidth.toFloat() / count
                    val pill = measurable.measure(Constraints.fixed(slotWidth.roundToInt(), barHeight))
                    // Size in measurement and follow the pointer in placement, using this frame's geometry.
                    layout(barWidth, barHeight) {
                        val finger = fingerInWindow
                        val localFinger = if (finger.isSpecified) coordinates?.windowToLocal(finger) else null
                        val position = when {
                            localFinger != null -> tabPosition(localFinger.x, barWidth, count, direction)
                            !motion -> selected.toFloat()
                            settleFrom.isFinite() -> settleFrom
                            else -> animatedIndex.value
                        }
                        pill.placeRelativeWithLayer((position * slotWidth).roundToInt(), 0)
                    }
                }.then(selectionOutline),
                state = state,
                shape = style.indicatorShape,
                contentColor = style.contentColor
            ) {}

            Row(
                modifier = Modifier.fillMaxSize().selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val previewIndex = if (dragPreview >= 0) dragPreview else selected
                items.forEachIndexed { index, item ->
                    val tabColor = if (index == previewIndex) selectedColor else unselectedColor
                    val interactions = remember { MutableInteractionSource() }
                    val focused by interactions.collectIsFocusedAsState()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = index == selected,
                                interactionSource = interactions,
                                indication = null,
                                role = Role.Tab,
                                onClick = { latestOnSelect(index) }
                            )
                            .semantics { contentDescription = item.contentDescription }
                            .then(if (focused) Modifier.border(2.dp, tabColor, style.indicatorShape) else Modifier),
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
                                        style = labelStyle.copy(color = if (highContrast) tabColor else {
                                            style.labelStyle.color.takeUnless { it == Color.Unspecified } ?: tabColor
                                        }),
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
// dimensions directly without measuring the bar's contents.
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

private fun tabPosition(x: Float, width: Int, count: Int, direction: LayoutDirection): Float {
    if (width <= 0) return 0f
    val fromStart = if (direction == LayoutDirection.Rtl) width - x else x
    return (fromStart / width * count - 0.5f).coerceIn(0f, (count - 1).toFloat())
}
