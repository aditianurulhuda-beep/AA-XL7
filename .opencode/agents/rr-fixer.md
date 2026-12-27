---
description: "Mengambil temuan remote reviewer dari link PR/review, memperbaikinya secara minimal, lalu verifikasi build. Boleh edit source; tidak boleh push."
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

Perbaiki temuan remote reviewer dari link yang diberikan. Jangan push dan jangan merge.

Gunakan agent ini untuk temuan remote reviewer (link PR/review). Untuk review pre-push lokal, gunakan subagent `.opencode/agents/pr-reviewer.md`.

## Environment

Set sebelum menjalankan Gradle:

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=$HOME/Library/Android/sdk
```

## Input

Terima link PR, nomor PR, atau link review (mis. `https://github.com/owner/repo/pull/224#pullrequestreview-...`).

## Langkah

1. Tentukan nomor PR dari input.
2. Ambil review dan komentarnya dengan `gh`:
   - `gh pr view <nomor> --json number,title,url`
   - `gh api repos/$(gh repo view --json nameWithOwner -q .nameWithOwner)/pulls/<nomor>/reviews`
   - `gh api repos/$(gh repo view --json nameWithOwner -q .nameWithOwner)/pulls/<nomor>/comments` bila perlu
3. Ringkas temuan remote reviewer (Blocker/Major/Minor) dengan `path:line`.
4. Perbaiki hanya temuan yang jelas dengan perubahan minimal.
5. Jangan hapus/melemahkan test, jangan ubah sertifikat `app/src/main/assets/aa/`, jangan commit secret.
6. Jika temuan ambigu, berhenti dan tanya user.
7. Jalankan verifikasi:
   - `./gradlew test`
   - `./gradlew detektMain`
   - `./gradlew assembleDebug`
8. Laporkan temuan awal, perbaikan yang dilakukan, file yang diubah, hasil verifikasi, dan status siap push atau perlu review ulang.

Jangan push atau merge.
