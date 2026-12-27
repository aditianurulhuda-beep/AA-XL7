#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ "$#" -eq 0 ]; then
  echo "Usage: $0 <pr-or-review-link-or-number> [...]" >&2
  exit 1
fi

exec opencode run --agent rr-fixer "Fix remote reviewer findings from: $*"
