#!/bin/bash
# Template for emulator_test. Starts an emulator, installs the app and its test
# app, and runs the instrumentation.

set -euo pipefail

readonly aapt2="$PWD/%{aapt2}"
readonly adb_bin="$PWD/%{adb}"
readonly app="$PWD/%{app}"
readonly test_app="$PWD/%{test_app}"
readonly emulator="$PWD/%{emulator}"
readonly image_dir="$(dirname "$PWD/%{image_properties}")"
readonly instrumentation="%{instrumentation}"

fail() {
  echo "FAILED: $*" >&2
  if [[ -f "${log:-}" ]]; then
    echo "--- End of the emulator log:" >&2
    tail -n 50 "$log" >&2
  fi
  exit 1
}

if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
  fail "The emulator needs KVM, but /dev/kvm is missing or not accessible."
fi

# Use a private adb server and home, to leave the developer's own alone.
readonly port=5584
readonly log="$TEST_TMPDIR/emulator.log"
export HOME="$TEST_TMPDIR/home"
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$TEST_TMPDIR/avd"
export ANDROID_ADB_SERVER_PORT=5047
mkdir -p "$ANDROID_USER_HOME" "$ANDROID_AVD_HOME/test.avd"

# The emulator refuses to start without an SDK that has these directories, but
# does not need anything in them.
export ANDROID_HOME="$TEST_TMPDIR/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
mkdir -p "$ANDROID_HOME/platforms" "$ANDROID_HOME/platform-tools"

adb() { "$adb_bin" -s "emulator-$port" "$@"; }

emulator_pid=
cleanup() {
  if [[ -n "$emulator_pid" ]]; then
    adb emu kill >/dev/null 2>&1 || true
    for _ in {1..10}; do
      kill -0 "$emulator_pid" 2>/dev/null || break
      sleep 1
    done
    kill -9 "$emulator_pid" 2>/dev/null || true
  fi
  "$adb_bin" kill-server >/dev/null 2>&1 || true
}
trap cleanup EXIT

cat >"$ANDROID_AVD_HOME/test.ini" <<INI
path=$ANDROID_AVD_HOME/test.avd
target=android-30
INI
cat >"$ANDROID_AVD_HOME/test.avd/config.ini" <<INI
abi.type=x86_64
disk.dataPartition.size=2048M
hw.cpu.arch=x86_64
hw.cpu.ncore=4
hw.lcd.density=320
hw.lcd.height=1280
hw.lcd.width=720
hw.ramSize=2048
image.sysdir.1=$image_dir/
tag.id=default
target=android-30
INI

"$adb_bin" start-server
"$emulator" -avd test -port "$port" -accel on -gpu swiftshader_indirect \
  -no-window -no-audio -no-boot-anim -no-metrics -no-snapshot \
  >"$log" 2>&1 &
emulator_pid=$!

echo "Waiting for the emulator to start..."
until [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do
  kill -0 "$emulator_pid" 2>/dev/null || fail "The emulator stopped."
  sleep 2
done
echo "The emulator started after $SECONDS seconds."

adb install -t "$app" || fail "Could not install the app."
adb install -t "$test_app" || fail "Could not install the test app."

readonly package="$("$aapt2" dump packagename "$test_app")"
output="$(adb shell am instrument -w -r "$package/$instrumentation" 2>&1 | tr -d '\r')"
echo "$output"

# "am instrument" succeeds even if the test crashes, so check for RESULT_OK (-1).
if ! grep -qx 'INSTRUMENTATION_CODE: -1' <<<"$output"; then
  adb logcat -d -b crash >&2 || true
  fail "The instrumentation did not finish with RESULT_OK."
fi
echo PASSED
