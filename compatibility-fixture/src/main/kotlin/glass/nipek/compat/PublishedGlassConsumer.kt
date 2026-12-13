package glass.nipek.compat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import glass.nipek.open.NiPEKGlassBackdrop
import glass.nipek.open.NiPEKGlassButton
import glass.nipek.open.NiPEKGlassContrast
import glass.nipek.open.NiPEKGlassNavItem
import glass.nipek.open.NiPEKGlassNavigationBar
import glass.nipek.open.NiPEKGlassNavigationBarStyle
import glass.nipek.open.NiPEKGlassSpec
import glass.nipek.open.nipekGlass

fun publishedGlassSpec(): NiPEKGlassSpec =
    NiPEKGlassSpec(tint = Color.White, tintAlpha = 0.125f, contrastMode = NiPEKGlassContrast.Dark)
        .copy(frost = 24f)
        .copyWithFlost(20f)

@Composable
fun PublishedGlassConsumer(onClick: () -> Unit) {
    val spec = publishedGlassSpec()
    NiPEKGlassBackdrop(background = {}) {
        Column {
            Box(Modifier.nipekGlass {
                frost = spec.frost
                tintAlpha = spec.tintAlpha
            })
            NiPEKGlassButton("Published consumer", onClick, spec = spec)
            NiPEKGlassNavigationBar(
                items = listOf(NiPEKGlassNavItem("Home") { Text("H") }),
                selectedIndex = 0,
                onSelect = {},
                style = NiPEKGlassNavigationBarStyle(baseSpec = spec)
            )
        }
    }
}
