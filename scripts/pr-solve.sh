#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

exec opencode run --agent pr-solve "Review dan perbaiki calon PR terhadap origin/main, lalu verifikasi build."
