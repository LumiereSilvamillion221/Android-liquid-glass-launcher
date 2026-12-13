# Liquid Glass engine (`:glass`)

Android 10 has no `RenderEffect`, no window blur and no AGSL/runtime shaders (API 31/33). Everything below is plain
Canvas/Paint/BitmapShader/Spring code with **no dependencies**, designed to stay cheap on weak GPUs.

## The material, layer by layer (`GlassPainter`)

| # | Layer | Purpose |
|---|---|---|
| 1 | **Two-layer shadow** (wide ambient + tight contact), baked into a bitmap with the shape punched out | depth / elevation (`elevation` 0.4 – 2). Padding is sized from the blur radius so the tail never clips |
| 2 | **Backdrop** – blurred *live screen* when an overlay supplies it, else the blurred wallpaper (saturated, slightly lifted) | what the glass is "made of" |
| 3 | **Lens** – three concentric rings sampling the backdrop at 1.22× / 1.15× / 1.08× | content bends along the rim like thick glass |
| 4 | **Baked material** – luminous cool-white tint, lit-top → shaded-bottom body gradient, specular patch, film grain, multi-step inner shadow, bounce light on the lower lip, outer hairline | thickness and frosted texture |
| 5 | **Accent bloom** | active controls: the accent grows out of the fingertip |
| 6 | **Tilt-reactive light** – specular rim, 5-step inner glow, faint prismatic edge, all aligned to a light vector that moves with the phone | the glass "catches" light as you move |
| 7 | **Press glow** | flash when pressed |

### Performance design
* Layers 4 (and the shadow) are **rendered once** and cached in a shared LRU (22 MB). Every surface of the same size – e.g. all Control Center tiles – shares one bitmap.
* Per frame a surface costs ≈ 2 area draws (backdrop, material) + a handful of thin strokes. There is **no per-frame blur, no per-frame allocation** (signatures are ints, not strings) and **no offscreen layer** (`hasOverlappingRendering = false`, which also keeps the shadow from being clipped while a surface fades).
* The wallpaper is blurred once at ~1/14 scale; the live-screen snapshot is a `PixelCopy` at 1/8 scale blurred on a background thread, only while an overlay is being pulled, and released when it closes.
* The motion sensor is registered **only while a Liquid screen is resumed**, at UI rate, and only invalidates when the quantised tilt changes. Setting *Motion lighting* off (or animations Off) never registers it.

## Live content behind the glass (`LiveBackdrop`)
When the Control Center, notification panel or drawer is pulled in, the launcher takes a `PixelCopy` of its own window (icons, widgets, wallpaper),
blurs it at two strengths and publishes it. Glass panels then refract the *real* screen, and the backdrop cross-fades from the lightly to the heavily
blurred copy as the pull progresses – a genuine progressive blur driven by the finger.
**Limit:** an app can only copy its *own* window, so the standalone Control Center (opened over other apps) frosts a full-screen blurred wallpaper instead of
the app underneath (Android 10 offers no public way to blur another app's pixels).

## Motion
* One spring integrator (`Spring`, Choreographer-driven) for everything; *Animations: Off* snaps, *Reduced* is critically damped, *Full* is springy.
* **Staggered emergence:** Control Center tiles rise out of the glass one after another with overshoot; drawer icons rise row by row.
* **Liquid press:** surfaces squash in with a specular flash and rebound with overshoot.
* **Slider:** the fill has a meniscus that bulges while dragging and wobbles back; the body stretches elastically past its ends.
* **Toggle bloom:** the accent expands from the touch point; the glyph pops.
* **Panels** expand with a spring; **pager** and **overlays** are finger-tracked then spring-settled.
* **Layered parallax** (tilt): wallpaper drifts most, dock next, icons least.

## Verified vs not
Verified on an Android 10 (API 29) emulator in CI (see `ci-logs`): renders without crashes, live backdrop capture works with `PixelCopy`,
mid-transition frames show the progressive blur and staggered entrance, toggles/sliders change real settings.
**Not measured:** real-GPU frame rate and battery (CI renders in software), tilt response on a real gyro/accelerometer.
