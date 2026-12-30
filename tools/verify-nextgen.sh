#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
gradle_cmd=gradle
if [[ -n "${GRADLE_HOME:-}" ]]; then gradle_cmd="$GRADLE_HOME/bin/gradle"; fi
"$gradle_cmd" --version | grep -E '^Gradle 9\.3\.1$'
"$gradle_cmd" :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug --no-daemon --stacktrace "$@"
