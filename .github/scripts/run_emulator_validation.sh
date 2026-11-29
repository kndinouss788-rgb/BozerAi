#!/usr/bin/env bash
set -uo pipefail

RESULTS="app/build/bozer-results"
APK="app/build/outputs/apk/debug/app-debug.apk"
APP_ID="ai.bozer.app"
mkdir -p "$RESULTS"
RESULT=0

if ! adb install -r "$APK"; then
  echo "APK installation failed." > "$RESULTS/install.txt"
  RESULT=1
fi
if [ "$RESULT" -eq 0 ]; then
  adb shell appops set "$APP_ID" SYSTEM_ALERT_WINDOW allow || RESULT=1
  adb shell appops set "$APP_ID" SCHEDULE_EXACT_ALARM allow || RESULT=1
  adb shell pm grant "$APP_ID" android.permission.POST_NOTIFICATIONS || true
fi

adb logcat -c
if [ "$RESULT" -eq 0 ]; then
  gradle :app:connectedDebugAndroidTest --no-daemon \
    -Pandroid.testInstrumentationRunnerArguments.class=ai.bozer.app.PreRestartInstrumentedSuite \
    > "$RESULTS/pre-restart-tests.log" 2>&1
  RESULT=$?
fi

if [ "$RESULT" -eq 0 ]; then
  adb shell am force-stop "$APP_ID" || true
  sleep 2
  gradle :app:connectedDebugAndroidTest --no-daemon \
    -Pandroid.testInstrumentationRunnerArguments.class=ai.bozer.app.ProcessRestartPersistenceTest \
    > "$RESULTS/process-restart-tests.log" 2>&1
  RESULT=$?
fi

adb logcat -d -v threadtime -s BOZER_E2E:I BOZER_PERF:I BOZER_MODEL:I BOZER_SEARCH:I BOZER_VOICE:I BOZER_FLOAT:I BOZER_ACTION:I BOZER_BRAIN:I BOZER_CHAT:E AndroidRuntime:E > "$RESULTS/logcat.txt" 2>&1 || true
adb exec-out screencap -p > "$RESULTS/screenshot.png" 2>/dev/null || true
adb shell dumpsys meminfo "$APP_ID" > "$RESULTS/memory.txt" 2>&1 || true
adb shell dumpsys cpuinfo > "$RESULTS/cpu.txt" 2>&1 || true
adb shell dumpsys batterystats > "$RESULTS/battery.txt" 2>&1 || true

if grep -Eq 'FATAL EXCEPTION|Fatal signal|Process: ai[.]bozer[.]app' "$RESULTS/logcat.txt" && [ "$RESULT" -eq 0 ]; then
  RESULT=1
fi
if [ "$RESULT" -eq 0 ]; then
  grep -q 'PASS: eight local turns' "$RESULTS/logcat.txt" || RESULT=1
  grep -q 'PASS: process restart restored history, memory and model' "$RESULTS/logcat.txt" || RESULT=1
  grep -q 'search_source_verified=true' "$RESULTS/logcat.txt" || RESULT=1
  grep -q 'neural_voice_synthesis_verified=true' "$RESULTS/logcat.txt" || RESULT=1
  grep -q 'microphone_permission_granted=true' "$RESULTS/logcat.txt" || RESULT=1
  grep -q 'shutdown_verified=true' "$RESULTS/logcat.txt" || RESULT=1
  grep -q 'embedded_model_bytes=.*verified=true' "$RESULTS/logcat.txt" || RESULT=1
  grep -q 'turn_1_latency_ms=' "$RESULTS/logcat.txt" || RESULT=1
  test -s "$RESULTS/screenshot.png" || RESULT=1
fi
echo "emulator_validation_result=$RESULT"
exit "$RESULT"
