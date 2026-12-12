# OpenFile — Capability-Aware Android File Manager

[![Android CI](https://github.com/sumon317/OpenFile/actions/workflows/android-ci.yml/badge.svg)](https://github.com/sumon317/OpenFile/actions/workflows/android-ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/sumon317/OpenFile?label=Release&logo=github)](https://github.com/sumon317/OpenFile/releases)
[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?logo=android&logoColor=white)](https://github.com/sumon317/OpenFile)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2%20%E2%80%A2%20Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

<p>
  <a href="https://sumon317.github.io/OpenFile/">
    <img src="docs/assets/website.svg" alt="Visit the Website" height="56" />
  </a><a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/sumon317/OpenFile">
    <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png"
         alt="Get it on Obtainium" height="56" />
  </a>
</p>

**OpenFile** (`com.openfile.manager`) is a fast, privacy-first, capability-aware file manager **and media studio** for Android built with **Kotlin** and **Jetpack Compose (Material 3)**. It unifies local internal storage, removable SD cards & USB OTG drives, restricted `/Android/obb` & `/Android/data` app directories, multi-format archives, LAN network shares (`FTP`, `FTPS`, `SFTP`, `SMB2/3`), and an embedded Wi-Fi FTP Server into a single 60/120fps interface — and doubles as a document suite (PDF, Office, comics, code), a media player (music with DSP equalizer, video with FFmpeg + ASS subtitles), a photo studio (editor, background remover, collage, batch tools), and an app manager.

---

## 📥 Download & Built-In Auto-Update

Download the latest signed APK directly from **[GitHub Releases](https://github.com/sumon317/OpenFile/releases)**.

### Native In-App Auto-Updater (No Obtainium Required)
OpenFile includes a built-in **GitHub Releases Auto-Updater** (`AppUpdateEngine`):
- **Automatic Startup Check**: Queries `https://api.github.com/repos/sumon317/OpenFile/releases/latest` in the background and notifies you with a banner on the Home screen whenever a newer semantic version tag (`vX.Y.Z`) is published.
- **Direct In-App Download & Install**: Streams the release `.apk` directly inside the app with live byte progress and launches Android's native `PackageInstaller` via `FileProvider`—no third-party updater apps like Obtainium or F-Droid required.
- **Manual Check Anytime**: Open **Settings → App Updates (GitHub Releases)** and tap **Check for Updates**.

---

## 📸 Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-13-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 1" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-35-14_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 2" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-38-43_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 3" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-47-49_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 4" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-27-29-14_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 5" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-27-34-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 6" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-28-14-00_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 7" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-28-17-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 8" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-28-55-56_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 9" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-02-51_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 10" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-05-64_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 11" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-13-54_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 12" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-32-92_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 13" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-37-98_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 14" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-53-08_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 15" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-59-38_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 16" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-30-06-03_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 17" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-30-09-25_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 18" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-30-16-29_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 19" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-31-21-24_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 20" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-32-19-29_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 21" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-32-58-62_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 22" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-33-18-98_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 23" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-33-38-84_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 24" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-34-50-69_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 25" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-34-54-58_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 26" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-34-58-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 27" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-35-05-37_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 28" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-35-09-67_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile screenshot 29" width="160"></td>
  </tr>
</table>

---

## ✨ Key Features

### 1. Complete Local & Scoped Storage Access
- **Full Internal & External Storage**: Browse `/storage/emulated/0`, physical SD cards, and USB OTG volumes via `StorageManager` and `MANAGE_EXTERNAL_STORAGE` (*All Files Access* on Android 11+).
- **`/Android/obb` & `/Android/data` Support**: Automatically discovers installed app package directories inside `/Android/obb` and `/Android/data`, launches targeted 1-tap SAF folder grants (`DocumentsContract.EXTRA_INITIAL_URI`), and supports root (`su`) fallback on rooted devices.
- **Recursive Search & Recent Files**: Instant nested-folder search with query highlighting, persisted search history, and a Recently Opened list with one-tap access.
- **Adaptive Responsive UI**: Symmetrical 3-column category dashboard on phones, collapsible navigation drawer, and canonical two-pane inspector + persistent `NavigationRail` on tablets and foldables.

### 2. Conflict-Safe File Transfer & Integrity Engine
- **Copy, Cut/Move, Rename & Multi-Select**: Full contextual bottom action bar with batch operations.
- **Safety Guards**: Automatic duplicate renaming (`file (1).ext`) when copying into the same directory and self-subfolder recursion guards.
- **Soft-Delete Trash & 1-Tap Undo**: Move deleted files to an internal Trash bin with instant restoration to original paths.
- **Cryptographic Verification**: Streaming `MD5` and `SHA-256` file checksum calculator and post-transfer integrity verification.

### 3. Multi-Format Archive Engine (`Zip-Slip` Hardened)
- **Inspect & Extract**: Browse virtual archive entries inside `ZIP`, `TAR`, `TAR.GZ`, `TAR.BZ2`, `TAR.XZ`, and `7Z` archives without full extraction, or extract selected/all entries.
- **Create Archives**: Compress any selection of files and folders into `ZIP`, `TAR`, `TAR.GZ`, or `TAR.XZ`.
- **Security**: Enforces canonical path validation (`validateSafeTargetFile`) to block `../../` Zip-Slip path traversal attacks.

### 4. Document Suite & Built-In Viewers
- **PDF Viewer**: Fast page rendering with page-wise zoom, a full-screen scrubber mode, and support sheets for outlines, search, and page tools.
- **Office Documents**: `DOCX`/`DOC`, `XLSX`/`XLS`, `PPTX`/`PPT`, and `ODT`/`ODS`/`ODP`/`ODF` through dedicated Word, spreadsheet, and presentation parsers.
- **Comics & Markdown**: `CBZ`/`CBR` comic browsing and Markdown rendering.
- **Code & Text Viewer/Editor**: Line-numbered editing for `TXT`, `MD`, `JSON`, `XML`, `YAML`, `CSV`, `HTML`, and source code (`KT`, `JAVA`, `PY`, `JS`, `TS`, `C`, `CPP`, `RS`, `GO`, `RB`, `PHP`, `SQL`, `GRADLE`, …) with save support.
- **OCR & Text Extraction**: On-device ML Kit text recognition and PDFBox text extraction from PDFs and images.
- **Dictionary & Word Selection**: Select any word while reading to look it up in the built-in dictionary popup.

### 5. Media Studio (Music & Video)
- **Music Player**: Album-art player with queue management, shuffle/repeat, favorites, animated audio progress bars, and a vinyl mode.
- **Equalizer & DSP**: Studio equalizer built on modern `Spatializer` and `AudioAttributes` audio effects.
- **Video Player**: Media3 + NextLib FFmpeg decoding with libass-styled `ASS`/`SSA` subtitles, multi-audio track switching, playback speed, rotate, aspect-ratio lock, and Picture-in-Picture.
- **Mini Player & Background Playback**: Persistent mini player while browsing, with a media foreground service for playback outside the app.

### 6. Photo & Image Tools
- **Image Editor**: Crop, rotate/flip, exposure/brightness/contrast/saturation/warmth/vignette/sharpness adjustments, drawing tools (pen, highlighter, arrow, rectangle, oval, pixelate), and text overlays.
- **Background Remover**: ML Kit subject and selfie segmentation to cut subjects out of photos.
- **Collage Studio**: Layout presets, aspect ratios, and fit modes for multi-photo collages.
- **Multi-Photo Batch Tools**: Convert photos to PDF, stitch images, generate contact sheets, and batch convert/resize, rotate, filter, or watermark.

### 7. App Manager & Personalization
- **Apps & APKs**: Lists installed apps and APK files, installs packages via Android's `PackageInstaller` (with session callback receiver), and opens app-info/uninstall flows.
- **10 Launcher Icon Styles**: Switch the adaptive launcher icon (`Aurora`, `Classic`, `Cyber`, `Emerald`, `Minimal`, `Mono`, `Obsidian`, `Sakura`, `Sunset`, `Cobalt`) via `<activity-alias>` entries.
- **12 Theme Palettes × 4 Color Modes**: `System`, `Light`, `Dark`, and `AMOLED` modes with 12 curated palettes (Professional, Cute & Cozy, Vibrant) plus Android 12+ Dynamic Color.

### 8. File Password Protection
- **Encrypted Containers**: Lock any file into a password-protected `.oflock` container that opens transparently in the built-in viewers after unlocking.
- **PDF Password Protection**: Add or remove passwords on PDF files via PDFBox standard security.

### 9. Network File Sharing & Remote Clients
- **Access from PC (Wi-Fi FTP / FTPS Server)**: Foreground service FTP server (`FtpServerForegroundService`) with configurable port (`2121`), passive port range, read/write permissions, explicit TLS, and strict canonical root sandboxing.
- **Remote Network Clients**: Connect to remote **FTP / FTPS** (`Apache Commons Net`), **SFTP** (`JSch` with interactive `SHA-256` SSH host-key verification and pinning), and **SMB2/3** (`SMBJ` for Windows/NAS shares) with mDNS LAN host discovery and Keystore-encrypted credentials.

### 10. Storage Analyzer & Parallel Duplicate Finder
- **Visual Breakdown**: Inspect storage usage by category with charts and locate large space-hogging files.
- **Two-Stage Parallel Duplicate Detection**: Groups candidate files by byte size, performs a fast 4 KB head+tail partial hash pass, and verifies exact matches with full `SHA-256` digests across CPU cores.

### 11. High-Frame-Rate (60/120fps) Compose Architecture
- **Zero-Jank Lazy Lists**: Stable item keys, `contentType` reuse, hoisted `CompositionLocal`s, unified draw-phase selection highlights, `ThreadLocal` + ring-buffer date formatting cache, and `RGB_565` hardware-backed `Coil` thumbnails.
- **Zero-Syscall MediaStore Indexing**: Direct cursor-to-model mapping and single-pass shared supplemental directory caching.


---

## 🛠️ Technology Stack

| Layer | Technology |
| :--- | :--- |
| **Language & Concurrency** | Kotlin `2.2.10`, Kotlin Coroutines & `StateFlow` |
| **UI & Design System** | Jetpack Compose (BOM `2024.09.00`), Material 3, Adaptive Navigation |
| **Local Persistence** | Room Database (`2.7.0` w/ KSP), Jetpack DataStore Preferences (`1.1.7`) |
| **Security & Credentials** | Android Keystore `AES/GCM/NoPadding` (`KeystoreCredentialVault`), `.oflock` encrypted containers |
| **Networking & Update Engine** | OkHttp `4.10.0`, Moshi `1.15.2`, Native GitHub Releases Updater (`AppUpdateEngine`) |
| **Archive Formats** | Apache Commons Compress `1.27.1`, Tukaani XZ `1.10`, Zip4j `2.11.6` (`7Z`, `ZIP`, `TAR`, `GZ`, `XZ`) |
| **Network Protocols** | Apache Commons Net `3.11.1` (`FTP`/`FTPS`), JSch `0.2.21` (`SFTP`), SMBJ `0.13.0` (`SMB2/3`) |
| **Media Engine** | AndroidX Media3 `1.11.1` + NextLib FFmpeg/libass (`ASS`/`SSA` subtitles, multi-audio) |
| **Documents & On-Device ML** | PDFBox-Android `2.0.27.0`, ML Kit Text Recognition `16.0.1`, Subject & Selfie Segmentation |
| **Image Pipeline** | Coil Compose `2.7.0` (`RGB_565` hardware bitmaps), ExifInterface-backed editor |
| **Testing** | JUnit 4, Robolectric `4.16.1`, Compose UI Test, AndroidX Runner / Espresso |

---

## 🚀 Building & Running Locally

### Prerequisites
- **Android Studio** (Meerkat / Ladybug or newer)
- **JDK 17 or 21**
- **Android SDK 36** (minimum supported device API is **24 / Android 7.0**)

### Build Commands
```bash
# Compile & assemble the Debug APK
./gradlew assembleDebug

# Run fast JVM & Robolectric unit tests
./gradlew testDebugUnitTest

# Assemble signed Release APK (uses KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD)
# ABI splits produce one APK per architecture plus a universal fallback:
# app-arm64-v8a-release.apk, app-armeabi-v7a-release.apk and app-universal-release.apk
# (each device downloads only its own native libraries when possible)
./gradlew assembleRelease
```

> [!IMPORTANT]
> **Production Release Policy — Never Send Debug APKs to Releases**:
> Under no circumstances should a debug APK (`app-debug.apk` or `*-debug.apk`) ever be attached to GitHub Releases or distributed to users. Debug builds have `android:debuggable="true"`, bypass R8 dead-code stripping and obfuscation, run significantly slower, and are signed with insecure development keys. All public distribution and updates must strictly use the signed, minified `OpenFile-*-release.apk`.


---

## 🔒 Privacy & Security
- **Zero Telemetry**: No analytics, no crash-reporting SDKs, and no advertisement libraries.
- **Hardware-Backed Secrets**: All FTP, SFTP, and SMB credentials are encrypted using `AES-256-GCM` keys stored in the Android Keystore (`KeystoreCredentialVault`).
- **On-Device Intelligence**: OCR, subject segmentation, and document parsing run locally on the device through ML Kit and PDFBox — file contents are not sent to a server.
- **Encrypted File Containers**: Password-protected `.oflock` files and secured PDFs stay encrypted at rest until you unlock them.

---

## 📄 License

Copyright (C) 2026 sumon317.

OpenFile is free software: you can redistribute it and/or modify it under the terms of the **GNU General Public License v3.0** as published by the Free Software Foundation. See [LICENSE](LICENSE) for the full text.

This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.
