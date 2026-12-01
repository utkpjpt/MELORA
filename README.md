<div align="center">
  <h1>MELORA</h1>
  <p><strong>Version 2.0.5 — An Android music player with a calm, glass-inspired interface and YouTube Music integration.</strong></p>
  <p>
    <a href="https://github.com/utkpjpt/MELORA/releases/latest/download/MELORA-v2.0.5-universal.apk">
      <img src="https://img.shields.io/badge/Download_APK-v2.0.5-E53935?style=for-the-badge&logo=android&logoColor=white" alt="Download MELORA APK">
    </a>
    <img src="https://img.shields.io/badge/Version-2.0.5-5268D8?style=for-the-badge&logo=android&logoColor=white" alt="MELORA v2.0.5">
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0 and later">
    <img src="https://img.shields.io/badge/License-GPL--3.0-blue?style=for-the-badge" alt="GPL-3.0 license">
  </p>
</div>

**MELORA** (`com.melora.music`) brings music discovery, YouTube Music streaming, synchronized word-level lyrics, and offline listening together in one Android app built with Kotlin, Jetpack Compose, and Media3.

## Download

Grab the right signed release APK directly from GitHub Releases:

| Build | Target Devices | Download |
| --- | --- | --- |
| **Universal (`arm64-v8a` + `x86_64`)** | 64-bit Android phones, tablets & emulators | [MELORA-v2.0.5-universal.apk](https://github.com/utkpjpt/MELORA/releases/latest/download/MELORA-v2.0.5-universal.apk) |
| **ARM64 (`arm64-v8a`)** | Modern 64-bit ARM phones *(Recommended)* | [MELORA-v2.0.5-arm64.apk](https://github.com/utkpjpt/MELORA/releases/latest/download/MELORA-v2.0.5-arm64.apk) |
| **ARMv7 (`armeabi-v7a`)** | 32-bit / older ARM Android devices | [MELORA-v2.0.5-armeabi-v7a.apk](https://github.com/utkpjpt/MELORA/releases/latest/download/MELORA-v2.0.5-armeabi-v7a.apk) |

- **All Releases:** [github.com/utkpjpt/MELORA/releases](https://github.com/utkpjpt/MELORA/releases)

> Requires **Android 8.0+**. Allow installation from unknown sources when sideloading the APK.

## What's New in v2.0.5

- **New MELORA Icon & Branding:** Updated adaptive launcher icons, splash intro monogram, and `com.melora.music` package identity.
- **YouTube Music Focused:** Clean YouTube Music sign-in and sync with unrelated third-party account connections removed.
- **Pre-Configured Defaults:** Pre-tuned playback, crossfade, AutoMix, lyrics animation, background, and streaming quality defaults ready out of the box.
- **Force 90Hz (Fixed):** Added a **Force 90Hz (Fixed)** toggle under **Appearance → Display**.

## Developer

- **Developer:** ZIOLEX VT

## Build Locally

### Requirements
- JDK 21
- Android SDK 37 & Android NDK (`27.0.12077973`)

```powershell
.\gradlew.bat :app:assembleArm64FossRelease --console=plain
```

## License

Licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE) and [NOTICE](NOTICE) for details.
