#!/usr/bin/env bash
# PreToolUse hook for the Bash tool of Claude Code.
# A Gradle build writes thousands of lines of startup output. The errors and the summary are at the end.
# For a simple "./gradlew ..." command, the hook keeps the last lines of the output and the exit status of Gradle.
# The hook does not change a command that has a pipe, a redirection, a list of commands or a substitution.
# Set FOLKHOLD_GRADLE_TAIL=0 in the environment to keep the full output.
set -uo pipefail

input=$(cat)
lines="${FOLKHOLD_GRADLE_TAIL:-120}"

if ! command -v jq >/dev/null 2>&1 || [ "$lines" = "0" ]; then
    echo '{}'
    exit 0
fi

cmd=$(printf '%s' "$input" | jq -r '.tool_input.command // empty')
pattern='^\./gradlew( [^;&|<>`$()\\[:cntrl:]]*)?$'

if [[ "$cmd" =~ $pattern ]]; then
    filtered="set -o pipefail; $cmd --console=plain 2>&1 | tail -n $lines"
    printf '%s' "$input" | jq --arg command "$filtered" \
        '{hookSpecificOutput: {hookEventName: "PreToolUse", updatedInput: (.tool_input + {command: $command})}}'
else
    echo '{}'
fi
