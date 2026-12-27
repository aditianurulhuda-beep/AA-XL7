#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ "$#" -eq 0 ]; then
  echo "Usage: $0 <pr-or-review-link-or-number> [...]" >&2
  exit 1
fi

# Only auto-commit when every dirty path can be attributed to rr-fixer (G-04/G-07).
if [ -n "$(git status --porcelain)" ]; then
  echo "Working tree is not clean; commit or handle your own changes before running $0." >&2
  exit 1
fi

opencode run --agent rr-fixer "Fix remote reviewer findings from: $*"

# Stage only the files the agent touched (tracked edits + new non-ignored files).
# Never `git add -A`: ignored build/signing artifacts stay out, and the clean-tree
# pre-check guarantees no unrelated user edits are swept into the commit.
files=()
while IFS= read -r path; do
  [ -n "$path" ] && files+=("$path")
done < <(git diff HEAD --name-only; git ls-files --others --exclude-standard)

if [ "${#files[@]}" -eq 0 ]; then
  echo "No changes from rr-fixer; nothing to commit."
  exit 0
fi

printf 'Staging files touched by rr-fixer:\n'
printf '  %s\n' "${files[@]}"
git add -- "${files[@]}"
git commit -m "fix: address remote reviewer findings"
