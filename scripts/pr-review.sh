#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

exec opencode run --agent pr-reviewer "Review calon PR sebelum push (origin/main...HEAD)."
