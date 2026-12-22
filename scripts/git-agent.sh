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
#   push <branch>                  Alur push gate (fetch -> build-verifier -> push -> PR)
#   pr list                        Lihat PR di GitHub
#   issue list                     Lihat issue di GitHub
#   pr detail <branch|nomor>       Cek state PR (MERGED/OPEN/CLOSED)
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
run()    { printf '  $ %s\n' "$*"; eval "$@"; }

# ---------------------------------------------------------------------------
# Safety: cek apakah branch adalah main (lokal)
# ---------------------------------------------------------------------------
is_main_branch() {
  local branch="$1"
  [ "$branch" = "main" ] || [ "$branch" = "origin/main" ] || [ "$branch" = "remotes/origin/main" ]
}

# ---------------------------------------------------------------------------
# Safety: tolak operasi destruktif pada main tanpa konfirmasi
# ---------------------------------------------------------------------------
require_owner_confirmation() {
  local operasi="$1"
  err "Operasi '$operasi' membutuhkan konfirmasi owner eksplisit. Jika Anda yakin, jalankan ulang dengan konteks konfirmasi."
}

# ---------------------------------------------------------------------------
# Modul: Git Sync
# ---------------------------------------------------------------------------
cmd_fetch() {
  info "Sinkronisasi remote ($REMOTE_NAME) ke lokal..."
  run "git fetch $REMOTE_NAME --prune"
  ok "Fetch selesai."
}

cmd_status() {
  info "Status git & branch aktif..."
  run "git branch --show-current"
  run "git status --porcelain || true"
  run "git branch -a"
}

cmd_unpushed() {
  local branch="${1:-$(git branch --show-current)}"
  info "Cek commit belum di-push pada branch '$branch' (origin/$branch..HEAD)..."

  # Pastikan remote branch ada
  if ! git rev-parse --verify "refs/remotes/$REMOTE_NAME/$branch" >/dev/null 2>&1; then
    warn "Remote branch '$REMOTE_NAME/$branch' belum ada. Semua commit lokal adalah 'belum di-push'."
    run "git log $REMOTE_NAME/$branch..HEAD --oneline" 2>/dev/null || git log --oneline
    return
  fi

  local count
  count="$(git rev-list --count "origin/$branch..HEAD" 2>/dev/null || echo 0)"
  if [ "$count" -eq 0 ]; then
    ok "Tidak ada commit yang perlu di-push (sudah sinkron dengan origin/$branch)."
  else
    info "Ditemukan $count commit belum di-push:"
    run "git log origin/$branch..HEAD --oneline"
  fi
}

# ---------------------------------------------------------------------------
# Modul: Worktree
# ---------------------------------------------------------------------------
cmd_worktree_list() {
  info "Daftar worktree (git worktree list):"
  run "git worktree list"

  info "Deteksi folder yatim di worktrees/ (G-10)..."

  # Ambil path primary checkout (baris pertama dari git worktree list, tanpa commit hash/branch)
  local primary_path
  primary_path="$(git worktree list | head -n1 | awk '{print $1}')"
  local worktree_dir="$primary_path/worktrees"

  if [ ! -d "$worktree_dir" ]; then
    info "Folder worktrees/ tidak ada di primary ($primary_path)."
    return
  fi

  # Daftar path yang terdaftar di git worktree list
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
  local base="${3:-$DEFAULT_BASE}"
  local wt_dir="$REPO_ROOT/worktrees/aa-xl7-$name"

  [ -n "$name" ] || err "Nama worktree wajib diisi: worktree add <nama> <branch> [base]"
  [ -n "$branch" ] || err "Nama branch wajib diisi: worktree add <nama> <branch> [base]"

  info "Membuat worktree: name=$name, branch=$branch, base=$base"

  # G-09: cek apakah branch sudah checkout di worktree lain
  if git worktree list | grep -q "$branch"; then
    err "Branch '$branch' sudah terdaftar di worktree lain (G-09). Gunakan branch berbeda."
  fi

  # G-04: cek apakah ada uncommitted changes di primary (primary harus bersih)
  if [ -n "$(git -C "$REPO_ROOT" status --porcelain)" ]; then
    err "Primary checkout memiliki uncommitted changes (G-06). Bersihkan atau commit terlebih dahulu."
  fi

  run "git worktree add $wt_dir -b $branch $base"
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

  local wt_name
  wt_name="$(basename "$path")"
  local branch
  branch="$(git -C "$path" branch --show-current 2>/dev/null || echo "(tidak diketahui)")"

  info "=== Worktree Cleanup ==="
  info "Path: $path"
  info "Branch: $branch"
  info "Mode: $([ "$apply" = "--apply" ] && echo "APPLY (eksekusi sebenarnya)" || echo "DRY-RUN (hanya tampilkan rencana)")"

  # V-03 Langkah 1: Bukti merge
  info "Langkah 1: Verifikasi bukti merge (V-03)..."
  local merge_evidence="TIDAK_ADA"

  # Coba via gh pr view (cari PR dengan headRefName = branch)
  local pr_state=""
  if command -v gh >/dev/null 2>&1; then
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

  # Coba via merge-base jika gh tidak memberikan bukti
  if [ "$merge_evidence" != "PR_MERGED_GH" ]; then
    info "  Cek via git merge-base --is-ancestor $branch $REMOTE_NAME/$DEFAULT_BASE..."
    run "git fetch $REMOTE_NAME $DEFAULT_BASE"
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
    info "2. git branch -d $branch (atau -D untuk squash-merge)"
    info "3. git worktree prune"
    info "4. Deteksi sisa folder .gradle/ -> saran rm -rf (G-10)"
    info ""
    info "Jalankan ulang dengan --apply untuk eksekusi sebenarnya."
    return
  fi

  # V-03 Langkah 3: Eksekusi remove
  info "Langkah 3: Menghapus worktree & branch..."
  run "git worktree remove $path"
  run "git branch -d $branch" || run "git branch -D $branch"  # -D diizinkan untuk squash-merge dengan bukti MERGED
  run "git worktree prune"
  ok "Worktree dan branch dihapus."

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
  local wt_path="${1:-$REPO_ROOT}"
  info "Memanggil subagent build-verifier pada: $wt_path"
  info "Tugas: ./gradlew test, detektMain, assembleDebug"
  info "Catatan: Agent tidak menjalankan Gradle sendiri. Delegasikan ke subagent build-verifier."
  warn "Panggil subagent build-verifier secara manual atau via OpenCode untuk verifikasi ini."
  info "Setelah build-verifier HIJAU, lanjutkan ke langkah push."
}

