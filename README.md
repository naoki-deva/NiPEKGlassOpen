# NiPEK Glass Open (`glass.nipek.open`)

Android library implementing the **NiPEK Design System — NiPEK Glass** optical material guidelines for **Jetpack Compose** and **Android View / XML** (API 34+ / Android 14+).

## Features & NiPEK Guidelines Compliance
- **Hardware-accelerated Optical Physics (AGSL + RenderEffect)**:
  - **Refraction** (`71` default): Curved bevel + subtle convex lens background bending.
  - **Depth** (`20` default): Bevel curvature and rim illumination thickness without relying solely on drop shadows.
  - **Dispersion** (`50` default): Subtle RGB chromatic separation along refracting glass edges while preserving foreground clarity.
  - **Light angle** (`-45°` default) & **Light intensity** (`80%` default): Consistent directional specular rim highlight and opposing internal reflection.
  - **Flost / Frost** (`12` default): Background diffusion (`RenderEffect.createBlurEffect`) that never blurs foreground text or icons.
  - **Splay** (`0` default): Controlled internal optical spread.
- **Shape-Agnostic**: Works on circles, pills, rounded cards, asymmetric sheets, buttons, and text badges without forcing circle/pill contours.
- **Multi-layer Hierarchy**: Supports screen-wide consistent `lightAngle` via `LocalNiPEKGlassSpec` while varying `frost`/`flost` across layers (including the 3-layer `NiPEKGlassNavigationBar`).

## Quick Start (Jetpack Compose)

```kotlin
import glass.nipek.open.*

NiPEKGlassBackdrop(
    background = { MyGradientOrImage() }
) {
    // 1) Apply to any Composable in 1 call
    Box(
        modifier = Modifier.nipekGlass(
            height = 64.dp,
            weight = NiPEKGlassWeight.Medium,
            frost = 12f
        )
    ) {
        Text("NiPEK Glass Surface")
    }

    // 2) Or use DSL style
    Box(
        modifier = Modifier.nipekGlass {
            height = 56.dp
            weight = 1.25f
            flost = 18f
            shape = RoundedCornerShape(20.dp)
        }
    )

    // 3) Ready-made components: Buttons, Surfaces, Badges, Optical Text, Navigation Bar
    NiPEKGlassButton(onClick = { }, height = 48.dp, frost = 12f) {
        Text("Continue")
    }
}
```

## Android View / XML Usage

```xml
<glass.nipek.open.view.NiPEKGlassLayout
    android:layout_width="match_parent"
    android:layout_height="120dp"
    app:nipekFrost="12"
    app:nipekWeight="1.0"
    app:nipekCornerRadius="20dp">

    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="Sharp Foreground Text" />
</glass.nipek.open.view.NiPEKGlassLayout>
```

## License

This project is licensed under the **Mozilla Public License Version 2.0 (MPL-2.0)** — see the [LICENSE](LICENSE) file for details.
