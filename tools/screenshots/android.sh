#!/bin/bash
# Captures MoonRise screenshots on a running Android emulator/device. Usage: tools/screenshots/android.sh apk [out-dir] [prefix]
set -euo pipefail
APK="$1"; OUT="${2:-screenshots/android}"; PREFIX="${3:-phone}"
mkdir -p "$OUT"
SCENES="${SCENES:-home receipt sounds picker display night warmup morph sun}"
# Looks to capture as well (see DesignStyle), each with its home, night, warm-up and sun screens.
STYLES="${STYLES:-storybook dial sky buddy clock}"
STYLE_SCENES="${STYLE_SCENES:-home display night warmup sun demo}"

# CHARGING=true captures the lively screens shown while charging.
EXTRA=""; SUFFIX=""
if [ "${CHARGING:-}" = true ]; then EXTRA="--ez charging true"; SUFFIX="-lively"; fi

adb install -r "$APK"
# Clean status bar: demo mode with a fixed clock and full battery.
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
adb shell cmd uimode night yes || true
# A slow emulator can show "Pixel Launcher isn't responding" over the app: never show those, and close any already up.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb shell am force-stop com.google.android.apps.nexuslauncher || true
# Skip the one-time "Viewing full screen" hint that covers the sleep screen.
adb shell settings put secure immersive_mode_confirmations confirmed

for s in $SCENES; do
  adb shell am force-stop com.kidclock.moonrise
  adb shell am start -W -n com.kidclock.moonrise/.MainActivity --es scene "$s" $EXTRA
  sleep 6
  adb exec-out screencap -p > "$OUT/$PREFIX-$s$SUFFIX.png"
done
for st in $STYLES; do
  for s in $STYLE_SCENES; do
    adb shell am force-stop com.kidclock.moonrise
    adb shell am start -W -n com.kidclock.moonrise/.MainActivity --es scene "$s" --es style "$st" $EXTRA
    sleep 5
    adb exec-out screencap -p > "$OUT/$PREFIX-$st-$s$SUFFIX.png"
  done
done
ls -la "$OUT"
