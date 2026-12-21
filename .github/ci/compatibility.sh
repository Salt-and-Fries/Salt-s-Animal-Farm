#!/usr/bin/env bash
set -euo pipefail
./gradlew --no-daemon --max-workers=2 -Dorg.gradle.java.home="$JAVA_HOME" -I scripts/optimization-tests.init.gradle -I scripts/report-tests.init.gradle optimizationRegression reportRegression
