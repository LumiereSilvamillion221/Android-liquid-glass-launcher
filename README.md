# Liquid OS — an iOS "Liquid Glass"–style launcher & Control Center for Android 10+

A real, installable Android home screen (not a wallpaper pack): launcher, app drawer, folders, a glass Control Center,
notification panel and a full settings page — drawn entirely with custom Canvas rendering, **no third‑party libraries
and no AndroidX**. Minimum SDK 29 (Android 10); no root, no ADB, no privileged permissions.

| Home | Drawer | Control Center |
|---|---|---|
| ![Home](docs/screenshots/home.jpg) | ![Drawer](docs/screenshots/drawer.jpg) | ![Control Center](docs/screenshots/control-center.jpg) |

| Folder | Notifications | Settings |
|---|---|---|
| ![Folder](docs/screenshots/folder.jpg) | ![Notifications](docs/screenshots/notifications.jpg) | ![Settings](docs/screenshots/settings.jpg) |

*Screenshots are from the Android 10 (API 29) emulator in CI.*

## Install

1. Download **`LiquidOS-debug.apk`** (or `LiquidOS-release.apk`) from the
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

Glass transparency · blur intensity · accent colour · theme (auto/dark/light) · wallpaper (6 gradients, your photo, device wallpaper) ·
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
core/           Prefs, themes, spring physics, PullOverlay base, GlassActivity (edge‑to‑edge + insets)
glass/          the Liquid Glass engine: cached blurred backdrop, GlassPainter, wallpapers, glyph icon set
data/           LauncherApps repository, icon cache (squircle masking), persistent home model
home/           HomeView (gestures, drag & drop, folders, menus), pager, icon grid, Today widgets
drawer/         app drawer
controlcenter/  tiles, sliders, panels, Control Center view/overlay/activity, Quick Settings tile
system/         defensive wrappers over the public Android 10 APIs
notifications/  listener service, store, notification panel
settings/       settings screen
weather/        pluggable weather provider
```

See **[docs/ANDROID10_LIMITATIONS.md](docs/ANDROID10_LIMITATIONS.md)** for the feasibility assessment, exactly what was verified on Android 10, and what is not implemented.

## Known limitations

* Glass blurs the *wallpaper*, not live content behind a panel; "refraction" is an edge approximation.
* Not yet implemented: third‑party Android widgets, edge‑swipe overlay over other apps, accessibility lock/shade gestures, icon packs, drag from drawer to home, work profile.
* Frame rate and battery use have **not** been measured on real hardware (CI emulator renders in software).
