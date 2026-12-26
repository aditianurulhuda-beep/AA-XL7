#!/usr/bin/env bash
#
# git.sh — Agent Git/GitHub untuk repositori AA-XL7
# Mematuhi aturan AGENTS.md (G-01..G-10, V-01, V-03)
#
# Usage: ./scripts/git.sh <perintah> [arg...]
#
# Perintah:
#   fetch                          Sinkronisasi remote ke lokal
#   status                         Cek status git & branch aktif
#   unpushed <branch>              Lihat commit belum di-push
#   worktree list                  Daftar worktree + deteksi folder yatim
#   worktree add <nama> <branch> [base]  Buat worktree baru
#   worktree cleanup [--all] [<path>] [--apply]
#                                  Bersihkan worktree setelah merge (default dry-run)
#   worktree link [<path>]         Symlink AGENTS.md ke worktree (default: cwd)
#   worktree path                  Cetak path canonical AGENTS.md
#   push <branch> [--build|--no-build|--verified|--rebase|--no-rebase]
#                                  [--title <judul>|--body-file <path>]
#                                  [--force-with-lease]
#                                  Alur push gate: auto-rebase bila tertinggal dari
#                                  remote main (default), resolusi konflik memakai AI
#                                  bila ada, build gate otomatis -> push -> PR.
#                                  PR title/body otomatis dari commit (bisa di-override).
#                                  --force-with-lease: opt-in owner untuk refresh branch
#                                  feature yang sudah di-push setelah rebase (bukan main).
#   pr list                        Lihat PR di GitHub
#   issue list                     Lihat issue di GitHub
#   pr detail <branch|nomor>       Cek state PR (MERGED/OPEN/CLOSED)
#   build-verifier                 Delegasi ke subagent build-verifier
#
# Bahasa respons: Indonesian

set -euo pipefail

# Non-interactive: jangan panggil pager (less/more) saat git/gh menampilkan log.
export GIT_PAGER=cat
export PAGER=cat
export GH_PAGER=cat

REPO_ROOT="$(git rev-parse --show-toplevel)"
REMOTE_NAME="${REMOTE_NAME:-origin}"
DEFAULT_BASE="${DEFAULT_BASE:-main}"

# ---------------------------------------------------------------------------
# Helper: output berwarna (ringkas, bahasa Indonesia)
# ---------------------------------------------------------------------------
info()   { printf '\n[INFO] %s\n' "$*"; }
ok()     { printf '\n[OK]   %s\n' "$*"; }
warn()   { printf '\n[PERINGATAN] %s\n' "$*" >&2; }
err()    { printf '\n[ERROR] %s\n' "$*" >&2; exit 1; }

# Log perintah lalu jalankan langsung (tanpa eval — mencegah pecahan spasi/injeksi)
# Usage: run_log "deskripsi" git arg1 arg2 ...
run_log() {
  local desc="$1"; shift
  printf '  $ %s\n' "$desc"
  printf '     %s\n' "$*"
  "$@"
}

run() {
  printf '  $ %s\n' "$*"
  "$@"
}

# ---------------------------------------------------------------------------
# Helper: ambil nama repo lengkap (owner/repo) yang working untuk SSH & HTTPS
# ---------------------------------------------------------------------------
get_repo_name() {
  local name
  if command -v gh >/dev/null 2>&1; then
    name="$(gh repo view --json nameWithOwner -q .nameWithOwner 2>/dev/null || true)"
    if [ -n "$name" ]; then
      echo "$name"
      return
    fi
  fi
  # Fallback: parse dari remote URL (SSH & HTTPS)
  local url
  url="$(git remote get-url "$REMOTE_NAME" 2>/dev/null || true)"
  echo "$url" | sed -e 's|^.*github.com[:/]||' -e 's|\.git$||'
}

# ---------------------------------------------------------------------------
# Safety: cek apakah branch adalah main (lokal)
# ---------------------------------------------------------------------------
is_main_branch() {
  local branch="$1"
  [ "$branch" = "main" ] || [ "$branch" = "origin/main" ] || [ "$branch" = "remotes/origin/main" ]
}

# ---------------------------------------------------------------------------
# Safety: tolak force-push dan argumen destruktif (G-02)
# ---------------------------------------------------------------------------
require_owner_confirmation() {
  local operasi="$1"
  err "Operasi '$operasi' membutuhkan konfirmasi owner eksplisit. Force-push / refspec destruktif dilarang tanpa konfirmasi owner (G-02)."
}

check_no_force_push() {
  local arg
  for arg in "$@"; do
    case "$arg" in
      --force|-f|+*)
        require_owner_confirmation "git push $*"
        ;;
    esac
  done
}

# ---------------------------------------------------------------------------
# Helper: cek keberadaan alat wajib
# ---------------------------------------------------------------------------
require_tool() {
  local tool="$1"
  command -v "$tool" >/dev/null 2>&1 || err "Alat wajib '$tool' tidak terpasang."
}

# ---------------------------------------------------------------------------
# Modul: Git Sync
# ---------------------------------------------------------------------------
cmd_fetch() {
  info "Sinkronisasi remote ($REMOTE_NAME) ke lokal..."
  run "git fetch" "$REMOTE_NAME" "--prune"
  ok "Fetch selesai."
}

cmd_status() {
  info "Status git & branch aktif..."
  run "git" "branch" "--show-current"
  # git status --porcelain sudah exit 0 walaupun ada perubahan; tidak perlu || true
  run "git" "status" "--porcelain"
  run "git" "branch" "-a"
}

cmd_unpushed() {
  local branch="${1:-$(git branch --show-current)}"
  info "Cek commit belum di-push pada branch '$branch' ($REMOTE_NAME/$branch..HEAD)..."

  if ! git rev-parse --verify "refs/remotes/$REMOTE_NAME/$branch" >/dev/null 2>&1; then
    warn "Remote branch '$REMOTE_NAME/$branch' belum ada. Semua commit lokal adalah 'belum di-push'."
    git log "$REMOTE_NAME/$branch"..HEAD --oneline 2>/dev/null || git log --oneline
    return
  fi

  local count
  count="$(git rev-list --count "$REMOTE_NAME/$branch..HEAD" 2>/dev/null || echo 0)"
  if [ "$count" -eq 0 ]; then
    ok "Tidak ada commit yang perlu di-push (sudah sinkron dengan $REMOTE_NAME/$branch)."
  else
    info "Ditemukan $count commit belum di-push:"
    git log "$REMOTE_NAME/$branch..HEAD" --oneline
  fi
}

# ---------------------------------------------------------------------------
# Modul: Worktree
# ---------------------------------------------------------------------------
# ---------------------------------------------------------------------------
# Helper: Worktree
# ---------------------------------------------------------------------------

primary_root() {
  local common
  common="$(git rev-parse --path-format=absolute --git-common-dir 2>/dev/null || true)"
  if [ -n "$common" ]; then
    dirname "$common"
    return
  fi
  # Fallback untuk Git lama: entri pertama adalah worktree utama.
  git worktree list --porcelain | awk '/^worktree / { print $2; exit }'
}

