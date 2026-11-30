# Catatan Keamanan

Dokumen ini menjelaskan apa yang dikerjakan untuk membuat APK HiHu Agent sulit diperiksa dan
diutak-atik isinya, serta batas jujur dari setiap langkah.

## 1. Hardening saat build (release)

| Langkah | Konfigurasi | Efek |
|---|---|---|
| R8 penuh | `android.enableR8.fullMode=true`, `isMinifyEnabled=true` | Semua kode dioptimasi dan diobfuskasi, simpan `--release`. |
| Agresivitas obfuscation | `-repackageclasses ''`, `-allowaccessmodification`, `-adaptclassstrings`, `-dontusemixedcaseclassnames` | Nama kelas dan anggota diacak total, seluruh kelas dikumpulkan di satu paket sehingga struktur asli hilang. |
| Nama sumber | `-renamesourcefileattribute SourceFile` | Stack trace tidak membocorkan nama berkas `.kt` asli. |
| Metadata Kotlin | tidak memakai `-keepkotlinmetadata` | Metadata Kotlin dibuang, dekompiler tidak bisa merekonstruksi deklarasi Kotlin dengan rapi. |
| Resource shrink | `isShrinkResources=true` | String, layout, dan drawable yang tidak terpakai dibuang. |
| Log | `-assumenosideeffects class android.util.Log { d,v,i,w }` | Panggilan log debug dihapus dari build release. |
| Debug info | `isDebuggable=false`, `isJniDebuggable=false` | APK tidak bisa di-debug dengan `adb jdwp`/debugger. |
| Backup | `android:allowBackup="false"`, `fullBackupContent=false` | Data sesi tidak bisa ditarik lewat `adb backup`. |
| Signing | keystore RSA 4096, skema v2+v3, v1 dimatikan | APK tidak bisa dipasang ulang tanpa kunci Anda. |

## 2. Integrity guard (anti bongkar-pasang)

`security/AppIntegrity.kt` membandingkan sidik SHA-256 sertifikat penanda tangan APK yang sedang
berjalan dengan nilai pin yang ditanam saat build (`BuildConfig.EXPECTED_SIGNER_SHA256`, diisi
Gradle dari `hihu.signerSha256` atau dari keystore release).

Bila tidak cocok, `MainActivity` menampilkan `TamperedScreen` (layar monokrom, tanpa emoji) dan
menutup aplikasi setelah 4 detik. Build `debug` melewati pemeriksaan ini supaya pengembangan tetap
nyaman.

Skenario yang diblokir: APK dibongkar dengan `apktool`, diubah, lalu ditandatangani ulang dengan
kunci lain. Skenario yang tidak diblokir: modifikasi yang mempertahankan tanda tangan asli (praktis
mustahil tanpa kunci), atau hook runtime pada perangkat yang sudah di-root (Frida, Xposed) yang
mematikan pemeriksaan sebelum dijalankan.

## 3. Permukaan jaringan

- Bridge perintah hanya bind ke `127.0.0.1:8643`, tidak bisa dijangkau dari jaringan luar.
- Setiap permintaan bridge wajib `Authorization: Bearer <token>`; token tidak lagi punya nilai
  default di repositori publik (wajib `BRIDGE_KEY`).
- `network_security_config.xml` mengizinkan cleartext HTTP karena endpoint bersifat lokal
  (`localhost`, `127.0.0.1`, `::1`, emulator host). Ini trade-off yang disengaja: banyak pengguna
  menjalankan agent di homeserver HTTP polos. Kalau endpoint Anda HTTPS, tidak ada alasan membiarkan
  cleartext; persempit `base-config` ke `cleartextTrafficPermitted="false"`.

## 4. Rahasia

Tidak ada token, password, atau kunci API yang ditulis di sumber. Nilai berikut diambil dari luar
repositori saat build:

- `hihu.bridgeKey` dari `~/.gradle/gradle.properties`.
- Kredensial keystore dari `~/.hihu-keys/keystore.properties`.

Token yang dikompilasi ke APK (misalnya token bridge default) tetap dapat diekstrak dari dex oleh
orang yang cukup gigih. Karena itu, jangan menganggap APK sebagai tempat menyimpan rahasia: anggap
APK sebagai kode yang bisa dibaca, hanya mahal.

## 5. Laporan masalah

Temuan keamanan dapat dilaporkan lewat issue pada repositori ini tanpa menyertakan eksploit siap
pakai untuk perangkat orang lain.