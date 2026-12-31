#!/usr/bin/env bash
set -uo pipefail
python3 tools/prepare_test_device.py || exit "$?"
# Exercise the editor with simulated readings. Leave system display overrides,
# global settings and Quick Settings tiles untouched in automated runs.
package=dev.rodrigo.hzmonitor
tests=()
for file in app/src/androidTest/java/dev/rodrigo/hzmonitor/*Test.kt; do
  test_name=$(basename "$file" .kt)
  case "$test_name" in
    ScreenPrivilegedIntegrationTest|StatusBarFontLayoutTest|SingleControlIntegrationTest|TilePresenceTest) continue ;;
    DisplayDetailsReadTest) test_name+="#dropsUnconfirmedResolutionAndDoesNotReadShellForHzOrInBackground" ;;
    HomePresentationTest) test_name+="#unifiedInformationShowsAppliedResolutionAndAnExplicitFallback" ;;
  esac
  tests+=("$package.$test_name")
done
classes=$(IFS=,; echo "${tests[*]}")
if [[ -z "$classes" ]]; then exit 1; fi

# Keep test data until screenshots are pulled; this emulator is discarded after the job.
./gradlew :app:connectedDebugAndroidTest \
  "-Pandroid.testInstrumentationRunnerArguments.class=$classes" \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --no-daemon --stacktrace
result=$?
mkdir -p app/build/reports/screenshots
adb pull /sdcard/Android/data/dev.rodrigo.hzmonitor/files/screenshots/ app/build/reports/screenshots/ || true
adb logcat -d -s AndroidRuntime HzMonitor > app/build/reports/device-log.txt
adb logcat -b events -d > app/build/reports/system-events.txt
adb logcat -b crash -d > app/build/reports/system-crashes.txt
# Compose assertions can pass behind an Android ANR dialog. Reject that emulator run.
if grep -Eq 'am_anr[[:space:]]*:.*(com\.android\.systemui|dev\.rodrigo\.hzmonitor)' app/build/reports/system-events.txt; then
  echo 'App or System UI ANR detected; this run is not valid for visual verification.'
  result=1
fi
exit "$result"
