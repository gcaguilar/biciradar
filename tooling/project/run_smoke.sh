#!/usr/bin/env bash

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
TARGET="${1:-}"
OVERRIDE="${2:-}"
RESOLVE_DESTINATION="$ROOT_DIR/tooling/generic-mobile-ci/resolve_xcode_destination.sh"

if [[ -z "${ANDROID_HOME:-}" && -z "${ANDROID_SDK_ROOT:-}" && -d "$HOME/Android/Sdk" ]]; then
  export ANDROID_HOME="$HOME/Android/Sdk"
fi

usage() {
  cat <<'EOF'
Usage:
  run_smoke.sh android-assistant [device-id]
  run_smoke.sh wear [device-id]
  run_smoke.sh ios [destination]
  run_smoke.sh watchos [destination]

Wear OS uses WEAR_CITY (default: madrid) to seed a city through the debug-only
receiver before running maestro/wear/smoke.yaml on the selected device.
EOF
}

if [[ -z "$TARGET" ]]; then
  usage >&2
  exit 1
fi

cd "$ROOT_DIR"

case "$TARGET" in
  android-assistant)
    device_id="${OVERRIDE:-emulator-5554}"
    locale="${MAESTRO_LOCALE:-es}"
    params_file="$ROOT_DIR/build/maestro/params-${locale}.env"
    python3 "$ROOT_DIR/tooling/project/maestro_i18n.py" \
      --locale "$locale" \
      --out "$params_file"
    env_args=()
    while IFS= read -r line; do
      [[ -z "$line" || "$line" == \#* ]] && continue
      env_args+=(-e "$line")
    done < "$params_file"
    ./gradlew :androidApp:installPlaystoreDebug
    maestro --device "$device_id" test "${env_args[@]}" maestro/android/assistant-smoke.yaml
    ;;
  wear)
    device_id="${OVERRIDE:-emulator-5556}"
    city="${WEAR_CITY:-madrid}"
    adb -s "$device_id" wait-for-device
    ./gradlew :wearApp:assemblePlaystoreDebug
    adb -s "$device_id" install -r \
      "$ROOT_DIR/wearApp/build/outputs/apk/playstore/debug/wearApp-playstore-debug.apk"
    adb -s "$device_id" shell pm clear com.gcaguilar.biciradar
    adb -s "$device_id" shell pm grant com.gcaguilar.biciradar \
      android.permission.ACCESS_FINE_LOCATION || true
    adb -s "$device_id" shell pm grant com.gcaguilar.biciradar \
      android.permission.ACCESS_COARSE_LOCATION || true
    adb -s "$device_id" shell pm grant com.gcaguilar.biciradar \
      android.permission.POST_NOTIFICATIONS || true
    adb -s "$device_id" shell am broadcast \
      -f 0x01000000 \
      -n com.gcaguilar.biciradar/.wear.WearDebugTestReceiver \
      -a com.gcaguilar.biciradar.wear.debug.SET_CITY \
      --es city_id "$city" >/dev/null
    case "$city" in
      madrid)
        geo_longitude="-3.7038"
        geo_latitude="40.4168"
        ;;
      zaragoza)
        geo_longitude="-0.8891"
        geo_latitude="41.6488"
        ;;
      *)
        geo_longitude=""
        geo_latitude=""
        ;;
    esac
    if [[ -n "$geo_longitude" && -n "$geo_latitude" ]]; then
      adb -s "$device_id" emu geo fix "$geo_longitude" "$geo_latitude" >/dev/null 2>&1 || true
    fi
    adb -s "$device_id" shell settings put global stay_on_while_plugged_in 7 >/dev/null 2>&1 || true
    adb -s "$device_id" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    maestro --device "$device_id" test "$ROOT_DIR/maestro/wear/smoke.yaml"
    ;;
  ios)
    destination="${OVERRIDE:-$($RESOLVE_DESTINATION ios)}"
    xcodebuild \
      -project apple/BiciRadar.xcodeproj \
      -scheme BiciRadar \
      -destination "$destination" \
      test
    ;;
  watchos)
    destination="${OVERRIDE:-$($RESOLVE_DESTINATION watchos)}"
    xcodebuild \
      -project apple/BiciRadar.xcodeproj \
      -scheme BiciRadarWatch \
      -sdk watchsimulator \
      -destination "$destination" \
      test
    ;;
  *)
    usage >&2
    exit 1
    ;;
esac
