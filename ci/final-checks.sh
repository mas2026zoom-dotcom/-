#!/usr/bin/env bash
# Reader and khatma checks, sourced from ci/nur-screens.sh so the helpers
# (shot, dump, has, tap_text, wait_for) and the installed APK are already there.
# Proves: the text mushaf pages render, paging advances, the khatma plan is
# created and stored, progress and badges move, and the daily reminder is really
# scheduled at the chosen local time and posts its notification.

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

page_label() {
  dump
  grep -o 'text="صفحة [^"]*"' /tmp/u.xml | head -1
}

echo "=== READER (design 2 text pages) ==="
for p in 1 2 293 552 604; do
  adb shell am start -S -n $PKG/.MainActivity --es open mushaf:$p > /dev/null 2>&1
  sleep 6
  shot 30-reader-page$p
  echo "reader page $p label: $(page_label)"
done

echo "=== PAGING SMOOTHNESS ==="
adb shell am start -S -n $PKG/.MainActivity --es open mushaf:100 > /dev/null 2>&1
sleep 6
adb shell dumpsys gfxinfo $PKG reset > /dev/null 2>&1
for i in $(seq 1 12); do
  adb shell input swipe 250 1200 950 1200 90
  sleep 0.3
done
sleep 1
adb shell dumpsys gfxinfo $PKG > shots/gfxinfo-paging.txt 2>&1
echo "page after swipes: $(page_label)"
grep -A 4 "Total frames rendered" shots/gfxinfo-paging.txt | head -12

echo "=== KHATMA ==="
adb shell am start -S -n $PKG/.MainActivity --es open khatma > /dev/null 2>&1
sleep 6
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
echo "--- plan prefs ---"; cat shots/khatma-prefs-before.txt
echo "--- scheduled alarm ---"
adb shell dumpsys alarm | grep -i -A 3 "com.mas.alsalah" | grep -i -E "khatma|RTC_WAKEUP|when" | head -12 > shots/alarm-schedule.txt
cat shots/alarm-schedule.txt
tap_text "تم الورد"
sleep 2
shot 44-khatma-progress
adb shell run-as $PKG cat shared_prefs/khatma_plan.xml > shots/khatma-prefs-after.txt 2>&1
echo "--- after marking today ---"; cat shots/khatma-prefs-after.txt
echo "--- fire the reminder receiver ---"
adb shell am broadcast -n $PKG/.KhatmaAlarmReceiver > /dev/null 2>&1
sleep 3
adb shell dumpsys notification --noredact > shots/notifications.txt 2>&1
grep -i -E "khatma|ورد الختم|ورد اليوم" shots/notifications.txt | head -10
adb shell cmd statusbar expand-notifications > /dev/null 2>&1
sleep 2
shot 45-khatma-notification
adb shell cmd statusbar collapse > /dev/null 2>&1
sleep 1
echo "=== PERSISTENCE AFTER RESTART ==="
adb shell am force-stop $PKG
sleep 1
adb shell am start -n $PKG/.MainActivity --es open khatma > /dev/null 2>&1
sleep 6
shot 46-khatma-after-restart
echo "label after restart: $(dump; grep -o 'text="الختم [^"]*"' /tmp/u.xml | head -1)"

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
adb shell dumpsys alarm > shots/alarm-dump.txt 2>&1
grep -n "KhatmaAlarmReceiver" shots/alarm-dump.txt | head -5
grep -A 6 "KhatmaAlarmReceiver" shots/alarm-dump.txt | grep -E "when|RTC" | head -5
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
