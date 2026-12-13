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

echo "=== READER: pages must report PAGE_FITS, never PAGE_OVERFLOW ==="
for p in 1 2 293 552 604; do
  adb shell am force-stop $PKG > /dev/null 2>&1
  adb shell logcat -c > /dev/null 2>&1
  adb shell am start -n $PKG/.MainActivity --es open mushaf:$p > /dev/null 2>&1
  sleep 8
  shot 30-reader-page$p
  adb shell input swipe 540 1800 540 900 300
  sleep 2
  shot 30-reader-page$p-end
  adb shell logcat -d -s QuranPage:* > shots/logcat-page$p.txt 2>&1
  echo "page $p: $(grep -E 'PAGE_(FITS|OVERFLOW)' shots/logcat-page$p.txt | tail -1)"
done

echo "=== CORPUS CHECK ON THIS VIEWPORT ==="
adb shell am force-stop $PKG > /dev/null 2>&1
adb shell logcat -c > /dev/null 2>&1
adb shell am start -n $PKG/.MainActivity --es open mushaf:1 --es checkLayout 1 > /dev/null 2>&1
# The check walks all 604 pages; on a slow emulator it needs longer than a fixed sleep.
for i in $(seq 1 30); do
  sleep 5
  adb shell logcat -d -s QuranLayout:* > shots/layout-check.txt 2>&1
  grep -q LAYOUT_CHECK shots/layout-check.txt && break
done
cat shots/layout-check.txt
grep -q "LAYOUT_CHECK" shots/layout-check.txt && echo "corpus check ran" || echo "corpus check did not run"

echo "=== ENLARGED TYPE: the last word must still be reachable ==="
for p in 552 604; do
  adb shell am force-stop $PKG > /dev/null 2>&1
  adb shell am start -n $PKG/.MainActivity --es open mushaf:$p > /dev/null 2>&1
  sleep 7
  tap_exact "+"; sleep 1; tap_exact "+"; sleep 1; tap_exact "+"; sleep 2
  shot 32-reader-page$p-enlarged-top
  for i in 1 2 3 4 5 6; do adb shell input swipe 540 1700 540 700 250; sleep 1; done
  shot 32-reader-page$p-enlarged-end
done

echo "=== PAGING ==="
adb shell am force-stop $PKG > /dev/null 2>&1
adb shell am start -n $PKG/.MainActivity --es open mushaf:100 > /dev/null 2>&1
sleep 8
echo "start page: $(reader_page)"
adb shell dumpsys gfxinfo $PKG reset > /dev/null 2>&1
for i in $(seq 1 12); do adb shell input swipe 250 1200 950 1200 90; sleep 0.25; done
sleep 1
adb shell dumpsys gfxinfo $PKG > shots/gfxinfo-text.txt 2>&1
echo "end page: $(reader_page)"
grep -E "Total frames rendered|50th percentile|90th percentile" shots/gfxinfo-text.txt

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

# A target that exists in the dump but sits outside the visible area cannot be
# tapped, and this screen scrolls, so scroll until the control is really on screen.
SCREEN_H=$(adb shell wm size | tr -d '\r' | sed 's/.*[^0-9]\([0-9]\{3,\}\)$/\1/')
tap_on_screen() {
  want="$1"
  for i in $(seq 1 6); do
    dump
    python3 - "$want" "$SCREEN_H" <<'PY' > /tmp/xy3.txt
import sys, re
import xml.etree.ElementTree as ET
want = sys.argv[1]
h = int(sys.argv[2] or 0)
best = None
for n in ET.parse('/tmp/u.xml').iter('node'):
    t = (n.get('text') or '')
    if want in t:
        b = list(map(int, re.findall(r'\d+', n.get('bounds') or '')))
        if len(b) == 4 and b[1] >= 0 and (h == 0 or b[3] <= h - 40) and b[3] > b[1]:
            c = ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
            if best is None or c[1] > best[1]:
                best = c
print(best[0] if best else '', best[1] if best else '')
PY
    read -r X Y < /tmp/xy3.txt
    if [ -n "$X" ]; then adb shell input tap "$X" "$Y"; echo "tapped $want at $X $Y (dump $i)"; return 0; fi
    adb shell input swipe 540 1700 540 900 300; sleep 2
  done
  echo "still off screen after scrolling: $want"; return 1
}

