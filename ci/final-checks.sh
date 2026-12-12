#!/usr/bin/env bash
# Reader, khatma and delivery checks. Sourced from ci/nur-screens.sh so the
# helpers (shot, dump, has, tap_text, wait_for), the installed APK and the
# emulator state are already there.

PKG=com.mas.alsalah

tap_exact() {
  dump
  python3 - "$1" <<'PY' > /tmp/xy2.txt
import sys, re
import xml.etree.ElementTree as ET
want = sys.argv[1]
best = None
for n in ET.parse('/tmp/u.xml').iter('node'):
    if (n.get('text') or '') == want:
        m = re.findall(r'\d+', n.get('bounds'))
        x1, y1, x2, y2 = map(int, m)
        c = ((x1 + x2) // 2, (y1 + y2) // 2)
        if best is None or c[1] > best[1]:
            best = c
if best:
    print(best[0], best[1])
PY
  read -r X Y < /tmp/xy2.txt
  if [ -n "$X" ]; then adb shell input tap "$X" "$Y"; echo "tapped exact $1 at $X $Y"; else echo "not found exact: $1"; fi
}

reader_page() {
  dump
  grep -o 'text="صفحة [^"]*"' /tmp/u.xml | head -1
}

# Frames for twelve page turns, so the same yardstick can be applied to the new
# text pages and to the old page-image mushaf on this (GPU-less) emulator.
measure_paging() {
  label="$1"; target="$2"; out="$3"
  adb shell am force-stop $PKG > /dev/null 2>&1
  adb shell am start -n $PKG/.MainActivity --es open $target > /dev/null 2>&1
  sleep 8
  echo "$label start: $(reader_page)"
  adb shell dumpsys gfxinfo $PKG reset > /dev/null 2>&1
  START=$(date +%s%N)
  for i in $(seq 1 12); do
    adb shell input swipe 250 1200 950 1200 90
    sleep 0.25
  done
  END=$(date +%s%N)
  sleep 1
  adb shell dumpsys gfxinfo $PKG > "shots/gfxinfo-$out.txt" 2>&1
  echo "$label end: $(reader_page)"
  echo "$label elapsed ms: $(( (END - START) / 1000000 ))"
  grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile" "shots/gfxinfo-$out.txt"
}

echo "=== READER (design 2 text pages) ==="
for p in 1 2 293 552 604; do
  adb shell am force-stop $PKG > /dev/null 2>&1
  adb shell am start -n $PKG/.MainActivity --es open mushaf:$p > /dev/null 2>&1
  sleep 7
  shot 30-reader-page$p
  echo "reader page $p shows: $(reader_page)"
done

echo "=== PAGING: text pages vs the old page images ==="
measure_paging "TEXT" "mushaf:100" text
measure_paging "IMAGE" "mushaf-image:100" image

echo "=== KHATMA ==="
adb shell am force-stop $PKG > /dev/null 2>&1
adb shell am start -n $PKG/.MainActivity --es open khatma > /dev/null 2>&1
sleep 7
shot 40-khatma-setup
tap_exact "٣"
sleep 1
shot 41-khatma-months
tap_text "تغيير"
sleep 2
shot 42-khatma-time-dialog
adb shell input keyevent KEYCODE_BACK
sleep 1
tap_text "ابدأ الخطة"
sleep 3
shot 43-khatma-plan
adb shell run-as $PKG cat shared_prefs/khatma_plan.xml > shots/khatma-prefs-before.txt 2>&1
echo "--- plan after start ---"; cat shots/khatma-prefs-before.txt
tap_text "تم الورد"
sleep 2
shot 44-khatma-progress
adb shell run-as $PKG cat shared_prefs/khatma_plan.xml > shots/khatma-prefs-after.txt 2>&1
echo "--- plan after marking today ---"; cat shots/khatma-prefs-after.txt
echo "--- khatma alarm in the system scheduler ---"
adb shell dumpsys alarm > shots/alarm-dump.txt 2>&1
grep -B 2 -A 3 "KhatmaAlarmReceiver" shots/alarm-dump.txt | head -12
echo "=== PERSISTENCE AFTER RESTART ==="
adb shell am force-stop $PKG
sleep 1
adb shell am start -n $PKG/.MainActivity --es open khatma > /dev/null 2>&1
sleep 7
shot 46-khatma-after-restart
echo "after restart: $(dump; grep -o 'text="الختم [^"]*"' /tmp/u.xml | head -1)"

echo "=== TIMED REMINDER AT THE CHOSEN LOCAL TIME ==="
adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow > /dev/null 2>&1 || true
TODAY=$(( $(date +%s) / 86400 ))
H=$(date -d '+2 minutes' +%H); M=$(date -d '+2 minutes' +%M)
echo "emulator clock $(date '+%F %T %Z'), chosen reminder $H:$M"
cat > /tmp/khatma_plan.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="active" value="true" />
    <int name="months" value="3" />
    <long name="start" value="$TODAY" />
    <long name="end" value="$(( TODAY + 89 ))" />
    <int name="page" value="45" />
    <int name="hour" value="$(( 10#$H ))" />
    <int name="minute" value="$(( 10#$M ))" />
    <boolean name="remind" value="true" />
    <int name="done_days" value="3" />
    <int name="streak" value="2" />
    <int name="best" value="2" />
</map>
XML
adb shell am force-stop $PKG
adb shell "run-as $PKG sh -c 'cat > shared_prefs/khatma_plan.xml'" < /tmp/khatma_plan.xml
adb shell am start -n $PKG/.MainActivity --es open khatma > /dev/null 2>&1
sleep 7
shot 47-khatma-timed-plan
adb shell dumpsys alarm > shots/alarm-dump-timed.txt 2>&1
grep -A 4 "KhatmaAlarmReceiver" shots/alarm-dump-timed.txt | head -8
echo "waiting for the chosen time..."
sleep 150
adb shell dumpsys notification --noredact > shots/notification-after-fire.txt 2>&1
if grep -q "ورد الختم اليوم" shots/notification-after-fire.txt; then
  echo "REMINDER FIRED at the chosen local time"
else
  echo "REMINDER DID NOT FIRE"
fi
adb shell cmd statusbar expand-notifications > /dev/null 2>&1
sleep 2
shot 48-khatma-fired
adb shell cmd statusbar collapse > /dev/null 2>&1

echo "=== INSTALL OVER THE PREVIOUS BUILD ==="
curl -sSL --retry 3 -o /tmp/prior.apk "https://github.com/mas2026zoom-dotcom/-/releases/download/apk-latest/al-salah-debug.apk" || true
if [ -s /tmp/prior.apk ]; then
  adb uninstall $PKG > /dev/null 2>&1
  adb install /tmp/prior.apk > shots/install-prior.txt 2>&1
  echo "previous build: $(cat shots/install-prior.txt | tail -1)"
  adb shell dumpsys package $PKG | grep -E "versionCode|versionName" | head -2
  APK_FILE=apk/app-release.apk
  [ -f "$APK_FILE" ] || APK_FILE=apk/app-debug.apk
  echo "installing the exact delivered file: $APK_FILE"
  sha256sum "$APK_FILE" | tee shots/delivered-apk-sha256.txt
  adb install -r "$APK_FILE" > shots/install-over.txt 2>&1
  echo "update over it: $(cat shots/install-over.txt | tail -1)"
  adb shell dumpsys package $PKG | grep -E "versionCode|versionName" | head -2
  INSTALLED=$(adb shell pm path $PKG | head -1 | tr -d '\r' | sed 's/package://')
  echo "installed at: $INSTALLED"
  adb shell sha256sum "$INSTALLED" 2>/dev/null | tee shots/installed-apk-sha256.txt || true
else
  echo "could not fetch the previous APK for the install-over check"
fi
