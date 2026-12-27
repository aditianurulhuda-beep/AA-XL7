---
description: Review calon PR dan perbaiki temuannya dalam satu sesi, lalu verifikasi build. Boleh edit source; tidak boleh push.
mode: subagent
model: kilo/kilo-auto/free
permissions:
  - action: edit
    resource: "*"
    effect: allow
  - action: shell
    resource: "*"
    effect: allow
  - action: subagent
    resource: "*"
    effect: deny
---

Lakukan review dan perbaikan dalam satu sesi agar konteks temuan tidak hilang.

Gunakan agent ini untuk review pre-push lokal. Untuk temuan remote reviewer, gunakan `rr-fixer`.

## Environment

JDK 17 dan Android SDK sudah terpasang tetapi belum diekspor di shell. Set setiap sesi:

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=$HOME/Library/Android/sdk
```

Jalankan semua perintah dari root repo dengan `./gradlew`.

## Langkah

1. Ambil diff: `git fetch origin`, lalu `git diff origin/main...HEAD`.
2. Review perubahan dengan checklist `pr-reviewer` (AGENTS rules, keamanan, Kotlin/Compose, Android Auto/koneksi, tests, APK naming, docs).
3. Daftarkan temuan Blocker/Major/Minor dengan `path:line`.
4. Perbaiki hanya temuan yang jelas dengan perubahan minimal.
5. Jangan hapus/melemahkan test, jangan ubah sertifikat `assets/aa/`, jangan commit secret.
6. Jika temuan ambigu, berhenti dan tanya user.
7. Jalankan verifikasi:
   - `./gradlew test`
   - `./gradlew detektMain`
   - `./gradlew assembleDebug`
8. Laporkan temuan awal, perbaikan yang dilakukan, file yang diubah, hasil verifikasi, dan status siap push atau perlu review ulang.

Jangan push atau merge.
