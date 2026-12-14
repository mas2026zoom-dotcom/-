#!/usr/bin/env bash
# Smoothness measurement harness (CI only). The same script runs before and
# after a fix so the numbers are directly comparable. Everything it reports is
# the app's own work, measured inside the app (logcat tag PERF) plus am start
# timings from the system.
mkdir -p perf
exec > >(tee perf/perf.txt) 2>&1
set -x
PKG=com.mas.alsalah
adb wait-for-device
adb root > /dev/null 2>&1 || true
sleep 3
adb wait-for-device
adb shell "setprop persist.sys.locale ar-EG" || true
adb shell "setprop persist.sys.language ar" || true
adb shell "setprop persist.sys.country EG" || true
adb shell stop || true
sleep 2
adb shell start || true
sleep 45
adb wait-for-device
adb shell getprop persist.sys.locale
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb install -r apk/app-debug.apk || exit 1
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p || true; done
adb shell cmd uimode night yes || true
adb emu geo fix 29.9187 31.2001 || true
# The emulator runner turns animations off for stability. Measure with them on:
# the splash fade, the screen crossfade and the capsule spring are animations.
for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $s 1; done
# the display must stay on: a sleeping screen swallows adb input and then the app
# is idle for the wrong reason
adb shell svc power stayon true || true
adb shell settings put system screen_off_timeout 1800000 || true
adb shell dumpsys package $PKG | grep -E "versionCode|versionName" | head -2

tap_text() {
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  python3 - "$1" <<'PY' > /tmp/xy.txt
import sys,re
import xml.etree.ElementTree as ET
want=sys.argv[1]
best=None
for n in ET.parse('/tmp/u.xml').iter('node'):
    t=(n.get('text') or '')+' '+(n.get('content-desc') or '')
    if want in t:
        m=re.findall(r'\d+',n.get('bounds'))
        x1,y1,x2,y2=map(int,m)
        c=((x1+x2)//2,(y1+y2)//2)
        if best is None or c[1]>best[1]: best=c
if best: print(best[0],best[1])
PY
  read -r X Y < /tmp/xy.txt
  if [ -n "$X" ]; then adb shell input tap "$X" "$Y"; echo "tapped $1 at $X $Y"; else echo "not found: $1"; fi
}
shot() { adb exec-out screencap -p > "perf/$1.png"; }
wake() { adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1; adb shell wm dismiss-keyguard > /dev/null 2>&1; }
perf_lines() { adb logcat -d | grep -E "PERF|Displayed $PKG"; }

echo "########## 1. COLD START TO FIRST FRAME (3 runs)"
for i in 1 2 3; do
  adb shell am force-stop $PKG; sleep 3
  adb logcat -c
  adb shell am start -W -n $PKG/.MainActivity --ei perf 1 > perf/cold-start-$i.txt 2>&1
  sleep 9
  echo "--- cold start run $i"
  grep -E "Status|TotalTime|WaitTime" perf/cold-start-$i.txt
  perf_lines | grep -E "Displayed|splash_gone|first_frame" | head -5
done

wake
echo "########## 2. TAB SWITCH: tap to first frame of the new screen"
adb logcat -c
tap_text "القبلة"; sleep 4
tap_text "الأذكار"; sleep 4
tap_text "المسبحة"; sleep 4
tap_text "الرئيسية"; sleep 4
perf_lines | grep -E "first_frame" | tail -8

wake
echo "########## 3. IDLE RECOMPOSITION, home, 20 seconds"
adb logcat -c
sleep 21
perf_lines | grep -E "recompose\|window10s" | tail -20

wake
echo "########## 4. ADHKAR: ten taps on the dhikr"
tap_text "الأذكار"; sleep 4
adb logcat -c
for i in $(seq 1 10); do adb shell input tap 540 900; sleep 0.4; done
sleep 2
perf_lines | grep -E "recompose\|window10s|first_frame" | tail -10

wake
echo "########## 5. MUSHAF: first open, then six page turns"
adb shell am force-stop $PKG; sleep 3
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity --ei perf 1 --es open mushaf:1 > perf/mushaf-open.txt 2>&1
sleep 16
echo "--- first open"
grep -E "Status|TotalTime" perf/mushaf-open.txt
perf_lines | grep -E "quran_repo_parse|quran_index_build|blocks_for|fit_cache|quran_fit_compute|first_frame|splash_gone" | head -25
echo "--- page turns (6 swipes)"
perf_lines | grep -E "turn_begin|mushaf_page_ready" > perf/mushaf-open-turns.txt || true
cat perf/mushaf-open-turns.txt
wake
adb logcat -c
for i in 1 2 3 4 5 6; do wake; adb shell input swipe 1000 1200 80 1200 120; sleep 3; done
perf_lines | grep -E "turn_begin|mushaf_page_ready|fit_cache|blocks_for|quran_fit_compute" | tail -40

echo "########## 6. BOTTOM BAR GEOMETRY SHOTS (first tab, middle tab, last tab)"
adb shell am force-stop $PKG; sleep 3
adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
sleep 10
shot bar-1-home
tap_text "القبلة"; sleep 4; shot bar-2-qibla
tap_text "المزيد"; sleep 4; shot bar-3-more
adb logcat -d > perf/logcat-full.txt || true
echo "########## DONE"
