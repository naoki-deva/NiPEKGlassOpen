package glass.nipek.open

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Tab item definition for [NiPEKGlassNavigationBar].
 */
@Immutable
data class NiPEKGlassNavItem(
    val label: String,
    val contentDescription: String = label,
    val icon: @Composable (selected: Boolean) -> Unit
)

/**
 * Three-layer NiPEK Glass Navigation Bar strictly following the NiPEK Design System specification:
 * - Layer 1 (Base): Horizontal pill surface using NiPEK Glass (lower Flost/Frost, default `12f`).
 * - Layer 2 (Active Tab): Elevated pill surface using NiPEK Glass with higher Flost (`26f`) and
 *   matching `lightAngle` so the selected state stands out clearly in optical hierarchy.
 * - Layer 3 (Icons & Labels): Crisp, unblurred icons; expands on long-press + horizontal swipe to
 *   reveal labels and smoothly track the finger before snapping to the nearest tab.
 *
 * Supports up to 5 tabs per the NiPEK Design System Navigation Bar guidelines.
 */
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
    require(items.isNotEmpty() && items.size <= 5) {
        "NiPEKGlassNavigationBar supports between 1 and 5 items (got ${items.size})."
    }

    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    var isExpanded by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(safeIndex.toFloat()) }

    val targetHeight by animateDpAsState(
        targetValue = if (isExpanded) expandedHeight else height,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "nipek_nav_height"
    )
    val animatedIndex by animateFloatAsState(
        targetValue = if (isExpanded) dragFraction else safeIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "nipek_nav_indicator"
    )

    val contentColor = resolveNiPEKContentColor(Color.Unspecified, contrastMode)
    val density = LocalDensity.current
    val pillShape = RoundedCornerShape(percent = 50)

    NiPEKGlassSurface(
        modifier = modifier.fillMaxWidth(),
        state = state,
        height = targetHeight,
        weight = weight,
        frost = baseFrost,
        lightAngle = lightAngle,
        shape = pillShape,
        contrastMode = contrastMode,
        contentColor = contentColor,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(items.size) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            isExpanded = true
                            val slotWidth = size.width.toFloat() / items.size
                            dragFraction = ((offset.x / slotWidth) - 0.5f)
                                .coerceIn(0f, items.lastIndex.toFloat())
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val slotWidth = size.width.toFloat() / items.size
                            dragFraction = ((change.position.x / slotWidth) - 0.5f)
                                .coerceIn(0f, items.lastIndex.toFloat())
                        },
                        onDragEnd = {
                            val snapped = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                            isExpanded = false
                            onSelect(snapped)
                        },
                        onDragCancel = {
                            isExpanded = false
                        }
                    )
                }
        ) {
            val slotWidthDp = maxWidth / items.size
            val slotWidthPx = with(density) { slotWidthDp.toPx() }
            val indicatorOffsetX = (animatedIndex * slotWidthPx).roundToInt()

            // Layer 2: Active tab pill with higher Flost/Frost and identical lightAngle.
            NiPEKGlassSurface(
                modifier = Modifier
                    .offset { IntOffset(x = indicatorOffsetX, y = 0) }
                    .width(slotWidthDp)
                    .fillMaxHeight(),
                state = state,
                weight = (weight * 1.25f).coerceAtMost(2.0f),
                frost = activeFrost,
                lightAngle = lightAngle,
                shape = pillShape,
                contrastMode = contrastMode
            ) {}

            // Layer 3: Crisp icons & expanding labels.
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == safeIndex
                    val itemAlpha = if (isSelected) 1f else 0.72f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                            }
                            .pointerInput(index) {
                                detectTapGestures(
                                    onTap = { onSelect(index) }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides contentColor.copy(alpha = itemAlpha)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                item.icon(isSelected)
                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        androidx.compose.foundation.text.BasicText(
                                            text = item.label,
                                            style = LocalTextStyle.current.copy(
                                                color = contentColor.copy(alpha = itemAlpha),
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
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
}
