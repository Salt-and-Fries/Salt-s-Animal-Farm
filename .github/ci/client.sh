#!/usr/bin/env bash
set -euo pipefail
./gradlew --no-daemon --max-workers=2 -Dorg.gradle.java.home="$JAVA_HOME" -I scripts/client-smoke.init.gradle -PclientSmokeId=ci :26.3:fabric:runClient | tee "$RUNNER_TEMP/smoke.log"
grep -F SAF_CLIENT_MIXIN_SMOKE_PASS "$RUNNER_TEMP/smoke.log"
