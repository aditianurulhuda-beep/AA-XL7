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
# Ensure changelog entry exists. The release-train exception allows editing
# changelog.json in place on main without a worktree and without a PR, so this
# script now creates the missing entry itself instead of aborting and forcing a
# manual step: first it asks the in-place agent to curate English notes, then
# it falls back to a deterministic entry built from commits since the previous
# tag. Both paths keep the compact single-line JSON format.
# Validate that changelog.json is sound JSON, that the new entry is first, and that
# no other file was touched by the agent. Used after the agent path and after
# the deterministic fallback. Aborts (non-zero) on any problem.
_validate_changelog() {
  if ! python3 - "$1" <<'PY'
import json
import sys

version = sys.argv[1]
path = "app/src/main/assets/changelog.json"
try:
    with open(path, encoding="utf-8") as f:
        raw = f.read()
    if "\n" in raw or "\r" in raw:
        print("changelog.json must be compact single-line JSON", file=sys.stderr)
        sys.exit(1)
    data = json.loads(raw)
except (OSError, json.JSONDecodeError) as e:
    print(f"changelog.json is not valid JSON: {e}", file=sys.stderr)
    sys.exit(1)
if not isinstance(data, list) or not data:
    print("changelog.json must be a non-empty JSON array", file=sys.stderr)
    sys.exit(1)
for i, entry in enumerate(data):
    if not isinstance(entry, dict):
        print(f"changelog.json entry {i} is not an object", file=sys.stderr)
        sys.exit(1)
    for key in ("version", "date", "notes"):
        if not isinstance(entry.get(key), str) or not entry.get(key):
            print(f"changelog.json entry {i} has invalid {key}", file=sys.stderr)
            sys.exit(1)
first = data[0]
if first["version"] != version:
    print(f"changelog.json first entry version is {first['version']!r}, expected {version!r}", file=sys.stderr)
    sys.exit(1)
versions = [e["version"] for e in data]
if versions.count(version) > 1:
    print(f"changelog.json has duplicate entries for {version}", file=sys.stderr)
    sys.exit(1)
PY
  then
    return 1
  fi
  _unexpected="$(git status --porcelain | grep -v 'app/src/main/assets/changelog.json' || true)"
  if [ -n "$_unexpected" ]; then
    echo "changelog generation touched unexpected files:" >&2
    printf '%s\n' "$_unexpected" >&2
    return 1
  fi
}

_dup_count() { grep -oE "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json | wc -l | tr -d ' '; }
if [ "$(_dup_count)" -gt 1 ]; then
  echo "changelog.json has duplicate entries for $VERSION. Aborting." >&2
  exit 1
fi
if ! grep -Eq "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json; then
  echo "changelog.json missing entry for $VERSION — generating it in place (release-train exception, no worktree)."
  # 1) Prefer the agent for curated English release notes. The prompt restates
  #    the release-train exception so the agent edits the current checkout
  #    instead of creating a worktree (which broke the single-flow release).
  if command -v opencode >/dev/null 2>&1; then
    timeout 300 opencode run --auto -- \
      "Release-train exception: edit app/src/main/assets/changelog.json in the CURRENT checkout on branch main. Do NOT create or use a git worktree, and do not run git add/commit/tag/push. Add one changelog entry for version $VERSION based on commits since the previous changelog entry version, or the last 20 commits. Use English only. Keep the compact single-line JSON format (no spaces after colons/commas) and insert the entry as the first array element: {\"version\":\"$VERSION\",\"date\":\"YYYY-MM-DD\",\"notes\":\"...\"}. Do not modify any other file." \
      >/dev/null 2>&1 || true
  fi
  # Validate an agent-written entry strictly; abort (do not silently commit)
  # if it is malformed or touched other files.
  if grep -Eq "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json; then
    _validate_changelog "$VERSION" || exit 1
  else
    # 2) Deterministic fallback so the release never blocks on agent/network.
    # Derive the previous tag from the SECOND changelog entry when that tag
    # exists; otherwise fall back to the last 20 commits (recent tags in this
    # repo are sparse, so git describe would reach too far back).
    SECOND_VERSION="$(python3 - <<'PY'
import json
path = "app/src/main/assets/changelog.json"
try:
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
except Exception:
    data = []
if isinstance(data, list) and len(data) >= 2 and isinstance(data[1], dict):
    v = data[1].get("version")
    if isinstance(v, str):
        print(v)
PY
)"
    PREV_TAG=""
    if [ -n "$SECOND_VERSION" ] && git rev-parse -q --verify "refs/tags/v$SECOND_VERSION" >/dev/null 2>&1; then
      PREV_TAG="v$SECOND_VERSION"
    fi
    python3 - "$VERSION" "$PREV_TAG" <<'PY'
import json
import subprocess
import sys
from datetime import date

version = sys.argv[1]
prev_tag = sys.argv[2].strip()
path = "app/src/main/assets/changelog.json"

# Build notes from commits since the previous tag (English commit subjects).
# Last-resort fallback only: subjects may include developer wording, but
# chore(release) commits are skipped to keep user-facing notes cleaner.
# The summary is always "Patch."; major/minor releases may want manual wording.
if prev_tag:
    cmd = ["git", "log", f"{prev_tag}..HEAD", "--no-merges", "--pretty=%s"]
else:
    cmd = ["git", "log", "-20", "--no-merges", "--pretty=%s"]
try:
    out = subprocess.check_output(cmd, text=True, stderr=subprocess.DEVNULL)
except Exception:
    out = ""
subjects = []
seen = set()
for line in out.splitlines():
    subject = line.strip()
    if not subject or subject in seen:
        continue
    if subject.startswith("chore(release)"):
        continue
    seen.add(subject)
    subjects.append(subject)
if subjects:
    notes = "Patch.\n" + "\n".join("- " + s for s in subjects)
else:
    notes = "Patch."

try:
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
except (OSError, json.JSONDecodeError) as e:
    raise SystemExit(f"changelog.json is not valid JSON: {e}")
if not isinstance(data, list):
    raise SystemExit("changelog.json must be a JSON array")
if any(isinstance(e, dict) and e.get("version") == version for e in data):
    # Entry already present (e.g. added by the agent): leave it untouched.
    raise SystemExit(0)
data.insert(0, {"version": version, "date": date.today().isoformat(), "notes": notes})
with open(path, "w", encoding="utf-8") as f:
    json.dump(data, f, separators=(",", ":"), ensure_ascii=False)
PY
    _validate_changelog "$VERSION" || exit 1
  fi
  if [ "$(_dup_count)" -gt 1 ]; then
    echo "changelog generation created duplicate entries for $VERSION. Aborting." >&2
    exit 1
  fi
  if ! grep -Eq "\"version\"[[:space:]]*:[[:space:]]*\"$VERSION\"" app/src/main/assets/changelog.json; then
    echo "Failed to create changelog entry for $VERSION. Aborting." >&2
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