resolve_path() {
  local p="$1" dir link i=0
  while [ -L "$p" ] && [ "$i" -lt 10 ]; do
    dir="$(cd "$(dirname "$p")" 2>/dev/null && pwd -P)" || { printf '%s\n' "$p"; return 0; }
    link="$(readlink "$p")"
    case "$link" in
      /*) p="$link" ;;
      *) p="$dir/$link" ;;
    esac
    i=$((i + 1))
  done
  if dir="$(cd "$(dirname "$p")" 2>/dev/null && pwd -P)"; then
    printf '%s\n' "$dir/$(basename "$p")"
  else
    printf '%s\n' "$p"
  fi
}

copy_local_config() {
  local primary="$1" wt="$2" f
  for f in keystore.properties aabridge-xl7-release.jks local.properties; do
    if [ -f "$primary/$f" ]; then
      if [ -e "$wt/$f" ]; then
        warn "$f sudah ada di $wt; tidak ditimpa."
      else
        cp "$primary/$f" "$wt/$f"
        info "Copy $f"
      fi
    fi
  done
}

link_agents() {
  local wt="$1" canonical target primary
  primary="$(primary_root)"
  canonical="$(resolve_path "$primary/AGENTS.md")"
  target="$wt/AGENTS.md"
  if [ ! -f "$canonical" ]; then
    warn "Canonical AGENTS.md tidak ditemukan: $canonical"
    return 0
  fi
  if [ -L "$target" ] && [ "$(resolve_path "$target")" = "$canonical" ]; then
    return 0
  fi
  if [ -e "$target" ] && [ ! -L "$target" ]; then
    warn "AGENTS.md di $target adalah file reguler; tidak diganti."
    return 0
  fi
  ln -sfn "$canonical" "$target"
  info "Linked AGENTS.md -> $canonical"
}

default_branch() {
  local primary="$1" b
  b="$(git -C "$primary" symbolic-ref --quiet --short refs/remotes/origin/HEAD 2>/dev/null | sed 's|^origin/||' || true)"
  [ -n "$b" ] || b="$DEFAULT_BASE"
  printf '%s' "$b"
}

prune_orphan_worktree_folders() {
  local primary="$1" apply="$2"
  local wt_dir="$primary/worktrees"
  [ -d "$wt_dir" ] || return 0

  local active
  active="$(git -C "$primary" worktree list --porcelain | awk '/^worktree / { print substr($0, 10) }')"
  active="$(printf '%s\n' "$active" "$primary" | sort -u)"

  local d leftover orphans=0 removed=0
  for d in "$wt_dir"/*; do
    [ -d "$d" ] || continue
    if printf '%s\n' "$active" | grep -Fxq "$d"; then
      continue
    fi
    if [ -e "$d/.git" ] || [ -e "$d/app" ] || [ -e "$d/build.gradle.kts" ] || [ -e "$d/settings.gradle.kts" ]; then
      if [ "$apply" = "yes" ]; then
        warn "ORPHAN-SKIP $d (looks like a real tree, not pruned)"
      else
        info "WOULD SKIP orphan $d (looks like a real tree, not pruned)"
      fi
      continue
    fi
    leftover="$(find "$d" -mindepth 1 -maxdepth 1 -not -name '.gradle' -print -quit 2>/dev/null)"
    find_rc=$?
    if [ $find_rc -ne 0 ]; then
      if [ "$apply" = "yes" ]; then
        warn "ORPHAN-SKIP $d (find gagal, periksa manual)"
      else
        info "WOULD SKIP orphan $d (find gagal, periksa manual)"
      fi
      continue
    fi
    if [ -n "$leftover" ]; then
      if [ "$apply" = "yes" ]; then
        warn "ORPHAN-SKIP $d (isi selain .gradle/; periksa manual)"
      else
        info "WOULD SKIP orphan $d (isi selain .gradle/; periksa manual)"
      fi
      continue
    fi
    orphans=$((orphans + 1))
    if [ "$apply" = "yes" ]; then
      rm -rf "$d"
      ok "REMOVED orphan worktree folder $d"
      removed=$((removed + 1))
    else
      info "WOULD REMOVE orphan worktree folder $d"
    fi
  done
  if [ "$orphans" -gt 0 ]; then
    info "Orphan folders: $orphans found, $removed removed"
  fi
}

cmd_worktree_list() {
  local primary worktree_dir registered dir dir_clean dirname
  primary="$(primary_root)"
  info "Daftar worktree (git worktree list):"
  run "git" "-C" "$primary" "worktree" "list"
  info "Primary: $primary"

  info "Deteksi folder yatim di worktrees/ (G-10)..."
  worktree_dir="$primary/worktrees"
  if [ ! -d "$worktree_dir" ]; then
    info "Folder worktrees/ tidak ada di primary ($primary)."
    return
  fi

  registered="$(git -C "$primary" worktree list --porcelain | awk '/^worktree / { print substr($0, 10) }')"

  for dir in "$worktree_dir"/*/; do
    [ -d "$dir" ] || continue
    dir_clean="${dir%/}"
    dirname="$(basename "$dir_clean")"
    if printf '%s\n' "$registered" | grep -Fxq "$dir_clean"; then
      ok "Terdaftar: $dirname"
    else
      warn "YATIM (tidak dalam git worktree list): $dirname"
      if [ -d "$dir_clean/.gradle" ] && [ ! -e "$dir_clean/build.gradle.kts" ] && [ ! -e "$dir_clean/settings.gradle.kts" ]; then
        info "  -> Indikasi sisa cache Gradle (.gradle/ saja), aman untuk dihapus manual per G-10."
      else
        info "  -> Periksa isi sebelum menghapus (mungkin masih ada source/WIP)."
      fi
    fi
  done
}

