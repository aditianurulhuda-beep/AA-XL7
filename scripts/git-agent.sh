#!/usr/bin/env bash
#
# git-agent.sh — Agent Git/GitHub untuk repositori AA-XL7
# Mematuhi aturan AGENTS.md (G-01..G-10, V-01, V-03)
#
# Usage: ./scripts/git-agent.sh <perintah> [arg...]
#
# Perintah:
#   fetch                          Sinkronisasi remote ke lokal
#   status                         Cek status git & branch aktif
#   unpushed <branch>              Lihat commit belum di-push
#   worktree list                  Daftar worktree + deteksi folder yatim
#   worktree add <nama> <branch> [base]  Buat worktree baru
#   worktree cleanup <path> [--apply]    Bersihkan worktree setelah merge
#   push <branch> [--build|--no-build|--verified|--rebase]  Alur push gate (cek remote main + build gate otomatis -> push -> PR)
#   pr list                        Lihat PR di GitHub
#   issue list                     Lihat issue di GitHub
#   pr detail <branch|nomor>       Cek state PR (MERGED/OPEN/CLOSED)
#   build-verifier                 Delegasi ke subagent build-verifier
#
# Bahasa respons: Indonesian

set -euo pipefail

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
cmd_worktree_list() {
  info "Daftar worktree (git worktree list):"
  run "git" "worktree" "list"

  info "Deteksi folder yatim di worktrees/ (G-10)..."

  local primary_path
  primary_path="$(git worktree list | head -n1 | awk '{print $1}')"
  local worktree_dir="$primary_path/worktrees"

  if [ ! -d "$worktree_dir" ]; then
    info "Folder worktrees/ tidak ada di primary ($primary_path)."
    return
  fi

  local registered
  registered="$(git worktree list | awk '{print $1}')"

  for dir in "$worktree_dir"/*/; do
    local dir_clean="${dir%/}"
    local dirname
    dirname="$(basename "$dir_clean")"
    if echo "$registered" | grep -qF "$dir_clean"; then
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
  local name="$1"
  local branch="$2"
  local base="${3:-$REMOTE_NAME/$DEFAULT_BASE}"
  local wt_dir="$REPO_ROOT/worktrees/aa-xl7-$name"

  [ -n "$name" ] || err "Nama worktree wajib diisi: worktree add <nama> <branch> [base]"
  [ -n "$branch" ] || err "Nama branch wajib diisi: worktree add <nama> <branch> [base]"

  info "Membuat worktree: name=$name, branch=$branch, base=$base"

  # G-09: cek apakah branch sudah checkout di worktree lain (cocok [branch] field secara utuh)
  if git worktree list | awk '{print $3}' | tr -d '[]' | grep -qxF "$branch"; then
    err "Branch '$branch' sudah terdaftar di worktree lain (G-09). Gunakan branch berbeda."
  fi

  # G-06: primary harus bersih
  if [ -n "$(git -C "$REPO_ROOT" status --porcelain)" ]; then
    err "Primary checkout memiliki uncommitted changes (G-06). Bersihkan atau commit terlebih dahulu."
  fi

  # Pastikan base fresh dari remote (fetch dulu agar tidak branched dari main yang stale)
  info "Fetch $REMOTE_NAME $DEFAULT_BASE sebelum membuat worktree..."
  run "git" "fetch" "$REMOTE_NAME" "$DEFAULT_BASE"

  run "git" "worktree" "add" "$wt_dir" "-b" "$branch" "$base"
  ok "Worktree dibuat di: $wt_dir"
  info "Selanjutnya: pindahkan session ke worktree tersebut (session.move) sebelum edit file."
}

cmd_worktree_cleanup() {
  local path="$1"
  local apply="${2:-dry-run}"

  [ -n "$path" ] || err "Path worktree wajib diisi: worktree cleanup <path> [--apply]"

  # Resolve path relatif terhadap repo root
  if [[ "$path" != /* ]]; then
    path="$REPO_ROOT/$path"
  fi

  if [ ! -d "$path" ]; then
    err "Path worktree tidak ditemukan: $path"
  fi

  # Canonicalisasi path (hindari lolos melalui ../) sebelum pengecekan prefix
  local worktree_dir="$REPO_ROOT/worktrees"
  path="$(cd "$path" && pwd -P)"
  worktree_dir="$(cd "$worktree_dir" && pwd -P)"

  # Safety: path harus berada di bawah worktrees/ (G-10)
  case "$path" in
    "$worktree_dir"/*) ;;
    *) err "Worktree cleanup hanya diizinkan di bawah $worktree_dir (G-10). Path '$path' di luar area tersebut." ;;
  esac

  require_tool "jq"

  local wt_name
  wt_name="$(basename "$path")"
  local branch
  branch="$(git -C "$path" branch --show-current 2>/dev/null || true)"

  # Safety: branch tidak boleh kosong (detached HEAD)
  if [ -z "$branch" ]; then
    err "Worktree '$path' dalam status detached HEAD (branch kosong). Tidak dapat cleanup tanpa branch yang valid."
  fi

  info "=== Worktree Cleanup ==="
  info "Path: $path"
  info "Branch: $branch"
  info "Mode: $([ "$apply" = "--apply" ] && echo "APPLY (eksekusi sebenarnya)" || echo "DRY-RUN (hanya tampilkan rencana)")"

  # V-03 Langkah 1: Bukti merge
  info "Langkah 1: Verifikasi bukti merge (V-03)..."
  local merge_evidence="TIDAK_ADA"

  if command -v gh >/dev/null 2>&1; then
    local pr_state=""
    pr_state="$(gh pr view "$branch" --json state,mergedAt,headRefName,url 2>/dev/null | jq -r '.state // empty' 2>/dev/null || true)"
    if [ -n "$pr_state" ]; then
      info "  Ditemukan PR via gh: state=$pr_state"
      if [ "$pr_state" = "MERGED" ]; then
        merge_evidence="PR_MERGED_GH"
        ok "  Bukti merge ditemukan: PR state = MERGED"
      elif [ "$pr_state" = "OPEN" ]; then
        warn "  PR masih OPEN. Tidak dapat cleanup."
        report_cleanup_abort "$path" "$branch" "PR masih OPEN"
      elif [ "$pr_state" = "CLOSED" ]; then
        warn "  PR CLOSED (unmerged). Ini BUKAN bukti merge (V-03)."
        report_cleanup_abort "$path" "$branch" "PR closed tapi unmerged — bukan bukti merge"
      fi
    fi
  fi

  if [ "$merge_evidence" != "PR_MERGED_GH" ]; then
    info "  Cek via git merge-base --is-ancestor $branch $REMOTE_NAME/$DEFAULT_BASE..."
    run "git" "fetch" "$REMOTE_NAME" "$DEFAULT_BASE"
    if git merge-base --is-ancestor "$branch" "$REMOTE_NAME/$DEFAULT_BASE" 2>/dev/null; then
      merge_evidence="MERGE_BASE_ANCESTOR"
      ok "  Bukti merge ditemukan: $branch adalah ancestor of $REMOTE_NAME/$DEFAULT_BASE"
    else
      warn "  Tidak ditemukan bukti merge (PR bukan MERGED dan bukan ancestor of main)."
      report_cleanup_abort "$path" "$branch" "Tidak ada bukti merge"
    fi
  fi

  # V-03 Langkah 2: Cek status bersih & tidak ada commit di luar PR
  info "Langkah 2: Cek status working tree bersih..."
  local wt_status
  wt_status="$(git -C "$path" status --porcelain 2>/dev/null || true)"
  if [ -n "$wt_status" ]; then
    warn "  Working tree TIDAK bersih (ada WIP):"
    echo "$wt_status"
    report_cleanup_abort "$path" "$branch" "Working tree masih ada WIP — jangan paksa --force / rm -rf"
  fi
  ok "  Working tree bersih."

  # Jika dry-run, hentikan di sini dan tampilkan rencana
  if [ "$apply" != "--apply" ]; then
    info ""
    info "=== RENCANA CLEANUP (DRY-RUN) ==="
    info "1. git worktree remove $path"
    info "2. git branch -d $branch (fallback -D jika gagal padahal ada bukti merge)"
    info "3. git worktree prune"
    info "4. Deteksi sisa folder .gradle/ -> saran rm -rf (G-10)"
    info ""
    info "Jalankan ulang dengan --apply untuk eksekusi sebenarnya."
    return
  fi

  # V-03 Langkah 3: Eksekusi remove
  info "Langkah 3: Menghapus worktree & branch..."
  run "git" "worktree" "remove" "$path"

  # Hapus branch: coba -d dulu; jika gagal (mis. git anggap belum merged penuh)
  # padahal ada bukti merge, fallback ke -D. -D hanya dengan bukti merge (V-03).
  if ! run "git" "branch" "-d" "$branch"; then
    warn "  git branch -d gagal (lihat pesan di atas); fallback ke -D (bukti merge: $merge_evidence)."
    run "git" "branch" "-D" "$branch"
  fi

  run "git" "worktree" "prune"
  ok "Worktree dan branch dihapus."

  # Bersihkan sisa folder (sering berisi .gradle/ cache) jika aman.
  if [ -d "$path" ]; then
    local leftover find_rc
    leftover="$(find "$path" -mindepth 1 -maxdepth 1 -not -name '.gradle' -print -quit 2>/dev/null)"
    find_rc=$?
    if [ "$find_rc" -ne 0 ]; then
      warn "  Inspeksi folder gagal (exit $find_rc); tidak menghapus otomatis: $path"
    elif [ -z "$leftover" ]; then
      info "Menghapus sisa folder cache: $path"
      rm -rf "$path"
      ok "Sisa folder dihapus."
    else
      warn "Sisa folder berisi file selain .gradle; tidak dihapus otomatis: $path"
    fi
  fi

  # V-03 Langkah 4: Verifikasi & deteksi sisa folder
  info "Langkah 4: Verifikasi..."
  if git worktree list | grep -qF "$path"; then
    warn "Perhatian: path masih muncul di git worktree list."
  else
    ok "Path tidak lagi terdaftar di git worktree list."
  fi

  if [ -d "$path" ]; then
    warn "Folder fisik masih ada: $path"
    if [ -d "$path/.gradle" ] && [ ! -e "$path/build.gradle.kts" ] && [ ! -e "$path/settings.gradle.kts" ]; then
      info "  -> Indikasi sisa cache Gradle (.gradle/ saja). Saran: rm -rf $path (G-10)"
    else
      info "  -> Periksa isi folder sebelum menghapus manual."
    fi
  else
    ok "Folder fisik sudah hilang."
  fi

  ok "=== Cleanup selesai ==="
  info "Bukti merge: $merge_evidence"
  info "Path yang dihapus: $path"
  info "Branch yang dihapus: $branch"
}

report_cleanup_abort() {
  local path="$1"
  local branch="$2"
  local reason="$3"
  err "Cleanup dibatalkan: $reason
  Path: $path
  Branch: $branch
  Langkah selanjutnya: pastikan PR sudah MERGED atau branch sudah menjadi ancestor of main, lalu coba lagi."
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
      info "  ./scripts/git-agent.sh push <branch>"
      info ""
      info "Atau paksa build: ./scripts/git-agent.sh push <branch> --build"
      info "Atau pakai marker lama: ./scripts/git-agent.sh push <branch> --verified"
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
# Modul: Push Gate (V-01)
# ---------------------------------------------------------------------------
cmd_push() {
  require_tool "gh"

  local branch=""
  local verified="no"
  local run_build="auto"
  local auto_rebase="no"
  local arg

  for arg in "$@"; do
    case "$arg" in
      --verified) verified="yes" ;;
      --build) run_build="yes" ;;
      --no-build) run_build="no" ;;
      --rebase) auto_rebase="yes" ;;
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
  done

  [ -n "$branch" ] || err "Branch wajib diisi: push <branch> [--verified]"

  # G-01: tolak push langsung ke main
  if is_main_branch "$branch"; then
    err "Tidak boleh push langsung ke main (G-01). Gunakan branch task, lalu buka PR."
  fi

  info "=== Alur Push Gate (V-01) ==="
  info "Branch: $branch"

  # Langkah 1: fetch
  info "Langkah 1: git fetch $REMOTE_NAME..."
  run "git" "fetch" "$REMOTE_NAME" "--prune"

  # Langkah 1b: cek apakah remote main sudah bergerak (potensi rebase)
  info "Langkah 1b: Cek apakah branch tertinggal dari $REMOTE_NAME/main..."
  local behind
  behind="$(git rev-list --count "$branch..$REMOTE_NAME/main" 2>/dev/null || echo 0)"
  if [ "$behind" -gt 0 ]; then
    warn "Branch tertinggal $behind commit dari $REMOTE_NAME/main."
    git log "$branch..$REMOTE_NAME/main" --oneline | sed 's/^/  /'
    if [ "$auto_rebase" = "yes" ]; then
      info "Menjalankan rebase otomatis: git rebase $REMOTE_NAME/main..."
      if ! git rebase "$REMOTE_NAME/main"; then
        err "Rebase gagal (konflik). Selesaikan konflik, lalu jalankan ulang push."
      fi
      ok "Rebase selesai. Marker lama tidak valid lagi; build gate akan dijalankan ulang."
    else
      err "Branch tertinggal dari remote main. Rebase dulu (git rebase $REMOTE_NAME/main) atau panggil ulang dengan --rebase."
    fi
  else
    ok "Branch up-to-date dengan $REMOTE_NAME/main."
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
  info "Langkah 3: git push $REMOTE_NAME $branch (batch)..."
  run "git" "push" "$REMOTE_NAME" "$branch"
  ok "Push selesai."

  # Langkah 4: buka PR (atau reuse PR yang sudah ada)
  info "Langkah 4: Buka PR via gh pr create (base: main)..."
  local repo
  repo="$(get_repo_name)"

  if gh pr view "$branch" --repo "$repo" --json state >/dev/null 2>&1; then
    info "PR sudah ada untuk branch '$branch', melewati pembuatan PR baru."
    run "gh" "pr" "view" "$branch" "--repo" "$repo" "--json" "state,url"
  else
    run "gh" "pr" "create" "--head" "$branch" "--base" "$DEFAULT_BASE" "--repo" "$repo" \
      --title "$branch" \
      --body "PR otomatis dari git-agent (branch: $branch)"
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
  worktree cleanup <path> [--apply]
  push <branch> [--build|--no-build|--verified|--rebase]  Alur push gate (cek remote main + build gate otomatis -> push -> PR)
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
        cleanup) cmd_worktree_cleanup "${3:-}" "${4:-}" ;;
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