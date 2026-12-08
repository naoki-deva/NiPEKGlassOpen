# NiPEK Glass Open (`glass.nipek.open`)

Android library implementing the **NiPEK Design System — NiPEK Glass** optical material guidelines for **Jetpack Compose** and **Android View / XML** (API 34+ / Android 14+).

## Installation from Maven Central

NiPEK Glass Open requires `minSdk` 34 and `compileSdk` 36 or later. For Compose screens, enable Compose in the consuming module and configure its Compose compiler plugin.

Keep `google()` and `mavenCentral()` in the repositories in `settings.gradle.kts`.

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

After version `1.0.0` is published, add this to your module's `build.gradle.kts`.

```kotlin
dependencies {
    implementation("io.github.naoki-deva:nipek-glass-open:1.0.0")
}
```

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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import glass.nipek.open.NiPEKGlassBackdrop
import glass.nipek.open.NiPEKGlassButton
import glass.nipek.open.NiPEKGlassGradientButton
import glass.nipek.open.NiPEKGlassNavItem
import glass.nipek.open.NiPEKGlassNavigationBar

@Composable
fun GlassControls(onSave: () -> Unit, saving: Boolean = false) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        NiPEKGlassNavItem("Home") { Text("⌂") },
        NiPEKGlassNavItem("Saved") { Text("☆") }
    )

    NiPEKGlassBackdrop(
        background = {
            Box(
                Modifier.matchParentSize().background(
                    Brush.linearGradient(listOf(Color(0xFFCEE6FF), Color(0xFFFFD3E6)))
                )
            )
        }
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NiPEKGlassNavigationBar(tabs, selectedTab, onSelect = { selectedTab = it })
            NiPEKGlassButton("Reset", onClick = { selectedTab = 0 })
            NiPEKGlassGradientButton("Save", onClick = onSave, loading = saving)
        }
    }
}
```

The sample app's **Components** tab runs both button APIs alongside a standalone glass surface.
The application supplies its own icons, screen routing, and loading state. For live refraction,
put the controls inside `NiPEKGlassBackdrop`, or share an explicit state from
`rememberNiPEKGlassState()` and `Modifier.nipekGlassSource(state)`.

### Customize the components

- **Navigation Bar** accepts one to five destinations. A tap selects a destination. Holding the bar expands it in both directions, reveals labels, and moves the selected pill with the finger. Pass a `NiPEKGlassNavigationBarStyle` to customize the two optical specs, the shapes, expanded and compact sizes, foreground colors, labels, and motion.
- **Button** and **Gradient Button** accept either a label with an optional leading icon or a Compose content slot. Set `spec`, `shape`, `contentColor`, or `contentPadding` to customize appearance. Set `loading = true` to show progress, preserve the label, and block repeat presses. Their default press scale is `1.2f`. Use `pressedScale` to tune it or `reduceMotion` to keep the feedback static.
- **Gradient Button** accepts `NiPEKGlassButtonGradient(startColor, endColor, edgeOpacity, fadeFraction)`. The rim follows a pill or circle and fades inward to reveal the glass. Use the same start and end color for a single-color rim.

```kotlin
NiPEKGlassGradientButton(
    text = "Publish",
    onClick = ::publish,
    gradient = NiPEKGlassButtonGradient(Color(0xFF6E95FB), Color(0xFFAD8AF2)),
    spec = NiPEKGlassSpec.Prominent.copy(frost = 18f)
)
```

### Use the glass material on its own

```kotlin
val glass = Modifier.nipekGlass {
    flost = 18f
    shape = RoundedCornerShape(20.dp)
}
Box(glass) {
    Text("Custom content", Modifier.padding(16.dp))
}
```

`NiPEKGlassSurface` is also available when you need a container with content padding and alignment.

## Android View / XML Usage

```xml
<glass.nipek.open.view.NiPEKGlassLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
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

## Releasing

Use JDK 21, Android SDK Platform 36.1, and Android SDK Build-Tools 36.0.0 to build the library. Before the first release, verify ownership of `io.github.naoki-deva` in the [Central Portal](https://central.sonatype.com/), generate a Portal user token, and distribute the public part of your OpenPGP signing key to a [keyserver supported by Maven Central](https://central.sonatype.org/publish/requirements/gpg/#distributing-your-public-key).

Provide the following environment variables from your local secret store or CI secrets.

| Variable | Value |
| --- | --- |
| `ORG_GRADLE_PROJECT_mavenCentralUsername` | Central Portal token username |
| `ORG_GRADLE_PROJECT_mavenCentralPassword` | Central Portal token password |
| `ORG_GRADLE_PROJECT_signingInMemoryKey` | ASCII-armored exported private key, including the armor lines |
| `ORG_GRADLE_PROJECT_signingInMemoryKeyPassword` | Private key passphrase, if the key is protected |
| `ORG_GRADLE_PROJECT_signingInMemoryKeyId` | Signing key ID, when needed to select a signing subkey |

Set the release version in `nipekglassopen/build.gradle.kts` and update the dependency example above. Run the verification and local publication tasks before uploading.

```sh
./gradlew :nipekglassopen:testDebugUnitTest :nipekglassopen:lintRelease \
  :nipekglassopen:publishToMavenLocal
```

## License

This project is licensed under the **Mozilla Public License Version 2.0 (MPL-2.0)** — see the [LICENSE](LICENSE) file for details.
