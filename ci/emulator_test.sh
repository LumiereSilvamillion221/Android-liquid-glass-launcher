#!/bin/bash
# Runs inside the Android 10 (API 29) emulator. Installs the debug APK, makes Liquid OS the home app,
# drives the main gestures/screens with `adb input`, and records screenshots + logs for review.
set +e
OUT=ci-out; mkdir -p "$OUT"; PKG=com.liquidos.launcher
APK=dist/LiquidOS-debug.apk
echo "API level: $(adb shell getprop ro.build.version.sdk)" | tee "$OUT/summary.txt"
echo "Device: $(adb shell getprop ro.product.model)" | tee -a "$OUT/summary.txt"
adb install -r -g "$APK" > "$OUT/install.txt" 2>&1; cat "$OUT/install.txt" | tee -a "$OUT/summary.txt"
adb shell appops set $PKG WRITE_SETTINGS allow
adb shell cmd package set-home-activity $PKG/.LauncherActivity > "$OUT/sethome.txt" 2>&1
adb shell cmd role add-role-holder --user 0 android.app.role.HOME $PKG >> "$OUT/sethome.txt" 2>&1
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME > "$OUT/role.txt" 2>&1
echo "HOME resolves to: $(tail -1 $OUT/role.txt)" | tee -a "$OUT/summary.txt"
adb logcat -c
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
echo "Screen: ${W}x${H}" | tee -a "$OUT/summary.txt"
snap() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; }
x() { echo $(( W * $1 / 100 )); }; y() { echo $(( H * $1 / 100 )); }
swipe() { adb shell input swipe $(x $1) $(y $2) $(x $3) $(y $4) ${5:-350}; }
focus() { adb shell dumpsys window | grep -E "mCurrentFocus" | head -1; }

