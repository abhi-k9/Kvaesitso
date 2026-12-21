#!/usr/bin/env bash
# Single list of Android plugin modules and their stable release filenames.
# Source this from the repository root in a Bash build or signing step.
declare -A plugin_names=(
  [openmeteo]=open-meteo
  [calendarfeeds]=calendar-feeds
  [markdownnotes]=markdown-notes
  [slobdictionary]=offline-dictionary
)

plugin_tasks() {
  local task=$1 module
  for module in "${!plugin_names[@]}"; do
    printf ':plugins:%s:%s\n' "$module" "$task"
  done
}

assemble_release_apks() {
  local -a tasks
  mapfile -t tasks < <(plugin_tasks assembleRelease)
  ./gradlew :app:app:assembleDefaultRelease "${tasks[@]}" "$@"
}
