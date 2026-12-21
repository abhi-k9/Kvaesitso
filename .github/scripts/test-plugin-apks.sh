#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
source .github/scripts/plugin-apks.sh
mapfile -t tasks < <(plugin_tasks connectedDebugAndroidTest)
./gradlew --configure-on-demand --continue "${tasks[@]}" "$@"
