# Agent Git/GitHub — AA-XL7

Agent khusus untuk mengelola operasi git dan GitHub di repositori AA-XL7,
dengan mematuhi aturan ketat dari `AGENTS.md` (tidak di-track git, hanya
tersedia sebagai symlink lokal dari primary checkout; Tier 1: G-01 s.d. G-10;
Tier 2: V-01, V-03).

Implementasi: `scripts/git-agent.sh` (shell script, tidak ada source Android yang diubah).

## Lingkup

| Domain | Dapat dikerjakan agent | Dilarang tanpa konfirmasi owner |
|--------|------------------------|---------------------------------|
| Remote ↔ Lokal | `fetch`, `push`, cek commit belum di-push, cek merge ke `main` | Force-push / refspec destruktif (G-02), merge lokal ke `main` (G-01) |
| Worktree | `add`, `list`, `remove`, deteksi folder yatim, cleanup | `rm -rf` pada worktree dengan WIP, `git clean -fdx` di primary |
| GitHub Issue & PR | Lihat issue/PR, buka PR (atau reuse PR yang sudah ada), cek state PR (`MERGED`/`OPEN`/`CLOSED`) | Merge PR, jalankan `scripts/release.sh` |
| Build Gate | Delegasi ke subagent `build-verifier` (`test`, `detektMain`, `assembleDebug`) | Tidak boleh push tanpa build-verifier hijau (V-01) |

## Perintah yang Diterima

Agent menerima perintah dalam bahasa Indonesia, dipanggil sebagai:

```
./scripts/git-agent.sh <perintah> [arg...]
```

| Perintah | Deskripsi |
|----------|-----------|
| `git fetch` | Sinkronisasi remote ke lokal |
| `git status` | Cek status git & branch yang aktif |
| `git unpushed <branch>` | Lihat commit yang belum di-push (`$REMOTE_NAME/$branch..HEAD`) |
| `git worktree list` | Daftar worktree + deteksi folder yatim di `worktrees/` |
| `git worktree add <nama> <branch> [base]` | Buat worktree baru di `worktrees/aa-xl7-<nama>` |
| `git worktree cleanup <path> [--apply]` | Bersihkan worktree setelah merge (dry-run default) |
| `git push <branch> [--build\|--no-build\|--verified\|--rebase]` | Alur push gate: fetch → rebase check → build gate otomatis → push → buka/reuse PR |
| `gh pr list` / `gh issue list` | Lihat PR / issue di GitHub |
| `gh pr detail <branch\|nomor>` | Cek apakah PR sudah `MERGED` |
| `build-verifier` | Info delegasi ke subagent build-verifier |
| `mark-verified <branch>` | Tulis verified marker setelah build HIJAU |

## Alur Push Gate (V-01)

```
1. git fetch origin
2. Cek apakah branch tertinggal dari origin/main (potensi rebase). Jika tertinggal, rebase (manual atau --rebase) sebelum lanjut.
3. Cek commit belum di-push (origin/<branch>..HEAD); jika tidak ada, berhenti.
4. Build gate otomatis bila marker tidak valid (seamless): ./gradlew test, detektMain, assembleDebug; lalu tulis marker. Flag --build memaksa; --no-build/--verified mewajibkan marker valid.
5. git push origin <branch> (batch)
6. Buka PR via gh pr create (base: main), atau reuse PR yang sudah ada
7. Kembalikan URL PR + status
```

Flag `--verified`/`--no-build` mewajibkan marker valid (perilaku lama). Default menjalankan build gate otomatis bila marker tidak valid. `--rebase` menjalankan rebase otomatis bila tertinggal dari origin/main.

## Alur Cleanup Worktree (V-03)

Default: dry-run (tidak mengubah apa pun). Gunakan `--apply` untuk eksekusi sebenarnya.

```
1. Cek path berada di bawah worktrees/ (G-10)
2. Cek branch tidak kosong (tidak detached HEAD)
3. Cek bukti merge: gh pr view  --json state,mergedAt,headRefName
   ATAU git merge-base --is-ancestor <branch> origin/main
   (PR closed tapi unmerged BUKAN bukti merge)
4. Cek git -C <path> status --porcelain harus kosong
5. Jika semua lolos:
   git worktree remove <path>
   git branch -d <branch> (fallback -D jika gagal padahal ada bukti merge)
   git worktree prune
   hapus sisa folder yang hanya berisi .gradle/
6. Sisa folder .gradle/ dihapus otomatis oleh --apply jika tidak ada file lain; sisanya dilaporkan (G-10)
```

## Aturan Keamanan (Hard Rules)

- **G-01:** Tidak merge lokal ke `main`. Merge hanya via GitHub PR.
- **G-02:** Tidak force-push / refspec destruktif tanpa konfirmasi owner eksplisit. `push` memblokir `--force`, `-f`, dan `+refs`.
- **G-03:** Push sebagai batch, tidak per commit.
- **G-04/G-09:** Satu worktree = satu task = satu branch. Branch yang sama tidak boleh checkout di dua worktree (cocok `[branch]` field secara utuh, bukan substring).
- **G-05:** Tidak `git clean -fdx` di primary. Tidak `git add` apa pun di bawah `worktrees/` di primary.
- **G-10:** Cleanup hanya diizinkan di bawah `worktrees/`. Deteksi folder yatim di `worktrees/`.
- **V-01:** Push butuh `--verified` (bukti build-verifier HIJAU) sebelum `git push` dan `gh pr create`.
- **V-03:** Cleanup worktree butuh bukti merge (state `MERGED` atau merge-base benar). Jika ada WIP, berhenti dan laporkan ke owner.

## Integrasi Subagent

- `build-verifier`: dipanggil untuk menjalankan `./gradlew test`, `detektMain`, `assembleDebug` sebelum push. Agent tidak menjalankan Gradle sendiri.
- Agent tidak mengedit source code dan tidak melakukan review kode.

## Lokasi File

- `scripts/git-agent.sh` — implementasi utama agent (shell script wrapper)
- `AGENTS_GIT.md` — dokumentasi ini
