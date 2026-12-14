#!/usr/bin/env bash
# Only run on a disposable GitHub-hosted runner. Never grant access to a physical device.
set -euo pipefail
[[ "${CI_RUNNER_TYPE:-}" == github-hosted ]]
export ANDROID_SERIAL=emulator-5554
image='system-images;android-30;default;x86_64'
sdkmanager "$image"
# avdmanager and emulator releases can use different default config roots.
export ANDROID_USER_HOME="$RUNNER_TEMP/android-user"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
avd_path="$ANDROID_AVD_HOME/actionhub.avd"
avdmanager create avd --name actionhub --package "$image" --path "$avd_path" --force <<< no
test -s "$avd_path/config.ini"
if [[ ! -s "$ANDROID_AVD_HOME/actionhub.ini" ]]; then
  printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-30\n' "$avd_path" > "$ANDROID_AVD_HOME/actionhub.ini"
fi
emulator -list-avds | grep -Fx actionhub
sudo chgrp "$(id -gn)" /dev/kvm
sudo chmod g+rw /dev/kvm
adb start-server
emulator -avd actionhub -port 5554 -no-window -no-boot-anim -no-audio \
  -gpu swiftshader_indirect -no-snapshot -accel on -camera-back none -camera-front none \
  > "$RUNNER_TEMP/emulator.log" 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for attempt in {1..120}; do
  if ! kill -0 "$pid" 2>/dev/null; then
    tail -40 "$RUNNER_TEMP/emulator.log"
    exit 1
  fi
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; then
    break
  fi
  sleep 2
done
[[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant dev.actionhub android.permission.RECORD_AUDIO
# The summary also checks per-test status codes. adb can exit zero after a failed assertion.
timeout 10m adb shell am instrument -w -r -e sleepTest true \
  dev.actionhub.test/androidx.test.runner.AndroidJUnitRunner | tee instrumentation.log
