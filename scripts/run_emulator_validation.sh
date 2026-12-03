#!/usr/bin/env bash
set -uo pipefail

APP_DIR="${1:?Android project directory required}"
RESULTS="${APP_DIR}/app/build/bozer-results"
mkdir -p "$RESULTS"
cd "$APP_DIR" || exit 2

# Keep the whole validation in one shell: the emulator runner executes each
# workflow script line separately, so cwd and shell variables must not leak.
adb logcat -c
./gradlew --no-daemon --stacktrace connectedDebugAndroidTest > "$RESULTS/instrumented-tests.log" 2>&1
TEST_RESULT=$?

adb shell am force-stop com.bozer.ai >/dev/null 2>&1 || true
# Launch the concrete activity declared by the generated BOZER manifest.
adb shell am start -W -n com.bozer.ai/com.example.llama.MainActivity > "$RESULTS/launch.txt" 2>&1 || true
sleep 12
adb shell dumpsys activity activities > "$RESULTS/activities.txt" 2>&1 || true
PID="$(adb shell pidof com.bozer.ai | tr -d '\r' | xargs)"
if [ -z "$PID" ]; then
  echo "BOZER launcher activity did not remain running." >> "$RESULTS/instrumented-tests.log"
  TEST_RESULT=1
fi

adb logcat -d -v time -s BOZER_E2E:I BOZER_PERF:I BOZER_BRAIN:I BOZER_ACTION_TEST:I BOZER_CHAT:E AndroidRuntime:E > "$RESULTS/logcat.txt" 2>&1 || true
if grep -Eq 'FATAL EXCEPTION|E/AndroidRuntime|Process: com[.]bozer[.]ai' "$RESULTS/logcat.txt" && [ "$TEST_RESULT" -eq 0 ]; then
  TEST_RESULT=1
fi
adb exec-out screencap -p > "$RESULTS/screenshot.png" 2>/dev/null || true
APK="$APP_DIR/app/build/outputs/apk/debug/app-debug.apk"
if [ -s "$APK" ]; then
  sha256sum "$APK" | tee "$APP_DIR/app/build/bozer-apk.sha256"
fi
echo "emulator_pid=$PID test_result=$TEST_RESULT"
exit "$TEST_RESULT"
