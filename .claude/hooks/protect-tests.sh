#!/usr/bin/env bash
# Blocks edits to test files when TDD_PHASE=green (set via: export TDD_PHASE=green)
set -euo pipefail
[[ "${TDD_PHASE:-}" != "green" ]] && exit 0
file=$(jq -r '.tool_input.file_path // empty')
if [[ "$file" =~ (src/test/|\.spec\.ts$|\.test\.ts$|/e2e/) ]]; then
  echo "Blocked: '$file' is a test file and TDD_PHASE=green. Tests are the committed contract. \
If you believe the test is wrong, stop and explain why to the developer." >&2
  exit 2
fi
exit 0