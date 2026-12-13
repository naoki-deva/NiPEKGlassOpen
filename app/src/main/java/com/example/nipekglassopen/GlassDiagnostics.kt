package com.example.nipekglassopen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import glass.nipek.open.NiPEKGlassBackdrop
import glass.nipek.open.NiPEKGlassButton
import glass.nipek.open.NiPEKGlassGradientButton
import glass.nipek.open.NiPEKGlassSpec
import glass.nipek.open.NiPEKGlassSurface

@Composable
internal fun GlassDiagnostics() {
    var count by rememberSaveable { mutableIntStateOf(5) }
    var inverted by rememberSaveable { mutableStateOf(false) }
    var loading by rememberSaveable { mutableStateOf(false) }
    var flost by rememberSaveable { mutableFloatStateOf(12f) }
    val dark = Color(0xFF171C35)
    val light = Color(0xFFF1F5FC)
    val colors = listOf(dark, light, dark, light).let { if (inverted) it.reversed() else it }
    val spec = NiPEKGlassSpec.Default.copy(frost = flost)

    NiPEKGlassBackdrop(
        modifier = Modifier.fillMaxSize(),
        background = { Box(Modifier.matchParentSize().background(Brush.verticalGradient(colors))) }
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp)) {
                Text(stringResource(R.string.diagnostics_frost, flost.toInt()), color = MaterialTheme.colorScheme.onSurface)
                Slider(value = flost, onValueChange = { flost = it }, valueRange = 0f..40f)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(1, 5, 20).forEach { surfaces ->
                    NiPEKGlassButton(surfaces.toString(), { count = surfaces }, spec = spec)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                NiPEKGlassButton(stringResource(R.string.diagnostics_swap), { inverted = !inverted }, spec = spec)
                NiPEKGlassGradientButton(
                    stringResource(R.string.diagnostics_loading), {}, enabled = false, loading = loading, spec = spec
                )
                NiPEKGlassButton(stringResource(R.string.diagnostics_toggle), { loading = !loading }, spec = spec)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val columns = if (count == 20) 4 else 1
                for (row in 0 until count / columns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(columns) { column ->
                            val number = row * columns + column + 1
                            NiPEKGlassSurface(
                                modifier = Modifier.weight(1f).height(if (columns == 4) 46.dp else 58.dp),
                                spec = spec,
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Text(if (columns == 4) number.toString() else stringResource(R.string.diagnostics_surface, number))
                            }
                        }
                    }
                }
            }
        }
    }
}