adb shell input keyevent KEYCODE_HOME; sleep 8
echo "focus after HOME: $(focus)" | tee -a "$OUT/summary.txt"
snap 01_home 4
# NOTE: the CI emulator renders in software (~5x slower than a phone), so every step waits generously.
swipe 50 85 50 30 300; snap 02_drawer_open 6                      # swipe up: app drawer
adb shell input keyevent KEYCODE_BACK; sleep 5
swipe 85 8 85 60 350;  snap 03_control_center 6                   # swipe down, top-right: Control Center
adb shell input keyevent KEYCODE_BACK; sleep 5
# frames with the finger held mid-pull: progressive blur + staggered entrance of the real home screen
adb shell "input motionevent DOWN $(x 85) $(y 8); sleep 0.3; input motionevent MOVE $(x 85) $(y 18); sleep 0.3; input motionevent MOVE $(x 85) $(y 27); sleep 3"
snap 03b_cc_mid_pull 1
adb shell "input motionevent UP $(x 85) $(y 27)"; sleep 6; adb shell input keyevent KEYCODE_BACK; sleep 6
adb shell "input motionevent DOWN $(x 88) $(y 88); sleep 0.3; input motionevent MOVE $(x 88) $(y 75); sleep 0.3; input motionevent MOVE $(x 88) $(y 64); sleep 3"
snap 02b_drawer_mid_pull 1
adb shell "input motionevent UP $(x 88) $(y 64)"; sleep 6; adb shell input keyevent KEYCODE_BACK; sleep 6
swipe 15 8 15 60 350;  snap 04_notifications 6                    # swipe down, top-left: notifications
adb shell input keyevent KEYCODE_BACK; sleep 5
swipe 50 40 50 75 350; snap 05_search_gesture 6                   # swipe down elsewhere: search
adb shell input text "cal"; snap 06_search_typed 4
adb shell input keyevent KEYCODE_BACK; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 5
swipe 20 50 85 50 250; snap 07_today_page 5                       # swipe right: Today page
adb shell input keyevent KEYCODE_HOME; sleep 5
adb shell input swipe $(x 50) $(y 55) $(x 50) $(y 55) 900; snap 08_longpress_empty 4   # long-press empty space: home menu
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell input swipe $(x 12) $(y 13) $(x 12) $(y 13) 700; snap 09_icon_menu 4          # long-press an icon: quick menu
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell input draganddrop $(x 12) $(y 13) $(x 37) $(y 13) 2500 > "$OUT/drag.txt" 2>&1; snap 10_drag_to_folder 6
# hold-to-merge: press+hold Gallery, move onto Contacts, hover, release -> should create a folder
X1=$(x 12); Y1=$(y 13); X2=$(x 37)
adb shell "input motionevent DOWN $X1 $Y1; sleep 1.2; input motionevent MOVE $((X1+40)) $Y1; sleep 0.4; input motionevent MOVE $((X2-30)) $Y1; sleep 0.4; input motionevent MOVE $X2 $Y1; sleep 1.8; input motionevent UP $X2 $Y1" > "$OUT/merge.txt" 2>&1
snap 10b_folder_created 6
adb shell input tap $X2 $Y1; snap 10c_folder_open 6
adb shell input keyevent KEYCODE_BACK; sleep 4
adb shell am start -n $PKG/.settings.SettingsActivity; snap 11_settings 6
adb shell input swipe $(x 50) $(y 80) $(x 50) $(y 15) 500; snap 12_settings_scrolled 4
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell am start -n $PKG/com.liquidos.controlcenter.ControlCenterActivity; snap 13_cc_standalone 7
adb shell input keyevent KEYCODE_BACK; sleep 4
# notification listener path: grant access via shell, post notifications, open the panel
adb shell cmd notification allow_listener $PKG/com.liquidos.launcher.notifications.LiquidNotificationService > "$OUT/listener.txt" 2>&1
sleep 3
adb shell cmd notification post -S bigtext -t "Liquid test" tagA "Hello from the emulator. This should appear as a glass card." >> "$OUT/listener.txt" 2>&1
adb shell cmd notification post -S bigtext -t "Second notification" tagB "Same app, so these are grouped." >> "$OUT/listener.txt" 2>&1
adb shell input keyevent KEYCODE_HOME; sleep 5; snap 15_home_with_notif_pill 4
swipe 15 8 15 60 350; snap 16_notifications_with_cards 7
adb shell input keyevent KEYCODE_BACK; sleep 5
# Quick Settings tile: click it from the shell (if supported on API 29)
adb shell cmd statusbar click-tile $PKG/com.liquidos.controlcenter.LiquidTileService > "$OUT/tile.txt" 2>&1; snap 17_after_tile_click 6
adb shell dumpsys activity activities | grep -E "mResumedActivity" | head -1 >> "$OUT/tile.txt"
adb shell input keyevent KEYCODE_BACK; sleep 4
# Control Center claims: direct toggles change real settings; restricted tiles open Android's own panels
adb shell cmd notification allow_dnd $PKG > "$OUT/dnd_grant.txt" 2>&1
# open the Control Center via its standalone activity (deterministic; the gesture path is covered by step 03)
adb shell input keyevent KEYCODE_HOME; sleep 5
adb shell am start -n $PKG/com.liquidos.controlcenter.ControlCenterActivity --ef hold 1.0; sleep 8
R0=$(adb shell settings get system accelerometer_rotation)
adb shell input tap $(x 62) $(y 12); sleep 3
R1=$(adb shell settings get system accelerometer_rotation)
echo "rotation tile: accelerometer_rotation $R0 -> $R1" | tee -a "$OUT/summary.txt"
Z0=$(adb shell settings get global zen_mode)
adb shell input tap $(x 85) $(y 12); sleep 3
Z1=$(adb shell settings get global zen_mode)
echo "DND tile: zen_mode $Z0 -> $Z1" | tee -a "$OUT/summary.txt"
snap 20_cc_after_toggles 2
adb shell input tap $(x 17) $(y 21); sleep 6; snap 21_wifi_panel 2
echo "wifi tile opened: $(adb shell dumpsys activity activities | grep -E 'mResumedActivity' | head -1)" | tee -a "$OUT/summary.txt"
adb shell input keyevent KEYCODE_BACK; sleep 4
adb shell input tap $(x 17) $(y 12); sleep 6; snap 22_airplane_settings 2
echo "airplane tile opened: $(adb shell dumpsys activity activities | grep -E 'mResumedActivity' | head -1)" | tee -a "$OUT/summary.txt"
adb shell input keyevent KEYCODE_BACK; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 3; adb shell input keyevent KEYCODE_HOME; sleep 4
adb shell cmd notification disallow_dnd $PKG >/dev/null 2>&1; adb shell settings put global zen_mode 0
# live-setting check: drag the tall brightness slider (WRITE_SETTINGS granted via appops) and read the real system value back
B0=$(adb shell settings get system screen_brightness)
adb shell input keyevent KEYCODE_HOME; sleep 4; swipe 85 8 85 60 300; sleep 6
adb shell input swipe $(x 13) $(y 48) $(x 13) $(y 31) 600; sleep 3
B1=$(adb shell settings get system screen_brightness)
echo "brightness before=$B0 after-slider-drag=$B1" | tee -a "$OUT/summary.txt"
snap 14_cc_brightness 3
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -2 > "$OUT/resumed.txt"
adb logcat -c
REL=dist/LiquidOS-release.apk
adb install -r -g "$REL" > "$OUT/install_release.txt" 2>&1; cat "$OUT/install_release.txt" | tee -a "$OUT/summary.txt"
adb shell input keyevent KEYCODE_HOME; sleep 8
echo "release focus: $(focus)" | tee -a "$OUT/summary.txt"
snap 18_release_home 5
swipe 85 8 85 60 350; snap 19_release_control_center 7
adb shell input keyevent KEYCODE_BACK; sleep 4
adb logcat -d -b crash > "$OUT/crash_release.txt" 2>&1; echo "release crash lines: $(wc -l < $OUT/crash_release.txt)" | tee -a "$OUT/summary.txt"
adb shell dumpsys meminfo $PKG | grep -E "TOTAL|Java Heap|Native Heap|Graphics" | head -6 > "$OUT/meminfo.txt"
adb shell dumpsys gfxinfo $PKG | grep -E "Total frames|Janky|50th|90th|95th|99th" > "$OUT/gfxinfo.txt"
adb logcat -d -b crash > "$OUT/crash.txt" 2>&1
adb logcat -d | grep -E "AndroidRuntime|FATAL EXCEPTION|ANR in|liquidos" | tail -150 > "$OUT/log.txt"
{ echo "--- crash buffer lines: $(wc -l < $OUT/crash.txt)"; echo "--- resumed:"; cat "$OUT/resumed.txt"; echo "--- meminfo:"; cat "$OUT/meminfo.txt"; echo "--- gfxinfo:"; cat "$OUT/gfxinfo.txt"; } | tee -a "$OUT/summary.txt"
exit 0
