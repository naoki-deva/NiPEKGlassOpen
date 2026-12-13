package com.example.nipekglassopen

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.graphics.toColorInt
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import glass.nipek.open.LocalNiPEKGlassSpec
import glass.nipek.open.NiPEKGlassBackdrop
import glass.nipek.open.NiPEKGlassBaseColor
import glass.nipek.open.NiPEKGlassButton
import glass.nipek.open.NiPEKGlassButtonGradient
import glass.nipek.open.NiPEKGlassDefaults
import glass.nipek.open.NiPEKGlassGradientButton
import glass.nipek.open.NiPEKGlassNavItem
import glass.nipek.open.NiPEKGlassNavigationBar
import glass.nipek.open.NiPEKGlassNavigationBarStyle
import glass.nipek.open.NiPEKGlassSpec
import glass.nipek.open.NiPEKGlassSurface
import glass.nipek.open.NiPEKGlassText
import glass.nipek.open.NiPEKGlassTextBadge
import glass.nipek.open.NiPEKGlassWeight
import glass.nipek.open.nipekGlass
import glass.nipek.open.view.NiPEKGlassButtonView
import glass.nipek.open.view.NiPEKGlassLayout

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NiPEKGlassShowcaseApp()
        }
    }
}

@Composable
private fun NiPEKGlassShowcaseApp() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val navItems = remember {
        listOf(
            NiPEKGlassNavItem(label = "Spec") { selected ->
                NavDotLabel("◉", selected)
            },
            NiPEKGlassNavItem(label = "Components") { selected ->
                NavDotLabel("◫", selected)
            },
            NiPEKGlassNavItem(label = "View XML") { selected ->
                NavDotLabel("◈", selected)
            },
            NiPEKGlassNavItem(label = "Diagnostics") { selected ->
                NavDotLabel("◎", selected)
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NiPEKGlassBackdrop(
            modifier = Modifier.fillMaxSize(),
            background = {
                when (selectedTab) {
                    0 -> FigmaReferenceBackdrop()
                    1 -> GeometricEditorialBackdrop()
                    else -> DeepAuroraBackdrop()
                }
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = 92.dp)
            ) {
                when (selectedTab) {
                    0 -> FigmaSpecPlaygroundScreen()
                    1 -> VersatileComponentsScreen()
                    2 -> AndroidViewInteropScreen()
                    else -> GlassDiagnostics()
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                NiPEKGlassNavigationBar(
                    items = navItems,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    style = NiPEKGlassNavigationBarStyle(contentColor = Color.White)
                )
            }
        }
    }
}

@Composable
private fun NavDotLabel(symbol: String, selected: Boolean) {
    Text(
        text = symbol,
        fontSize = if (selected) 20.sp else 18.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = Color.White
    )
}

@Composable
private fun FigmaReferenceBackdrop() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF4E44C),
                        Color(0xFFD69E33),
                        Color(0xFFBC4B21),
                        Color(0xFFA82112)
                    )
                )
            )
    )
}

@Composable
private fun GeometricEditorialBackdrop() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0F172A), Color(0xFF1E3A5F), Color(0xFF3B1F52)),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF7A59), Color(0x00FF7A59))
            ),
            radius = size.width * 0.55f,
            center = Offset(size.width * 0.2f, size.height * 0.25f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF38BDF8), Color(0x0038BDF8))
            ),
            radius = size.width * 0.6f,
            center = Offset(size.width * 0.85f, size.height * 0.52f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFACC15), Color(0x00FACC15))
            ),
            radius = size.width * 0.5f,
            center = Offset(size.width * 0.3f, size.height * 0.82f)
        )
    }
}

@Composable
private fun DeepAuroraBackdrop() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0A2E36), Color(0xFF144552), Color(0xFF212F45))
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF2EC4B6), Color(0x002EC4B6))
            ),
            radius = size.width * 0.65f,
            center = Offset(size.width * 0.7f, size.height * 0.28f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFE76F51), Color(0x00E76F51))
            ),
            radius = size.width * 0.55f,
            center = Offset(size.width * 0.25f, size.height * 0.65f)
        )
    }
}

