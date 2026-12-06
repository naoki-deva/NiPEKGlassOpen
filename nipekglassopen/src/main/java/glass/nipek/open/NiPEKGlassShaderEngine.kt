package glass.nipek.open

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated optical rendering engine for NiPEK Glass built on Android AGSL [RuntimeShader]
 * and [RenderEffect].
 *
 * Combines:
 * 1. Background frost diffusion (`RenderEffect.createBlurEffect` driven by `frost`/`flost`)
 * 2. Shape-agnostic Rounded Box SDF geometry & surface normal estimation
 * 3. Convex + beveled edge refraction (`refraction`, `depth`, `splay`)
 * 4. Chromatic dispersion (`dispersion`) concentrated cleanly at refracting edges
 * 5. Directional specular rim lighting & subtle internal reflection (`lightAngle`, `lightIntensity`)
 * 6. Adaptive glass scattering veil & contrast preservation (`weight`, `tint`, `contrastMode`)
 */
internal object NiPEKGlassShaderEngine {

    private const val AGSL_SOURCE = """
        uniform shader background;
        uniform float2 uOrigin;
        uniform float2 uSize;
        uniform float2 uLayerSize;
        uniform float4 uCornerRadii; // (topRight, bottomRight, topLeft, bottomLeft)
        uniform float uDensity;
        uniform float2 uLightDir;    // Normalized direction toward the light source
        uniform float uLightIntensity;
        uniform float uRefraction;
        uniform float uDepth;
        uniform float uDispersion;
        uniform float uFrost;
        uniform float uSplay;
        uniform float uWeight;
        uniform float4 uTintColor;   // rgb + target veil alpha in .a
        uniform float uBorderWidthPx;

        float sdRoundedBox(float2 p, float2 b, float4 r) {
            r.xy = (p.x > 0.0) ? r.xy : r.zw;
            r.x  = (p.y > 0.0) ? r.x  : r.y;
            float2 q = abs(p) - b + r.x;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
        }

        float2 calcNormal(float2 p, float2 b, float4 r) {
            float eps = 0.75;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 1e-4 ? g / len : float2(0.0, 0.0);
        }

        float3 sampleSafe(float2 coord) {
            float2 clamped = clamp(coord, float2(0.5), uLayerSize - float2(0.5));
            half4 s = background.eval(clamped);
            float a = max(float(s.a), 1e-4);
            return float3(s.rgb) / a;
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = max(uSize * 0.5, float2(1.0));
            float2 center = uOrigin + halfSize;
            float2 p = fragCoord - center;

            float d = sdRoundedBox(p, halfSize, uCornerRadii);
            float aa = smoothstep(0.75, -0.75, d);
            if (aa <= 0.001) {
                return half4(0.0);
            }

            float minDim = min(uSize.x, uSize.y);
            float distFromEdge = max(0.0, -d);

            // Physical bezel thickness driven by Depth, Weight, and Splay.
            float splayExtra = max(0.0, uSplay) * 0.45 * uDensity;
            float rawBevel = max(4.0, uDepth * 1.15 * (0.65 + 0.35 * uWeight)) * uDensity + splayExtra;
            float bezelWidth = clamp(rawBevel, 3.0, minDim * 0.48);

            // Quarter-ellipse bezel curve: steep near perimeter, smoothly flat inward.
            float t = clamp(distFromEdge / bezelWidth, 0.0, 1.0);
            float oneMinusT = 1.0 - t;
            float heightFactor = sqrt(max(0.0, 1.0 - oneMinusT * oneMinusT));
            float bevelSlope = oneMinusT / max(0.22, heightFactor);
            float bevelFade = smoothstep(1.0, 0.0, t);

            float2 n2d = calcNormal(p, halfSize, uCornerRadii);

            // Optical refraction strength (Depth + Refraction).
            float depthScale = clamp(uDepth / 20.0, 0.0, 3.0);
            float refractNorm = max(0.0, uRefraction) / 100.0;
            float refractStrength = refractNorm * (0.45 + 0.55 * depthScale);

            // 1) Bevel rim refraction (pulls surrounding light inward around curved edges)
            float2 bevelOffset = -n2d * bevelSlope * bevelFade * (14.0 * refractStrength * uDensity);

            // 2) Subtle convex lens interior refraction (creates continuous glass volume)
            float2 normPos = p / max(halfSize, float2(1.0));
            float radial2 = clamp(dot(normPos, normPos), 0.0, 1.4);
            float2 domeOffset = -p * (0.042 * refractStrength * (1.0 - 0.35 * radial2));

            float2 baseOffset = bevelOffset + domeOffset;

            // Chromatic dispersion concentrated on curved refracting edges.
            float dispNorm = max(0.0, uDispersion) / 100.0;
            float dispAmount = dispNorm * (0.22 * bevelFade * bevelSlope + 0.025) * (0.7 + 0.3 * uWeight);

            float2 coordR = fragCoord + baseOffset * (1.0 + dispAmount);
            float2 coordG = fragCoord + baseOffset;
            float2 coordB = fragCoord + baseOffset * (1.0 - dispAmount);

            float rCh = sampleSafe(coordR).r;
            float gCh = sampleSafe(coordG).g;
            float bCh = sampleSafe(coordB).b;
            float3 refracted = float3(rCh, gCh, bCh);

            // Directional lighting along Light angle (-45 deg default -> top-left in Figma coords).
            float intensity = clamp(uLightIntensity / 100.0, 0.0, 2.0);
            float faceDot = dot(normPos, uLightDir);

            // Subtle directional ambient sheen across the glass surface.
            float3 glassBody = refracted + float3(0.045 * faceDot * intensity);

            // Adaptive translucent scattering veil (keeps background visible, prevents flat solid fill).
            float veilAlpha = clamp(uTintColor.a, 0.0, 0.65);
            glassBody = mix(glassBody, uTintColor.rgb, veilAlpha);

            // Directional Fresnel & specular rim highlights (front-facing + opposing internal reflection).
            float rimAlign = dot(n2d, uLightDir);
            float primaryLobe = pow(max(0.0, rimAlign), 2.0);
            float secondaryLobe = 0.58 * pow(max(0.0, -rimAlign), 2.6);
            float ambientRim = 0.14;
            float directionalRim = primaryLobe + secondaryLobe + ambientRim;

            float rimWidth = max(1.0, uBorderWidthPx);
            float crispRim = smoothstep(rimWidth * 1.45, 0.0, distFromEdge);
            float innerGlow = smoothstep(bezelWidth * 0.65, 0.0, distFromEdge) * 0.16;

            float specularStrength = (crispRim * 0.52 + innerGlow) * directionalRim * intensity * (0.7 + 0.3 * uWeight);

            // Subtle edge shadow opposite/perpendicular to light for physical depth without heavy drop shadows.
            float edgeDarken = smoothstep(rimWidth * 2.2, 0.0, distFromEdge) *
                (1.0 - max(primaryLobe, secondaryLobe)) * 0.06 * intensity * clamp(depthScale, 0.2, 1.5);

            float3 finalRgb = clamp(glassBody + float3(specularStrength) - float3(edgeDarken), 0.0, 1.0);
            return half4(half3(finalRgb) * aa, aa);
        }
    """

