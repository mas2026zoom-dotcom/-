#!/usr/bin/env bash
# Tap the first UI node matching a resource-id suffix, content description or
# exact text. Usage: bash ci/tap-id.sh <target>
TARGET="$1"
adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
COORDS=$(python3 ci/ui_tap.py "$TARGET" /tmp/u.xml)
if [ -z "$COORDS" ]; then
  echo "not found: $TARGET"
  exit 1
fi
adb shell input tap $COORDS
echo "tapped $TARGET at $COORDS"
