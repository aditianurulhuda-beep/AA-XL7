#!/bin/sh
# Release train helper: bump version, commit, tag, push. CI builds & publishes.
# Usage: scripts/release.sh 1.2.0
#
# This push is the documented release-train exception to the PR-only rule
# in AGENTS.md: day-to-day changes land via PR, but cutting a release tags
# the already-merged main directly. The owner runs this interactively;
# agents must not run it (agent pushes go through the local build-verifier
# gate first, then remote review on the PR; see docs/REVIEW.md for review flow).
set -e
VERSION="$1"
if [ -z "$VERSION" ]; then echo "Usage: $0 <version>"; exit 1; fi
# Release-train exception: the changelog entry may be prepared in place (uncommitted)
# before this script runs, so we only block changes to OTHER files.
_other_dirty="$(git status --porcelain | grep -v 'app/src/main/assets/changelog.json' || true)"
if [ -n "$_other_dirty" ]; then
  echo "Working tree is dirty (files other than changelog.json) — commit or stash first." >&2
  printf '%s\n' "$_other_dirty" >&2
  exit 1
fi
if [ "$(git branch --show-current)" != "main" ]; then echo "Releases are cut from main."; exit 1; fi
# Ensure local main is in sync with origin/main before cutting a release.
if ! git fetch origin main >/dev/null 2>&1; then
  echo "Could not fetch origin/main. Check network and try again." >&2
  exit 1
fi
# Local main may be ahead of origin/main (e.g. a just-committed release-prep fix);
# release.sh pushes main anyway. Only block if local is BEHIND origin/main.
if ! git merge-base --is-ancestor origin/main main 2>/dev/null; then
  echo "Local main is behind origin/main. Run: git pull --ff-only origin main" >&2
  exit 1
fi
if git rev-parse -q --verify "refs/tags/v$VERSION" >/dev/null; then echo "Tag v$VERSION already exists."; exit 1; fi
# Ensure changelog entry exists (prepared beforehand, on main, as part of the
# release-train exception — no worktree). We do NOT auto-invoke an agent here:
# doing so made the agent create a worktree, which deviates from the single-flow
# release. If missing, abort with instructions and let the owner/agent add it
# in place on main, then re-run this script.
# Guard against duplicate entries for the same version (idempotency).
_dup_count() { grep -oE "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json | wc -l | tr -d ' '; }
if [ "$(_dup_count)" -gt 1 ]; then
  echo "changelog.json has duplicate entries for $VERSION. Aborting." >&2
  exit 1
fi
if ! grep -Eq "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json; then
  echo "changelog.json missing entry for $VERSION." >&2
  echo "Add it on main directly (release-train exception, no worktree), then re-run:" >&2
  echo "  - English only; compact single-line format (no spaces after colons/commas)." >&2
  echo "  - Insert as the first array element: {\"version\":\"$VERSION\",\"date\":\"YYYY-MM-DD\",\"notes\":\"...\"}" >&2
  echo "  scripts/release.sh $VERSION" >&2
  exit 1
fi

CODE=$(grep -oE 'versionCode = [0-9]+' app/build.gradle.kts | head -1 | grep -oE '[0-9]+')
NEWCODE=$((CODE + 1))
sed -i.bak -E "s/versionCode = [0-9]+/versionCode = $NEWCODE/" app/build.gradle.kts
sed -i.bak -E "s/versionName = \"[^\"]+\"/versionName = \"$VERSION\"/" app/build.gradle.kts
rm -f app/build.gradle.kts.bak
# Verify the bump actually landed (sed can silently no-op on unexpected formatting).
if ! grep -Eq "versionName[[:space:]]*=[[:space:]]*\"$VERSION\"" app/build.gradle.kts; then
  echo "Version bump failed: versionName is not $VERSION. Aborting." >&2
  exit 1
fi
if ! grep -Eq "versionCode[[:space:]]*=[[:space:]]*[0-9]+" app/build.gradle.kts; then
  echo "Version bump failed: versionCode missing. Aborting." >&2
  exit 1
fi
git add app/build.gradle.kts app/src/main/assets/changelog.json
git commit -m "chore(release): bump version to $VERSION (code $NEWCODE)"
git tag "v$VERSION"
git push origin main "v$VERSION"
echo "Pushed v$VERSION - CI will build & publish release."
