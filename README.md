# HiHu Agent

Aplikasi Android **native** (Kotlin + Jetpack Compose) untuk mengobrol dengan AI agent yang berjalan
di perangkat sendiri. Aplikasi ini adalah klien tipis: otak agent, gateway model, dan eksekutor
perintah hidup sebagai layanan lokal di Termux, sementara HP hanya mengurus UI, database sesi, dan
pemanggilan HTTP ke `127.0.0.1`.

Tidak ada emoji di seluruh antarmuka, tidak ada WebView untuk narasi, dan tidak ada framework
cross-platform. Semua UI Compose, semua ikon vektor.

---

## Unduh dan pasang (versi cepat)

APK siap pakai: `dist/HiHu-Agent-1.0.0-release.apk` (2,9 MB, sudah diminifikasi dan ditandatangani
keystore 4096-bit, **tanpa token bridge tertanam**). Pengguna cukup memasang APK ini, tidak perlu
build sendiri.

1. Unduh APK lalu buka dari pengelola berkas; izinkan "Instal dari sumber tidak dikenal" bila diminta.
2. Buka aplikasi, isi **Pengaturan Koneksi** (URL 9Router, API Key, dan Bearer token shell bridge).
3. Agar alat lokal hidup (baca/tulis berkas, perintah Termux), jalankan `termux/start-hihu-services.sh`
   lebih dulu supaya bridge port 8643 dan 9Router port 20128 menyala.

