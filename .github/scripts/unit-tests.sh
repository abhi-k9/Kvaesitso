#!/usr/bin/env bash
# Runs the unit tests of all modules that have any (src/test). They run on the JVM, partly with
# Robolectric, so they don't need a device or an emulator. Extra arguments are passed to Gradle.
set -euo pipefail
cd "$(dirname "$0")/../.."

mapfile -t tasks < <(
  find . -type d \( -name build -o -name .git -o -name .gradle -o -name node_modules \) -prune -o \
    -type d -path '*/src/test' -print | sort \
    | sed -E 's#^\./##; s#/src/test$##; s#/#:#g; s#^(.*)$#:\1:testDebugUnitTest#'
)
(( ${#tasks[@]} > 0 )) || { echo "No test modules found" >&2; exit 1; }
./gradlew "${tasks[@]}" --continue "$@"
