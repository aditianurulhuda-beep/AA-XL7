# Agent Git/GitHub — AA-XL7

Agent khusus untuk mengelola operasi git dan GitHub di repositori AA-XL7,
dengan mematuhi aturan ketat dari `AGENTS.md` (Tier 1: G-01 s.d. G-10;
Tier 2: V-01, V-03).

## Lingkup

| Domain | Dapat dikerjakan agent | Dilarang tanpa konfirmasi owner |
|--------|------------------------|---------------------------------|
| Remote ↔ Lokal | `fetch`, `push`, cek commit belum di-push, cek merge ke `main` | Force-push `main`, merge lokal ke `main` |
| Worktree | `add`, `list`, `remove`, deteksi folder yatim, cleanup | `rm -rf` pada worktree dengan WIP, `git clean -fdx` di primary |
| GitHub Issue & PR | Lihat issue/PR, buka PR, cek state PR (`MERGED`/`OPEN`/`CLOSED`) | Merge PR, jalankan `scripts/release.sh` |
| Build Gate | Delegasi ke subagent `build-verifier` (`test`, `detektMain`, `assembleDebug`) | Tidak boleh push tanpa build-verifier hijau |

## Perintah yang Diterima

Agent menerima perintah dalam bahasa Indonesia:

| Perintah | Deskripsi |
|----------|-----------|
| `git fetch` | Sinkronisasi remote ke lokal |
| `git status` | Cek status git & branch yang aktif |
| `git unpushed <branch>` | Lihat commit yang belum di-push (`origin/<branch>..HEAD`) |
| `git worktree list` | Daftar worktree + deteksi folder yatim di `worktrees/` |
| `git worktree add <nama> <branch> [base]` | Buat worktree baru di `worktrees/aa-xl7-<nama>` |
| `git worktree cleanup <path> [--apply]` | Bersihkan worktree setelah merge (dry-run default) |
| `git push <branch>` | Alur push gate: fetch → build-verifier → push → buka PR |
| `gh pr list` / `gh issue list` | Lihat PR / issue di GitHub |
| `gh pr detail <branch\|nomor>` | Cek apakah PR sudah `MERGED` |

## Alur Push Gate (V-01)

```
1. git fetch origin
2. Cek commit belum di-push (origin/<branch>..HEAD)
3. Panggil subagent build-verifier:
   ./gradlew test
   ./gradlew detektMain
   ./gradlew assembleDebug
4. Jika HIJAU: git push origin <branch> (batch, per G-03)
5. Buka PR via gh pr create (base: main)
6. Kembalikan URL PR + status
```

## Alur Cleanup Worktree (V-03)

Default: dry-run (tidak mengubah apa pun). Gunakan `--apply` untuk eksekusi sebenarnya.

```
1. Cek bukti merge: gh pr view  --json state,mergedAt,headRefName
   ATAU git merge-base --is-ancestor <branch> origin/main
   (PR closed tapi unmerged BUKAN bukti merge)
2. Cek git -C <path> status --porcelain harus kosong
3. Cek branch tidak punya commit di luar PR
4. Jika semua lolos:
   git worktree remove <path>
   git branch -d <branch> (atau -D untuk squash-merge)
   git worktree prune
5. Deteksi sisa folder .gradle/ -> saran rm -rf (G-10)
```

## Aturan Keamanan (Hard Rules)

- **G-01:** Tidak merge lokal ke `main`. Merge hanya via GitHub PR.
- **G-02:** Tidak force-push `main` tanpa konfirmasi owner eksplisit.
- **G-03:** Push sebagai batch, tidak per commit.
- **G-04/G-09:** Satu worktree = satu task = satu branch. Branch yang sama tidak boleh checkout di dua worktree.
- **G-05:** Tidak `git clean -fdx` di primary. Tidak `git add` apa pun di bawah `worktrees/` di primary.
- **V-03:** Cleanup worktree butuh bukti merge (state `MERGED` atau merge-base benar). Jika ada WIP, berhenti dan laporkan ke owner.

## Integrasi Subagent

- `build-verifier`: dipanggil untuk menjalankan `./gradlew test`, `detektMain`, `assembleDebug` sebelum push. Agent tidak menjalankan Gradle sendiri.
- Agent tidak mengedit source code dan tidak melakukan review kode.

## Lokasi File

- `scripts/git-agent.sh` — implementasi utama agent (shell script wrapper)
- `AGENTS_GIT.md` — dokumentasi ini
