#!/usr/bin/env bash
# Screenshots for the «نور» design (CI only). Based on ci/screens.sh, with a live GPS fix
# so the home prayer rail renders, and with waits for the right screen before each shot.
mkdir -p shots
exec > >(tee shots/log.txt) 2>&1
set -x
ls -la apk || true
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
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
bash ci/icon-check.sh || true
adb install -r apk/app-release.apk || adb install -r apk/app-debug.apk || exit 1
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p || true; done
adb shell cmd uimode night yes || true
# make a real GPS fix available to the fused provider: Rosetta, Egypt
adb shell cmd location providers add-test-provider gps --requiresNetwork false --requiresSatellite false --requiresCell false --hasMonetaryCost false --supportsAltitude true --supportsSpeed true --supportsBearing true --powerRequirement 1 --accuracy 1 || true
adb shell cmd location providers set-test-provider-enabled gps true || true
adb shell cmd location providers set-test-provider-location gps --location 31.4046,30.4187 --accuracy 5 || true
adb shell cmd location providers add-test-provider network --requiresNetwork false --requiresSatellite false --requiresCell false --hasMonetaryCost false --supportsAltitude false --supportsSpeed false --supportsBearing false --powerRequirement 1 --accuracy 1 || true
adb shell cmd location providers set-test-provider-enabled network true || true
adb shell cmd location providers set-test-provider-location network --location 31.4046,30.4187 --accuracy 20 || true
# and keep the emulator GPS fed for the whole run: Rosetta, Egypt (lon lat)
( for i in $(seq 1 500); do adb emu geo fix 30.41 31.40 > /dev/null 2>&1; sleep 4; done ) &
GEO_PID=$!
shot() { adb exec-out screencap -p > "shots/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1; }
has() { dump; grep -q "$1" /tmp/u.xml; }
tap_text() {
  dump
  python3 - "$1" <<'PY' > /tmp/xy.txt
import sys, re
import xml.etree.ElementTree as ET
want = sys.argv[1]
best = None
for n in ET.parse('/tmp/u.xml').iter('node'):
    t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if want in t:
        m = re.findall(r'\d+', n.get('bounds'))
        x1, y1, x2, y2 = map(int, m)
        c = ((x1 + x2) // 2, (y1 + y2) // 2)
        if best is None or c[1] > best[1]:
            best = c
if best:
    print(best[0], best[1])
PY
  read -r X Y < /tmp/xy.txt
  if [ -n "$X" ]; then adb shell input tap "$X" "$Y"; echo "tapped $1 at $X $Y"; else echo "not found: $1"; fi
}
wait_for() { for i in $(seq 1 20); do if has "$1"; then echo "found $1 after $i"; return 0; fi; sleep 3; done; echo "timeout waiting for $1"; return 1; }
ensure_home() {
  for try in 1 2 3; do
    adb shell am start -S -n $PKG/.MainActivity > /dev/null 2>&1
    sleep 6
    if has "حدد الموقع"; then tap_text "تحديد الموقع"; fi
    if wait_for "المغرب"; then return 0; fi
    if wait_for "الفجر"; then return 0; fi
  done
  return 1
}
# Coordinates used only if the in-app city picker cannot resolve them on the emulator.
# Same place the picker would resolve: Rosetta (رشيد), Beheira.
SAVED_LOCATION_PB="ChUKCGxhdGl0dWRlEgk5K/aX3ZNnP0AKFgoJbG9uZ2l0dWRlEgk50NVW7C9rPkAKIwoEY2l0eRIbKhnYsdi02YrYr9iMINin2YTYqNit2YrYsdip"

seed_saved_location() {
  adb shell am force-stop $PKG
  adb shell "run-as $PKG mkdir -p files/datastore"
  echo "$SAVED_LOCATION_PB" | adb shell "run-as $PKG sh -c 'base64 -d > files/datastore/al_salah_settings.preferences_pb'"
  adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
  sleep 10
}

set_city_manually() {
  # GPS off: the saved city must be the only source of the prayer times.
  adb shell cmd location providers set-test-provider-enabled gps false || true
  adb shell cmd location providers set-test-provider-enabled network false || true
  adb shell am start -S -n $PKG/.MainActivity > /dev/null 2>&1; sleep 6
  tap_text "المزيد"; sleep 3
  tap_text "الإعدادات"; sleep 4
  tap_text "الموقع والمدينة"; sleep 5
  tap_text "تحديد الموقع يدويًا"; sleep 2
  tap_text "المحافظة"; sleep 3
  for i in $(seq 1 8); do
    if has "البحيرة"; then tap_text "البحيرة"; break; fi
    adb shell input swipe 540 1800 540 1200 300; sleep 1
  done
  sleep 2
  tap_text "المركز"; sleep 3
  for i in $(seq 1 8); do
    if has "رشيد"; then tap_text "رشيد"; break; fi
    adb shell input swipe 540 1800 540 1200 300; sleep 1
  done
  sleep 2
  tap_text "حفظ الموقع المختار"; sleep 8
  dump; echo "--- location screen after save ---"; grep -o 'text="[^"]*"' /tmp/u.xml | sed -n 1,25p
  adb shell input keyevent KEYCODE_BACK; sleep 2
  adb shell input keyevent KEYCODE_BACK; sleep 2
  tap_text "الرئيسية"; sleep 4
}
set_city_manually
if wait_for "المغرب"; then
  echo "RAIL: rendered from the city chosen in Settings"
else
  echo "RAIL: the picker did not produce it, seeding the same saved city to test the rail itself"
  seed_saved_location
  if wait_for "المغرب"; then echo "RAIL: rendered from saved coordinates"; else echo "RAIL: still missing with saved coordinates"; fi
fi
sleep 3
shot 01-home
adb shell input swipe 540 1800 540 900 400; sleep 2; shot 02-home-scrolled
adb shell input swipe 540 900 540 1800 400; sleep 1
tap_text "القبلة"; sleep 3; shot 03-qibla
tap_text "الأذكار"; sleep 3; shot 04-adhkar
tap_text "اضغط للتسبيح"; sleep 1; tap_text "اضغط للتسبيح"; sleep 2; shot 04b-adhkar-counted
tap_text "المسبحة"; sleep 3
adb shell input tap 540 1150; sleep 1; adb shell input tap 540 1150; sleep 1; adb shell input tap 540 1150; sleep 2
shot 05-tasbeeh
tap_text "المزيد"; sleep 3; shot 06-more
tap_text "مواقيت الصلاة"; sleep 4; shot 07-prayer-times
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "الأدعية"; sleep 4; shot 08-duas
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "التقويم الهجري"; sleep 4; shot 09-calendar
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "الإعدادات"; sleep 4; shot 10-settings
tap_text "تنبيهات الصلاة"; sleep 4; shot 11-settings-alerts
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell input swipe 540 1700 540 800 300; sleep 2
tap_text "حول التطبيق"; sleep 4; shot 12-about
adb shell am start -S -n $PKG/.MainActivity --es open quran; sleep 9; shot 14-quran-list
adb shell am start -S -n $PKG/.MainActivity --es open quran --es tab juz; sleep 7; shot 15-quran-juz
adb shell am start -S -n $PKG/.MainActivity --es open quran --es tab bookmarks; sleep 7; shot 16-quran-bookmarks
adb shell am start -S -n $PKG/.MainActivity --es open quran --es download 1; sleep 12; shot 25-quran-download-progress
ready=0
for try in $(seq 1 6); do
  sleep 15
  adb shell am start -S -n $PKG/.MainActivity --es open mushaf:1 > /dev/null 2>&1
  sleep 6
  if has "سورة الفاتحة"; then ready=1; echo "mushaf ready after $try"; break; fi
done
shot 21-mushaf-fatiha
adb shell am start -S -n $PKG/.MainActivity --es open mushaf:2; sleep 7; shot 17-mushaf-baqarah
adb shell am start -S -n $PKG/.MainActivity --es open mushaf:293; sleep 7; shot 22-mushaf-kahf
source ci/final-checks.sh || true
adb shell cmd uimode night no || true
sleep 3
ensure_home
sleep 2
shot 13-home-light
adb shell logcat -d -s AndroidRuntime:E > shots/crash.log 2>&1 || true
[ -s shots/crash.log ] || rm -f shots/crash.log
kill $GEO_PID 2>/dev/null || true
exit 0
