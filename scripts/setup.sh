#!/usr/bin/env bash
# One-time local setup: checks the toolchain and points Gradle at the Android SDK.
# Usage: ./scripts/setup.sh
set -euo pipefail
cd "$(dirname "$0")/.."

ok() { printf '  \033[32mok\033[0m   %s\n' "$1"; }
warn() { printf '  \033[33mwarn\033[0m %s\n' "$1"; }
fail() { printf '  \033[31mfail\033[0m %s\n' "$1"; exit 1; }

echo "Checking toolchain"

if command -v java >/dev/null 2>&1; then
  java_major=$(java -version 2>&1 | awk -F'"' '/version/ {split($2, v, "."); print v[1]}')
  if [ "${java_major:-0}" -ge 21 ]; then
    ok "JDK $java_major"
  elif [ "${java_major:-0}" -ge 17 ]; then
    warn "JDK $java_major runs Gradle; compilation uses a JDK 21 toolchain that Gradle provisions if missing"
  else
    fail "JDK ${java_major:-unknown} is too old: AGP 9 needs JDK 17+ to run Gradle. Install JDK 21 (for example: sdk install java 21-tem)."
  fi
else
  fail "No JDK found. Install JDK 21 (for example with SDKMAN: sdk install java 21-tem)."
fi

sdk_dir="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$sdk_dir" ] && [ -d "$HOME/Library/Android/sdk" ]; then sdk_dir="$HOME/Library/Android/sdk"; fi
if [ -z "$sdk_dir" ] && [ -d "$HOME/Android/Sdk" ]; then sdk_dir="$HOME/Android/Sdk"; fi
if [ -n "$sdk_dir" ] && [ -d "$sdk_dir" ]; then
  ok "Android SDK at $sdk_dir"
  if [ ! -f local.properties ]; then
    printf 'sdk.dir=%s\n' "$sdk_dir" > local.properties
    ok "wrote local.properties"
  fi
else
  fail "Android SDK not found. Install Android Studio or set ANDROID_HOME."
fi

# The server this build talks to: the app has no fake backend to fall back to, so a build needs an address.
# An existing value is never overwritten.
if grep -Eq '^[[:space:]]*pursuitofwind\.apiBaseUrl[[:space:]]*[=:][[:space:]]*[^[:space:]]' local.properties; then
  ok "server address in local.properties"
else
  api_base_url="${API_BASE_URL:-}"
  if [ -z "$api_base_url" ] && [ -t 0 ]; then
    read -r -p "  Server address for this build, an origin such as https://api.example.com (empty to skip): " api_base_url || api_base_url=""
  fi
  api_base_url="$(printf '%s' "$api_base_url" | tr -d '[:space:]')"
  if [ -n "$api_base_url" ] && ! printf '%s\n' "$api_base_url" | grep -Eq '^https?://[^/?#]+$'; then
    warn "'$api_base_url' is not an origin (http:// or https:// and a host, no path): nothing was written. Run this script again with the right address."
  elif [ -n "$api_base_url" ]; then
    # local.properties may lack a final newline.
    if [ -s local.properties ] && [ -n "$(tail -c1 local.properties)" ]; then printf '\n' >> local.properties; fi
    printf 'pursuitofwind.apiBaseUrl=%s\n' "$api_base_url" >> local.properties
    ok "wrote the server address to local.properties"
  else
    warn "No server address: ./gradlew :androidApp:assembleDebug will fail until there is one. Add pursuitofwind.apiBaseUrl=https://api.example.com to local.properties, pass -Ppursuitofwind.apiBaseUrl=..., or set API_BASE_URL, then run this script again."
  fi
fi

# The iOS build reads its address from Config.local.xcconfig (git-ignored). Copy the Android one there unless the file
# already sets API_BASE_URL, which is never overwritten.
xcconfig=iosApp/Configuration/Config.local.xcconfig
api_line=$(grep -E '^[[:space:]]*pursuitofwind\.apiBaseUrl[[:space:]]*[=:]' local.properties | tail -n 1 || true)
api_value=$(printf '%s' "$api_line" | sed -E 's/^[^=:]*[=:]//; s/\\//g' | tr -d '[:space:]')
if [ -z "$api_value" ]; then
  warn "No server address for iOS either: the Xcode build stops until Config.local.xcconfig sets API_BASE_URL"
elif ! printf '%s\n' "$api_value" | grep -Eq '^https?://[^/?#]+$'; then
  warn "The server address in local.properties ('$api_value') is not an origin: correct it there, then run this script again for iOS"
elif [ -f "$xcconfig" ] && grep -Eq '^[[:space:]]*API_BASE_URL[[:space:]]*=' "$xcconfig"; then
  ok "API_BASE_URL in $xcconfig"
else
  mkdir -p "$(dirname "$xcconfig")"
  if [ -s "$xcconfig" ] && [ -n "$(tail -c1 "$xcconfig")" ]; then printf '\n' >> "$xcconfig"; fi
  # A double slash starts a comment in an xcconfig file: put an empty variable between the slashes. With sed, not
  # ${value//...}: the bash 3.2 of macOS keeps the backslashes of such a replacement.
  printf 'API_BASE_URL = %s\n' "$(printf '%s\n' "$api_value" | sed 's#//#/$()/#')" >> "$xcconfig"
  ok "wrote API_BASE_URL to $xcconfig"
fi

if [ "$(uname)" = "Darwin" ]; then
  if xcode_version=$(xcodebuild -version 2>/dev/null | head -1); then ok "$xcode_version"; else warn "Xcode not found: iOS builds will not work. Install Xcode from the App Store and run it once."; fi
else
  warn "Not macOS: iOS targets are skipped on this machine."
fi

chmod +x gradlew scripts/*.sh .claude/hooks/*.sh 2>/dev/null || true

echo "Warming up Gradle"
./gradlew --quiet help
echo "Done. Next: ./scripts/check.sh"