    fun createShader(): RuntimeShader = RuntimeShader(AGSL_SOURCE)

    /**
     * Computes the pixel margin around the glass element required so blur and refraction
     * always have valid surrounding backdrop pixels without clamp artifacts.
     */
    fun computePaddingPx(spec: NiPEKGlassSpec, density: Float): Int {
        val blurPx = frostToBlurRadiusPx(spec.frost, density)
        val refractPx = (spec.refraction.coerceAtLeast(0f) / 100f) *
            (0.45f + 0.55f * (spec.depth.coerceAtLeast(0f) / 20f).coerceAtMost(3f)) *
            18f * density
        val splayPx = spec.splay.coerceAtLeast(0f) * 0.5f * density
        return (blurPx * 1.5f + refractPx + splayPx + 12f * density).toInt().coerceIn(16, 220)
    }

    fun frostToBlurRadiusPx(frost: Float, density: Float): Float {
        // Maps Figma Frost=12 to ~10dp Gaussian blur radius, linearly scalable from 0 upwards.
        return (frost.coerceAtLeast(0f) * 0.85f * density).coerceIn(0f, 180f)
    }

    fun resolveTintAndAlpha(
        spec: NiPEKGlassSpec,
        isSystemDark: Boolean
    ): FloatArray {
        val hasCustomTint = spec.tint != androidx.compose.ui.graphics.Color.Unspecified
        val baseColor = when {
            hasCustomTint -> spec.tint
            spec.contrastMode == NiPEKGlassContrast.Dark -> androidx.compose.ui.graphics.Color(0xFF141821)
            spec.contrastMode == NiPEKGlassContrast.Light -> androidx.compose.ui.graphics.Color.White
            spec.contrastMode == NiPEKGlassContrast.Neutral -> androidx.compose.ui.graphics.Color.White
            isSystemDark -> androidx.compose.ui.graphics.Color(0xFFEAF0FA)
            else -> androidx.compose.ui.graphics.Color.White
        }

        val alpha = if (!spec.tintAlpha.isNaN()) {
            spec.tintAlpha.coerceIn(0f, 0.65f)
        } else {
            val baseVeil = when (spec.contrastMode) {
                NiPEKGlassContrast.Neutral -> 0.08f
                NiPEKGlassContrast.Dark -> 0.22f
                NiPEKGlassContrast.Light -> 0.22f
                NiPEKGlassContrast.Auto -> if (isSystemDark) 0.16f else 0.22f
            }
            val frostFactor = ((spec.frost.coerceAtLeast(0f) / 40f).coerceIn(0f, 1.2f)) * 0.08f
            val weightFactor = (spec.weight.coerceIn(0.2f, 2.5f) - 1.0f) * 0.06f
            (baseVeil + frostFactor + weightFactor).coerceIn(0.04f, 0.55f)
        }

        return floatArrayOf(baseColor.red, baseColor.green, baseColor.blue, alpha)
    }

