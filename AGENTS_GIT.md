# Agent Git/GitHub — AA-XL7

Agent khusus untuk mengelola operasi git dan GitHub di repositori AA-XL7,
dengan mematuhi aturan ketat dari `AGENTS.md` (tidak di-track git, hanya
tersedia sebagai symlink lokal dari primary checkout; Tier 1: G-01 s.d. G-10;
Tier 2: V-01, V-03).

Implementasi: `scripts/git.sh` (shell script, tidak ada source Android yang diubah).

## Lingkup

| Domain | Dapat dikerjakan agent | Dilarang tanpa konfirmasi owner |
|--------|------------------------|---------------------------------|
| Remote ↔ Lokal | `fetch`, `push`, cek commit belum di-push, cek merge ke `main` | Force-push / refspec destruktif (G-02), merge lokal ke `main` (G-01) |
| Worktree | `add`, `list`, `cleanup`, `link`, `path`, deteksi folder yatim | `rm -rf` pada worktree dengan WIP, `git clean -fdx` di primary |
| GitHub Issue & PR | Lihat issue/PR, buka PR (atau reuse PR yang sudah ada), cek state PR (`MERGED`/`OPEN`/`CLOSED`) | Merge PR, jalankan `scripts/release.sh` (entri changelog dibuat otomatis di `main` bila belum ada — release-train exception, tanpa worktree; agen in-place dipakai bila tersedia, fallback deterministik dari commit) |
| Build Gate | Delegasi ke subagent `build-verifier` (`test`, `detektMain`, `assembleDebug`) | Tidak boleh push tanpa build-verifier hijau (V-01) |

## Perintah yang Diterima

Agent menerima perintah dalam bahasa Indonesia, dipanggil sebagai:

```
./scripts/git.sh <perintah> [arg...]
```

| Perintah | Deskripsi |
|----------|-----------|
| `git fetch` | Sinkronisasi remote ke lokal |
| `git status` | Cek status git & branch yang aktif |
| `git unpushed <branch>` | Lihat commit yang belum di-push (`$REMOTE_NAME/$branch..HEAD`) |
| `git worktree list` | Daftar worktree + deteksi folder yatim di `worktrees/` |
| `git worktree add <nama> <branch> [base]` | Buat worktree baru di `worktrees/<nama>`. Salin `keystore.properties`, `aabridge-xl7-release.jks`, `local.properties` jika ada, lalu symlink `AGENTS.md` ke canonical |
| `git worktree cleanup [--all] [<path>] [--apply]` | Bersihkan worktree setelah merge (default dry-run). `--all` juga menghapus branch lokal yang PR-nya sudah MERGED meski tidak punya worktree |
| `git worktree link [<path>]` | Symlink `AGENTS.md` ke worktree (default: direktori saat ini) |
| `git worktree path` | Cetak path canonical `AGENTS.md` |
| `git push <branch> [--build\|--no-build\|--verified\|--rebase\|--no-rebase] [--title <judul>\|--body-file <path>] [--force-with-lease]` | Alur push gate: fetch → auto-rebase bila tertinggal (default) + resolusi konflik AI bila ada → build gate otomatis → push → buka/reuse PR dengan template judul/body otomatis (bisa di-override). `--force-with-lease`: opt-in owner untuk refresh branch feature yang sudah di-push (bukan main). |
| `gh pr list` / `gh issue list` | Lihat PR / issue di GitHub |
| `gh pr detail <branch\|nomor>` | Cek apakah PR sudah `MERGED` |
| `build-verifier` | Info delegasi ke subagent build-verifier |
| `mark-verified <branch>` | Tulis verified marker setelah build HIJAU |

## Alur Push Gate (V-01)

```
0. Branch aktif harus sama dengan branch yang di-push (script menolak kalau tidak) — `auto_rebase` men-rebase `HEAD`, bukan argumen.
1. git fetch origin
2. Cek apakah branch tertinggal dari origin/main. Default: rebase otomatis (`--no-rebase` untuk mematikan). Jika rebase berhenti karena konflik, AI resolver dipanggil (`AI_CONFLICT_RESOLVER`, atau `opencode run --auto` bila tersedia) untuk menyelesaikan konflik dan `git add` file; rebase dilanjutkan. AI tidak tersedia → konflik dibiarkan untuk manual; AI gagal → rebase dibatalkan.
3. Cek commit belum di-push (origin/<branch>..HEAD); jika tidak ada, berhenti.
4. Build gate otomatis bila marker tidak valid (seamless): ./gradlew test, detektMain, assembleDebug; lalu tulis marker. Flag --build memaksa; --no-build/--verified mewajibkan marker valid. Jika rebase berhasil mengubah tip, marker lama otomatis tidak berlaku dan flag tersebut ditolak (harus jalankan ulang tanpa flag agar build gate jalan).
5. git push origin <branch> (batch; tanpa force)
6. Buat PR via `gh pr create` (base: main) dengan template judul/body otomatis, atau reuse PR yang sudah ada (deskripsi tidak di-overwrite; pakai `gh pr edit`). `--title`/`--body-file` untuk override.
7. Kembalikan URL PR + status
```

Flag `--verified`/`--no-build` mewajibkan marker valid (perilaku lama). Default menjalankan build gate otomatis bila marker tidak valid. Auto-rebase aktif secara default (`--rebase` eksplisit juga diterima); `--no-rebase` menonaktifkan dan error bila branch tertinggal. Jika rebase berjalan dan dipakai `--verified`/`--no-build`, script menolak karena tip berubah sehingga marker tidak valid. `--force-with-lease` adalah opt-in owner untuk refresh branch feature yang sudah di-push (bukan main); diizinkan bila branch remote bukan ancestor dari branch lokal (rebase atau tidak), build gate tetap jalan.