cmd_worktree_add() {
  local name="${1:-}" branch="${2:-}" base="${3:-}"
  [ -n "$name" ] || err "Nama worktree wajib diisi: worktree add <nama> <branch> [base]"
  [ -n "$branch" ] || err "Nama branch wajib diisi: worktree add <nama> <branch> [base]"
  case "$name" in
    -*|*..*|*/*) err "Nama worktree tidak boleh mulai dengan '-' atau berisi '..' / '/'." ;;
  esac

  local primary wt_dir
  primary="$(primary_root)"
  wt_dir="$primary/worktrees/$name"

  # G-09: branch sudah dipakai di worktree lain
  if git -C "$primary" worktree list --porcelain | awk -v b="refs/heads/$branch" '
        $1 == "branch" && $2 == b { found=1 }
        END { exit !found }'; then
    err "Branch '$branch' sudah terdaftar di worktree (G-09). Gunakan branch berbeda."
  fi

  # G-06: primary harus bersih
  if [ -n "$(git -C "$primary" status --porcelain)" ]; then
    err "Primary checkout memiliki uncommitted changes (G-06). Bersihkan atau commit terlebih dahulu."
  fi

  # Branch lokal belum boleh ada; kita selalu membuat branch baru.
  if git -C "$primary" show-ref --verify --quiet "refs/heads/$branch"; then
    err "Branch '$branch' sudah ada lokal. Gunakan nama branch lain."
  fi

  # Base default: origin/main bila ada, else main. Base origin/main di-fetch dulu.
  if [ -z "$base" ]; then
    if git -C "$primary" rev-parse --verify --quiet refs/remotes/origin/main >/dev/null; then
      base="origin/main"
    else
      base="main"
    fi
  fi
  if [ "$base" = "origin/main" ]; then
    info "Fetch origin/main..."
    git -C "$primary" fetch origin main || warn "Fetch gagal; memakai origin/main yang tersedia."
  fi

  if [ -e "$wt_dir" ]; then
    err "Folder worktree sudah ada: $wt_dir"
  fi

  info "Membuat worktree: name=$name, branch=$branch, base=$base"
  if ! git -C "$primary" worktree add "$wt_dir" -b "$branch" "$base"; then
    err "Gagal membuat worktree untuk branch '$branch'."
  fi
  copy_local_config "$primary" "$wt_dir"
  link_agents "$wt_dir"
  ok "Worktree dibuat di: $wt_dir"
  info "Selanjutnya: pindahkan session ke worktree tersebut (session.move) sebelum edit file."
}

cmd_worktree_cleanup() {
  local scope="all" path="" apply="no" all_flag="no" arg
  for arg in "$@"; do
    case "$arg" in
      --apply) apply="yes" ;;
      --dry-run) apply="no" ;;
      --all) scope="all"; all_flag="yes" ;;
      -h|--help)
        cat >&2 <<'EOF'
Usage: git.sh worktree cleanup [--all] [<path>] [--apply]

Without --all/<path>: dry-run for all merged task worktrees.
With <path>: dry-run only for that worktree (must be under primary/worktrees/).
--all: also removes merged local branches even without a worktree.
--apply: actually remove (only with merge evidence).
EOF
        return 0 ;;
      -*)
        err "Opsi tidak dikenal: $arg" ;;
      *)
        if [ -n "$path" ]; then
          err "Hanya satu path yang diizinkan (jangan kombinasi dengan --all)."
        fi
        path="$arg"
        ;;
    esac
  done
  if [ -n "$path" ] && [ "$all_flag" = "yes" ]; then
    err "Pakai --all atau path, bukan keduanya."
  fi
  if [ -n "$path" ]; then
    scope="path"
  fi

  local primary
  primary="$(primary_root)"
  require_tool "gh"

  if [ "$scope" = "path" ]; then
    # Resolve path relatif ke primary, dan batasi ke primary/worktrees (G-10).
    case "$path" in
      /*) ;;
      *) path="$primary/$path" ;;
    esac
    local worktree_dir resolved
    resolved="$(cd "$path" 2>/dev/null && pwd -P)" || err "Path worktree tidak ditemukan: $path"
    path="$resolved"
    worktree_dir="$(cd "$primary/worktrees" 2>/dev/null && pwd -P)" || err "Folder primary/worktrees tidak ditemukan: $primary/worktrees"
    case "$path" in
      "$worktree_dir"/*) ;;
      *) err "Worktree cleanup hanya diizinkan di bawah $worktree_dir (G-10). Path '$path' di luar area tersebut." ;;
    esac
  fi

  info "=== Worktree Cleanup ==="
  info "Scope: $([ "$scope" = "all" ] && echo "ALL (merged task worktrees + local branches)" || echo "PATH: $path")"
  info "Mode: $([ "$apply" = "yes" ] && echo "APPLY" || echo "DRY-RUN")"
  info "Primary: $primary"

  local tmpdir
  tmpdir="$(mktemp -d)"
  trap "rm -rf '$tmpdir'; prune_orphan_worktree_folders '$primary' '$apply'" EXIT INT TERM

  info "Fetch $REMOTE_NAME --prune..."
  git -C "$primary" fetch "$REMOTE_NAME" --prune || err "Fetch gagal."

  local def_branch
  def_branch="$(default_branch "$primary")"
  info "Default branch: $def_branch"

  info "Mengambil daftar PR merged..."
  gh pr list --state merged --limit 200 --json headRefName,headRefOid,number \
    --jq '.[] | [.headRefName, .headRefOid, (.number | tostring)] | @tsv' > "$tmpdir/merged.tsv" \
    || err "gh pr list gagal."

  git -C "$primary" worktree list --porcelain > "$tmpdir/wt-porcelain.txt"
  awk '/^worktree / { wt = substr($0, 10); branch = "" }
       /^branch refs\/heads\// { branch = substr($0, 19); if (branch != "") print branch "\t" wt }' \
       "$tmpdir/wt-porcelain.txt" > "$tmpdir/worktrees.tsv"
  git -C "$primary" for-each-ref --format='%(refname:short)%09%(objectname)' refs/heads/ > "$tmpdir/branches.tsv"

  if [ "$scope" = "path" ]; then
    if ! awk -F '\t' -v p="$path" '$2 == p { found=1 } END { exit !found }' "$tmpdir/worktrees.tsv"; then
      err "Path bukan worktree terdaftar: $path"
    fi
  fi

  local primary_wt cur_top
  primary_wt="$(git -C "$primary" worktree list --porcelain | awk '/^worktree / { print substr($0, 10); exit }')"
  cur_top="$(git rev-parse --show-toplevel 2>/dev/null || true)"

  local candidates=0 skipped=0 failures=0
  local branch tip row merged_oid pr_num wt remove_ok
  local tab
  tab="$(printf '\t')"
  while IFS="$tab" read -r branch tip; do
    if [ -z "$branch" ]; then
      continue
    fi
    if [ "$branch" = "$def_branch" ]; then
      continue
    fi

    row="$(awk -F '\t' -v b="$branch" '$1 == b { print $2 "\t" $3; exit }' "$tmpdir/merged.tsv")"
    if [ -z "$row" ]; then
      continue
    fi
    merged_oid="$(printf '%s' "$row" | cut -f1)"
    pr_num="$(printf '%s' "$row" | cut -f2)"

    # Branch boleh dihapus hanya kalau tip-nya sudah ada di merged head atau origin/default.
    if [ "$tip" != "$merged_oid" ]; then
      if git -C "$primary" cat-file -e "$merged_oid^{commit}" 2>/dev/null &&
         git -C "$primary" merge-base --is-ancestor "$tip" "$merged_oid" 2>/dev/null; then
        :
      elif git -C "$primary" merge-base --is-ancestor "$tip" "$REMOTE_NAME/$def_branch" 2>/dev/null; then
        :
      else
        skipped=$((skipped + 1))
        echo "SKIP $branch (PR #$pr_num MERGED, tapi tip lokal punya commit di luar merged head)"
        continue
      fi
    fi

    wt="$(awk -F '\t' -v b="$branch" '$1 == b { print $2; exit }' "$tmpdir/worktrees.tsv")"

    if [ "$scope" = "path" ] && { [ -z "$wt" ] || [ "$wt" != "$path" ]; }; then
      continue
    fi

    if [ -n "$wt" ]; then
      if [ "$wt" = "$primary_wt" ]; then
        skipped=$((skipped + 1))
        echo "SKIP $branch (worktree utama)"
        continue
      fi
      if [ -n "$cur_top" ] && [ "$wt" = "$cur_top" ]; then
        skipped=$((skipped + 1))
        echo "SKIP $branch (worktree aktif/saat ini)"
        continue
      fi
      if [ -n "$(git -C "$wt" status --porcelain 2>/dev/null | grep -v '^?? AGENTS.md$')" ]; then
        skipped=$((skipped + 1))
        echo "SKIP $branch + worktree $wt (working tree masih ada WIP)"
        continue
      fi
    fi

    candidates=$((candidates + 1))
    if [ "$apply" = "no" ]; then
      if [ -n "$wt" ]; then
        echo "WOULD REMOVE worktree $wt + branch $branch (PR #$pr_num MERGED)"
      else
        echo "WOULD REMOVE branch $branch (PR #$pr_num MERGED)"
      fi
      continue
    fi

    remove_ok=1
    if [ -n "$wt" ]; then
      if git -C "$primary" worktree remove "$wt"; then
        echo "REMOVED worktree $wt"
      else
        echo "ERROR: worktree remove gagal: $wt" >&2
        remove_ok=0
        failures=$((failures + 1))
      fi
    fi
    if [ "$remove_ok" = "1" ]; then
      if git -C "$primary" branch -D "$branch"; then
        echo "REMOVED branch $branch (PR #$pr_num MERGED)"
      else
        echo "ERROR: branch delete gagal: $branch" >&2
        failures=$((failures + 1))
      fi
    fi
  done < "$tmpdir/branches.tsv"

  if [ "$apply" = "yes" ]; then
    git -C "$primary" worktree prune
  fi

  info "=== Cleanup selesai ==="
  info "Kandidat: $candidates, dilewati: $skipped, gagal: $failures"
  if [ "$apply" = "no" ] && [ "$candidates" -gt 0 ]; then
    info "Jalankan ulang dengan --apply untuk menghapus kandidat di atas."
  fi

  # Prune orphan folders while locals are still in scope (success path).
  prune_orphan_worktree_folders "$primary" "$apply"
  trap - EXIT INT TERM
  if [ "$failures" -ne 0 ]; then
    return 1
  fi
  return 0
}

cmd_worktree_link() {
  local target="${1:-}"
  if [ -z "$target" ]; then
    target="$(git rev-parse --show-toplevel 2>/dev/null || true)"
  fi
  [ -n "$target" ] || err "Jalankan di dalam git repo atau beri path: worktree link <path>"
  [ -d "$target" ] || err "Path tidak ditemukan: $target"
  link_agents "$target"
}

cmd_worktree_path() {
  printf '%s/AGENTS.md\n' "$(primary_root)"
}

# ---------------------------------------------------------------------------
# Modul: Build-Verifier Integration
# ---------------------------------------------------------------------------
cmd_build_verifier() {
  local sub="${1:-}"
  local branch="${2:-}"

  case "$sub" in
    --mark)
      # Deprecated alias; gunakan mark-verified <branch> untuk kejelasan.
      cmd_mark_verified "$branch"
      ;;
    *)
      info "Build-verifier (V-01): wajib sebelum push."
      info "Tugas: ./gradlew test, detektMain, assembleDebug"
      info "Path: $REPO_ROOT"
      info ""
      info "Cara seamless (baru): push langsung menjalankan build gate bila marker tidak valid:"
      info "  ./scripts/git.sh push <branch>"
      info ""
      info "Atau paksa build: ./scripts/git.sh push <branch> --build"
      info "Atau pakai marker lama: ./scripts/git.sh push <branch> --verified"
      ;;
  esac
}

# ---------------------------------------------------------------------------
# Modul: Mark Verified (anti self-attestation untuk --verified)
# Menulis file .git-agent-verified dengan <branch> <branch_tip_hash>.
# Hanya menulis marker; TIDAK menjalankan build-verifier.
# ---------------------------------------------------------------------------
cmd_mark_verified() {
  local branch="${1:-}"
  [ -n "$branch" ] || err "mark-verified <branch> butuh nama branch."

  # Validasi branch benar-benar ada sebelum menulis marker.
  local branch_tip
  branch_tip="$(git rev-parse --verify "$branch^{commit}" 2>/dev/null)" || \
    err "Branch '$branch' tidak ditemukan."

  write_verified_marker "$branch" "$branch_tip"
}

# ---------------------------------------------------------------------------
# Modul: GitHub (via gh CLI)
# ---------------------------------------------------------------------------
get_gh_args() {
  local repo
  repo="$(get_repo_name)"
  echo "--repo" "$repo"
}

cmd_pr_list() {
  info "Daftar PR di GitHub..."
  require_tool "gh"
  local args
  args="$(get_gh_args)"
  # shellcheck disable=SC2086
  run "gh" "pr" "list" $args "--limit" "20"
}

cmd_issue_list() {
  info "Daftar Issue di GitHub..."
  require_tool "gh"
  local args
  args="$(get_gh_args)"
  # shellcheck disable=SC2086
  run "gh" "issue" "list" $args "--limit" "20"
}

cmd_pr_detail() {
  local target="$1"
  [ -n "$target" ] || err "Target wajib diisi: pr detail <branch|nomor>"

  info "Detail PR: $target"
  require_tool "gh"
  local repo
  repo="$(get_repo_name)"

  if [[ "$target" =~ ^[0-9]+$ ]]; then
    run "gh" "pr" "view" "$target" "--repo" "$repo" "--json" "state,mergedAt,headRefName,url,author"
  else
    run "gh" "pr" "view" "$target" "--repo" "$repo" "--json" "state,mergedAt,headRefName,url,author" 2>/dev/null || {
      warn "Gagal mencari PR berdasarkan branch '$target'. Coba dengan nomor PR."
    }
  fi
}

# ---------------------------------------------------------------------------
# Verified marker (anti self-attestation untuk --verified)
# File: .git-agent-verified  berisi: <branch> <branch_tip_hash>
# Dibuat oleh subagent build-verifier setelah build HIJAU.
# Gitignored (lihat .gitignore) agar tidak commit dan tidak travel ke clone lain.
# ---------------------------------------------------------------------------
VERIFIED_MARKER="$REPO_ROOT/.git-agent-verified"

write_verified_marker() {
  local branch="$1"
  local hash="$2"
  echo "$branch $hash" > "$VERIFIED_MARKER"
  ok "Verified marker ditulis: $VERIFIED_MARKER ($branch $hash)"
}

check_verified_marker() {
  local branch="$1"
  local current_branch
  current_branch="$(git branch --show-current 2>/dev/null || true)"
  local branch_tip
  branch_tip="$(git rev-parse "$branch" 2>/dev/null || true)"

  if [ ! -f "$VERIFIED_MARKER" ]; then
    err "Verified marker tidak ditemukan ($VERIFIED_MARKER). Jalankan build-verifier terlebih dahulu dan buat marker dengan 'build-verifier --mark <branch>'."
  fi

  local marker_content
  marker_content="$(cat "$VERIFIED_MARKER" 2>/dev/null || true)"
  local marker_branch marker_hash
  marker_branch="$(echo "$marker_content" | awk '{print $1}')"
  marker_hash="$(echo "$marker_content" | awk '{print $2}')"

  if [ "$marker_branch" != "$branch" ]; then
    err "Verified marker branch='$marker_branch' tidak cocok dengan branch target='$branch'. Buat marker ulang untuk branch ini."
  fi

  # Harus berada di branch yang sama dengan marker
  if [ "$current_branch" != "$branch" ]; then
    err "Anda sedang berada di branch '$current_branch', tetapi marker untuk branch '$branch'. Checkout ke branch '$branch' terlebih dahulu."
  fi

  # Marker harus cocok dengan branch tip (HEAD of branch), bukan sekadar HEAD saat ini
  if [ "$marker_hash" != "$branch_tip" ]; then
    err "Verified marker hash='$marker_hash' tidak cocok dengan branch tip '$branch'='$branch_tip'. Ada commit baru setelah verifikasi. Jalankan build-verifier ulang."
  fi

  ok "Verified marker valid: $branch @ $branch_tip"
}

# ---------------------------------------------------------------------------
# Build gate otomatis (seamless push): jalankan Gradle lalu tulis marker.
# ---------------------------------------------------------------------------
run_build_gate() {
  local branch="$1"
  cd "$REPO_ROOT"
  # Set JAVA_HOME/ANDROID_HOME hanya jika path ada; jangan timpa yang sudah di-export.
  if [ -z "${JAVA_HOME:-}" ] && [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  fi
  if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/Library/Android/sdk" ]; then
    export ANDROID_HOME="$HOME/Library/Android/sdk"
  fi

  info "Build gate: ./gradlew test"
  if ! ./gradlew test; then err "Build gate GAGAL: test."; fi
  info "Build gate: ./gradlew detektMain"
  if ! ./gradlew detektMain; then err "Build gate GAGAL: detektMain."; fi
  info "Build gate: ./gradlew assembleDebug"
  if ! ./gradlew assembleDebug; then err "Build gate GAGAL: assembleDebug."; fi

  local branch_tip
  branch_tip="$(git rev-parse --verify "$branch^{commit}" 2>/dev/null)" || err "Branch '$branch' tidak ditemukan."
  write_verified_marker "$branch" "$branch_tip"
  ok "Build gate HIJAU. Marker ditulis."
}

verified_marker_valid() {
  local branch="$1"
  local current_branch branch_tip marker_content marker_branch marker_hash
  current_branch="$(git branch --show-current 2>/dev/null || true)"
  branch_tip="$(git rev-parse "$branch" 2>/dev/null || true)"
  [ -f "$VERIFIED_MARKER" ] || return 1
  marker_content="$(cat "$VERIFIED_MARKER" 2>/dev/null || true)"
  marker_branch="$(echo "$marker_content" | awk '{print $1}')"
  marker_hash="$(echo "$marker_content" | awk '{print $2}')"
  [ "$marker_branch" = "$branch" ] || return 1
  [ "$current_branch" = "$branch" ] || return 1
  [ "$marker_hash" = "$branch_tip" ] || return 1
  return 0
}

# ---------------------------------------------------------------------------
# Modul: Auto-rebase & resolusi konflik otomatis (push gate)
# ---------------------------------------------------------------------------
#
# Kebijakan:
#   - Default: branch tertinggal dari origin/main di-rebase otomatis
#     (--no-rebase untuk mematikannya).
#   - Jika rebase berhenti karena konflik, script memanggil AI resolver
#     (AI_CONFLICT_RESOLVER, atau opencode CLI bila tersedia) untuk
#     menyelesaikan konflik dan menambahkan file ke index. Rebase lalu
#     dilanjutkan. Bisa berulang per commit (max AI_REBASE_MAX_ROUNDS).
#   - AI tidak tersedia: konflik dibiarkan agar owner bisa menyelesaikan
#     manual (exit non-zero, rebase tetap berjalan).
#   - AI gagal: rebase dibatalkan agar tidak ada state setengah-resolusi.
#   - Branch dengan merge commit: auto-rebase ditolak (flattening bisa
#     menghilangkan keputusan merge).
#   - Working tree tidak bersih: rebase ditolak.
#   - Force-push tidak pernah dijalankan otomatis (G-02). Jika rebase
#     mengubah commit yang sudah di-push, script berhenti dengan pesan.
#
# AI resolver kontrak: dipanggil sebagai `<resolver> "<prompt>"` dengan cwd
# repo root. Prompt menyebut file konflik; resolver harus mengedit file,
# menghapus marker konflik, lalu `git add <file>`. Resolver TIDAK boleh
# commit/continue/abort/push; script yang memanggil akan melanjutkan.

AI_REBASE_MAX_ROUNDS="${AI_REBASE_MAX_ROUNDS:-20}"

rebase_in_progress() {
  local gd
  gd="$(git rev-parse --git-dir 2>/dev/null)" || return 1
  [ -d "$gd/rebase-merge" ] || [ -d "$gd/rebase-apply" ]
}

unmerged_files() {
  local f
  while IFS= read -r f; do
    [ -n "$f" ] && printf '%s\n' "$f"
  done < <(git diff --name-only --diff-filter=U 2>/dev/null || true)
}

resolve_conflicts_with_ai() {
  local branch="$1" base="$2"
  shift 2
  local -a files=("$@")
  local -a ai_cmd
  local prompt files_text remaining f

  if [ -n "${AI_CONFLICT_RESOLVER:-}" ]; then
    # shellcheck disable=SC2206
    ai_cmd=(${AI_CONFLICT_RESOLVER})
  elif command -v opencode >/dev/null 2>&1; then
    ai_cmd=(opencode run --auto)
  else
    return 2
  fi

  if ! command -v "${ai_cmd[0]}" >/dev/null 2>&1; then
    return 2
  fi

  files_text="$(printf '  - %s\n' "${files[@]}")"
  prompt="$(cat <<EOF
Kamu adalah asisten resolusi konflik git. Kerja di direktori repository: $REPO_ROOT
Situasi: branch '$branch' di-rebase ke '$base' dan berhenti karena konflik.
File yang mengalami konflik:
$files_text
Instruksi:
1. Baca file bermasalah dan cari marker konflik (<<<<<<<, =======, >>>>>>>).
2. Pahami perubahan branch lokal dan perubahan di '$base'. Gabungkan keduanya sesuai maksud fitur; jangan menjatuhkan perubahan penting dari sisi mana pun.
3. Edit file hingga tidak ada marker konflik dan kode tetap valid/konsisten dengan gaya project.
4. Lakukan 'git add' untuk setiap file yang sudah selesai.
5. Jangan jalankan git commit, git rebase --continue, git rebase --skip, git rebase --abort, atau git push. Script yang memanggil kamu akan melanjutkan rebase.
6. Jika resolusi tidak dapat ditentukan dengan pasti, hentikan dan jelaskan alasannya; jangan menebak.
7. Di akhir, ringkas file yang diubah dan alasan resolusi.
EOF
)"

  cd "$REPO_ROOT" || return 1
  info "Memanggil AI resolver konflik: ${ai_cmd[*]}"
  if "${ai_cmd[@]}" "$prompt"; then
    remaining="$(unmerged_files)"
    if [ -z "$remaining" ]; then
      ok "AI menyelesaikan semua konflik."
      return 0
    fi
    warn "AI selesai tetapi masih ada file konflik:"
    while IFS= read -r f; do
      printf '  %s\n' "$f"
    done <<< "$remaining"
    return 1
  fi
  warn "AI resolver gagal (exit non-zero)."
  return 1
}

auto_rebase_branch() {
  local branch="$1"
  local base="$REMOTE_NAME/main"
  local round=0 f
  local -a unmerged=()

  if ! git rev-parse --verify --quiet "refs/remotes/$base" >/dev/null; then
    err "Remote '$base' tidak ditemukan. Jalankan 'git fetch $REMOTE_NAME --prune' lalu coba lagi."
  fi

  local behind
  behind="$(git rev-list --count "$branch..$base" 2>/dev/null || echo 0)"
  if [ "$behind" -eq 0 ]; then
    ok "Branch '$branch' up-to-date dengan $base."
    return 0
  fi

  warn "Branch '$branch' tertinggal $behind commit dari $base:"
  git log "$branch..$base" --oneline | sed 's/^/  /'

  if [ -n "$(git status --porcelain)" ]; then
    err "Working tree tidak bersih; rebase tidak bisa dijalankan. Commit dulu (G-07: jangan stash lintas sesi)."
  fi

  local merge_count
  merge_count="$(git rev-list --merges "$base..$branch" 2>/dev/null | wc -l | tr -d ' ')"
  if [ "${merge_count:-0}" -gt 0 ]; then
    err "Branch punya $merge_count merge commit. Rebase otomatis bisa menghapus/melakukan flattening pada merge commit. Selesaikan manual (git rebase $base) atau buat branch linear dulu."
  fi

  while :; do
    round=$((round + 1))
    if [ "$round" -gt "$AI_REBASE_MAX_ROUNDS" ]; then
      git rebase --abort 2>/dev/null || true
      err "Terlalu banyak putaran resolusi konflik ($AI_REBASE_MAX_ROUNDS). Rebase dibatalkan; selesaikan manual."
    fi

    if ! rebase_in_progress; then
      info "Menjalankan rebase otomatis: git rebase $base..."
      if git rebase "$base"; then
        ok "Rebase selesai."
        return 0
      fi
    fi

    if ! rebase_in_progress; then
      err "Rebase berhenti tanpa progress (bukan konflik). Periksa pesan git di atas."
    fi

    unmerged=()
    while IFS= read -r f; do
      [ -n "$f" ] && unmerged+=("$f")
    done < <(unmerged_files)

    if [ "${#unmerged[@]}" -eq 0 ]; then
      info "Tidak ada file konflik; mencoba melanjutkan rebase..."
      if GIT_EDITOR=true git rebase --continue; then
        if rebase_in_progress; then
          warn "Rebase masih berhenti setelah continue; putaran berikutnya..."
          continue
        fi
        ok "Rebase selesai."
        return 0
      fi
      if rebase_in_progress; then
        warn "Continue gagal tetapi rebase masih berjalan; putaran berikutnya..."
        continue
      fi
      err "Rebase berhenti tanpa konflik dan tidak bisa dilanjutkan. Periksa pesan git di atas."
    fi

    warn "Rebase berhenti karena konflik pada ${#unmerged[@]} file:"
    printf '  - %s\n' "${unmerged[@]}"

    local ai_rc=0
    resolve_conflicts_with_ai "$branch" "$base" "${unmerged[@]}" || ai_rc=$?
    case "$ai_rc" in
      0) : ;;
      2)
        err "AI resolver tidak tersedia (set AI_CONFLICT_RESOLVER atau pasang opencode). Konflik dibiarkan agar bisa diselesaikan manual; setelah itu jalankan 'git rebase --continue' dan ulangi push."
        ;;
      *)
        git rebase --abort 2>/dev/null || true
        err "AI gagal menyelesaikan konflik (exit $ai_rc); rebase dibatalkan. Selesaikan manual lalu jalankan ulang push."
        ;;
    esac

    info "Melanjutkan rebase..."
    if GIT_EDITOR=true git rebase --continue; then
      if rebase_in_progress; then
        warn "Rebase lanjut, tetapi masih berhenti. Putaran resolusi berikutnya..."
      else
        ok "Rebase selesai setelah resolusi konflik."
        return 0
      fi
    else
      if ! rebase_in_progress; then
        err "git rebase --continue gagal dan rebase tidak berjalan; periksa pesan git di atas."
      fi
      warn "Rebase berhenti lagi setelah continue; siklus resolusi berikutnya..."
    fi
  done
}

# ---------------------------------------------------------------------------
# Modul: PR template otomatis
# ---------------------------------------------------------------------------
#
# Judul: subjek commit terdahulu di atas base (umumnya commit fitur pertama),
# dengan fallback ke nama branch bila subjek terlalu generik (WIP/update/misc).
# Body: ringkasan (judul), daftar commit/file, dan status verifikasi.
# Bisa di-override: `push <branch> --title "..." --body-file <path>`.
# PR yang sudah ada tidak di-overwrite; pakai `gh pr edit` bila perlu.

pr_first_subject() {
  local base_ref="$1" branch="$2"
  git log --reverse --format='%s' "$base_ref..$branch" 2>/dev/null | head -n 1
}

pr_is_generic_subject() {
  case "$1" in
    [Ww][Ii][Pp]*|"update"|"updates"|"fix typo"*|"Fix typo"*|"misc"|"temp"*|"Temp"*) return 0 ;;
  esac
  return 1
}

pr_default_title() {
  local base_ref="$1" branch="$2" subject
  subject="$(pr_first_subject "$base_ref" "$branch")"
  if [ -z "$subject" ] || pr_is_generic_subject "$subject"; then
    subject="$branch"
  fi
  if [ "${#subject}" -gt 72 ]; then
    # Potong di batas kata agar judul PR tidak terpotong mid-word
    # (contoh "extract hea..." → "extract..."). Fallback ke hard cut
    # bila subjek 69 karakter pertama tidak mengandung spasi.
    local head="${subject:0:69}"
    local without_last="${head% *}"
    if [ "${#without_last}" -gt 0 ] && [ "$without_last" != "$head" ]; then
      subject="$without_last..."
    else
      subject="${subject:0:69}..."
    fi
  fi
  printf '%s' "$subject"
}

pr_default_body() {
  local base_ref="$1" branch="$2" title="$3"
  local commits files
  commits="$(git rev-list --count "$base_ref..$branch" 2>/dev/null || echo 0)"
  files="$(git diff --name-only "$base_ref...$branch" 2>/dev/null | wc -l | tr -d ' ')"

  {
    printf '## Ringkasan\n\n%s\n\n' "$title"
    printf '## Perubahan\n\n'
    if [ "$commits" -eq 1 ]; then
      printf 'File yang diubah:\n\n'
      git diff --name-only "$base_ref...$branch" 2>/dev/null | sed 's/^/- /'
      printf '\n'
    else
      printf 'Commit:\n\n'
      git log --reverse --format='- %s (%h)' "$base_ref..$branch" 2>/dev/null
      printf '\n'
    fi
    printf '## Verifikasi\n\n'
    printf -- '- Build gate push: hijau (`./gradlew test`, `detektMain`, `assembleDebug`)\n'
    printf -- '- %s commit(s), %s file(s) diubah terhadap `%s`\n' "$commits" "$files" "$base_ref"
    printf '\n_Dihasilkan otomatis oleh `scripts/git.sh`. Edit bebas di GitHub._\n'
  }
}

# ---------------------------------------------------------------------------
# Modul: Push Gate (V-01)
# ---------------------------------------------------------------------------
cmd_push() {
  require_tool "gh"

  local branch=""
  local verified="no"
  local run_build="auto"
  local auto_rebase="yes"
  local pr_title=""
  local pr_body_file=""
  local force_with_lease="no"
  local arg

  while [ $# -gt 0 ]; do
    arg="$1"
    case "$arg" in
      --verified) verified="yes" ;;
      --build) run_build="yes" ;;
      --no-build) run_build="no" ;;
      --rebase) auto_rebase="yes" ;;
      --no-rebase) auto_rebase="no" ;;
      --title)
        [ $# -ge 2 ] || err "--title butuh nilai."
        pr_title="$2"
        shift 2
        continue
        ;;
      --body-file)
        [ $# -ge 2 ] || err "--body-file butuh nilai."
        pr_body_file="$2"
        shift 2
        continue
        ;;
      --force-with-lease) force_with_lease="yes" ;;
      --force|--force-*|-f|+*) require_owner_confirmation "git push $*" ;;
      -*)
        err "Argumen '$arg' tidak diperbolehkan sebagai nama branch (mencegah destructive flags seperti --mirror, --delete, --all)."
        ;;
      *)
        if [ -z "$branch" ]; then
          branch="$arg"
        else
          err "Argumen tidak dikenal: $arg"
        fi
        ;;
    esac
    shift
  done

  [ -n "$branch" ] || err "Branch wajib diisi: push <branch> [--verified]"

  # G-01: tolak push langsung ke main
  if is_main_branch "$branch"; then
    err "Tidak boleh push langsung ke main (G-01). Gunakan branch task, lalu buka PR."
  fi

  # Guard: auto_rebase men-rebase HEAD, bukan $branch. Pastikan branch aktif = branch target.
  local current_branch
  current_branch="$(git branch --show-current 2>/dev/null || true)"
  if [ "$current_branch" != "$branch" ]; then
    err "Branch aktif '$current_branch' bukan '$branch'. Checkout ke branch '$branch' dulu (atau jalankan dari worktree branch itu), lalu ulangi push."
  fi

  info "=== Alur Push Gate (V-01) ==="
  info "Branch: $branch"

  # Langkah 1: fetch
  info "Langkah 1: git fetch $REMOTE_NAME..."
  run "git" "fetch" "$REMOTE_NAME" "--prune"

  # Langkah 1b: auto-rebase bila tertinggal (default); --no-rebase mematikan
  info "Langkah 1b: Cek ketersingkaran branch dari $REMOTE_NAME/main..."
  local tip_before tip_after rebased="no"
  tip_before="$(git rev-parse "$branch")"
  if [ "$auto_rebase" = "yes" ]; then
    auto_rebase_branch "$branch"
    tip_after="$(git rev-parse "$branch")"
    if [ "$tip_after" != "$tip_before" ]; then
      rebased="yes"
      ok "Branch di-rebase ke $REMOTE_NAME/main (tip berubah)."
    fi
  else
    local behind
    behind="$(git rev-list --count "$branch..$REMOTE_NAME/main" 2>/dev/null || echo 0)"
    if [ "$behind" -gt 0 ]; then
      err "Branch tertinggal $behind commit dari $REMOTE_NAME/main. Rebase manual (git rebase $REMOTE_NAME/main) atau jalankan ulang tanpa --no-rebase."
    fi
    ok "Branch up-to-date dengan $REMOTE_NAME/main (auto-rebase dimatikan)."
  fi

  if [ "$rebased" = "yes" ]; then
    if [ "$verified" = "yes" ] || [ "$run_build" = "no" ]; then
      err "Rebase otomatis mengubah tip branch, sehingga marker verifikasi lama tidak berlaku. Jalankan ulang tanpa --verified/--no-build (build gate otomatis) atau pakai --no-rebase."
    fi
  fi

  # Non-fast-forward guard for already-pushed branches.
  if git rev-parse --verify --quiet "refs/remotes/$REMOTE_NAME/$branch" >/dev/null; then
    if ! git merge-base --is-ancestor "$REMOTE_NAME/$branch" "$branch" 2>/dev/null; then
      if [ "$force_with_lease" = "yes" ]; then
        ok "Force-with-lease diizinkan oleh owner: menimpa histori branch feature (bukan main)."
      else
        err "Rebase mengubah histori branch yang sudah ada di $REMOTE_NAME/$branch. Push normal akan ditolak (non-fast-forward). Jalankan ulang dengan --force-with-lease (opt-in owner) untuk refresh branch feature."
      fi
    else
      if [ "$force_with_lease" = "yes" ]; then
        err "force-with-lease tidak perlu: push normal sudah cukup (remote adalah ancestor)."
      fi
    fi
  else
    if [ "$force_with_lease" = "yes" ]; then
      err "force-with-lease tidak perlu: branch belum ada di remote."
    fi
  fi

  # Langkah 2: cek commit belum di-push (sebelum build gate, agar tidak build sia-sia)
  info "Langkah 2: Cek commit belum di-push ($REMOTE_NAME/$branch..HEAD)..."
  local count
  if git rev-parse --verify "$REMOTE_NAME/$branch" >/dev/null 2>&1; then
    count="$(git rev-list --count "$REMOTE_NAME/$branch..HEAD" 2>/dev/null || echo 0)"
  else
    # Branch baru: belum ada di remote -> hitung commit di atas origin/main.
    count="$(git rev-list --count "$REMOTE_NAME/$DEFAULT_BASE..$branch" 2>/dev/null || echo 0)"
    if [ "$count" -eq 0 ]; then
      count="$(git rev-list --count "$branch" 2>/dev/null || echo 0)"
    fi
  fi
  if [ "$count" -eq 0 ]; then
    warn "Tidak ada commit yang perlu di-push."
    return
  fi
  info "Ditemukan $count commit belum di-push:"
  if git rev-parse --verify "$REMOTE_NAME/$branch" >/dev/null 2>&1; then
    git log "$REMOTE_NAME/$branch..$branch" --oneline
  else
    git log "$REMOTE_NAME/$DEFAULT_BASE..$branch" --oneline
  fi

  # V-01: push gate — build gate otomatis bila marker tidak valid (seamless).
  # Mode:
  #   --verified / --no-build : wajib marker valid (perilaku lama).
  #   --build                 : paksa jalankan build gate.
  #   (default)               : jalankan build gate hanya bila marker tidak valid.
  if [ "$verified" = "yes" ] || [ "$run_build" = "no" ]; then
    check_verified_marker "$branch"
  else
    local need_build="yes"
    if verified_marker_valid "$branch"; then
      need_build="no"
    fi
    if [ "$run_build" = "yes" ]; then
      need_build="yes"
    fi
    if [ "$need_build" = "yes" ]; then
      info "Menjalankan build gate (test, detektMain, assembleDebug)..."
      run_build_gate "$branch"
    else
      ok "Verified marker valid; build gate dilewati."
    fi
  fi

  # Langkah 3: push (batch, G-03)
  if [ "$force_with_lease" = "yes" ]; then
    info "Langkah 3: git push --force-with-lease $REMOTE_NAME $branch (batch, opt-in owner)..."
    run "git" "push" "--force-with-lease" "$REMOTE_NAME" "$branch"
  else
    info "Langkah 3: git push $REMOTE_NAME $branch (batch)..."
    run "git" "push" "$REMOTE_NAME" "$branch"
  fi
  ok "Push selesai."

  # Langkah 4: siapkan/buka PR (atau reuse PR yang sudah ada)
  info "Langkah 4: Siapkan PR via gh pr create (base: $DEFAULT_BASE)..."
  local repo
  repo="$(get_repo_name)"

  local base_ref="$REMOTE_NAME/main"
  local final_title="$pr_title"
  if [ -z "$final_title" ]; then
    final_title="$(pr_default_title "$base_ref" "$branch")"
  fi

  local final_body
  if [ -n "$pr_body_file" ]; then
    [ -f "$pr_body_file" ] || err "File body tidak ditemukan: $pr_body_file"
    final_body="$(cat "$pr_body_file")"
  else
    final_body="$(pr_default_body "$base_ref" "$branch" "$final_title")"
  fi

  if gh pr view "$branch" --repo "$repo" --json state >/dev/null 2>&1; then
    info "PR sudah ada untuk branch '$branch', melewati pembuatan PR baru (deskripsi tidak di-overwrite; pakai 'gh pr edit' bila mau diperbarui)."
    run "gh" "pr" "view" "$branch" "--repo" "$repo" "--json" "state,url"
  else
    run "gh" "pr" "create" "--head" "$branch" "--base" "$DEFAULT_BASE" "--repo" "$repo" \
      --title "$final_title" \
      --body "$final_body"
    ok "PR dibuat."
  fi

  ok "=== Push Gate selesai ==="
  info "Tunggu review remote reviewer di GitHub."
}

# ---------------------------------------------------------------------------
# Main router
# ---------------------------------------------------------------------------
main() {
  local cmd="${1:-}"
  [ -n "$cmd" ] || err "Usage: $0 <perintah> [arg...]

Perintah yang tersedia:
  fetch                          Sinkronisasi remote ke lokal
  status                         Cek status git & branch aktif
  unpushed <branch>              Lihat commit belum di-push
  worktree list                  Daftar worktree + deteksi folder yatim
  worktree add <nama> <branch> [base]
  worktree cleanup [--all] [<path>] [--apply]
                                  Bersihkan worktree setelah merge (default dry-run)
  worktree link [<path>]         Symlink AGENTS.md ke worktree (default: cwd)
  worktree path                  Cetak path canonical AGENTS.md
  push <branch> [--build|--no-build|--verified|--rebase|--no-rebase]
                                  [--title <judul>|--body-file <path>]
                                  [--force-with-lease]
                                  Alur push gate: auto-rebase bila tertinggal (default),
                                  resolusi konflik memakai AI bila tersedia, build gate
                                  otomatis -> push -> PR (PR title/body otomatis)
                                  --force-with-lease: opt-in owner untuk refresh branch
                                  feature yang sudah di-push setelah rebase (bukan main)
  pr list                        Lihat PR di GitHub
  issue list                     Lihat issue di GitHub
  pr detail <branch|nomor>       Cek state PR (MERGED/OPEN/CLOSED)
  build-verifier                 Info delegasi ke subagent build-verifier
  mark-verified <branch>         Tulis verified marker setelah build HIJAU
"

  git rev-parse --is-inside-work-tree >/dev/null 2>&1 || err "Bukan direktori git repo."

  case "$cmd" in
    fetch)                  cmd_fetch ;;
    status)                 cmd_status ;;
    unpushed)               cmd_unpushed "${2:-}" ;;
    worktree)
      local sub="${2:-}"
      case "$sub" in
        list)    cmd_worktree_list ;;
        add)     cmd_worktree_add "${3:-}" "${4:-}" "${5:-}" ;;
        cleanup) cmd_worktree_cleanup "${@:3}" ;;
        link)    cmd_worktree_link "${3:-}" ;;
        path)    cmd_worktree_path ;;
        *)       err "Subcommand worktree tidak dikenal: $sub" ;;
      esac
      ;;
    push)                   cmd_push "${@:2}" ;;
    pr)
      local sub="${2:-}"
      case "$sub" in
        list)   cmd_pr_list ;;
        detail) cmd_pr_detail "${3:-}" ;;
        *)      err "Subcommand pr tidak dikenal: $sub" ;;
      esac
      ;;
    issue)
      local sub="${2:-}"
      case "$sub" in
        list) cmd_issue_list ;;
        *)    err "Subcommand issue tidak dikenal: $sub" ;;
      esac
      ;;
    build-verifier)         cmd_build_verifier "${@:2}" ;;
    mark-verified)          cmd_mark_verified "${@:2}" ;;
    *)                      err "Perintah tidak dikenal: $cmd" ;;
  esac
}

main "$@"