    /**
     * Builds or updates the combined [RenderEffect] (`BlurEffect` -> AGSL `RuntimeShaderEffect`).
     */
    fun buildRenderEffect(
        shader: RuntimeShader,
        spec: NiPEKGlassSpec,
        originX: Float,
        originY: Float,
        widthPx: Float,
        heightPx: Float,
        layerWidthPx: Float,
        layerHeightPx: Float,
        cornerRadii: NiPEKCornerRadiiPx,
        density: Float,
        isSystemDark: Boolean
    ): RenderEffect {
        // Figma dial: 0° = top (0, -1), -45° = top-left (-0.707, -0.707).
        val rad = spec.lightAngle * (PI.toFloat() / 180f)
        val lightDirX = sin(rad)
        val lightDirY = -cos(rad)

        val tintRgba = resolveTintAndAlpha(spec, isSystemDark)
        val borderWidthPx = if (spec.specularBorderWidth != androidx.compose.ui.unit.Dp.Unspecified) {
            (spec.specularBorderWidth.value * density).coerceAtLeast(0.5f)
        } else {
            (1.1f * (0.65f + 0.35f * spec.weight) * (0.75f + 0.25f * (spec.depth / 20f).coerceIn(0.2f, 2.5f))) * density
        }

        shader.setFloatUniform("uOrigin", originX, originY)
        shader.setFloatUniform("uSize", widthPx, heightPx)
        shader.setFloatUniform("uLayerSize", layerWidthPx, layerHeightPx)
        shader.setFloatUniform(
            "uCornerRadii",
            cornerRadii.topRight,
            cornerRadii.bottomRight,
            cornerRadii.topLeft,
            cornerRadii.bottomLeft
        )
        shader.setFloatUniform("uDensity", density)
        shader.setFloatUniform("uLightDir", lightDirX, lightDirY)
        shader.setFloatUniform("uLightIntensity", spec.lightIntensity)
        shader.setFloatUniform("uRefraction", spec.refraction)
        shader.setFloatUniform("uDepth", spec.depth)
        shader.setFloatUniform("uDispersion", spec.dispersion)
        shader.setFloatUniform("uFrost", spec.frost)
        shader.setFloatUniform("uSplay", spec.splay)
        shader.setFloatUniform("uWeight", spec.weight)
        shader.setFloatUniform("uTintColor", tintRgba[0], tintRgba[1], tintRgba[2], tintRgba[3])
        shader.setFloatUniform("uBorderWidthPx", borderWidthPx)

        val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "background")
        val blurRadiusPx = frostToBlurRadiusPx(spec.frost, density)

        return if (blurRadiusPx >= 0.5f) {
            val blurEffect = RenderEffect.createBlurEffect(
                blurRadiusPx,
                blurRadiusPx,
                Shader.TileMode.CLAMP
            )
            RenderEffect.createChainEffect(shaderEffect, blurEffect)
        } else {
            shaderEffect
        }
    }
}
