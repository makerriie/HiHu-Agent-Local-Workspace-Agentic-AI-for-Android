# Security Notes

This document explains what is done to make the HiHu Agent APK difficult to inspect and tamper with, as well as the honest boundaries of each step.

## 1. Build Hardening (Release)

| Step | Configuration | Effect |
|---|---|---|
| Full R8 | `android.enableR8.fullMode=true`, `isMinifyEnabled=true` | All code is optimized and obfuscated, keeping `--release`. |
| Obfuscation aggressiveness | `-repackageclasses ''`, `-allowaccessmodification`, `-adaptclassstrings`, `-dontusemixedcaseclassnames` | Class and member names are completely randomized, all classes are collected into a single package so the original structure is lost. |
| Source name | `-renamesourcefileattribute SourceFile` | Stack traces do not leak original `.kt` file names. |
| Kotlin metadata | Without `-keepkotlinmetadata` | Kotlin metadata is discarded, decompilers cannot cleanly reconstruct Kotlin declarations. |
| Resource shrink | `isShrinkResources=true` | Unused strings, layouts, and drawables are discarded. |
| Logging | `-assumenosideeffects class android.util.Log { d,v,i,w }` | Debug log calls are removed from release builds. |
| Debug info | `isDebuggable=false`, `isJniDebuggable=false` | The APK cannot be debugged with `adb jdwp`/debugger. |
| Backup | `android:allowBackup="false"`, `fullBackupContent=false` | Session data cannot be extracted via `adb backup`. |
| Signing | RSA 4096 keystore, v2+v3 scheme, v1 disabled | The APK cannot be reinstalled without your key. |

## 2. Integrity Guard (Anti-Tampering)

`security/AppIntegrity.kt` compares the SHA-256 fingerprint of the running APK's signing certificate with the pinned value embedded at build time (`BuildConfig.EXPECTED_SIGNER_SHA256`, populated by Gradle from `hihu.signerSha256` or from the release keystore).

If they do not match, `MainActivity` displays `TamperedScreen` (monochrome screen, no emojis) and exits the application after 4 seconds. Debug builds bypass this check to keep development convenient.

Blocked scenarios: APK is unpacked with `apktool`, modified, and re-signed with another key. Unblocked scenarios: modifications preserving the original signature (practically impossible without the key), or runtime hooks on a rooted device (Frida, Xposed) that bypass the check before execution.

## 3. Network Surface

- The command bridge only binds to `127.0.0.1:8643` and is unreachable from external networks.
- Every bridge request requires `Authorization: Bearer <token>`; the token no longer has a default value in public repositories (`BRIDGE_KEY` is required).
- `network_security_config.xml` allows cleartext HTTP because endpoints are local (`localhost`, `127.0.0.1`, `::1`, emulator host). This is an intentional trade-off: many users run agents on plain HTTP homeservers. If your endpoint uses HTTPS, there is no reason to allow cleartext; narrow `base-config` to `cleartextTrafficPermitted="false"`.

## 4. Secrets

No tokens, passwords, or API keys are written in the source. The following values are fetched from outside the repository during build:

- `hihu.bridgeKey` from `~/.gradle/gradle.properties`.
- Keystore credentials from `~/.hihu-keys/keystore.properties`.

Tokens compiled into the APK (such as default bridge tokens) can still be extracted from dex by a persistent individual. Therefore, do not consider the APK as a place to store secrets: treat the APK as readable code, just expensive.

## 5. Issue Reporting

Security findings can be reported via issues in this repository without including ready-to-use exploits for other people's devices.
