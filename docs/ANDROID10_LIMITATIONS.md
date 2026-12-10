# Android 10 (API 29) feasibility & limitations

Liquid OS is a normal, unrooted app. It needs no ADB, Shizuku, root or privileged permission for any core feature.
This document records, for every requested capability, **how Android 10 treats it**, **what Liquid OS does about it**, and
**whether that has actually been tested**.

**Classes**

1. Fully supported through public Android APIs
2. Supported through a system Settings panel / intent (Android blocks direct control)
3. Requires a special, user‑granted permission
4. Restricted by Android 10 (direct control impossible, workaround used)
5. Impossible without root / privileged / OEM access

**Test legend**

* ✅ **Verified** – exercised on an Android 10 (API 29, x86_64) emulator in CI; evidence is in the `ci-logs` branch (`latest/ci-out/`).
* 🟡 **Implemented, not verified** – compiles and is wired up, but the emulator can't exercise it (no flash, no Bluetooth, no GPU…). Needs a physical device.
* ❌ **Not implemented**

## Capability matrix

| Capability | Class | What Liquid OS does | Status |
|---|---|---|---|
| Launcher (HOME), app drawer, search, launch | 1 | `CATEGORY_HOME` activity, `LauncherApps`, live filter | ✅ HOME resolves to Liquid OS and holds focus; drawer opens by gesture; search filters; apps launch |
| Default‑launcher onboarding | 1 | `RoleManager.ROLE_HOME` request card + Settings entry | 🟡 role request dialog not driven; default was set via `cmd package set-home-activity` |
| App shortcuts on long‑press | 1 | `LauncherApps.getShortcuts` (works once we are the home app) | ✅ "Add contact" shortcut shown for Contacts |
| Drag & drop, reflow, folders | 1 | custom drag layer, FLIP‑animated reflow, hold‑to‑merge | ✅ reorder; ✅ folder created by hold‑to‑merge; 🟡 drag across pages / into dock |
| Clock / date / device widgets | 1 | built‑in glass widgets | ✅ |
| Weather widget | 1 + runtime perm | pluggable `Weather.Provider` (Open‑Meteo, no key), coarse last‑known location, 30‑min cache | 🟡 UI states verified ("waiting for location"); live fetch needs a device with a location fix |
| Flashlight | 1 | `CameraManager.setTorchMode` (no camera permission) | 🟡 emulator has no flash; tile correctly dims as unavailable |
| Volume (media/ring/notification/alarm) | 1 | `AudioManager.setStreamVolume`; ring/notification may be blocked by DND policy → toast | 🟡 slider renders and reads real value |
| Battery, RAM, storage, device info | 1 | `BatteryManager`, `ActivityManager`, `StatFs`, `Build` | ✅ |
| Wi‑Fi / data / BT / location / saver **status** | 1 | read‑only public getters + live receivers (only while Control Center is visible) | ✅ Wi‑Fi tile reflects state |
| **Bluetooth toggle** | 1 *on API 29 only* | `BluetoothAdapter.enable()/disable()` (BLUETOOTH_ADMIN). Deprecated/ineffective from Android 13, so it falls back to the Bluetooth settings screen | 🟡 emulator has no Bluetooth |
| **Wi‑Fi** | 2 (direct toggle = 4) | `setWifiEnabled` is a no‑op for apps targeting 29+; opens the Android 10 `Settings.Panel` slide‑up | ✅ opens `SettingsPanelActivity` |
| **Mobile data** | 2 (direct = 5) | internet‑connectivity panel; direct toggle needs `MODIFY_PHONE_STATE` | 🟡 intent verified indirectly (same panel) |
| **Airplane mode** | 2 (direct = 5) | reads state; opens airplane/wireless settings; writing needs `WRITE_SECURE_SETTINGS` | ✅ opens Android network settings |
| **Hotspot** | 2 (OEM dependent) | no public tethering API; tries the OEM tether screen, falls back to wireless settings | 🟡 varies by device |
| Location, battery saver, display, sound, device info, system dark mode | 2 | matching `ACTION_*_SETTINGS` intents | 🟡 |
| **Brightness**, auto‑brightness, **auto‑rotate**, screen timeout | 3 | `Settings.System` writes after the user grants *Modify system settings*; tile shows a lock badge until then | ✅ brightness slider changes the real system value (e.g. 102→217); ✅ rotation tile flips `accelerometer_rotation` |
| **Do Not Disturb** | 3 | `setInterruptionFilter` after *Do Not Disturb access* | ✅ tile flips `zen_mode` (0→1) once DND access is granted |
| **Notifications** (cards, grouping, dismiss, clear all, count, badges) | 3 | `NotificationListenerService` + explanation card before asking | ✅ listener access granted, real notifications captured, grouped, count shown; 🟡 swipe‑to‑dismiss / clear‑all not driven |
| Control Center from anywhere | 2/3 | standalone translucent activity + Quick Settings tile + app shortcut | ✅ activity opens over the launcher; 🟡 tile (shell can't click it on API 29) |
| Wallpaper | 1 | built‑in gradients, picked photo (document picker, no permission), or device wallpaper (needs READ_EXTERNAL_STORAGE on Android 10) | ✅ presets; 🟡 photo / device wallpaper |
| Blur & glass | 1 (custom rendering) | see "Rendering" below | ✅ renders; ⚠️ performance not measurable on a software‑rendered emulator |
| System‑wide dark mode toggle | 5 | not attempted; Liquid OS has its own Auto/Dark/Light theme and links to the display settings | – |
| Glass effect over other apps, status bar, lock screen, recents | 5 | not possible for a third‑party app | – |
| Android AppWidget hosting (third‑party widgets) | 3 | ❌ not implemented in this version | ❌ |
| Edge‑swipe overlay Control Center over any app (`SYSTEM_ALERT_WINDOW`) | 3 | ❌ deliberately omitted: it needs a permanent foreground service (battery/RAM). The Quick Settings tile + shortcut cover "open from anywhere" | ❌ |
| Accessibility actions (double‑tap to lock, open system shade) | 3 | ❌ not implemented | ❌ |
| Icon packs, drag from drawer to home, drag icons out of folders, work‑profile apps | – | ❌ (menu actions *Add to Home* / *Remove from Folder* cover the first three) | ❌ |

## Rendering (why it is fast enough on weak hardware)

Android 10 has **no `RenderEffect`, no window blur and no AGSL/runtime shaders** (these arrive in API 31/33), so real‑time blur
is not an option. Liquid OS therefore:

1. blurs the wallpaper **once** (at ~1/14 scale, 3‑pass box blur, +45 % saturation) on a background thread and caches it;
2. makes every glass surface sample *the part of that cached bitmap that lies behind it* with a `BitmapShader` (aligned to the view's window position and the wallpaper parallax offset) – i.e. one textured rounded‑rect per surface per frame, never a per‑frame blur;
3. layers a refraction band (the backdrop magnified 1.16× around the centre, visible only along the rim), a theme tint (the *glass transparency* setting), a top sheen gradient, and a specular rim gradient;
4. bakes soft shadows into small cached bitmaps (shadow only *outside* the shape, so translucent glass doesn't show a dark box through it);
5. animates only translation/alpha/scale (GPU‑composited) with a Choreographer spring integrator; the user can switch animations to *Reduced* or *Off*.

Limits of this approach: the glass blurs the **wallpaper**, not live content behind it (icons/windows under a panel are not
blurred), and "refraction" is an edge‑displacement approximation, not a physical simulation.

## What still needs a physical Android 10 device

Frame rate (the CI emulator renders in software at ~150 ms/frame, so its jank numbers are meaningless), battery impact,
torch, Bluetooth, hotspot/OEM settings screens, mobile‑data panel, location‑based weather, photo/device wallpaper,
swipe‑to‑dismiss and *Clear all*, the Quick Settings tile, and feel/ergonomics of the gestures on a real touchscreen.
