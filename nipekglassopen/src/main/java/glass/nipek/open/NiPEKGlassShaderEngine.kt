package glass.nipek.open

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated optical rendering engine for NiPEK Glass built on Android AGSL [RuntimeShader]
 * and [RenderEffect].
 *
 * Engineered for mobile GPU power efficiency:
 * - Single-pass analytic Rounded Box SDF + exact normal gradient (no 5-tap finite differences)
 * - CPU pre-packed optical uniforms (`uOpticsA`, `uOpticsB`) eliminating per-fragment scalar math
 * - Interior fast-path bypassing bevel, Fresnel, and 3-tap dispersion when away from curved edges
 * - FP16 (`half`) color blending & lighting with FP32 (`float`) geometry coordinates
 * - Stateful [NiPEKGlassRenderCache] reusing compiled `BlurEffect` and `RenderEffect` instances
 */
internal object NiPEKGlassShaderEngine {

    private const val AGSL_SOURCE = """
        uniform shader background;
        uniform float2 uOrigin;
        uniform float2 uSize;
        uniform float2 uLayerSize;
        uniform float4 uCornerRadii; // (topRight, bottomRight, topLeft, bottomLeft)
        uniform float2 uLightDir;    // Normalized direction toward the light source
        uniform float4 uOpticsA;     // x=bezelWidth, y=refractScale, z=dispScale, w=intensity
        uniform float4 uOpticsB;     // x=rimWidth, y=weightScale, z=edgeDarkenScale, w=domeScale
        uniform float4 uTintColor;   // rgb + target veil alpha in .a

        half3 sampleSafe(float2 coord) {
            float2 clamped = clamp(coord, float2(0.5), uLayerSize - float2(0.5));
            half4 s = background.eval(clamped);
            half a = max(s.a, half(1e-4));
            return s.rgb / a;
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = max(uSize * 0.5, float2(1.0));
            float2 center = uOrigin + halfSize;
            float2 p = fragCoord - center;

            // Analytic Rounded Box SDF + exact unit normal in a single pass.
            float2 s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
            float2 r2 = (p.x > 0.0) ? uCornerRadii.xy : uCornerRadii.zw;
            float rx = (p.y > 0.0) ? r2.x : r2.y;
            float2 q = abs(p) - halfSize + rx;

            float d;
            float2 n2d;
            if (q.x > 0.0 && q.y > 0.0) {
                float l = length(q);
                d = l - rx;
                n2d = s * (q / max(l, 1e-4));
            } else if (q.x > q.y) {
                d = q.x - rx;
                n2d = float2(s.x, 0.0);
            } else {
                d = q.y - rx;
                n2d = float2(0.0, s.y);
            }

            half aa = half(smoothstep(0.75, -0.75, d));
            if (aa <= half(0.001)) {
                return half4(0.0);
            }

            float distFromEdge = max(0.0, -d);
            float bezelWidth = uOpticsA.x;
            float2 normPos = p / halfSize;
            float radial2 = min(dot(normPos, normPos), 1.4);

            // Subtle convex lens interior refraction (always continuous across the surface).
            float2 baseOffset = -p * (uOpticsB.w * (1.0 - 0.35 * radial2));
            half specularStrength = half(0.0);
            half edgeDarken = half(0.0);
            float dispAmount = uOpticsA.z * 0.025;

            // Bevel, edge refraction, Fresnel rim, and strong dispersion only run within the bevel band.
            if (distFromEdge < bezelWidth) {
                float t = distFromEdge / bezelWidth;
                float oneMinusT = 1.0 - t;
                float heightFactor = sqrt(max(0.0, 1.0 - oneMinusT * oneMinusT));
                float bevelSlope = oneMinusT / max(0.22, heightFactor);
                float bevelFade = smoothstep(1.0, 0.0, t);

                baseOffset -= n2d * (bevelSlope * bevelFade * uOpticsA.y);
                dispAmount += uOpticsA.z * (0.22 * bevelFade * bevelSlope);

                half rimAlign = half(dot(n2d, uLightDir));
                half posDot = max(half(0.0), rimAlign);
                half negDot = max(half(0.0), -rimAlign);
                half primaryLobe = posDot * posDot;
                half secondaryLobe = half(0.58) * pow(negDot, half(2.6));
                half directionalRim = primaryLobe + secondaryLobe + half(0.14);

                half crispRim = half(smoothstep(uOpticsB.x, 0.0, distFromEdge));
                half innerGlow = half(smoothstep(bezelWidth * 0.65, 0.0, distFromEdge)) * half(0.16);

                specularStrength = (crispRim * half(0.52) + innerGlow) *
                    directionalRim * half(uOpticsA.w) * half(uOpticsB.y);

                edgeDarken = half(smoothstep(uOpticsB.x * 1.5, 0.0, distFromEdge)) *
                    (half(1.0) - max(primaryLobe, secondaryLobe)) * half(uOpticsB.z);
            }

            // Skip 3-tap RGB dispersion fetches when wavelength offset is sub-pixel (< 0.25 px).
            half3 refracted;
            float offsetMag2 = dot(baseOffset, baseOffset);
            if (dispAmount > 0.002 && (dispAmount * dispAmount * offsetMag2) > 0.0625) {
                half rCh = sampleSafe(fragCoord + baseOffset * (1.0 + dispAmount)).r;
                half gCh = sampleSafe(fragCoord + baseOffset).g;
                half bCh = sampleSafe(fragCoord + baseOffset * (1.0 - dispAmount)).b;
                refracted = half3(rCh, gCh, bCh);
            } else {
                refracted = sampleSafe(fragCoord + baseOffset);
            }

            half faceDot = half(dot(normPos, uLightDir));
            half3 glassBody = refracted + half3(half(0.045) * faceDot * half(uOpticsA.w));
            glassBody = mix(glassBody, half3(uTintColor.rgb), half(uTintColor.a));

            half3 finalRgb = clamp(
                glassBody + half3(specularStrength) - half3(edgeDarken),
                half(0.0),
                half(1.0)
            );
            return half4(finalRgb * aa, aa);
        }
    """