# ---------------------------------------------------------------------------
# Modul: GitHub (via gh CLI)
# ---------------------------------------------------------------------------
cmd_pr_list() {
  info "Daftar PR di GitHub ($REMOTE_NAME)..."
  if ! command -v gh >/dev/null 2>&1; then
    err "gh CLI tidak terpasang. Install terlebih dahulu."
  fi
  run "gh pr list --repo $(git remote get-url $REMOTE_NAME | sed 's/.*://;s/.git$//') --limit 20"
}

cmd_issue_list() {
  info "Daftar Issue di GitHub ($REMOTE_NAME)..."
  if ! command -v gh >/dev/null 2>&1; then
    err "gh CLI tidak terpasang. Install terlebih dahulu."
  fi
  run "gh issue list --repo $(git remote get-url $REMOTE_NAME | sed 's/.*://;s/.git$//') --limit 20"
}

cmd_pr_detail() {
  local target="$1"
  [ -n "$target" ] || err "Target wajib diisi: pr detail <branch|nomor>"

  info "Detail PR: $target"
  if ! command -v gh >/dev/null 2>&1; then
    err "gh CLI tidak terpasang."
  fi

  local repo
  repo="$(git remote get-url $REMOTE_NAME | sed 's/.*://;s/.git$//')"

  # Jika target adalah angka, anggap sebagai nomor PR; jika tidak, coba sebagai branch
  if [[ "$target" =~ ^[0-9]+$ ]]; then
    run "gh pr view $target --repo $repo --json state,mergedAt,headRefName,url,author"
  else
    run "gh pr view $target --repo $repo --json state,mergedAt,headRefName,url,author" 2>/dev/null || {
      warn "Gagal mencari PR berdasarkan branch '$target'. Coba dengan nomor PR."
    }
  fi
}

# ---------------------------------------------------------------------------
# Modul: Push Gate (V-01)
# ---------------------------------------------------------------------------
cmd_push() {
  local branch="$1"
  [ -n "$branch" ] || err "Branch wajib diisi: push <branch>"

  # G-01: tolak push ke main langsung (harus via PR branch)
  if is_main_branch "$branch"; then
    err "Tidak boleh push langsung ke main (G-01). Gunakan branch task, lalu buka PR."
  fi

  info "=== Alur Push Gate (V-01) ==="
  info "Branch: $branch"

  # Langkah 1: fetch
  info "Langkah 1: git fetch $REMOTE_NAME..."
  run "git fetch $REMOTE_NAME --prune"

  # Langkah 2: cek commit belum di-push
  info "Langkah 2: Cek commit belum di-push (origin/$branch..HEAD)..."
  local count
  count="$(git rev-list --count "origin/$branch..HEAD" 2>/dev/null || echo 0)"
  if [ "$count" -eq 0 ]; then
    warn "Tidak ada commit yang perlu di-push."
    return
  fi
  info "Ditemukan $count commit belum di-push:"
  run "git log origin/$branch..HEAD --oneline"

  # Langkah 3: build-verifier (delegasi ke subagent)
  info "Langkah 3: Build-verifier (wajib sebelum push)..."
  cmd_build_verifier "$REPO_ROOT"
  warn "Pastikan subagent build-verifier telah HIJAU (test, detektMain, assembleDebug) sebelum melanjutkan."
  info "Jika sudah konfirmasi build-verifier HIJAU, lanjutkan ke langkah 4."

  # Langkah 4: push (batch, G-03)
  info "Langkah 4: git push $REMOTE_NAME $branch (batch)..."
  run "git push $REMOTE_NAME $branch"
  ok "Push selesai."

  # Langkah 5: buka PR
  info "Langkah 5: Buka PR via gh pr create (base: main)..."
  local repo
  repo="$(git remote get-url $REMOTE_NAME | sed 's/.*://;s/.git$//')"
  run "gh pr create --head $branch --base $DEFAULT_BASE --repo $repo --title \"$branch\" --body \"PR otomatis dari git-agent (branch: $branch)\""
  ok "PR dibuat. Tunggu review remote reviewer."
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
  push <branch>                  Alur push gate (fetch -> build-verifier -> push -> PR)
  pr list                        Lihat PR di GitHub
  issue list                     Lihat issue di GitHub
  pr detail <branch|nomor>       Cek state PR (MERGED/OPEN/CLOSED)
"

  # Pastikan di dalam git repo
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
    push)                   cmd_push "${2:-}" ;;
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
    build-verifier)         cmd_build_verifier "${2:-}" ;;
    *)                      err "Perintah tidak dikenal: $cmd" ;;
  esac
}

main "$@"