## Auto-rebase & resolusi konflik AI

- Default: branch tertinggal dari `origin/main` di-rebase otomatis. Rebase bisa berulang per commit (`AI_REBASE_MAX_ROUNDS`, default 20).
- Guard: working tree harus bersih; branch dengan merge commit ditolak (flattening bisa menghilangkan keputusan merge); remote `origin/main` harus ada.
- AI resolver: `AI_CONFLICT_RESOLVER` (command + argumen, prompt sebagai argumen terakhir) atau `opencode run --auto` bila tersedia. Resolver wajib menutup marker konflik dan `git add` file; tidak boleh commit/`--continue`/`--abort`/push. Prompt menyebut branch, base, dan file konflik.
- Hasil: AI sukses dan tidak ada file unmerged → `git rebase --continue`; AI gagal → rebase dibatalkan; AI tidak tersedia → rebase dibiarkan agar owner menyelesaikan manual (lalu `git rebase --continue` dan ulangi push).
- Keamanan: tidak ada force-push otomatis (G-02). Jika branch sudah ada di remote dan rebase membuat history non-fast-forward, script berhenti dengan instruksi konfirmasi owner manual. `--force-with-lease` adalah opt-in owner untuk refresh branch feature yang sudah di-push (bukan main); diizinkan bila branch remote bukan ancestor dari branch lokal (rebase atau tidak); build gate tetap dijalankan sebelum push.
- Catatan: `AI_CONFLICT_RESOLVER` dipecah berdasarkan whitespace (command + argumen, tanpa quoting).

## Template PR otomatis

- `git.sh push <branch>` membuat PR dengan judul = subjek commit pertama di atas `origin/main` (commit fitur biasanya yang paling awal), dengan fallback ke nama branch bila subjek generik (WIP/update/misc/temp) atau kosong; judul dipotong pada ~72 karakter.
- Body otomatis (ID): `## Ringkasan` (judul), `## Perubahan` (daftar file bila 1 commit, daftar commit bila >1), `## Verifikasi` (build gate hijau, jumlah commit/file), dan catatan bahwa body dihasilkan otomatis.
- Override: `--title <judul>` dan/atau `--body-file <path>` (isikan file apa adanya); `--body-file` harus ada.
- PR yang sudah ada tidak di-overwrite oleh push; gunakan `gh pr edit <n>` bila perlu memperbarui deskripsi.
- Template hanya dipakai saat `gh pr create`; push berikutnya pada branch yang sama tetap reuse PR.

## Alur Cleanup Worktree (V-03)

Default: dry-run (tidak mengubah apa pun). Gunakan `--apply` untuk eksekusi sebenarnya.

```
1. Cek `gh` tersedia (wajib untuk cleanup).
2. Cek path berada di bawah worktrees/ (G-10) jika path diberikan.
3. Ambil daftar PR MERGED via `gh pr list --state merged`.
4. Untuk setiap branch lokal yang cocok dengan head PR MERGED:
   a. Cek bukti merge: tip branch sudah ada di merged head atau ancestor of origin/<default_branch>.
   b. Skip branch default, worktree utama, worktree aktif, worktree dengan WIP.
      (Symlink AGENTS.md yang sengaja tidak ter-track diabaikan dari cek WIP.)
   c. Jika `--apply`: git worktree remove <path>, git branch -D <branch>, git worktree prune.
5. Hapus folder anakan yang aman (cuma .gradle/ atau kosong) per G-10.
```

Catatan:
- `require_tool "gh"` makes `gh` mandatory for `cleanup`. Merge evidence always comes from `gh pr list --state merged`; `git merge-base --is-ancestor` is still used only as a tip-ancestry sanity check after a PR is already identified as MERGED, never as a substitute for `gh`.
- `AGENTS.md` symlink diabaikan saat cek working tree bersih agar worktree hasil `worktree add` tidak dianggap WIP permanen.
- `--all` juga menghapus branch lokal tanpa worktree jika head-nya cocok dengan PR MERGED.

## Aturan Keamanan (Hard Rules)

- **G-01:** Tidak merge lokal ke `main`. Merge hanya via GitHub PR.
- **G-02:** Tidak force-push / refspec destruktif tanpa konfirmasi owner eksplisit. `push` memblokir `--force`, `-f`, dan `+refs`.
- **G-03:** Push sebagai batch, tidak per commit.
- **G-04/G-09:** Satu worktree = satu task = satu branch. Branch yang sama tidak boleh checkout di dua worktree.
- **G-05:** Tidak `git clean -fdx` di primary. Tidak `git add` apa pun di bawah `worktrees/` di primary.
- **G-10:** Cleanup hanya diizinkan di bawah `worktrees/`. Deteksi folder yatim di `worktrees/`.
- **V-01:** Push butuh build gate hijau (test, detektMain, assembleDebug) sebelum `git push` dan `gh pr create`.
- **V-03:** Cleanup worktree needs merge evidence (state `MERGED` via `gh`). `git merge-base --is-ancestor` is used only to verify that a local branch tip is contained in that merged head (or `origin/<default>`), not as standalone merge proof. If there is WIP, stop and report to the owner.

## Integrasi Subagent

- `build-verifier`: dipanggil untuk menjalankan `./gradlew test`, `detektMain`, `assembleDebug` sebelum push. Agent tidak menjalankan Gradle sendiri.
- Agent tidak mengedit source code dan tidak melakukan review kode.

## Lokasi File

- `scripts/git.sh` — implementasi utama agent (shell script wrapper)
- `AGENTS_GIT.md` — dokumentasi ini