    fun createShader(): RuntimeShader = RuntimeShader(AGSL_SOURCE)

    /**
     * Computes the pixel margin around the glass element required so blur and refraction
     * always have valid surrounding backdrop pixels without clamp artifacts.
     */
    fun computePaddingPx(spec: NiPEKGlassSpec, density: Float): Int {
        val blurPx = frostToBlurRadiusPx(spec.frost, density)
        val depthScale = (spec.depth.coerceAtLeast(0f) / 20f).coerceAtMost(3f)
        val refractPx = (spec.refraction.coerceAtLeast(0f) / 100f) *
            (0.45f + 0.55f * depthScale) * 18f * density
        val splayPx = spec.splay.coerceAtLeast(0f) * 0.5f * density
        val effectiveBlurMargin = blurPx.coerceAtMost(64f * density)
        return (effectiveBlurMargin + refractPx + splayPx + 8f * density)
            .toInt()
            .coerceIn(16, 160)
    }

    fun frostToBlurRadiusPx(frost: Float, density: Float): Float {
        // Maps Figma Frost=12 to ~10dp Gaussian blur radius, linearly scalable from 0 upwards.
        return (frost.coerceAtLeast(0f) * 0.85f * density).coerceIn(0f, 180f)
    }

    fun resolveTintRed(spec: NiPEKGlassSpec, isSystemDark: Boolean): Float =
        resolveBaseTintColor(spec, isSystemDark).red

    fun resolveTintGreen(spec: NiPEKGlassSpec, isSystemDark: Boolean): Float =
        resolveBaseTintColor(spec, isSystemDark).green

    fun resolveTintBlue(spec: NiPEKGlassSpec, isSystemDark: Boolean): Float =
        resolveBaseTintColor(spec, isSystemDark).blue

