# Changelog

## 1.1.0 — development

- Adaptive glass protects the contrast of built-in foregrounds on changing light and dark backgrounds.
  Explicit colors, fixed tints and legacy material settings retain their optical behavior.
- Compose surfaces and optical text sample the background using both source and consumer transforms.
  View layouts draw a simplified glass surface on software canvases. Glass Text uses regular text
  while its source is unavailable.
- View buttons expand to about 1.2 times their original scale and ease back on release. Use
  `pressedScale = 0.965f` or `app:nipekPressedScale="0.965"` for the previous scale. Set
  `reduceMotion` or `app:nipekReduceMotion="true"` for static press feedback.
- `nipekGlassFromProvider` inherits the current provider's full spec. Glass Text and Text Badge
  have overloads that accept `NiPEKGlassSpec`.
- Existing `tint`, `tintAlpha`, `contrastMode` and `nipekTintColor` calls remain supported.
  For new code, use `NiPEKGlassBaseColor.System` or `Tinted(color)` and set the foreground through
  the component's color options. The alpha of `Tinted(color)` scales the material's tint strength.
- Added the Diagnostics sample, instrumentation coverage, published AAR compatibility checks,
  and an optional Macrobenchmark module.

## 1.0.0

Initial Maven Central release for Android 14 and later, with Jetpack Compose and Android View/XML
integrations.
