# NiPEK Glass 1.1.0 verification

The comparison baseline is the library at `c0caa17`. Public ABI compatibility uses the
1.0.0 AAR from Maven Central. The performance comparison uses the same Diagnostics sample
and gesture driver on both library revisions.

| Check | Result |
| --- | --- |
| JVM unit tests | 8 passed |
| Android 14 emulator | 25 final library tests passed, 1 platform-specific test skipped |
| Android 15 emulator | 25 final library tests passed, 1 platform-specific test skipped |
| Android 16 emulator (API 36.1) | 25 tests in the initial matrix. The final dark-theme run passed 26 tests, including keyboard input with 200% text, transformed sources and the system text-outline toggle |
| Release APK | All four sample pages opened with R8 and resource shrinking enabled |
| Public 1.0.0 compatibility | 262 JVM declarations and 24 Android resource symbols retained. The precompiled consumer ran on all three API levels |
| Local 1.1.0 package | AAR, module metadata, POM, sources and Dokka archive validated |
| Sample smoke test | Passed on Android 14, 15 and 16 emulators |
| Debug documentation sample | README Compose quick start compiled |
| Release lint | Library has no issues |
| Debug lint | Sample has no errors and 3 dependency-update warnings |

The encoded version, JVM declarations, and Android resource names can be checked on the
release AAR and generated POM using the commands in the [README](../README.md). The
instrumentation suite also runs code compiled against 1.0.0 with the candidate at runtime.

Physical devices, power consumption and hardware GPU behavior are outside these measurements.
The sample retains the existing dependency versions for this comparison.

## Screenshot comparison

The default Spec screen was captured at 1080 × 2400 on the same Android 16 emulator.
The circular material preview, tuning panel and navigation bar matched pixel for pixel in
the sampled regions. The main content crop had 13 differing pixels out of 2,477,520.
Each difference was at most one RGB code value per channel.

## Performance comparison

Both revisions completed all four Macrobenchmarks with five iterations per workload on
the same Android 16 emulator with SwiftShader. The table reports P95 in milliseconds
from the initial comparison.

| Workload | CPU frame baseline | CPU frame candidate | Frame overrun baseline | Frame overrun candidate |
| --- | ---: | ---: | ---: | ---: |
| 1 surface | 88.75 | 86.71 | 105.52 | 101.14 |
| 5 surfaces | 108.39 | 89.25 | 128.63 | 96.55 |
| 20 surfaces | 108.19 | 91.98 | 126.88 | 93.92 |
| Navigation drag and Flost adjustment | 112.66 | 124.09 | 136.34 | 149.52 |

The combined drag and Flost scenario had a longer tail in the initial comparison. The
median CPU frame was 43.87 ms before and 44.36 ms after. These single-run observations
vary with emulator scheduling and software rendering. Retain the combined scenario as
a regression check alongside the other workloads. The Perfetto traces include named
sections for Compose backdrop recording, View backdrop recording and render-effect construction.

The final build avoids allocating and inverting full matrices for translation-only placements.
In the follow-up run the combined scenario measured 132.32 ms CPU P95 and 176.41 ms overrun P95.
The five follow-up traces showed a median of 3.28 ms of total effect construction and 0.21 ms of
total Compose source recording per iteration. RenderThread buffer acquisition timed differently
between iterations. The traces leave the cause of the longer frame-time tail unresolved.
Analysis used the [Perfetto Trace Processor](https://perfetto.dev/docs/analysis/trace-processor).
