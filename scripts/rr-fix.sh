#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ "$#" -eq 0 ]; then
  echo "Usage: $0 <pr-or-review-link-or-number> [...]" >&2
  exit 1
fi

opencode run --agent rr-fixer "Fix remote reviewer findings from: $*"

# Commit any fix so the working tree is clean and ready for `scripts/git.sh push`.
# G-03/G-04: commit locally, push is still via git.sh (build gate + PR), never raw push.
if [ -n "$(git status --porcelain)" ]; then
  git add -A
  git commit -m "fix: address remote reviewer findings"
fi
