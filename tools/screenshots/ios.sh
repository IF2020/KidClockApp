#!/bin/bash
# Captures MoonRise screenshots in the iOS Simulator (macOS + Xcode). Usage: tools/screenshots/ios.sh [out-dir]
set -euo pipefail
OUT="${1:-screenshots/ios}"
mkdir -p "$OUT"
SCENES="${SCENES:-home receipt sounds picker display night warmup morph sun}"
# Looks to capture as well (see DesignStyle), each with its home, night, warm-up and sun screens.
STYLES="${STYLES:-storybook dial sky buddy clock}"
STYLE_SCENES="${STYLE_SCENES:-home display night warmup sun demo}"

xcodebuild build -project KidClockApp.xcodeproj -scheme KidClockApp -configuration Debug \
  -destination 'generic/platform=iOS Simulator' -derivedDataPath build/ios CODE_SIGNING_ALLOWED=NO -quiet
APP=build/ios/Build/Products/Debug-iphonesimulator/KidClockApp.app

# CHARGING=true captures the lively screens shown while charging.
EXTRA=""; SUFFIX=""
if [ "${CHARGING:-}" = true ]; then EXTRA="-MRCharging YES"; SUFFIX="-lively"; fi

shoot() { # $1 = device name pattern, $2 = file prefix
  local udid
  udid=$(xcrun simctl list devices available -j | python3 -c "
import json,sys,re
d=json.load(sys.stdin)['devices']
ios=[k for k in d if 'iOS' in k]; ios.sort(key=lambda k:[int(x) for x in re.findall(r'\d+',k)])
for k in reversed(ios):
    for dev in d[k]:
        if re.fullmatch(sys.argv[1], dev['name']): print(dev['udid']); sys.exit()
" "$1")
  if [ -z "$udid" ]; then echo "No simulator matching $1"; return 0; fi
  echo "Using $1 -> $udid"
  xcrun simctl boot "$udid" || true
  xcrun simctl bootstatus "$udid" -b
  xcrun simctl ui "$udid" appearance dark || true
  xcrun simctl status_bar "$udid" override --time "9:41" --dataNetwork wifi --wifiMode active --wifiBars 3 \
    --cellularMode active --cellularBars 4 --batteryState charged --batteryLevel 100 || true
  xcrun simctl install "$udid" "$APP"
  for s in $SCENES; do
    xcrun simctl terminate "$udid" com.kidclock.moonrise 2>/dev/null || true
    xcrun simctl launch "$udid" com.kidclock.moonrise -MRScene "$s" $EXTRA
    sleep "${WAIT:-8}"
    xcrun simctl io "$udid" screenshot "$OUT/$2-$s$SUFFIX.png"
  done
  for st in $STYLES; do
    for s in $STYLE_SCENES; do
      xcrun simctl terminate "$udid" com.kidclock.moonrise 2>/dev/null || true
      xcrun simctl launch "$udid" com.kidclock.moonrise -MRScene "$s" -MRStyle "$st" $EXTRA
      sleep 5
      xcrun simctl io "$udid" screenshot "$OUT/$2-$st-$s$SUFFIX.png"
    done
  done
  xcrun simctl shutdown "$udid" || true
}

shoot 'iPhone 1[6-9] Pro Max' iphone
shoot 'iPad Pro 13-inch.*' ipad
ls -la "$OUT"
