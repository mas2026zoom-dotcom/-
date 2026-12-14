#!/usr/bin/env bash
# Install-over proof for the launcher icon change (CI only).
# Installs the build the owner already has (3.2.1), reads its version and takes
# the launcher, then installs 3.2.2 over it WITHOUT uninstalling. If the signing
# key differed, adb would refuse with INSTALL_FAILED_UPDATE_INCOMPATIBLE.
set -uo pipefail
PKG=com.mas.alsalah
OLD=$(ls apk/*.apk | head -1)
NEW=$(ls apknew/*.apk | head -1)
mkdir -p shots

shot() { adb exec-out screencap -p > "shots/$1.png"; }
ver() { adb shell dumpsys package "$PKG" | grep -E "versionCode|versionName" | head -2; }

echo "== waiting for device"; adb wait-for-device; sleep 5
echo "== installing the delivered build: $OLD"
adb install -r "$OLD" || { echo "RESULT: could not install the delivered build"; exit 1; }
echo "== before"; ver
adb shell input keyevent KEYCODE_HOME; sleep 10; shot 01-launcher-3.2.1
adb shell input swipe 540 2000 540 700 300; sleep 6; shot 02-drawer-3.2.1
adb shell input keyevent KEYCODE_HOME; sleep 4

echo "== installing 3.2.2 OVER it, no uninstall: $NEW"
if adb install -r "$NEW"; then
  echo "RESULT: install-over SUCCEEDED"
else
  echo "RESULT: install-over FAILED (signature or downgrade)"; exit 1
fi
echo "== after"; ver
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell input keyevent KEYCODE_HOME; sleep 10; shot 03-launcher-3.2.2
adb shell input swipe 540 2000 540 700 300; sleep 6; shot 04-drawer-3.2.2
adb shell input keyevent KEYCODE_HOME; sleep 3
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 12
shot 05-app-open-3.2.2
echo "== done"