echo "=== REMINDER AT A USER-CHOSEN TIME 07:03 (Africa/Cairo) ==="
adb shell setprop persist.sys.timezone Africa/Cairo > /dev/null 2>&1
# The app asks for "Alarms & reminders" (SCHEDULE_EXACT_ALARM); this grants what the
# reader would grant in Settings, so the reminder can be exact instead of windowed.
adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow > /dev/null 2>&1
echo "exact alarm appop: $(adb shell appops get $PKG SCHEDULE_EXACT_ALARM | tr -d '\r')"
echo "device zone: $(adb shell getprop persist.sys.timezone | tr -d '\r'), clock: $(adb shell date | tr -d '\r')"
adb shell am force-stop $PKG
adb shell logcat -c > /dev/null 2>&1
adb shell am start -n $PKG/.MainActivity --es open khatma > /dev/null 2>&1
sleep 8
# The plan made above is live, so the reader's own control changes its time.
# Set the time through the dialog, verify it on the plan card, and retry the whole
# dialog when the typed digits did not land: the platform picker swaps its field
# ids when it switches between the clock face and text entry.
set_picked_time() {
  for attempt in 1 2 3; do
    tap_on_screen "تغيير الوقت" || return 1
    sleep 3
    dump; cp /tmp/u.xml "shots/dialog-time-$attempt.xml"
    echo "--- dialog ids (attempt $attempt) ---"; grep -o 'resource-id="[^"]*"' /tmp/u.xml | sort -u | tr '\n' ' '; echo
    bash ci/tap-id.sh toggle_mode > /dev/null 2>&1 || true; sleep 2
    bash ci/tap-id.sh input_hour || bash ci/tap-id.sh hours || echo "hour field not found"
    sleep 1
    adb shell input keyevent KEYCODE_MOVE_END; adb shell input keyevent 67; adb shell input keyevent 67
    adb shell input text "07"; sleep 1
    bash ci/tap-id.sh input_minute || bash ci/tap-id.sh minutes || echo "minute field not found"
    sleep 1
    adb shell input keyevent KEYCODE_MOVE_END; adb shell input keyevent 67; adb shell input keyevent 67
    adb shell input text "03"; sleep 1
    dump; echo "--- dialog after typing (attempt $attempt) ---"; grep -o 'text="[^"]*"' /tmp/u.xml | sed -n 1,12p | tr '\n' ' '; echo
    bash ci/tap-id.sh am_label > /dev/null 2>&1 || true; sleep 1
    bash ci/tap-id.sh button1 || tap_text "حسنًا" || echo "no OK button"
    sleep 3
    shot "49-khatma-time-0703-attempt$attempt"
    dump; echo "--- reminder card after the change ---"; grep -o 'text="[^"]*"' /tmp/u.xml | grep -E 'في |التذكير' | head -4
    if grep -q 'text="في ٧:٠٣' /tmp/u.xml || grep -q 'text="في ٠٧:٠٣' /tmp/u.xml; then
      echo "CARD_SHOWS_PICKED_TIME 07:03 (attempt $attempt)"
      return 0
    fi
    echo "CARD_SHOWS_WRONG_TIME (attempt $attempt)"
  done
  echo "COULD_NOT_SET_THE_PICKED_TIME"
  return 1
}
set_picked_time
shot 49-khatma-time-0703
echo "PICKED_TIME 07:03 set through the dialog"
adb shell logcat -d -s Khatma:* > shots/logcat-scheduled-0703.txt 2>&1
echo "--- scheduled from the picked time ---"; grep REMINDER_SCHEDULED shots/logcat-scheduled-0703.txt | tail -2
SCHED=$(grep REMINDER_SCHEDULED shots/logcat-scheduled-0703.txt | tail -1)
case "$SCHED" in *"at=7:3"*) echo "SCHEDULED_AT_PICKED_TIME 7:3";; *) echo "SCHEDULED_AT_WRONG_TIME";; esac
echo "--- survives a restart ---"
adb shell am force-stop $PKG; sleep 1
adb shell logcat -c > /dev/null 2>&1
adb shell am start -n $PKG/.MainActivity --es open khatma > /dev/null 2>&1
sleep 8
shot 51-khatma-0703-after-restart
adb shell logcat -d -s Khatma:* > shots/logcat-after-restart.txt 2>&1
grep REMINDER_SCHEDULED shots/logcat-after-restart.txt | tail -2
RESCHED=$(grep REMINDER_SCHEDULED shots/logcat-after-restart.txt | tail -1)
case "$RESCHED" in *"at=7:3"*) echo "SURVIVED_RESTART at=7:3";; *) echo "DID_NOT_SURVIVE_RESTART";; esac
echo "--- move the clock to 07:01 and let 07:03 arrive ---"
adb shell date 121307012026.00 > /dev/null 2>&1
echo "device clock now: $(adb shell date | tr -d '\r')"
adb shell logcat -c > /dev/null 2>&1
adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
sleep 5
adb shell dumpsys alarm > shots/alarm-dump-0703.txt 2>&1
echo "--- pending khatma alarm at 07:01 ---"; grep -A 2 "KhatmaAlarmReceiver" shots/alarm-dump-0703.txt | head -4
sleep 60
echo "device clock at the 07:02 check: $(adb shell date | tr -d '\r')"
adb shell dumpsys notification --noredact > shots/notification-0702.txt 2>&1
if grep -q "ورد الختم اليوم" shots/notification-0702.txt; then echo "EARLY_FIRE notification already there at 07:02"; else echo "NO_EARLY_FIRE no khatma notification at 07:02"; fi
adb shell dumpsys alarm > shots/alarm-dump-0702.txt 2>&1
echo "--- pending khatma alarm at 07:02 ---"; grep -A 2 "KhatmaAlarmReceiver" shots/alarm-dump-0702.txt | head -4
sleep 240
echo "device clock at check: $(adb shell date | tr -d '\r')"
adb shell logcat -d -s Khatma:* > shots/logcat-reminder-0703.txt 2>&1
grep -E "REMINDER_(SCHEDULED|FIRED|POSTED)" shots/logcat-reminder-0703.txt || echo "no reminder in logcat"
FIRELINE=$(grep REMINDER_FIRED shots/logcat-reminder-0703.txt | tail -1)
echo "FIRED line: $FIRELINE"
case "$FIRELINE" in *" 07:03:"*) echo "FIRED_AT_PICKED_TIME 07:03";; *) echo "FIRED_AT_WRONG_TIME";; esac
POSTLINE=$(grep REMINDER_POSTED shots/logcat-reminder-0703.txt | tail -1)
echo "POSTED line: $POSTLINE"
adb shell dumpsys notification --noredact > shots/notification-0703.txt 2>&1
grep -A 12 "ورد الختم اليوم" shots/notification-0703.txt | grep -E "when=|android.title" | head -3
if grep -q "ورد الختم اليوم" shots/notification-0703.txt; then
  echo "REMINDER CONFIRMED: notification present"
  grep -A 3 "ورد الختم اليوم" shots/notification-0703.txt | head -6
  adb shell cmd statusbar expand-notifications > /dev/null 2>&1
  sleep 3
  shot 52-khatma-fired-0703
  adb shell cmd statusbar collapse > /dev/null 2>&1
else
  echo "REMINDER MISSING: no khatma notification"
fi
adb shell dumpsys alarm > shots/alarm-dump-after-0703.txt 2>&1
echo "--- khatma alarm after 07:03 ---"; grep -A 2 "KhatmaAlarmReceiver" shots/alarm-dump-after-0703.txt | head -4 || echo "no pending khatma alarm"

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
