#!/usr/bin/env bash
set -euo pipefail

python3 scripts/check-code-size.py
python3 scripts/check-viewmodel-factories.py

./gradlew \
  ktlintCheck \
  detekt \
  :app:compileDebugKotlin \
  :app:compileDebugAndroidTestKotlin \
  :glancemapcompanionapp:compileDebugKotlin \
  :glancemapcompanionapp:compileDebugAndroidTestKotlin \
  :app:testDebugUnitTest \
  :glancemapcompanionapp:testDebugUnitTest \
  :trailcore:test \
  :transfercontract:test \
  :app:lintDebug \
  :glancemapcompanionapp:lintDebug

git diff --check
