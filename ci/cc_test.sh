#!/bin/bash
# Standalone Liquid Control Center app on Android 10: frames of the opening transition, interactions, panels.
set +e
OUT=ci-out-cc; mkdir -p "$OUT"; PKG=com.liquidos.controlcenter
APK=$(ls dist/LiquidControlCenter-debug.apk | head -1)
echo "API $(adb shell getprop ro.build.version.sdk)" | tee "$OUT/summary.txt"
adb install -r -g "$APK" > "$OUT/install.txt" 2>&1; cat "$OUT/install.txt" | tee -a "$OUT/summary.txt"
adb shell appops set $PKG WRITE_SETTINGS allow
adb shell cmd notification allow_dnd $PKG > /dev/null 2>&1
adb logcat -c
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
x() { echo $(( W * $1 / 100 )); }; y() { echo $(( H * $1 / 100 )); }
snap() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; }
# a colourful host screen behind the translucent Control Center
adb shell am start -a android.settings.DISPLAY_SETTINGS > /dev/null 2>&1; sleep 6
adb shell am start -n $PKG/.CcMainActivity; snap 00_app_main 6
for P in 0.25 0.5 0.75 1.0; do
  adb shell am start -n $PKG/com.liquidos.controlcenter.ControlCenterActivity --ef hold $P > /dev/null; snap "01_hold_$P" 6
  adb shell input keyevent KEYCODE_BACK; sleep 3
done
adb shell am start -n $PKG/com.liquidos.controlcenter.ControlCenterActivity; sleep 10
snap 02_open 2
# press-and-hold a tile to capture the pressed state, then expand panels
adb shell input swipe $(x 62) $(y 12) $(x 62) $(y 12) 1500 &
sleep 1.0; adb exec-out screencap -p > "$OUT/03_pressed_tile.png"; wait
adb shell input tap $(x 50) $(y 59); sleep 5; snap 04_connectivity_open 2
adb shell input tap $(x 50) $(y 59); sleep 3
adb shell input swipe $(x 13) $(y 48) $(x 13) $(y 38) 800 ; snap 05_brightness_drag 2
adb shell input keyevent KEYCODE_BACK; sleep 4
adb logcat -d -b crash > "$OUT/crash.txt" 2>&1; echo "crash lines: $(wc -l < $OUT/crash.txt)" | tee -a "$OUT/summary.txt"
adb logcat -d | grep -E "AndroidRuntime|FATAL|liquidos" | tail -80 > "$OUT/log.txt"
exit 0