    fun resolveTintAlpha(spec: NiPEKGlassSpec, isSystemDark: Boolean): Float {
        if (!spec.tintAlpha.isNaN()) {
            return spec.tintAlpha.coerceIn(0f, 0.65f)
        }
        val baseVeil = when (spec.contrastMode) {
            NiPEKGlassContrast.Neutral -> 0.08f
            NiPEKGlassContrast.Dark -> 0.22f
            NiPEKGlassContrast.Light -> 0.22f
            NiPEKGlassContrast.Auto -> if (isSystemDark) 0.16f else 0.22f
        }
        val frostFactor = ((spec.frost.coerceAtLeast(0f) / 40f).coerceIn(0f, 1.2f)) * 0.08f
        val weightFactor = (spec.weight.coerceIn(0.2f, 2.5f) - 1.0f) * 0.06f
        return (baseVeil + frostFactor + weightFactor).coerceIn(0.04f, 0.55f)
    }

    private fun resolveBaseTintColor(spec: NiPEKGlassSpec, isSystemDark: Boolean): Color {
        if (spec.tint != Color.Unspecified) return spec.tint
        return when (spec.contrastMode) {
            NiPEKGlassContrast.Dark -> Color(0xFF141821)
            NiPEKGlassContrast.Light, NiPEKGlassContrast.Neutral -> Color.White
            NiPEKGlassContrast.Auto -> if (isSystemDark) Color(0xFFEAF0FA) else Color.White
        }
    }

