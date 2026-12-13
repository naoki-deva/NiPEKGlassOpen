package glass.nipek.open

import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.colorspace.ColorModel
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toAndroidColorSpace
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
        uniform float4 uCornerRadiiY;
        uniform int uPathOutline;
        uniform float2 uLightDir;    // Normalized direction toward the light source
        uniform float4 uOpticsA;     // x=bezelWidth, y=refractScale, z=dispScale, w=intensity
        uniform float4 uOpticsB;     // x=rimWidth, y=weightScale, z=edgeDarkenScale, w=domeScale
        layout(color) uniform half4 uTintColor; // rgb + target veil alpha in .a
        uniform float4 uLumaProbe;  // x/y of the upper-left probe, x/y of the lower-right probe
        uniform int uAdaptiveBase;
        // Negative disables correction. Values above one describe a dark foreground.
        uniform float uContrastLimit;

        half4 sampleSafe(float2 coord) {
            float2 clamped = clamp(coord, float2(0.5), uLayerSize - float2(0.5));
            half4 s = background.eval(clamped);
            half a = max(s.a, half(1e-4));
            return half4(s.rgb / a, s.a);
        }

        half3 resolveBaseColor(float2 center) {
            if (uAdaptiveBase == 0) {
                return uTintColor.rgb;
            }
            // Five fixed probes over the face, before refraction. All fragments share the same
            // coordinates, so these reads are coherent and reuse the existing filtered input.
            half4 samples = background.eval(center) +
                background.eval(uLumaProbe.xy) + background.eval(uLumaProbe.zy) +
                background.eval(uLumaProbe.xw) + background.eval(uLumaProbe.zw);
            if (samples.a <= half(0.001)) {
                return uTintColor.rgb;
            }
            // The backdrop is premultiplied. Normalize by coverage so transparent padding
            // or content does not appear as black when estimating the brightness.
            half luma = dot(samples.rgb, half3(0.2126, 0.7152, 0.0722)) / samples.a;
            return half3(smoothstep(half(0.40), half(0.60), luma));
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = max(uSize * 0.5, float2(0.5));
            float2 center = uOrigin + halfSize;
            float2 p = fragCoord - center;

            // Analytic Rounded Box SDF + exact unit normal in a single pass.
            float2 s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
            float2 radiusX = (p.x > 0.0) ? uCornerRadii.xy : uCornerRadii.zw;
            float2 radiusY = (p.x > 0.0) ? uCornerRadiiY.xy : uCornerRadiiY.zw;
            float2 radius = p.y < 0.0 ? float2(radiusX.x, radiusY.x) : float2(radiusX.y, radiusY.y);
            float2 q = abs(p) - halfSize + radius;
            float2 outside = abs(p) - halfSize;

            float d;
            float2 n2d;
            if (uPathOutline != 0) {
                // The host clips to the actual path and draws the highlight on its outline.
                d = -max(uSize.x, uSize.y);
                n2d = float2(0.0, 0.0);
            } else if (q.x > 0.0 && q.y > 0.0 && radius.x > 0.0 && radius.y > 0.0) {
                if (radius.x == radius.y) {
                    float l = length(q);
                    d = l - radius.x;
                    n2d = s * (q / max(l, 1e-4));
                } else {
                    float2 unit = q / radius;
                    float2 gradient = unit / radius;
                    float lengthUnit = length(unit);
                    float lengthGradient = max(length(gradient), 1e-4);
                    d = lengthUnit * (lengthUnit - 1.0) / lengthGradient;
                    n2d = s * gradient / lengthGradient;
                }
            } else if (outside.x > 0.0 && outside.y > 0.0) {
                d = length(outside);
                n2d = s * outside / max(d, 1e-4);
            } else if (outside.x > outside.y) {
                d = outside.x;
                n2d = float2(s.x, 0.0);
            } else {
                d = outside.y;
                n2d = float2(0.0, s.y);
            }

            half aa = half(1.0 - smoothstep(-0.75, 0.75, d));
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
                float bevelFade = 1.0 - smoothstep(0.0, 1.0, t);

                baseOffset -= n2d * (bevelSlope * bevelFade * uOpticsA.y);
                dispAmount += uOpticsA.z * (0.22 * bevelFade * bevelSlope);

                half rimAlign = half(dot(n2d, uLightDir));
                half posDot = max(half(0.0), rimAlign);
                half negDot = max(half(0.0), -rimAlign);
                half primaryLobe = posDot * posDot;
                half secondaryLobe = half(0.58) * pow(negDot, half(2.6));
                half directionalRim = primaryLobe + secondaryLobe + half(0.14);

                half crispRim = half(1.0 - smoothstep(0.0, uOpticsB.x, distFromEdge));
                half innerGlow = half(1.0 - smoothstep(0.0, bezelWidth * 0.65, distFromEdge)) * half(0.16);

                specularStrength = (crispRim * half(0.52) + innerGlow) *
                    directionalRim * half(uOpticsA.w) * half(uOpticsB.y);

                edgeDarken = half(1.0 - smoothstep(0.0, uOpticsB.x * 1.5, distFromEdge)) *
                    (half(1.0) - max(primaryLobe, secondaryLobe)) * half(uOpticsB.z);
            }

            // Skip 3-tap RGB dispersion fetches when wavelength offset is sub-pixel (< 0.25 px).
            half4 centralSample = sampleSafe(fragCoord + baseOffset);
            half3 refracted = centralSample.rgb;
            float offsetMag2 = dot(baseOffset, baseOffset);
            if (dispAmount > 0.002 && (dispAmount * dispAmount * offsetMag2) > 0.0625) {
                half rCh = sampleSafe(fragCoord + baseOffset * (1.0 + dispAmount)).r;
                half bCh = sampleSafe(fragCoord + baseOffset * (1.0 - dispAmount)).b;
                refracted = half3(rCh, centralSample.g, bCh);
            }

            half faceDot = half(dot(normPos, uLightDir));
            half tintAlpha = half(uTintColor.a);
            half backdropAlpha = centralSample.a * (half(1.0) - tintAlpha);
            half alpha = backdropAlpha + tintAlpha;
            half3 glassBody = refracted * backdropAlpha + resolveBaseColor(center) * tintAlpha;
            glassBody += half3(half(0.045) * faceDot * half(uOpticsA.w) * backdropAlpha);

            half3 finalRgb = clamp(
                glassBody + half3((specularStrength - edgeDarken) * alpha),
                half(0.0),
                alpha
            );
            if (uContrastLimit >= 0.0) {
                // RenderEffect produces premultiplied pixels. If the backdrop is incomplete,
                // only an opaque result can guarantee contrast against the host window.
                half3 linear = toLinearSrgb(finalRgb / max(alpha, half(0.0001)));
                float luma = dot(float3(linear), float3(0.2126, 0.7152, 0.0722));
                bool brighten = uContrastLimit >= 1.0;
                float limit = brighten ? uContrastLimit - 1.0 : uContrastLimit;
                bool adjust = brighten ? luma < limit : luma > limit;
                if (adjust || alpha < half(1.0)) {
                    if (brighten && adjust) {
                        linear = mix(linear, half3(1.0), half((limit - luma) / max(1.0 - luma, 0.0001)));
                    } else if (adjust) {
                        linear *= half(limit / max(luma, 0.0001));
                    }
                    finalRgb = clamp(fromLinearSrgb(linear), half(0.0), half(1.0));
                    alpha = half(1.0);
                }
            }
            return half4(finalRgb * aa, alpha * aa);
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
        val refractPx = (spec.refraction.coerceIn(0f, 400f) / 100f) *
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

    @Suppress("DEPRECATION")
    fun resolveTintAlpha(spec: NiPEKGlassSpec, isSystemDark: Boolean): Float {
        val baseColor = spec.baseColor
        if (baseColor == null && !spec.tintAlpha.isNaN()) {
            return spec.tintAlpha.coerceIn(0f, 0.65f)
        }
        val baseVeil = when {
            baseColor != null -> 0.22f
            spec.contrastMode == NiPEKGlassContrast.Neutral -> 0.08f
            spec.contrastMode == NiPEKGlassContrast.Auto && spec.tint != Color.Unspecified && isSystemDark -> 0.16f
            else -> 0.22f
        }
        val frostFactor = ((spec.frost.coerceAtLeast(0f) / 40f).coerceIn(0f, 1.2f)) * 0.08f
        val weightFactor = (spec.weight.coerceIn(0.2f, 2.5f) - 1.0f) * 0.06f
        val materialAlpha = (baseVeil + frostFactor + weightFactor).coerceIn(0.04f, 0.55f)
        return materialAlpha * ((baseColor as? NiPEKGlassBaseColor.Tinted)?.color?.alpha ?: 1f)
    }

    @Suppress("DEPRECATION")
    fun usesAdaptiveBase(spec: NiPEKGlassSpec): Boolean = when (spec.baseColor) {
        NiPEKGlassBaseColor.System -> true
        is NiPEKGlassBaseColor.Tinted -> false
        null -> spec.tint == Color.Unspecified && spec.contrastMode == NiPEKGlassContrast.Auto
    }

    @Suppress("DEPRECATION")
    fun resolveBaseTintColor(spec: NiPEKGlassSpec, isSystemDark: Boolean): Color = when (val baseColor = spec.baseColor) {
        is NiPEKGlassBaseColor.Tinted -> baseColor.color
        NiPEKGlassBaseColor.System -> if (isSystemDark) Color.Black else Color.White
        null -> if (spec.tint != Color.Unspecified) spec.tint else when (spec.contrastMode) {
            NiPEKGlassContrast.Dark -> Color(0xFF141821)
            NiPEKGlassContrast.Light, NiPEKGlassContrast.Neutral -> Color.White
            NiPEKGlassContrast.Auto -> if (isSystemDark) Color.Black else Color.White
        }
    }

    /** Allow custom tint and legacy material choices to retain their original optical behavior. */
    @Suppress("DEPRECATION")
    fun allowsAutomaticContrast(spec: NiPEKGlassSpec): Boolean =
        spec.baseColor == NiPEKGlassBaseColor.System ||
            (spec.baseColor == null && spec.tint == Color.Unspecified &&
                spec.tintAlpha.isNaN() && spec.contrastMode == NiPEKGlassContrast.Auto)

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
        cachedBlurEffect: RenderEffect? = null,
        automaticForeground: Color = Color.Unspecified
    ): RenderEffect {
        val rad = (spec.lightAngle % 360f) * (PI.toFloat() / 180f)
        val lightDirX = sin(rad)
        val lightDirY = -cos(rad)

        val minDim = minOf(widthPx, heightPx).coerceAtLeast(1f)
        val splayExtra = spec.splay.coerceAtLeast(0f) * 0.45f * density
        val rawBevel = maxOf(4f, spec.depth * 1.15f * (0.65f + 0.35f * spec.weight.coerceIn(0f, 8f))) * density + splayExtra
        val maxBezelWidth = minDim * 0.48f
        val bezelWidth = rawBevel.coerceIn(minOf(3f, maxBezelWidth), maxBezelWidth)

        val depthScale = (spec.depth / 20f).coerceIn(0f, 3f)
        val refractNorm = spec.refraction.coerceIn(0f, 400f) / 100f
        val refractStrength = refractNorm * (0.45f + 0.55f * depthScale)
        val refractScale = 14f * refractStrength * density
        val domeScale = 0.042f * refractStrength

        val weightScale = 0.7f + 0.3f * spec.weight.coerceIn(0f, 8f)
        val dispScale = (spec.dispersion.coerceIn(0f, 400f) / 100f) * weightScale
        val intensity = (spec.lightIntensity / 100f).coerceIn(0f, 2f)

        val borderWidthPx = if (spec.specularBorderWidth != Dp.Unspecified) {
            (spec.specularBorderWidth.value * density).coerceIn(0.5f, maxOf(widthPx, heightPx))
        } else {
            (1.1f * (0.65f + 0.35f * spec.weight.coerceIn(0f, 8f)) * (0.75f + 0.25f * depthScale.coerceIn(0.2f, 2.5f))) * density
        }
        val rimWidth = maxOf(1f, borderWidthPx) * 1.45f
        val edgeDarkenScale = 0.06f * intensity * depthScale.coerceIn(0.2f, 1.5f)

        val baseTint = resolveBaseTintColor(spec, isSystemDark)
        val tintColor = if (baseTint.colorSpace.model == ColorModel.Rgb) {
            baseTint
        } else {
            baseTint.convert(ColorSpaces.ExtendedSrgb)
        }
        val tintAlpha = resolveTintAlpha(spec, isSystemDark)
        val adaptBase = tintAlpha > 0f && usesAdaptiveBase(spec)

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
        shader.setFloatUniform(
            "uCornerRadiiY",
            cornerRadii.topRightY,
            cornerRadii.bottomRightY,
            cornerRadii.topLeftY,
            cornerRadii.bottomLeftY
        )
        shader.setIntUniform("uPathOutline", if (cornerRadii.usesPath) 1 else 0)
        shader.setFloatUniform("uLightDir", lightDirX, lightDirY)
        shader.setFloatUniform("uOpticsA", bezelWidth, refractScale, dispScale, intensity)
        shader.setFloatUniform("uOpticsB", rimWidth, weightScale, edgeDarkenScale, domeScale)
        shader.setColorUniform(
            "uTintColor",
            AndroidColor.valueOf(
                tintColor.red, tintColor.green, tintColor.blue, tintAlpha,
                tintColor.colorSpace.toAndroidColorSpace()
            )
        )
        shader.setIntUniform("uAdaptiveBase", if (adaptBase) 1 else 0)
        shader.setFloatUniform("uContrastLimit", contrastLuminanceLimit(automaticForeground))
        if (adaptBase) {
            shader.setFloatUniform(
                "uLumaProbe",
                originX + widthPx * 0.25f, originY + heightPx * 0.25f,
                originX + widthPx * 0.75f, originY + heightPx * 0.75f
            )
        }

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
    private val shader: RuntimeShader by lazy(LazyThreadSafetyMode.NONE) {
        NiPEKGlassShaderEngine.createShader()
    }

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
    private var lastForeground = Color.Unspecified
    private var hasResult = false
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
        isSystemDark: Boolean,
        automaticForeground: Color = Color.Unspecified
    ): RenderEffect? {
        if (hasResult &&
            lastSpec == spec &&
            lastOriginX == originX &&
            lastOriginY == originY &&
            lastWidthPx == widthPx &&
            lastHeightPx == heightPx &&
            lastLayerW == layerWidthPx &&
            lastLayerH == layerHeightPx &&
            lastRadii == cornerRadii &&
            lastDensity == density &&
            lastIsDark == isSystemDark && lastForeground == automaticForeground
        ) {
            return cachedEffect
        }

        val built = try {
            traceGlass("NiPEKGlass.buildEffect") {
                buildEffect(
                    spec, originX, originY, widthPx, heightPx, layerWidthPx, layerHeightPx,
                    cornerRadii, density, isSystemDark, automaticForeground
                )
            }
        } catch (_: RuntimeException) {
            // Cache failure for this configuration. Geometry or optical changes permit recovery.
            null
        }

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
        lastForeground = automaticForeground
        hasResult = true
        cachedEffect = built
        cachedComposeEffect = null
        return built
    }

    private fun buildEffect(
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
        automaticForeground: Color
    ): RenderEffect {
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

        return NiPEKGlassShaderEngine.buildRenderEffect(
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
            cachedBlurEffect = blur,
            automaticForeground = automaticForeground
        )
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
        automaticForeground: Color = Color.Unspecified
    ): androidx.compose.ui.graphics.RenderEffect? {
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
            isSystemDark = isSystemDark,
            automaticForeground = automaticForeground
        ) ?: return null
        return cachedComposeEffect ?: nextPlatform.asComposeRenderEffect().also {
            cachedComposeEffect = it
        }
    }
}