Langkah rinci ada di bagian [Penggunaan (untuk pengguna)](#penggunaan-untuk-pengguna); SHA-256 dan
sidik sertifikat ada di [Rilis siap pakai](#rilis-siap-pakai).

---

## Fitur

**Percakapan**
- Streaming jawaban lewat SSE (`/chat/completions`) dengan indikator kursor dan pembatalan kapan saja.
- Render hybrid untuk jawaban: narasi dirender `Text` Compose, sedangkan ekspresi matematika saja
  yang dirender WebView KaTeX kecil (offline, font 13.5 px, tanpa scroll internal) sehingga daftar
  chat tetap ringan.
- Parser markdown inline: tebal, miring, dan kode sebaris. Tanda bintang yang tidak berpasangan
  dibersihkan supaya tidak pernah muncul mentah.
- Riwayat sesi tersimpan (Room + cermin JSON), retensi maksimum 25 sesi terbaru.

**Agen lokal (shell bridge)**
- 9 alat lokal yang dijalankan di perangkat lewat bridge HTTP di port 8643:
  `list_files`, `read_file`, `write_file`, `patch_file`, `search_files`, `save_memory`,
  `read_memory`, `get_device_info`, `run_termux_command`.
- Loop agent multi-turn: model meminta alat, aplikasi menjalankannya, hasilnya dikirim balik.
- Monitor proses: panel ringkas di drawer (status masih/aktif, turn, jumlah run latar).

**Input**
- Lampiran lewat drawer tombol `+`: galeri, dokumen, dan kamera langsung.
- Voice-to-text memakai recognition service sistem.
- Prompt bar mengambang dengan quick prompt.

**Tema**
- Monokrom gelap/terang, empat keluarga font terkunci: Lora 700 Italic (judul brand),
  Lora 400 Regular (combo/pil/footer), Poppins 400 Regular (menu/drawer/pengaturan),
  Roboto 400 Regular (bubble chat/input/status).

**9Router Token & Quota Monitor**
- Panel quota yang menempel rata bawah (custom bottom sheet) berisi total token, biaya, request
  harian, dan status pool akun.

---

## Arsitektur singkat

```
app/src/main/java/com/local/hihuagent/
  MainActivity.kt              single-activity Compose + integrity guard
  security/AppIntegrity.kt     pinning sidik sertifikat APK
  data/local/                  Room (sesi & pesan), DataStore, cermin JSON 25 sesi
  data/model/                  model UI (AppSettings, ChatUiState, AgentActivity, ...)
  data/remote/                 HermesSseClient (SSE), RouterApiService (9Router), LocalApiClient
  domain/LocalAgentTools.kt    9 alat lokal via shell bridge 127.0.0.1:8643
  ui/components/               bubble pesan, MathText (KaTeX), drawer, monitor proses, lampiran
  ui/screen/                   ChatScreen, WelcomeScreen, SettingsScreen, UsageSheet, TamperedScreen
  ui/theme/                    palet monokrom + konfigurasi 4 font
  viewmodel/ChatViewModel.kt   state, loop agent, polling status & quota
termux/
  shell_bridge.py              server HTTP lokal Termux (port 8643) untuk menjalankan perintah
  start-hihu-services.sh       menyalakan 9Router (20128) + bridge (8643) sekali jalan
```

Alur data: `ChatViewModel` menyimpan `ChatUiState` yang mengalir ke `ChatScreen`. Permintaan model
dikirim ke endpoint chat efektif (URL AI Agent bila sakelar "Gunakan Endpoint AI Agent Terpisah"
aktif, kalau tidak mengikuti URL 9Router). Bila model meminta alat lokal, `LocalAgentTools`
memanggil bridge 8643 dan hasilnya dikembalikan ke loop agent.

---

## Kebutuhan

- JDK 17
- Android SDK: `platforms;android-35`, `build-tools;35.0.0`
- Gradle 8.9 lewat wrapper (sudah disertakan, `gradlew`)

Catatan Termux: binary build-tools bawaan Google adalah x86_64 dan tidak bisa dieksekusi di
perangkat aarch64. Pakai `aapt2` dari Termux dan arahkan Gradle ke sana:

```bash
pkg install openjdk-17 aapt2
export JAVA_HOME=$PREFIX/lib/jvm/java-17-openjdk
export ANDROID_HOME=$HOME/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
./gradlew -Pandroid.aapt2FromMavenOverride=$PREFIX/bin/aapt2 assembleDebug
```

Build di perangkat kelas menengah bisa memakan beberapa menit karena R8 bekerja penuh di release.

---

## Build

### Debug

```bash
./gradlew -Pandroid.aapt2FromMavenOverride=$PREFIX/bin/aapt2 assembleDebug
# hasil: app/build/outputs/apk/debug/HiHu-Agent-debug.apk
```

### Release (minify + shrink + tanda tangan)

Kredensial keystore sengaja tidak ada di repositori. Buat keystore sendiri lalu simpan kredensialnya
di luar repo:

```bash
mkdir -p ~/.hihu-keys
keytool -genkeypair -keystore ~/.hihu-keys/hihu-release.jks \
  -alias hihu -keyalg RSA -keysize 4096 -validity 10950 \
  -storepass '<password>' -keypass '<password>' \
  -dname "CN=HiHu Agent, O=HiHu Agent, C=ID"

cat > ~/.hihu-keys/keystore.properties <<'EOF'
storeFile=/data/data/com.termux/files/home/.hihu-keys/hihu-release.jks
storePassword=<password>
keyAlias=hihu
keyPassword=<password>
EOF
chmod 600 ~/.hihu-keys/keystore.properties
```

`app/build.gradle.kts` membaca `~/.hihu-keys/keystore.properties` bila ada; kalau tidak ada, build
release jatuh ke keystore debug (tetap bisa dibangun, tapi jangan dipublikasikan).

### Nilai sensitif lewat properti Gradle

Token shell bridge tidak ditulis di sumber. Isi lewat `~/.gradle/gradle.properties` (di luar repo):

```properties
hihu.bridgeKey=<token-bridge-anda>
# opsional, untuk memaksa ulang pin sertifikat release
hihu.signerSha256=<SIDIK-SHA256-SERTIFIKAT>
```

Sidik sertifikat didapat dengan:

```bash
keytool -exportcert -alias hihu -keystore ~/.hihu-keys/hihu-release.jks -storepass '<password>' \
  | sha256sum | cut -d' ' -f1 | tr 'a-f' 'A-F'
```

---

## Menjalankan layanan lokal (Termux)

```bash
export BRIDGE_KEY=$(python3 -c 'import secrets;print(secrets.token_hex(16))')
python3 termux/shell_bridge.py            # bridge perintah, 127.0.0.1:8643
bash termux/start-hihu-services.sh        # 9Router 20128 + bridge 8643 sekaligus
```

Lalu di aplikasi, buka **Pengaturan Koneksi** dan isi URL 9Router, URL AI Agent (bila memakai
endpoint terpisah), API Key, dan token bridge. Kolom **API Key wajib diisi** sebelum menyimpan atau
menguji koneksi.

---

## Penggunaan (untuk pengguna)

### 1. Memasang aplikasi

1. Unduh `dist/HiHu-Agent-1.0.0-release.apk` (atau file yang Anda terima dari pembuatnya).
2. Verifikasi dulu, jangan langsung pasang:

   ```bash
   sha256sum HiHu-Agent-1.0.0-release.apk
   apksigner verify --print-certs HiHu-Agent-1.0.0-release.apk
   ```

   SHA-256 harus sama dengan yang tertulis di bagian "Rilis siap pakai", dan sertifikat harus
   `CN=HiHu Agent`. Kalau berbeda, file itu sudah diubah orang lain: jangan dipasang.
3. Buka file APK, izinkan "Instal dari sumber tidak dikenal" untuk aplikasi pengelola berkas yang
   Anda pakai, lalu pasang.
4. Bila sebelumnya sudah ada versi debug, hapus dulu aplikasi lamanya. Android menolak memasang APK
   yang sertifikatnya berbeda di atas aplikasi yang sudah terpasang.

### 2. Izin yang diminta

| Izin | Kapan diminta | Kalau ditolak |
|---|---|---|
| Kamera | Saat menekan tombol kamera di drawer `+` | Foto langsung tidak bisa, lampiran lain tetap jalan |
| Mikrofon | Saat menekan tombol voice-to-text | Ketik manual tetap bisa |
| Semua file (Android 11+) | Saat membuka Pengaturan lalu menekan tombol izin penyimpanan | Alat lokal tidak bisa baca/tulis `/sdcard`, chat tetap jalan |

Izin "Semua file" dibutuhkan karena agen lokal memang membaca dan menulis berkas di penyimpanan
Anda. Aplikasi tidak mengirim berkas ke mana pun kecuali ke endpoint AI yang Anda isi sendiri.

### 3. Menyiapkan layanan lokal (sekali saja)

Aplikasi ini klien. Otaknya berupa layanan di Termux pada perangkat yang sama:

```bash
pkg install python
export BRIDGE_KEY=$(python3 -c 'import secrets;print(secrets.token_hex(16))')
echo "simpan token ini: $BRIDGE_KEY"

python3 termux/shell_bridge.py     # jembatan perintah, 127.0.0.1:8643
bash termux/start-hihu-services.sh # 9Router 20128 + bridge 8643 sekaligus
```

Agar tetap hidup saat layar mati, jalankan `termux-wake-lock` dan kecualikan Termux dari optimasi
baterai. Kalau Anda memakai server lain (VPS/homeserver), layanan lokal ini boleh dilewati.

### 4. Mengisi Pengaturan Koneksi

Buka drawer lalu **Settings**. Isi berurutan:

1. **URL 9Router (OpenAI compatible)** — default `http://127.0.0.1:20128/v1`.
2. **Gunakan Endpoint AI Agent Terpisah** — biarkan nonaktif kalau memakai 9Router. Aktifkan bila
   ingin mengarahkan chat ke server agent lain (mis. `http://192.168.1.10:8642/v1`); kolom
   **URL AI Agent (chat/completions)** baru bisa diketik setelah sakelar ini aktif. Saat nonaktif,
   kolom itu terkunci dan otomatis mengikuti URL 9Router.
3. **API Key** — wajib. Tombol **Test Koneksi** dan **Simpan** menolak jalan kalau kolom ini kosong.
4. **Token CLI 9Router** (16 karakter hex dari dashboard 9Router, menu CLI Tools) atau
   **Password dashboard** sebagai alternatif login. Dipakai untuk panel quota.
5. **Bearer token shell bridge** — tempel token `BRIDGE_KEY` dari langkah 3. Ini yang membuat alat
   lokal (baca/tulis berkas, jalankan perintah) bisa dipakai.
6. **Test Koneksi** — lihat panel diagnostik: `AI Agent: OK` dan `9Router: OK` berarti siap.
7. **Simpan**.

Tombol **Default** mengembalikan URL ke nilai awal tanpa menghapus token yang sudah diisi.

### 5. Mulai mengobrol

- Ketik di kolom bawah lalu kirim. Jawaban muncul bertahap (streaming); tombol berhenti tersedia
  selama agen bekerja.
- **+** di kiri kolom input membuka drawer lampiran: **Galeri**, **Dokumen**, **Kamera**. Gambar
  ikut dikirim ke model; dokumen teks dibaca isinya dulu.
- Tombol **mikrofon** memakai pengenalan suara bawaan Android; hasilnya masuk ke kolom input dan
  masih bisa diedit sebelum dikirim.
- **Quick prompt** di layar kosong mengisi contoh pertanyaan (kode, kuota, pemakaian).
- Rumus matematika dirender rapi oleh KaTeX; teks bercetak tebal dari markdown tampil sebagai tebal
  biasa, tanpa tanda bintang mentah.

### 6. Drawer, sesi, dan monitor

- **CHAT BARU** menyimpan sesi berjalan lalu memulai percakapan kosong.
- **SESI TERBARU** berisi sampai 25 percakapan terakhir, lengkap dengan nama combo dan tombol hapus
  kecil. Ketuk untuk membuka kembali.
- **ACTIVE PROCESS MONITOR** di atas tombol Stop menampilkan status `STILL` (menganggur) atau
  `ACTIVE` (bekerja), langkah yang sedang dijalankan, turn ke berapa, dan endpoint yang dipakai.
- **Stop / Abort** menghentikan agen yang sedang bekerja.
- **9Router Token & Quota Monitor** membuka panel dari bawah: total token, biaya, request harian,
  lima model teratas, dan status pool akun.

### 7. Data yang disimpan di perangkat

- Sesi dan pesan: basis data aplikasi di penyimpanan internal, ditambah `files/hihu_sessions.json`.
- Cermin riwayat: `/sdcard/Download/HiHuAgent/chat_history.json` (25 sesi terbaru) bila izin
  penyimpanan diberikan, supaya riwayat tetap bisa dibaca walau aplikasi dihapus.
- Pengaturan (URL, API key, token, tema) di DataStore aplikasi.
- Backup Android dimatikan, jadi data tidak ikut ADB backup atau cloud backup.

### 8. Pemecahan masalah

| Gejala | Penyebab umum | Tindakan |
|---|---|---|
| `AI Agent: Gagal` | Layanan belum jalan atau URL/port salah | Cek `curl http://127.0.0.1:20128/api/health`, pastikan port di URL sama |
| Bridge 401 / alat lokal gagal | Bearer token tidak cocok | Samakan token di Pengaturan dengan `BRIDGE_KEY` yang dipakai bridge |
| Tombol Simpan tidak bereaksi | API Key kosong | Isi API Key, pesan "API Key wajib diisi" muncul di bawah kolom |
| Panel quota kosong | Token CLI/password 9Router belum diisi | Isi salah satu, lalu Test Koneksi |
| Alat lokal tidak bisa tulis `/sdcard` | Izin "Semua file" belum diberikan | Buka Pengaturan, tekan tombol izin penyimpanan |
| Streaming berhenti saat layar mati | Termux dibunuh sistem | `termux-wake-lock`, kecualikan dari optimasi baterai |
| Rumus tampil sebagai teks mentah | Aset KaTeX tidak ada (hanya pada build sendiri) | Pastikan `app/src/main/assets/katex/` ikut terpaket |
| Riwayat hilang setelah install ulang | Data internal terhapus saat uninstall | Ambil dari `/sdcard/Download/HiHuAgent/chat_history.json` |

---

## Keamanan

Ringkas (detil di `docs/SECURITY.md`):

- **R8 full mode** dengan `-repackageclasses`, `-allowaccessmodification`, `-adaptclassstrings`,
  nama sumber diubah ke `SourceFile`, dan metadata Kotlin dihapus sehingga hasil dekompilasi tidak
  bisa direkonstruksi rapi.
- **Resource shrinking** dan penghapusan kelas yang tidak terpakai.
- **Log dibuang** di build release (`android.util.Log` d/v/i/w dihapus oleh R8).
- **Backup dimatikan** (`allowBackup=false`) sehingga data sesi tidak bisa ditarik lewat ADB backup.
- **Signature pinning**: aplikasi memverifikasi sidik SHA-256 sertifikat penandatangannya saat
  start. APK yang diubah lalu ditandatangani ulang akan menampilkan layar blokir dan menutup diri.
- **Signing skema v2 + v3** (v1 dimatikan) dari keystore 4096-bit milik sendiri.
- Bridge perintah hanya mendengarkan di `127.0.0.1:8643` dan memerlukan Bearer token.

Yang **tidak** bisa dijamin: APK tetap bisa dibongkar (dekompilasi, dex dump, hook runtime). Yang
bisa dilakukan adalah membuatnya mahal dan tidak nyaman, bukan mustahil. Jangan menaruh rahasia
yang benar-benar sensitif di dalam aplikasi, karena string apa pun yang dikompilasi ke APK masih
dapat diekstrak dengan usaha cukup.

---

## Rilis siap pakai

`dist/HiHu-Agent-1.0.0-release.apk` adalah APK release yang sudah diminifikasi, diobfuskasi, dan
ditandatangani keystore 4096-bit. APK ini dibangun **tanpa token bridge** tertanam, jadi setelah
dipasang isi dulu `Bearer token` shell bridge di Pengaturan Koneksi.

- SHA-256 APK: `f055e26ecd00fbf3c4a59d270a9fe889641dcf586a8fe6043cd6cc97eb687dc9`
- Sidik sertifikat penanda tangan (SHA-256): `AAB63AB5D9E4C0C3CFFA3192F3A8250E18B05B36B3496537CC0EC523C9F9FEE7`

Periksa sebelum memasang:

```bash
sha256sum HiHu-Agent-1.0.0-release.apk
apksigner verify --print-certs HiHu-Agent-1.0.0-release.apk
```

Catatan pemasangan: APK release ditandatangani kunci berbeda dari APK debug. Bila sebelumnya sudah
terpasang build debug, hapus dulu aplikasinya (data sesi ikut hilang) karena Android menolak
memasang APK dengan sertifikat berbeda di atas aplikasi yang sudah ada.

---

## Push ke GitHub

Repositori ini sudah di-`git init` dan seluruh riwayat bersih (objek tak terpakai sudah dibuang).
Tinggal tambahkan remote lalu push:

```bash
cd /storage/emulated/0/Download/Project/HiHu-Agent
git remote add origin https://github.com/<user>/<repo>.git
git branch -M main
git push -u origin main
git push origin v1.0.0
```

Berkas yang tidak boleh masuk sudah diblokir `.gitignore`: `build/`, `.gradle/`, `.kotlin/`,
`local.properties`, `*.jks`, `*.keystore`, `keystore.properties`. Sebelum push, biasakan cek
`git status --short` dan pastikan tidak ada kredensial yang ikut tampil.

Jangan menaruh token di URL remote (`https://<token>@github.com/...`): alamat itu tersimpan apa adanya
di `.git/config`. Masukkan Personal Access Token saat Git meminta, atau pakai SSH.

Opsional: unggah `dist/HiHu-Agent-1.0.0-release.apk` ke GitHub Releases (tag `v1.0.0` sudah disiapkan)
supaya repo tetap ringan dan pengguna punya satu tautan unduhan yang stabil.

---

## Lisensi

MIT — lihat `LICENSE`.