#!/usr/bin/env bash
# Everything the Linux CI job runs: ktlint, detekt, Android Lint, unit tests on every available target,
# the module dependency rules, coverage verification and the debug APK.
# On macOS this also runs the Kotlin tests on the iOS simulator.
# Usage: ./scripts/check.sh [extra Gradle arguments]
set -euo pipefail
cd "$(dirname "$0")/.."

# A build needs a server address (pursuitofwind.apiBaseUrl in local.properties or -P, or API_BASE_URL). Without one
# the debug APK is still built, so Lint and the build are checked, with a placeholder address that nothing answers.
args=()
api_base_url="${API_BASE_URL:-}"
if [ -z "${api_base_url//[[:space:]]/}" ] && ! grep -Eq '^[[:space:]]*pursuitofwind\.apiBaseUrl[[:space:]]*[=:][[:space:]]*[^[:space:]]' local.properties 2>/dev/null; then
  args+=("-Ppursuitofwind.apiBaseUrl=https://api.example.invalid")
  echo "No server address: the debug APK is built with a placeholder address and is not for installing."
fi

# Arguments given to the script come last, so a caller's own -Ppursuitofwind.apiBaseUrl=... wins.
./gradlew check :androidApp:assembleDebug --continue ${args[@]+"${args[@]}"} "$@"
