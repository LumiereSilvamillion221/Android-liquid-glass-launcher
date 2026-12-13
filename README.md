# Liquid OS — an iOS "Liquid Glass"–style launcher & Control Center for Android 10+

A real, installable Android home screen (not a wallpaper pack): launcher, app drawer, folders, a glass Control Center,
notification panel and a full settings page — drawn entirely with custom Canvas rendering, **no third‑party libraries
and no AndroidX**. Minimum SDK 29 (Android 10); no root, no ADB, no privileged permissions.

| Home | App drawer | Control Center |
|---|---|---|
| ![Home](docs/screenshots/home.jpg) | ![Drawer](docs/screenshots/drawer.jpg) | ![Control Center](docs/screenshots/control-center.jpg) |

| Mid‑pull (progressive blur + staggered entrance) | Standalone Control Center | Notifications |
|---|---|---|
| ![Mid-pull](docs/screenshots/mid-pull.jpg) | ![Standalone](docs/screenshots/standalone.jpg) | ![Notifications](docs/screenshots/notifications.jpg) |

*Screenshots are from the Android 10 (API 29) emulator in CI. The mid‑pull frame is captured with the finger held part‑way through the gesture.*

## What's in the repo — two apps, one glass engine

| Module | What it is |
|---|---|
| `:glass` | the Liquid Glass engine, spring physics, UI kit (see [docs/GLASS_ENGINE.md](docs/GLASS_ENGINE.md)) |
| `:controlcenter` | the Control Center, its Quick Settings tile and the Android 10 system wrappers — developed and tested on its own |
| `:app` | **Liquid OS**, the launcher (`LiquidOS-*.apk`) |
| `:ccapp` | **Liquid Control Center**, a standalone app that works with *any* launcher (`LiquidControlCenter-*.apk`) |

The standalone app opens the Control Center over any app from a Quick Settings tile or an app shortcut. Because Android 10 gives an app no way to blur
*another app's* pixels, it frosts a full‑screen blurred wallpaper (optionally your real wallpaper) instead; inside the launcher the glass refracts the live home screen.

## Install

1. Download **`LiquidOS-debug.apk`** (launcher) and/or **`LiquidControlCenter-debug.apk`** (standalone Control Center); the `-release` builds are R8‑minified. Both are on the
   [latest build](https://github.com/LumiereSilvamillion221/Android-liquid-glass-launcher/releases/tag/latest-build).
   It is rebuilt automatically on every push.
2. Allow *Install unknown apps* for your browser/file manager and install it.
3. Press Home → Liquid OS offers to become your default home app (or: Settings → Apps → Default apps → Home app).

> The release APK is signed with the **debug key** unless you configure `LIQUID_KEYSTORE`, `LIQUID_KEYSTORE_PASSWORD`,
> `LIQUID_KEY_ALIAS`, `LIQUID_KEY_PASSWORD`; it installs fine but is not suitable for the Play Store.

## Using it

| Gesture | Action |
|---|---|
| Swipe up (lower part of screen) | App drawer (search, A–Z) |
| Swipe down — top‑right | Control Center |
| Swipe down — top‑left | Notifications |
| Swipe down — elsewhere | Search (drawer + keyboard) |
| Swipe sideways | Pages; the leftmost page is **Today** (clock, weather, device) |
| Long‑press an icon | Quick menu (app shortcuts, remove, info, uninstall); keep moving to drag |
| Drag onto another icon and hold | Make a folder |
| Long‑press empty space | Wallpaper & style, Control Center, Settings |
| Quick Settings tile / app shortcut | Open the Control Center **over any app** |

### Control Center — honest controls

Every control tells you how it works on Android 10:

* *no badge* – changes the setting directly (Bluetooth, flashlight, volume);
* **↗** – Android doesn't let apps change this (Wi‑Fi, mobile data, airplane mode, hotspot, location, battery saver…), so it opens the system panel/screen;
* **🔒** – works directly once you grant a special permission (*Modify system settings* for brightness/rotation/timeout, *Do Not Disturb access*).

Expandable **Connectivity / Display / Sound / Device** panels add the remaining controls; their order and visibility are configurable.

## Customisation (Settings → Liquid Settings)

Glass transparency · **Lite glass** (fewer effects; on by default for low‑RAM phones) · motion lighting · blur intensity · accent colour · theme (auto/dark/light) · wallpaper (6 gradients, your photo, device wallpaper) ·
parallax · icon size · icon shape · labels · dock transparency/labels · animation level (off/reduced/full) · gesture sensitivity ·
Control Center panel order & visibility. Everything persists across restarts.

## Permissions (all requested only when you use the feature)

| Permission | Why | Needed for |
|---|---|---|
| Notification access (special) | read/dismiss notifications | notification panel, icon badges |
| Modify system settings (special) | write brightness/rotation/timeout | Control Center display controls |
| Do Not Disturb access (special) | change interruption filter | DND tile |
| Coarse location (runtime) | last known location | weather widget |
| Read external storage (runtime) | read the system wallpaper | *device wallpaper* option only |
| Bluetooth admin, Wi‑Fi/network state (install‑time) | toggle Bluetooth, read connectivity | Bluetooth tile, status |
| Internet | Open‑Meteo weather | weather widget |
| Request delete packages | uninstall menu entry | uninstall |

## Build

```bash
# needs JDK 17 and the Android SDK (platform 34)
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # minified (R8), debug‑key signed unless a keystore is configured
```

CI (`.github/workflows/build.yml`) builds both APKs, publishes them to the `latest-build` release, runs the app on an
**Android 10 emulator** (`ci/emulator_test.sh`: installs, makes Liquid OS the home app, drives every gesture and screen,
toggles real settings, posts test notifications, smoke‑tests the release APK) and pushes screenshots/logs to the `ci-logs` branch.

## Code map

```
glass/          :glass         core (prefs, themes, springs, PullOverlay, GlassActivity) + glass (GlassPainter, Backdrop, LiveBackdrop, Light, wallpapers, glyphs, UI kit)
controlcenter/  :controlcenter tiles, panels, Control Center view/overlay/activity, Quick Settings tile, system/ (Sys, Torch, SystemWatcher)
app/            :app           launcher: home (HomeView, pager, icon grid, Today widgets), drawer, notifications, settings, weather, data
ccapp/          :ccapp         standalone Control Center app
```

See **[docs/ANDROID10_LIMITATIONS.md](docs/ANDROID10_LIMITATIONS.md)** for the feasibility assessment, exactly what was verified on Android 10, and what is not implemented.

## Known limitations

* "Refraction" is a three‑ring edge lens, not a physical simulation. Over *other apps* the Control Center cannot blur what is underneath (Android 10 limit); inside the launcher it blurs the live home screen.
* Not yet implemented: third‑party Android widgets, edge‑swipe overlay over other apps, accessibility lock/shade gestures, icon packs, drag from drawer to home, work profile.
* Frame rate, battery use and tilt response have **not** been measured on real hardware (the CI emulator renders in software and has no gyro). Use *Lite glass* if an older phone feels heavy.