    fun resolveTintAndAlpha(spec: NiPEKGlassSpec, isSystemDark: Boolean): FloatArray {
        val c = resolveBaseTintColor(spec, isSystemDark)
        return floatArrayOf(c.red, c.green, c.blue, resolveTintAlpha(spec, isSystemDark))
    }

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
        isSystemDark: Boolean,
        cachedBlurEffect: RenderEffect? = null
    ): RenderEffect {
        val rad = spec.lightAngle * (PI.toFloat() / 180f)
        val lightDirX = sin(rad)
        val lightDirY = -cos(rad)

        val minDim = minOf(widthPx, heightPx).coerceAtLeast(2f)
        val splayExtra = spec.splay.coerceAtLeast(0f) * 0.45f * density
        val rawBevel = maxOf(4f, spec.depth * 1.15f * (0.65f + 0.35f * spec.weight)) * density + splayExtra
        val bezelWidth = rawBevel.coerceIn(3f, minDim * 0.48f)

        val depthScale = (spec.depth / 20f).coerceIn(0f, 3f)
        val refractNorm = spec.refraction.coerceAtLeast(0f) / 100f
        val refractStrength = refractNorm * (0.45f + 0.55f * depthScale)
        val refractScale = 14f * refractStrength * density
        val domeScale = 0.042f * refractStrength

        val weightScale = 0.7f + 0.3f * spec.weight
        val dispScale = (spec.dispersion.coerceAtLeast(0f) / 100f) * weightScale
        val intensity = (spec.lightIntensity / 100f).coerceIn(0f, 2f)

        val borderWidthPx = if (spec.specularBorderWidth != Dp.Unspecified) {
            (spec.specularBorderWidth.value * density).coerceAtLeast(0.5f)
        } else {
            (1.1f * (0.65f + 0.35f * spec.weight) * (0.75f + 0.25f * depthScale.coerceIn(0.2f, 2.5f))) * density
        }
        val rimWidth = maxOf(1f, borderWidthPx) * 1.45f
        val edgeDarkenScale = 0.06f * intensity * depthScale.coerceIn(0.2f, 1.5f)

        val tintColor = resolveBaseTintColor(spec, isSystemDark)
        val tintAlpha = resolveTintAlpha(spec, isSystemDark).coerceIn(0f, 0.65f)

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
        shader.setFloatUniform("uLightDir", lightDirX, lightDirY)
        shader.setFloatUniform("uOpticsA", bezelWidth, refractScale, dispScale, intensity)
        shader.setFloatUniform("uOpticsB", rimWidth, weightScale, edgeDarkenScale, domeScale)
        shader.setFloatUniform("uTintColor", tintColor.red, tintColor.green, tintColor.blue, tintAlpha)

        val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "background")
        val blurRadiusPx = frostToBlurRadiusPx(spec.frost, density)

        return if (blurRadiusPx >= 0.5f) {
            val blurEffect = cachedBlurEffect ?: RenderEffect.createBlurEffect(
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

/**
 * Per-element render cache avoiding redundant `BlurEffect` and `RenderEffect` allocations
 * across unchanged frames, scroll movements, and optical animations.
 */
internal class NiPEKGlassRenderCache {
    val shader: RuntimeShader = NiPEKGlassShaderEngine.createShader()

    private var cachedBlurRadiusPx: Float = -1f
    private var cachedBlurEffect: RenderEffect? = null

    private var lastSpec: NiPEKGlassSpec? = null
    private var lastOriginX: Float = Float.NaN
    private var lastOriginY: Float = Float.NaN
    private var lastWidthPx: Float = Float.NaN
    private var lastHeightPx: Float = Float.NaN
    private var lastLayerW: Float = Float.NaN
    private var lastLayerH: Float = Float.NaN
    private var lastRadii: NiPEKCornerRadiiPx? = null
    private var lastDensity: Float = Float.NaN
    private var lastIsDark: Boolean = false
    private var cachedEffect: RenderEffect? = null
    private var cachedComposeEffect: androidx.compose.ui.graphics.RenderEffect? = null

    fun getOrBuildPlatformEffect(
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
        val current = cachedEffect
        if (current != null &&
            lastSpec == spec &&
            lastOriginX == originX &&
            lastOriginY == originY &&
            lastWidthPx == widthPx &&
            lastHeightPx == heightPx &&
            lastLayerW == layerWidthPx &&
            lastLayerH == layerHeightPx &&
            lastRadii == cornerRadii &&
            lastDensity == density &&
            lastIsDark == isSystemDark
        ) {
            return current
        }

        val blurRadiusPx = NiPEKGlassShaderEngine.frostToBlurRadiusPx(spec.frost, density)
        val blur = if (blurRadiusPx >= 0.5f) {
            if (cachedBlurEffect != null && kotlin.math.abs(cachedBlurRadiusPx - blurRadiusPx) < 0.05f) {
                cachedBlurEffect
            } else {
                RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP).also {
                    cachedBlurRadiusPx = blurRadiusPx
                    cachedBlurEffect = it
                }
            }
        } else {
            null
        }

        val built = NiPEKGlassShaderEngine.buildRenderEffect(
            shader = shader,
            spec = spec,
            originX = originX,
            originY = originY,
            widthPx = widthPx,
            heightPx = heightPx,
            layerWidthPx = layerWidthPx,
            layerHeightPx = layerHeightPx,
            cornerRadii = cornerRadii,
            density = density,
            isSystemDark = isSystemDark,
            cachedBlurEffect = blur
        )

        lastSpec = spec
        lastOriginX = originX
        lastOriginY = originY
        lastWidthPx = widthPx
        lastHeightPx = heightPx
        lastLayerW = layerWidthPx
        lastLayerH = layerHeightPx
        lastRadii = cornerRadii
        lastDensity = density
        lastIsDark = isSystemDark
        cachedEffect = built
        cachedComposeEffect = null
        return built
    }

    fun getOrBuildComposeEffect(
        spec: NiPEKGlassSpec,
        originX: Float,
        originY: Float,
        widthPx: Float,
        heightPx: Float,
        layerWidthPx: Float,
        layerHeightPx: Float,
        cornerRadii: NiPEKCornerRadiiPx,
        density: Float,
        isSystemDark: Boolean,
        asCompose: (RenderEffect) -> androidx.compose.ui.graphics.RenderEffect
    ): androidx.compose.ui.graphics.RenderEffect {
        val prevPlatform = cachedEffect
        val nextPlatform = getOrBuildPlatformEffect(
            spec = spec,
            originX = originX,
            originY = originY,
            widthPx = widthPx,
            heightPx = heightPx,
            layerWidthPx = layerWidthPx,
            layerHeightPx = layerHeightPx,
            cornerRadii = cornerRadii,
            density = density,
            isSystemDark = isSystemDark
        )
        val existingCompose = cachedComposeEffect
        if (existingCompose != null && prevPlatform === nextPlatform) {
            return existingCompose
        }
        return asCompose(nextPlatform).also { cachedComposeEffect = it }
    }
}
