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
if [ -n "$(git status --porcelain)" ]; then echo "Working tree is dirty — commit or stash first."; exit 1; fi
if [ "$(git branch --show-current)" != "main" ]; then echo "Releases are cut from main."; exit 1; fi
# Ensure local main is in sync with origin/main before cutting a release.
if ! git fetch origin main >/dev/null 2>&1; then
  echo "Could not fetch origin/main. Check network and try again." >&2
  exit 1
fi
if [ "$(git rev-parse main)" != "$(git rev-parse origin/main)" ]; then
  echo "Local main is out of sync with origin/main. Run: git fetch origin main && git merge --ff-only origin/main" >&2
  exit 1
fi
if git rev-parse -q --verify "refs/tags/v$VERSION" >/dev/null; then echo "Tag v$VERSION already exists."; exit 1; fi
# Ensure changelog entry exists; if missing, ask an agent to add it.
# Guard against duplicate entries for the same version (idempotency).
_dup_count() { grep -oE "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json | wc -l | tr -d ' '; }
if [ "$(_dup_count)" -gt 1 ]; then
  echo "changelog.json has duplicate entries for $VERSION. Aborting." >&2
  exit 1
fi
if ! grep -Eq "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json; then
  echo "changelog.json missing entry for $VERSION — invoking agent to add it."
  opencode run --auto "Add a changelog entry for version $VERSION to app/src/main/assets/changelog.json based on commits since the previous tag. Use English only. Keep JSON valid and keep the existing compact single-line format (no spaces after colons/commas)."
  if ! grep -Eq "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json; then
    echo "Agent did not add changelog entry. Aborting."; exit 1
  fi
  if [ "$(_dup_count)" -gt 1 ]; then
    echo "Agent created duplicate changelog entries for $VERSION. Aborting." >&2
    exit 1
  fi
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
