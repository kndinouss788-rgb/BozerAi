#!/usr/bin/env bash
set -uo pipefail

APP_DIR="${1:?Android project directory required}"
RESULTS="${APP_DIR}/app/build/bozer-results"
mkdir -p "$RESULTS"
cd "$APP_DIR" || exit 2

# Keep the whole validation in one shell: the emulator runner executes each
# workflow script line separately, so cwd and shell variables must not leak.
APK="$APP_DIR/app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK" ]; then
  echo "Installable debug APK is missing: $APK" | tee "$RESULTS/install.txt"
  exit 2
fi

# The earlier build step only creates the APK; it does not install it.
# Install explicitly before running instrumentation or launching the activity.
adb install -r "$APK" > "$RESULTS/install.txt" 2>&1
INSTALL_RESULT=$?
if [ "$INSTALL_RESULT" -ne 0 ]; then
  cat "$RESULTS/install.txt"
  exit "$INSTALL_RESULT"
fi

adb logcat -c
INIT_SCRIPT="${RUNNER_TEMP:-}/bozer-maven-mirror.init.gradle"
if [ -s "$INIT_SCRIPT" ]; then
  ./gradlew --no-daemon --stacktrace --init-script "$INIT_SCRIPT" connectedDebugAndroidTest > "$RESULTS/instrumented-tests.log" 2>&1
else
  ./gradlew --no-daemon --stacktrace connectedDebugAndroidTest > "$RESULTS/instrumented-tests.log" 2>&1
fi
TEST_RESULT=$?

# Preserve the actual instrumentation failure in the Actions console as well as
# in the artifact. A failed test must be diagnosable without guessing from the
# emulator runner's boot log.
if [ "$TEST_RESULT" -ne 0 ]; then
  echo "=== BOZER instrumentation Gradle log (last 240 lines) ==="
  tail -n 240 "$RESULTS/instrumented-tests.log" || true
  echo "=== BOZER instrumentation XML summaries ==="
  find "$APP_DIR/app/build/outputs/androidTest-results" "$APP_DIR/lib/build/outputs/androidTest-results" \
    -type f -name '*.xml' -print -exec grep -E '<failure|<error|<testsuite|<testcase' {} + 2>/dev/null || true
  echo "=== BOZER instrumentation report files ==="
  find "$APP_DIR/app/build/reports" "$APP_DIR/lib/build/reports" -type f -name '*.html' -print 2>/dev/null || true
  find "$APP_DIR/app/build/reports" "$APP_DIR/lib/build/reports" -type f -name '*.xml' -print 2>/dev/null || true
fi

# connectedDebugAndroidTest may uninstall the target package after a failed
# instrumentation setup. Reinstall the exact APK before the post-test launch.
adb install -r "$APK" > "$RESULTS/reinstall.txt" 2>&1
REINSTALL_RESULT=$?
if [ "$REINSTALL_RESULT" -ne 0 ]; then
  cat "$RESULTS/reinstall.txt"
  TEST_RESULT=1
fi

adb shell am force-stop com.bozer.ai >/dev/null 2>&1 || true
# Resolve the exported launcher from the installed manifest instead of
# assuming that namespace and applicationId form a particular component name.
adb shell monkey -p com.bozer.ai -c android.intent.category.LAUNCHER 1 > "$RESULTS/launch.txt" 2>&1
LAUNCH_RESULT=$?
if [ "$LAUNCH_RESULT" -ne 0 ]; then
  echo "BOZER launcher activity could not be started from the installed package." >> "$RESULTS/launch.txt"
  TEST_RESULT=1
fi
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
