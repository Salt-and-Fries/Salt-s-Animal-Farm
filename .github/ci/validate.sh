#!/usr/bin/env bash
set -euo pipefail
./gradlew --no-daemon --max-workers=2 -Dorg.gradle.java.home="$JAVA_HOME" -I scripts/optimization-tests.init.gradle -I scripts/report-tests.init.gradle \
  :26.3:common:optimizationRegression :26.3:common:reportRegression \
  :26.3:fabric:build :26.3:neoforge:build
