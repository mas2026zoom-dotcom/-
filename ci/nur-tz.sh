#!/usr/bin/env bash
# Timezone + alert proof for the «نور» home prayer rail (CI only).
# 1. device zone = Africa/Cairo, app restarted, home must show Cairo wall-clock times
# 2. clock pinned a few minutes before Dhuhr, so the scheduled alert must fire at that local time
mkdir -p shots
exec > >(tee shots/log.txt) 2>&1
set -x
PKG=com.mas.alsalah
shot() { adb exec-out screencap -p > "shots/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1; }
rail_text() { dump; grep -o 'text="[^"]*"' /tmp/u.xml | sed -n 1,60p; }

adb wait-for-device
adb root > /dev/null 2>&1 || true
sleep 3
adb wait-for-device
adb shell "setprop persist.sys.locale ar-EG" || true
adb shell "setprop persist.sys.language ar" || true
adb shell "setprop persist.sys.country EG" || true
adb shell "setprop persist.sys.timezone Africa/Cairo" || true
adb shell stop || true
sleep 2
adb shell start || true
sleep 45
adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
echo "--- device zone and clock after restart ---"
adb shell "getprop persist.sys.timezone; date; date +%z; date -u"
if ! adb shell "date +%z" | grep -q "+0200"; then
  echo "TZ: property did not take effect, retrying as root"
  adb shell "su 0 setprop persist.sys.timezone Africa/Cairo" || true
  sleep 3
  adb shell "am broadcast -a android.intent.action.TIMEZONE_CHANGED" || true
  sleep 3
  adb shell "date; date +%z"
fi

adb install -r apk/app-debug.apk || exit 1
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p || true; done
adb shell cmd appops set $PKG SCHEDULE_EXACT_ALARM allow || true
adb shell cmd uimode night yes || true

# Saved city: Rosetta (رشيد), Beheira. No GPS at all in this run, so the saved city is the
# only source of the prayer times, and the rail can only come from the app's own calculation.
SAVED_LOCATION_PB="ChUKCGxhdGl0dWRlEgk5K/aX3ZNnP0AKFgoJbG9uZ2l0dWRlEgk50NVW7C9rPkAKIwoEY2l0eRIbKhnYsdi02YrYr9iMINin2YTYqNit2YrYsdip"
adb shell am force-stop $PKG
adb shell "run-as $PKG mkdir -p files/datastore"
echo "$SAVED_LOCATION_PB" | adb shell "run-as $PKG sh -c 'base64 -d > files/datastore/al_salah_settings.preferences_pb'"

# Pin the device clock to 11:48 Cairo wall clock (09:48 UTC) so Dhuhr (11:53 local) is five
# minutes out and the alert lands inside this run.
adb shell "date -u 121209482026.00" || adb shell "su 0 date -u 121209482026.00" || true
echo "--- clock after pin ---"
adb shell "date; date +%z; date -u"

adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
sleep 14
echo "--- home rail text ---"
rail_text
shot 01-home-tz
echo "--- scheduled alarm ---"
adb shell dumpsys alarm | grep -i -B3 -A8 "$PKG" | head -60

# Dhuhr at-prayer alert should fire at 11:53 local; wait past it.
sleep 330
echo "--- clock when checking for the alert ---"
adb shell "date; date +%z"
adb shell cmd statusbar expand-notifications || true
sleep 3
shot 02-notification-shade
echo "--- notifications for the app ---"
adb shell dumpsys notification --noredact | grep -i -A30 "$PKG" | head -120
echo "--- logcat ---"
adb shell logcat -d -t 400 | grep -i -E "$PKG|PrayerAlarm|AlarmManager.*$PKG" | tail -60 || true
adb shell cmd statusbar collapse || true
sleep 2
shot 03-home-after-alert
rail_text
exit 0
