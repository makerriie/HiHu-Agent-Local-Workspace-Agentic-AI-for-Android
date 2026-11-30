# HiHu Agent

A **native** Android application (Kotlin + Jetpack Compose) for chatting with AI agents running on your own device. This application is a thin client: the agent's brain, model gateway, and command executor live as local services in Termux, while the phone only handles the UI, session database, and HTTP calls to `127.0.0.1`.

No emojis across the entire interface, no WebViews for narration, and no cross-platform frameworks. All Compose UI, all vector icons.

---

## Download and Install (Quick Version)

Ready-to-use APK: `dist/HiHu-Agent-1.0.0-release.apk` (2.9 MB, minified and signed with a 4096-bit keystore, **without embedded bridge token**). Users simply install this APK; no need to build from source.

1. Download the APK and open it from a file manager; allow "Install from unknown sources" if prompted.
2. Open the app, fill in **Connection Settings** (9Router URL, API Key, and shell bridge Bearer token).
3. For local tools to work (file read/write, Termux commands), run `termux/start-hihu-services.sh` first so that port 8643 bridge and port 20128 9Router are up.

Detailed steps are in the [Usage (for users)](#usage-for-users) section; SHA-256 and certificate fingerprints are in [Ready-to-use Releases](#ready-to-use-releases).

---

## Features

**Conversation**
- Streamed responses via SSE (`/chat/completions`) with a cursor indicator and cancellation at any time.
- Hybrid rendering for answers: narration is rendered using Compose `Text`, while mathematical expressions are rendered via a lightweight offline KaTeX WebView (13.5 px font, no internal scroll) keeping the chat list lightweight.
- Inline markdown parser: bold, italic, and inline code. Unpaired asterisks are cleaned up so they never appear raw.
- Saved session history (Room + JSON mirror), maximum retention of the latest 25 sessions.

**Local Agent (Shell Bridge)**
- 9 local tools executed on the device via an HTTP bridge on port 8643:
  `list_files`, `read_file`, `write_file`, `patch_file`, `search_files`, `save_memory`, `read_memory`, `get_device_info`, `run_termux_command`.
- Multi-turn agent loop: the model requests a tool, the app executes it, and the result is sent back.
- Process monitor: a concise panel in the drawer (status idle/active, turn count, background run count).

**Input**
- Attachments via the `+` button drawer: gallery, documents, and direct camera.
- Voice-to-text using the system recognition service.
- Floating prompt bar with quick prompts.

**Theme**
- Monochrome dark/light, four locked font families: Lora 700 Italic (brand title), Lora 400 Regular (combo/pill/footer), Poppins 400 Regular (menu/drawer/settings), Roboto 400 Regular (chat bubble/input/status).

**9Router Token & Quota Monitor**
- Bottom-docked quota panel (custom bottom sheet) containing total tokens, cost, daily requests, and account pool status.

---

## Brief Architecture

```
app/src/main/java/com/local/hihuagent/
  MainActivity.kt              single-activity Compose + integrity guard
  security/AppIntegrity.kt     APK certificate fingerprint pinning
  data/local/                  Room (sessions & messages), DataStore, 25-session JSON mirror
  data/model/                  UI models (AppSettings, ChatUiState, AgentActivity, ...)
  data/remote/                 HermesSseClient (SSE), RouterApiService (9Router), LocalApiClient
  domain/LocalAgentTools.kt    9 local tools via 127.0.0.1:8643 shell bridge
  ui/components/               message bubble, MathText (KaTeX), drawer, process monitor, attachment
  ui/screen/                   ChatScreen, WelcomeScreen, SettingsScreen, UsageSheet, TamperedScreen
  ui/theme/                    monochrome palette + 4-font configuration
  viewmodel/ChatViewModel.kt   state, agent loop, status & quota polling
termux/
  shell_bridge.py              local Termux HTTP server (port 8643) for command execution
  start-hihu-services.sh       starts 9Router (20128) + bridge (8643) in one go
```

Data flow: `ChatViewModel` holds `ChatUiState` flowing into `ChatScreen`. Model requests are sent to the effective chat endpoint (AI Agent URL if the "Use Separate AI Agent Endpoint" switch is active, otherwise follows the 9Router URL). When the model requests a local tool, `LocalAgentTools` calls the 8643 bridge and returns the result to the agent loop.

---

## Requirements

- JDK 17
- Android SDK: `platforms;android-35`, `build-tools;35.0.0`
- Gradle 8.9 via wrapper (included, `gradlew`)

Termux note: Google's default build-tools binaries are x86_64 and cannot execute on aarch64 devices. Use `aapt2` from Termux and direct Gradle to it:

```bash
pkg install openjdk-17 aapt2
export JAVA_HOME=$PREFIX/lib/jvm/java-17-openjdk
export ANDROID_HOME=$HOME/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
./gradlew -Pandroid.aapt2FromMavenOverride=$PREFIX/bin/aapt2 assembleDebug
```

Building on mid-range devices may take a few minutes because R8 performs full optimization during release builds.

---

## Building

### Debug

```bash
./gradlew -Pandroid.aapt2FromMavenOverride=$PREFIX/bin/aapt2 assembleDebug
# output: app/build/outputs/apk/debug/HiHu-Agent-debug.apk
```

### Release (minify + shrink + sign)

Keystore credentials are intentionally omitted from the repository. Create your own keystore and store credentials outside the repo:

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

`app/build.gradle.kts` reads `~/.hihu-keys/keystore.properties` if present; otherwise, release builds fall back to the debug keystore (buildable, but do not publish).

### Sensitive Values via Gradle Properties

Shell bridge token is not stored in sources. Provide it via `~/.gradle/gradle.properties` (outside the repo):

```properties
hihu.bridgeKey=<your-bridge-token>
# optional, to force re-pinning of release certificate
hihu.signerSha256=<CERTIFICATE-SHA256-FINGERPRINT>
```

Certificate fingerprint is obtained via:

```bash
keytool -exportcert -alias hihu -keystore ~/.hihu-keys/hihu-release.jks -storepass '<password>' \
  | sha256sum | cut -d' ' -f1 | tr 'a-f' 'A-F'
```

---

## Running Local Services (Termux)

```bash
export BRIDGE_KEY=$(python3 -c 'import secrets;print(secrets.token_hex(16))')
python3 termux/shell_bridge.py            # command bridge, 127.0.0.1:8643
bash termux/start-hihu-services.sh        # 9Router 20128 + bridge 8643 simultaneously
```

Then in the app, open **Connection Settings** and enter the 9Router URL, AI Agent URL (if using a separate endpoint), API Key, and bridge token. The **API Key field is mandatory** before saving or testing connection.

---

## Usage (For Users)

### 1. Installing the Application

1. Download `dist/HiHu-Agent-1.0.0-release.apk` (or the file received from the creator).
2. Verify first before installing:

   ```bash
   sha256sum HiHu-Agent-1.0.0-release.apk
   apksigner verify --print-certs HiHu-Agent-1.0.0-release.apk
   ```

   The SHA-256 must match the one listed in the "Ready-to-use Releases" section, and the certificate must be `CN=HiHu Agent`. If different, the file has been modified by someone else: do not install.
3. Open the APK file, allow "Install from unknown sources" for your file manager app, then install.
4. If a debug version was previously installed, uninstall it first. Android rejects installing an APK with a different certificate over an existing installation.

### 2. Permissions Requested

| Permission | When Requested | If Denied |
|---|---|---|
| Camera | When tapping the camera button in the `+` drawer | Direct photo capture unavailable, other attachments still work |
| Microphone | When tapping the voice-to-text button | Manual typing still works |
| All files (Android 11+) | When opening Settings then tapping storage permission button | Local tools cannot read/write `/sdcard`, chat still functions |

The "All files" permission is required because the local agent reads and writes files in your storage. The application does not send files anywhere except to the AI endpoint you configure yourself.

### 3. Setting Up Local Services (One-Time)

This app is a client. Its brain is a service running in Termux on the same device:

```bash
pkg install python
export BRIDGE_KEY=$(python3 -c 'import secrets;print(secrets.token_hex(16))')
echo "save this token: $BRIDGE_KEY"

python3 termux/shell_bridge.py     # command bridge, 127.0.0.1:8643
bash termux/start-hihu-services.sh # 9Router 20128 + bridge 8643 simultaneously
```

To keep it alive when the screen is off, run `termux-wake-lock` and exempt Termux from battery optimization. If using another server (VPS/homeserver), local services can be skipped.

### 4. Filling Connection Settings

Open the drawer then **Settings**. Fill in order:

1. **9Router URL (OpenAI compatible)** — default `http://127.0.0.1:20128/v1`.
2. **Use Separate AI Agent Endpoint** — keep disabled if using 9Router. Enable if directing chat to another agent server (e.g., `http://192.168.1.10:8642/v1`); the **AI Agent URL (chat/completions)** field becomes editable only when active. When inactive, it is locked and automatically follows the 9Router URL.
3. **API Key** — mandatory. **Test Connection** and **Save** buttons refuse to work if this field is empty.
4. **9Router CLI Token** (16 hex chars from 9Router dashboard, CLI Tools menu) or **Dashboard password** as an alternative login. Used for the quota panel.
5. **Shell bridge Bearer token** — paste the `BRIDGE_KEY` token from step 3. This enables local tools (file read/write, execute commands).
6. **Test Connection** — check diagnostic panel: `AI Agent: OK` and `9Router: OK` means ready.
7. **Save**.

The **Default** button resets URLs to initial values without clearing already entered tokens.

### 5. Start Chatting

- Type in the bottom text field and send. Answers appear progressively (streaming); a stop button is available while the agent works.
- **+** on the left of the input field opens the attachment drawer: **Gallery**, **Documents**, **Camera**. Images are sent to the model; text document contents are read first.
- The **microphone** button uses built-in Android speech recognition; results enter the input field and can still be edited before sending.
- **Quick prompts** on the empty screen populate example questions (code, quota, usage).
- Mathematical formulas are rendered cleanly by KaTeX; bold markdown text appears as normal bold text without raw asterisks.

### 6. Drawer, Sessions, and Monitor

- **NEW CHAT** saves the current session and starts an empty conversation.
- **RECENT SESSIONS** lists up to the last 25 conversations, complete with combo names and a small delete button. Tap to reopen.
- **ACTIVE PROCESS MONITOR** above the Stop button shows `STILL` (idle) or `ACTIVE` (working) status, current step, turn number, and active endpoint.
- **Stop / Abort** halts the working agent.
- **9Router Token & Quota Monitor** opens a panel from the bottom: total tokens, cost, daily requests, top five models, and account pool status.

### 7. Data Stored on Device

- Sessions and messages: app database in internal storage, plus `files/hihu_sessions.json`.
- History mirror: `/sdcard/Download/HiHuAgent/chat_history.json` (latest 25 sessions) if storage permission is granted, so history remains readable even if the app is uninstalled.
- Settings (URL, API key, token, theme) in app DataStore.
- Android backup is disabled, so data is not included in ADB backup or cloud backup.

### 8. Troubleshooting

| Symptom | Common Cause | Action |
|---|---|---|
| `AI Agent: Failed` | Service not running or wrong URL/port | Check `curl http://127.0.0.1:20128/api/health`, ensure port in URL matches |
| Bridge 401 / local tools fail | Bearer token mismatch | Match token in Settings with `BRIDGE_KEY` used by bridge |
| Save button does not react | API Key empty | Fill in API Key, message "API Key is required" appears below field |
| Quota panel empty | 9Router CLI token/password not filled | Fill in either, then Test Connection |
| Local tools cannot write `/sdcard` | "All files" permission not granted | Open Settings, tap storage permission button |
| Streaming stops when screen is off | Termux killed by system | `termux-wake-lock`, exempt from battery optimization |
| Formulas display as raw text | KaTeX assets missing (self-build only) | Ensure `app/src/main/assets/katex/` is packaged |
| History lost after reinstall | Internal data wiped on uninstall | Retrieve from `/sdcard/Download/HiHuAgent/chat_history.json` |

---

## Security

Summary (detailed in `docs/SECURITY.md`):

- **R8 full mode** with `-repackageclasses`, `-allowaccessmodification`, `-adaptclassstrings`, source names changed to `SourceFile`, and Kotlin metadata removed so decompiled output cannot be cleanly reconstructed.
- **Resource shrinking** and removal of unused classes.
- **Logs stripped** in release builds (`android.util.Log` d/v/i/w removed by R8).
- **Backup disabled** (`allowBackup=false`) so session data cannot be pulled via ADB backup.
- **Signature pinning**: application verifies its signing certificate SHA-256 fingerprint at startup. Modified and re-signed APKs display a block screen and terminate.
- **v2 + v3 signing scheme** (v1 disabled) using a custom 4096-bit keystore.
- Command bridge listens only on `127.0.0.1:8643` and requires a Bearer token.

What cannot be guaranteed: APKs can still be unpacked (decompilation, dex dump, runtime hooks). What can be done is making it expensive and inconvenient, not impossible. Do not place truly sensitive secrets inside the application, as any compiled string in an APK can still be extracted with sufficient effort.

---

## Ready-to-use Release

`dist/HiHu-Agent-1.0.0-release.apk` is a minified, obfuscated, and signed 4096-bit keystore release APK. This APK is built **without an embedded bridge token**, so after installation, populate the shell bridge `Bearer token` in Connection Settings first.

- APK SHA-256: `f055e26ecd00fbf3c4a59d270a9fe889641dcf586a8fe6043cd6cc97eb687dc9`
- Signer certificate fingerprint (SHA-256): `AAB63AB5D9E4C0C3CFFA3192F3A8250E18B05B36B3496537CC0EC523C9F9FEE7`

Verify before installing:

```bash
sha256sum HiHu-Agent-1.0.0-release.apk
apksigner verify --print-certs HiHu-Agent-1.0.0-release.apk
```

Installation note: The release APK is signed with a different key than the debug build. If a debug build is already installed, uninstall it first (session data will be lost) because Android rejects installing an APK with a different certificate over an existing application.

---

## Pushing to GitHub

This repository has been `git init`ed and all history is clean (unused objects purged). Simply add remote then push:

```bash
cd /storage/emulated/0/Download/Project/HiHu-Agent
git remote add origin https://github.com/<user>/<repo>.git
git branch -M main
git push -u origin main
git push origin v1.0.0
```

Files that should not be included are blocked by `.gitignore`: `build/`, `.gradle/`, `.kotlin/`, `local.properties`, `*.jks`, `*.keystore`, `keystore.properties`. Before pushing, make it a habit to check `git status --short` and ensure no credentials appear.

Do not put tokens in remote URLs (`https://<token>@github.com/...`): that address is stored as-is in `.git/config`. Enter your Personal Access Token when Git prompts, or use SSH.

Optional: upload `dist/HiHu-Agent-1.0.0-release.apk` to GitHub Releases (tag `v1.0.0` is prepared) so the repo stays light and users have a single stable download link.

---

## License

MIT — see `LICENSE`.

---

## Support me

Instagram : [@mashrvee](https://instagram.com/mashrvee)

Scoiabuzz : [@makerriie](https://sociabuzz.com/makerriie)
