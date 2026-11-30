# HiHu Agent

Aplikasi Android **native** (Kotlin + Jetpack Compose) untuk mengobrol dengan AI agent yang berjalan
di perangkat sendiri. Aplikasi ini adalah klien tipis: otak agent, gateway model, dan eksekutor
perintah hidup sebagai layanan lokal di Termux, sementara HP hanya mengurus UI, database sesi, dan
pemanggilan HTTP ke `127.0.0.1`.

Tidak ada emoji di seluruh antarmuka, tidak ada WebView untuk narasi, dan tidak ada framework
cross-platform. Semua UI Compose, semua ikon vektor.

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

Repositori ini sudah di-`git init` dan punya satu commit. Tinggal tambahkan remote lalu push:

```bash
cd /storage/emulated/0/Download/Project/HiHu-Agent
git remote add origin https://github.com/<user>/<repo>.git
git branch -M main
git push -u origin main
```

Berkas yang tidak boleh masuk sudah diblokir `.gitignore`: `build/`, `.gradle/`, `.kotlin/`,
`local.properties`, `*.jks`, `*.keystore`, `keystore.properties`. Sebelum push, biasakan cek
`git status --short` dan pastikan tidak ada kredensial yang ikut tampil.

---

## Lisensi

MIT — lihat `LICENSE`.