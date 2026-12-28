#!/bin/sh
# Runs the instrumentation tests of both modules on the connected emulator.
set -eu

# Right after boot the emulator can still drop its ADB connection. AGP then logs the error, runs
# no test and reports success, so start only after ADB has answered five times in a row.
answers=0
tries=0
while [ "$answers" -lt 5 ]; do
    tries=$((tries + 1))
    if [ "$tries" -gt 90 ]; then
        echo "The emulator did not keep a stable ADB connection" >&2
        exit 1
    fi
    if [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; then
        answers=$((answers + 1))
    else
        answers=0
    fi
    sleep 1
done

./gradlew :url-ads-sdk:connectedDebugAndroidTest :app:connectedDebugAndroidTest --continue
