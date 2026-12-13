#!/usr/bin/env bash
# Launcher icon proof (CI only). Installs the build the owner has (3.2.0), takes
# the launcher as it looks with it, installs the new build over it, and takes the
# launcher and the notification shade again.
PKG=com.mas.alsalah
DELIVERED=apk/delivered-3.2.0.apk
DELIVERED_SHA256=36a049d662e20dac31fe870edb835e0df2c1b339d001b17e1e636a2a5523b053

shot() { adb exec-out screencap -p > "shots/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1; }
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
launcher_shots() {
  local home=$1 drawer=$2
  adb shell am force-stop com.google.android.apps.nexuslauncher > /dev/null 2>&1 || true
  adb shell input keyevent KEYCODE_HOME; sleep 8
  shot "$home"
  adb shell input swipe 540 2000 540 700 300; sleep 5
  shot "$drawer"
  adb shell input keyevent KEYCODE_HOME; sleep 3
}

adb wait-for-device
adb root > /dev/null 2>&1 || true
sleep 3
adb wait-for-device
adb shell settings put global hide_error_dialogs 1 || true
adb shell input keyevent KEYCODE_WAKEUP; sleep 1
adb shell wm dismiss-keyguard || true
sleep 2

curl -sSL -o "$DELIVERED" https://github.com/mas2026zoom-dotcom/-/releases/download/v3.2.0/al-salah-3.2.0.apk || exit 1
ACTUAL_SHA256=$(sha256sum "$DELIVERED" | cut -d' ' -f1)
echo "DELIVERED_SHA256_ACTUAL=$ACTUAL_SHA256"
if [ "$ACTUAL_SHA256" = "$DELIVERED_SHA256" ]; then echo "DELIVERED_SHA256_OK"; else echo "DELIVERED_SHA256_MISMATCH"; fi

adb uninstall $PKG > /dev/null 2>&1 || true
if adb install -r "$DELIVERED"; then echo "DELIVERED_INSTALL_OK"; else echo "DELIVERED_INSTALL_FAILED"; fi
adb shell dumpsys package $PKG | grep -m2 -E "versionCode=|versionName="
launcher_shots 90-icon-before-home 91-icon-before-drawer

if adb install -r apk/app-release.apk; then echo "INSTALL_OVER_OK"; else echo "INSTALL_OVER_FAILED"; fi
adb shell dumpsys package $PKG | grep -m2 -E "versionCode=|versionName="
launcher_shots 92-icon-after-home 93-icon-after-drawer

# The app's own notification, so the shade shows the real small icon. The
# settings entry sits below the fold on «اكتشف المزيد», so scroll to it.
scroll_tap() {
  local want=$1
  for try in 1 2 3 4 5 6; do
    dump
    if grep -q "$want" /tmp/u.xml; then tap_text "$want"; return 0; fi
    adb shell input swipe 540 1900 540 900 300; sleep 2
  done
  echo "NOT_FOUND_AFTER_SCROLL: $want"
  return 1
}
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 8
scroll_tap "المزيد" || true; sleep 4
scroll_tap "الإعدادات" || true; sleep 4
scroll_tap "تنبيهات الصلاة" || true; sleep 4
scroll_tap "تجربة التنبيه" || true; sleep 2
adb shell dumpsys notification --noredact | grep -c "pkg=com.mas.alsalah" | sed 's/^/ALSALAH_NOTIFICATIONS=/'
adb shell cmd statusbar expand-notifications; sleep 2
shot 94-notification-shade
sleep 3
shot 95-notification-shade-later
adb shell cmd statusbar collapse > /dev/null 2>&1 || true
adb shell dumpsys notification --noredact | grep -m6 -E "pkg=com.mas.alsalah|android.title|channel=" || true
exit 0