@Composable
private fun FigmaSpecPlaygroundScreen() {
    var frost by rememberSaveable { mutableFloatStateOf(NiPEKGlassDefaults.FROST) }
    var weight by rememberSaveable { mutableFloatStateOf(NiPEKGlassDefaults.WEIGHT) }
    var refraction by rememberSaveable { mutableFloatStateOf(NiPEKGlassDefaults.REFRACTION) }
    var depth by rememberSaveable { mutableFloatStateOf(NiPEKGlassDefaults.DEPTH) }
    var dispersion by rememberSaveable { mutableFloatStateOf(NiPEKGlassDefaults.DISPERSION) }
    var lightAngle by rememberSaveable { mutableFloatStateOf(NiPEKGlassDefaults.LIGHT_ANGLE) }
    var lightIntensity by rememberSaveable { mutableFloatStateOf(NiPEKGlassDefaults.LIGHT_INTENSITY) }
    var sizeDp by rememberSaveable { mutableFloatStateOf(220f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "NiPEK Glass — Official Optical Spec",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1E1B18)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(Dp(sizeDp))
                    .nipekGlass(
                        weight = weight,
                        frost = frost,
                        shape = CircleShape,
                        refraction = refraction,
                        depth = depth,
                        dispersion = dispersion,
                        lightAngle = lightAngle,
                        lightIntensity = lightIntensity
                    )
            )
        }

        NiPEKGlassSurface(
            spec = NiPEKGlassSpec.Default.copy(
                frost = 16f,
                baseColor = NiPEKGlassBaseColor.Tinted(Color(0xFF141821))
            ),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            contentColor = Color.White,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Optical Tuning",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    NiPEKGlassButton(
                        spec = NiPEKGlassSpec.Default.copy(
                            frost = 20f,
                            baseColor = NiPEKGlassBaseColor.Tinted(Color(0xFF141821))
                        ),
                        onClick = {
                            frost = NiPEKGlassDefaults.FROST
                            weight = NiPEKGlassDefaults.WEIGHT
                            refraction = NiPEKGlassDefaults.REFRACTION
                            depth = NiPEKGlassDefaults.DEPTH
                            dispersion = NiPEKGlassDefaults.DISPERSION
                            lightAngle = NiPEKGlassDefaults.LIGHT_ANGLE
                            lightIntensity = NiPEKGlassDefaults.LIGHT_INTENSITY
                            sizeDp = 220f
                        },
                        height = 36.dp,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Reset Spec", fontSize = 12.sp, color = Color.White)
                    }
                }

                OpticalSlider("Flost (Frost)", frost, 0f..40f) { frost = it }
                OpticalSlider("Weight", weight, 0.4f..2.0f) { weight = it }
                OpticalSlider("Refraction", refraction, 0f..140f) { refraction = it }
                OpticalSlider("Depth", depth, 0f..60f) { depth = it }
                OpticalSlider("Dispersion", dispersion, 0f..120f) { dispersion = it }
                OpticalSlider("Light Angle", lightAngle, -180f..180f) { lightAngle = it }
                OpticalSlider("Light Intensity", lightIntensity, 0f..150f) { lightIntensity = it }
                OpticalSlider("Size (dp)", sizeDp, 120f..260f) { sizeDp = it }
            }
        }
    }
}

@Composable
private fun OpticalSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
            Text(
                text = String.format(Locale.getDefault(), "%.1f", value),
                color = Color.White,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White.copy(alpha = 0.85f),
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
            )
        )
    }
}

@Composable
private fun VersatileComponentsScreen() {
    var tapCount by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "Versatile NiPEK Glass Components",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        // 1. Optical glass display text
        CompositionLocalProvider(
            LocalNiPEKGlassSpec provides NiPEKGlassSpec.Default.copy(
                baseColor = NiPEKGlassBaseColor.Tinted(Color.White)
            )
        ) {
            NiPEKGlassText(
                text = "NiPEK GLASS",
                fontSize = 42.sp,
                fontWeight = FontWeight.Black,
                frost = 6f,
                weight = NiPEKGlassWeight.Heavy
            )
        }

        // 2. Concise DSL Modifier usage with height, weight, frost
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .nipekGlass {
                    height = 88.dp
                    weight = NiPEKGlassWeight.Regular
                    frost = 12f
                    shape = RoundedCornerShape(18.dp)
                    baseColor = NiPEKGlassBaseColor.System
                }
                .padding(16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Column {
                Text(
                    "Modifier.nipekGlass { height = 88.dp; weight = 1f; frost = 12f }",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Shape-agnostic card surface — foreground stays sharp.",
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.sp
                )
            }
        }

        // 3. Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NiPEKGlassButton(
                onClick = { tapCount++ },
                modifier = Modifier.weight(1f),
                height = 52.dp,
                weight = NiPEKGlassWeight.Medium,
                frost = 12f,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Tapped ($tapCount)", color = Color.White)
            }
            NiPEKGlassButton(
                text = "Reset",
                onClick = { tapCount = 0 },
                height = 52.dp,
                spec = NiPEKGlassSpec.Prominent.copy(frost = 24f),
                contentColor = Color.White
            )
        }
        NiPEKGlassGradientButton(
            text = "Apply ($tapCount)",
            onClick = { tapCount++ },
            modifier = Modifier.fillMaxWidth(),
            spec = NiPEKGlassSpec.Prominent.copy(
                baseColor = NiPEKGlassBaseColor.Tinted(Color(0xFF36266B))
            ),
            contentColor = Color.White,
            gradient = NiPEKGlassButtonGradient(
                startColor = Color(0xFF70A4FF),
                endColor = Color(0xFFB68AFF)
            )
        )

        // 4. Text badges across Flost hierarchy
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NiPEKGlassTextBadge(
                text = "Flost 4",
                frost = 4f,
                weight = NiPEKGlassWeight.Light,
                color = Color.White
            )
            NiPEKGlassTextBadge(
                text = "Flost 12 (Spec)",
                frost = 12f,
                weight = NiPEKGlassWeight.Regular,
                color = Color.White
            )
            NiPEKGlassTextBadge(
                text = "Flost 28",
                frost = 28f,
                weight = NiPEKGlassWeight.Heavy,
                color = Color.White
            )
        }
    }
}

@Composable
private fun AndroidViewInteropScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Android View / XML Support",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "NiPEKGlassLayout & NiPEKGlassButtonView run the exact same RenderNode + AGSL shader.",
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.85f)
        )

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp),
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    LayoutInflater.from(ctx).inflate(R.layout.glass_view_example, this, true)
                }
                val backdrop = container.findViewById<View>(R.id.glass_example_backdrop)
                backdrop.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf("#FF6B6B".toColorInt(), "#FFD93D".toColorInt(), "#4D96FF".toColorInt())
                ).apply { cornerRadius = 24f * ctx.resources.displayMetrics.density }
                container.findViewById<NiPEKGlassLayout>(R.id.glass_example_card).setBackdropView(backdrop)
                container.findViewById<NiPEKGlassButtonView>(R.id.glass_example_button).apply {
                    setBackdropView(backdrop)
                    setOnClickListener { Toast.makeText(ctx, R.string.view_button_example, Toast.LENGTH_SHORT).show() }
                }
                container
            }
        )
    }
}
