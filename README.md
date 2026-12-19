<p align="center">
  <img src="docs/favicon.svg" width="96" height="96" alt="OpenFile app icon" />
</p>

<h1 align="center">OpenFile</h1>

<p align="center">
  <strong>Fast, lightweight, ad-free Android file manager, media studio and document suite.</strong>
</p>

<p align="center">
  <a href="https://sumon317.github.io/OpenFile/"><strong>Website</strong></a>
  &nbsp;&middot;&nbsp;
  <a href="https://github.com/sumon317/OpenFile/releases/latest"><strong>Download</strong></a>
  &nbsp;&middot;&nbsp;
  <a href="#-screenshots"><strong>Screenshots</strong></a>
  &nbsp;&middot;&nbsp;
  <a href="#-key-features"><strong>Features</strong></a>
  &nbsp;&middot;&nbsp;
  <a href="#-frequently-asked-questions-faq"><strong>FAQ</strong></a>
  &nbsp;&middot;&nbsp;
  <a href="#-building--running-locally"><strong>Build</strong></a>
</p>

<p align="center">
  <a href="https://github.com/sumon317/OpenFile/actions/workflows/android-ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/sumon317/OpenFile/android-ci.yml?style=flat-square&label=CI&labelColor=14171D&logo=github"></a>
  <a href="https://github.com/sumon317/OpenFile/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/sumon317/OpenFile?style=flat-square&label=release&labelColor=14171D&color=1F5BB0"></a>
  <a href="https://github.com/sumon317/OpenFile/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/sumon317/OpenFile/total?style=flat-square&label=downloads&labelColor=14171D&color=1F5BB0"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-1E6B6B?style=flat-square&labelColor=14171D&logo=android&logoColor=white">
  <img alt="Kotlin + Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Compose-E8EAF0?style=flat-square&labelColor=14171D&logo=kotlin&logoColor=white">
  <a href="LICENSE"><img alt="Licence: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-E8EAF0?style=flat-square&labelColor=14171D"></a>
</p>

<p align="center">
  <a href="https://github.com/sumon317/OpenFile/releases"><img src="docs/assets/github.svg" alt="Get OpenFile from GitHub Releases" height="56" /></a>
  <a href="https://rookieenough.github.io/Orion-Data/app/?id=openfile"><img src="docs/assets/orion-store.svg" alt="Get OpenFile on Orion Store" height="56" /></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/sumon317/OpenFile"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get OpenFile on Obtainium" height="56" /></a>
  <a href="https://sumon317.github.io/OpenFile/"><img src="docs/assets/website.svg" alt="Visit the OpenFile website" height="56" /></a>
</p>

<p align="center"><sub>Android APK for arm64-v8a, armeabi-v7a &amp; universal &middot; all on <a href="https://github.com/sumon317/OpenFile/releases">GitHub Releases</a></sub></p>

**OpenFile** (`com.openfile.manager`) is a fast, lightweight (under 18 MB per-ABI APK), **privacy-first, open-source Android file manager, file explorer, and media studio** built with **Kotlin** and **Jetpack Compose (Material 3)**. Designed as a completely **ad-free, zero-telemetry** replacement for bloated file managers, OpenFile unifies internal storage, SD cards, USB OTG drives, `/Android/data` & `/Android/obb` directories (SAF, Shizuku, and Root `su`), multi-format archives (`ZIP`, `7Z`, `TAR`, `GZ`, `BZ2`, `XZ`), LAN network shares (**SMB2/3**, **SFTP**, **FTP/FTPS**), and a built-in **Wi-Fi FTP Server** into a smooth 60/120fps interface—paired with an integrated **PDF & Office document reader**, **FFmpeg video & music player**, **photo editor**, **storage analyzer**, and **APK manager**.

> **Official Website:** [sumon317.github.io/OpenFile](https://sumon317.github.io/OpenFile/) · **Latest APK:** [GitHub Releases](https://github.com/sumon317/OpenFile/releases) · **Orion Store:** [Orion Store](https://rookieenough.github.io/Orion-Data/app/?id=openfile) · **Issues:** [GitHub Issues](https://github.com/sumon317/OpenFile/issues)

### Table of Contents
- [Why Choose OpenFile?](#-why-choose-openfile)
- [Download & Auto-Updates](#-download--auto-updates)
- [Screenshots](#-screenshots)
- [Key Features](#-key-features)
- [Technology Stack](#-technology-stack)
- [Building & Running Locally](#-building--running-locally)
- [Frequently Asked Questions (FAQ)](#-frequently-asked-questions-faq)
- [Privacy & Security](#-privacy--security)
- [Contributing & License](#-contributing--license)

---

## ⭐ Why Choose OpenFile?

| Capability | OpenFile |
| :--- | :--- |
| **Price, Ads & Tracking** | **100% Free, GPLv3 Open Source, Zero Ads, Zero Telemetry** |
| **App Size** | **Under 18 MB** (per-ABI release APKs for `arm64-v8a` & `armeabi-v7a`) |
| **Storage Access** | Internal Storage, SD Card, USB OTG, `/Android/data` & `/Android/obb` (SAF / Shizuku / Root `su`) |
| **Network & PC Sharing** | **SMB2/3** (Windows/NAS), **SFTP** (SSH key pinning), **FTP/FTPS**, mDNS LAN discovery, **Wi-Fi FTP Server** |
| **Archives** | Browse, extract & compress **ZIP, 7Z, TAR, TAR.GZ, TAR.BZ2, TAR.XZ** (Zip-Slip protected) |
| **Built-In Media Player** | **Media3 + FFmpeg** video player (`ASS`/`SSA` subtitles, Chromecast, PiP) + **Music Player** with DSP equalizer |
| **Documents & OCR** | **PDF**, **DOCX/XLSX/PPTX/ODF**, **CBZ/CBR**, syntax-highlighted code editor, offline **ML Kit OCR** & dictionary |
| **Download & Updates** | **GitHub Releases** (built-in auto-updater), **Orion Store**, and **Obtainium** |

---

## 📥 Download & Auto-Updates

Choose whichever install method fits your setup:

- **GitHub Releases (Direct APK):** Download the latest signed production APK from **[GitHub Releases](https://github.com/sumon317/OpenFile/releases)**—pick `arm64-v8a` for most modern Android phones, `armeabi-v7a` for older 32-bit devices, or `universal` if unsure.
- **Orion Store:** OpenFile is available on **[Orion Store](https://rookieenough.github.io/Orion-Data/app/?id=openfile)** ([GitHub](https://github.com/RookieEnough/Orion-Store)). Search for **OpenFile** inside Orion Store for one-tap installation, automatic CPU architecture matching, and update tracking. Already have Orion Store installed? Open `orionstore://app/openfile` directly.
- **Obtainium:** Tap the **Get it on Obtainium** badge above to track and install releases straight from GitHub.

### Native In-App Auto-Updater (No Store Required)
OpenFile also ships with a built-in **GitHub Releases Auto-Updater** (`AppUpdateEngine`):
- **Automatic Startup Check:** Checks `https://api.github.com/repos/sumon317/OpenFile/releases/latest` in the background and shows a Home screen update banner when a newer release (`vX.Y.Z`) is available.
- **Direct In-App Download & Install:** Streams the signed `.apk` with live progress and launches Android's native `PackageInstaller` via `FileProvider`—no Google Play Store required.
- **Manual Check Anytime:** Go to **Settings → App Updates (GitHub Releases)** and tap **Check for Updates**.

---

## 📸 Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-13-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile Android file manager home dashboard and storage overview" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-35-14_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile internal storage file browser with Material 3 interface" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-38-43_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile grid view with photo and media thumbnails" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-26-47-49_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile file categories and quick navigation drawer" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-27-29-14_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile built-in Android music player with album artwork" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-27-34-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile built-in FFmpeg video player with subtitle controls" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-28-14-00_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile built-in PDF and document viewer with search and zoom" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-28-17-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile Wi-Fi FTP server and SMB/SFTP network connections" width="160"></td>
  </tr>
</table>

<details>
<summary><strong>View all 29 screenshots (Photo Editor, Collage Studio, Storage Analyzer, Themes & Settings)</strong></summary>
<br />
<table>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-28-55-56_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile storage analyzer and category breakdown chart" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-02-51_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile duplicate file finder with SHA-256 verification" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-05-64_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile archive browser for ZIP, 7Z, and TAR files" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-13-54_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile app manager and APK installer" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-32-92_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile photo editor with filters and drawing tools" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-37-98_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile ML Kit background remover tool" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-53-08_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile multi-photo collage studio" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-29-59-38_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile batch photo tools and PDF converter" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-30-06-03_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile code and text editor with line numbers" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-30-09-25_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile Office document viewer for DOCX, XLSX, and PPTX" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-30-16-29_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile built-in OCR text extraction and dictionary popup" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-31-21-24_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile password-protected .oflock encrypted container" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-32-19-29_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile music player studio customization settings" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-32-58-62_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile audio equalizer and DSP controls" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-33-18-98_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile Material 3 theme palettes and AMOLED dark mode" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-33-38-84_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile 10 custom adaptive launcher icon styles" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-34-50-69_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile recursive search with highlighted matches" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-34-54-58_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile trash bin and one-tap restore" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-34-58-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile MD5 and SHA-256 file checksum calculator" width="160"></td>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-35-05-37_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile settings and privacy controls" width="160"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/Screenshot_2026-12-09-17-35-09-67_d3c34f2b26ab8e22bd7a0843629353fb.jpg" alt="OpenFile built-in GitHub Releases auto-updater" width="160"></td>
  </tr>
</table>
</details>

---

## ✨ Key Features

### 1. Local, Removable & Restricted Android Storage Explorer
- **Internal Storage, SD Cards & USB OTG:** Browse `/storage/emulated/0`, physical SD cards, and USB OTG drives via `StorageManager` and `MANAGE_EXTERNAL_STORAGE` (*All Files Access* on Android 11–16).
- **`/Android/data` & `/Android/obb` Access (SAF, Shizuku & Root):** Automatically discovers installed app directories inside `/Android/data` and `/Android/obb`, supports non-Shizuku SAF CRUD grants (`DocumentsContract.EXTRA_INITIAL_URI`), Shizuku integration, and a Root (`su`) `/` filesystem explorer on rooted devices.
- **`.nomedia` Visibility Manager:** Toggle folder visibility in Android's media gallery cleanly from any local directory.
- **Rich Grid & Folder Previews:** 4-item folder collage previews (photos, videos, and embedded cover art), rich video cards (resolution badge, duration, watch progress, resume badge, and quick `⋮` menu), and optional sequential animated video thumbnails.
- **Adaptive Phone, Tablet & Foldable Layout:** 3-column dashboard on phones, collapsible drawer, and canonical two-pane inspector + persistent `NavigationRail` on tablets and foldables.

### 2. Conflict-Safe File Operations, Trash & Checksums
- **Batch Copy, Move, Rename & Multi-Select:** Contextual bottom action bar with live transfer progress notifications.
- **Safety Guards:** Automatic duplicate renaming (`file (1).ext`) when copying into the same directory and self-subfolder recursion prevention.
- **Soft-Delete Trash & 1-Tap Undo:** Move deleted files to an internal Trash bin and restore them to their original paths anytime.
- **Cryptographic Integrity:** Streaming **MD5** and **SHA-256** checksum calculator with optional post-transfer verification.

### 3. Multi-Format Archive Manager (`Zip-Slip` Hardened)
- **Inspect & Extract:** Browse entries inside **ZIP, 7Z, TAR, TAR.GZ, TAR.BZ2, and TAR.XZ** archives without full extraction, or extract large archives in the background with live progress notifications.
- **Create Archives:** Compress selected files and folders into `ZIP`, `TAR`, `TAR.GZ`, or `TAR.XZ`.
- **Security Hardened:** Canonical path validation (`validateSafeTargetFile`) blocks `../../` Zip-Slip traversal attacks.

### 4. Built-In Document Suite (PDF, Office, Comics, Code & OCR)
- **PDF Reader:** Fast page rendering, page-wise zoom, fullscreen scrubber, outline/search sheets, and PDF password protection via PDFBox.
- **Microsoft Office & OpenDocument Viewer:** Native parsing for **DOCX/DOC**, **XLSX/XLS**, **PPTX/PPT**, and **ODT/ODS/ODP/ODF**.
- **Comic & Markdown Reader:** Built-in **CBZ/CBR** comic viewer and Markdown renderer.
- **Code & Text Editor:** Line-numbered viewer and editor for `TXT`, `MD`, `JSON`, `XML`, `YAML`, `CSV`, `HTML`, and source code (`KT`, `JAVA`, `PY`, `JS`, `TS`, `C`, `CPP`, `RS`, `GO`, `RB`, `PHP`, `SQL`, `GRADLE`, and more).
- **On-Device OCR & Dictionary:** Offline ML Kit text recognition on PDFs/images and instant word lookup in the built-in dictionary.

### 5. Media Studio (Music Player, FFmpeg Video Player & Chromecast)
- **Music Player & Now Playing:** Optional blurred cover-art backdrop with dynamic button/accent colors, album-art carousel, translucent queue sheets with track artwork, vinyl mode, animated progress bars, lyrics, shuffle/repeat, and favorites.
- **Equalizer & DSP:** Built-in studio equalizer powered by modern Android `Spatializer` and `AudioAttributes` effects.
- **Video Player (Media3 + NextLib FFmpeg):** Hardware/HW+/SW FFmpeg decoding, libass-styled `ASS`/`SSA` subtitles, multi-audio track switching, playback speed, brightness/volume/seek gestures, watch-progress resume, Chromecast support, and Picture-in-Picture (PiP).
- **Mini Player & Home-Screen Widgets:** Persistent mini player with foreground playback service, plus home-screen widgets for music, favorites, pinned files, storage, FTP, and quick actions.

### 6. Photo Editor, Background Remover & Collage Studio
- **Photo Editor:** Crop, rotate/flip, color & lighting adjustments (exposure, brightness, contrast, saturation, warmth, vignette, sharpness), markup tools (pen, highlighter, arrow, shapes, pixelate), and text overlays.
- **AI Background Remover:** On-device ML Kit subject and selfie segmentation.
- **Collage & Batch Photo Tools:** Multi-photo collage layouts, image-to-PDF conversion, image stitching, contact sheets, and batch convert/resize/rotate/filter/watermark.

### 7. Network File Sharing (SMB3, SFTP, FTP/FTPS & Wi-Fi FTP Server)
- **Access Android from PC (Wi-Fi FTP / FTPS Server):** Foreground service FTP server (`FtpServerForegroundService`) with configurable port (`2121`), passive port range, read/write toggle, explicit TLS, and strict root sandboxing.
- **Remote Network Clients:** Connect to Windows/NAS **SMB2/3** shares (`SMBJ`), **SFTP** servers (`JSch` with interactive `SHA-256` SSH host-key pinning), and **FTP/FTPS** (`Apache Commons Net`) with mDNS LAN discovery and Keystore-encrypted credentials.

### 8. App & APK Manager, Storage Analyzer & Personalization
- **Apps & APK Backup:** View installed apps and local APKs, export single or all APKs, install via Android `PackageInstaller`, and manage app info/uninstall flows.
- **Storage Analyzer & Parallel Duplicate Finder:** Visual storage breakdown by category, large-file finder, and a two-stage parallel duplicate detector (byte-size grouping → 4 KB head+tail hash → full `SHA-256` verification).
- **File Password Protection:** Encrypt any file into a password-protected `.oflock` container that opens transparently in built-in viewers once unlocked.
- **Deep Personalization:** 12 curated Material 3 theme palettes × 4 color modes (`System`, `Light`, `Dark`, `AMOLED`), Android 12+ Dynamic Color, and **10 adaptive launcher icons**.

---

## 🛠️ Technology Stack

| Layer | Technology |
| :--- | :--- |
| **Language & Concurrency** | Kotlin `2.2.10`, Kotlin Coroutines & `StateFlow` |
| **UI & Design System** | Jetpack Compose (BOM `2024.09.00`), Material 3, Adaptive Navigation |
| **Local Persistence** | Room Database (`2.7.0` w/ KSP), Jetpack DataStore Preferences (`1.1.7`) |
| **Security & Credentials** | Android Keystore `AES/GCM/NoPadding` (`KeystoreCredentialVault`), `.oflock` encrypted containers |
| **Networking & Auto-Updater** | OkHttp `4.10.0`, Moshi `1.15.2`, Native GitHub Releases Updater (`AppUpdateEngine`) |
| **Archive Formats** | Apache Commons Compress `1.27.1`, Tukaani XZ `1.10`, Zip4j `2.11.6` (`7Z`, `ZIP`, `TAR`, `GZ`, `XZ`) |
| **Network Protocols** | Apache Commons Net `3.11.1` (`FTP`/`FTPS`), JSch `0.2.21` (`SFTP`), SMBJ `0.13.0` (`SMB2/3`) |
| **Media Engine** | AndroidX Media3 `1.11.1` + NextLib FFmpeg/libass (`ASS`/`SSA` subtitles, multi-audio) + Cast Framework |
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
# Clone the repository
git clone https://github.com/sumon317/OpenFile.git
cd OpenFile

# Compile & assemble the Debug APK
./gradlew assembleDebug

# Run fast JVM & Robolectric unit tests
./gradlew testDebugUnitTest

# Assemble signed Release APKs (arm64-v8a, armeabi-v7a, and universal)
# Uses KEYSTORE_PATH, STORE_PASSWORD, and KEY_PASSWORD environment variables
./gradlew assembleRelease
```

> [!IMPORTANT]
> **Production Release Policy — Never Publish Debug APKs**:
> Never attach a debug APK (`app-debug.apk` or `*-debug.apk`) to GitHub Releases or distribute it to end users. Debug builds enable `android:debuggable="true"`, skip R8 minification, run slower, and use development keys. Always ship signed, minified `OpenFile-*-release.apk` builds.

---

## ❓ Frequently Asked Questions (FAQ)

**Is OpenFile completely free and ad-free?**
Yes. OpenFile is licensed under **GPLv3** with zero ads, zero trackers, zero telemetry, and no paid pro tier.

**How do I access `/Android/data` and `/Android/obb` on Android 11–16?**
OpenFile automatically detects installed app folders inside `/Android/data` and `/Android/obb` and guides you through one-tap Android SAF folder grants—plus optional **Shizuku** and **Root (`su`)** support if available on your device.

**Can OpenFile transfer files between Android and a Windows PC, Mac, or NAS?**
Yes. You can either start OpenFile's built-in **Wi-Fi FTP / FTPS Server** to browse your phone from any PC/Mac on the same Wi-Fi network, or connect directly from OpenFile to **SMB2/3** (Windows/NAS), **SFTP** (Linux/macOS), and **FTP/FTPS** shares.

**Which video and archive formats does OpenFile support?**
OpenFile extracts and browses `ZIP`, `7Z`, `TAR`, `TAR.GZ`, `TAR.BZ2`, and `TAR.XZ` archives. Its built-in Media3 + FFmpeg video player handles `MP4`, `MKV`, `WEBM`, `MOV`, `M2TS`, `HLS`, and `ASS`/`SSA` subtitles, with one-tap **Open in External Player** handoff for legacy formats like `.rmvb`.

**How do I keep OpenFile updated without Google Play?**
OpenFile checks GitHub Releases automatically and downloads/installs signed updates right inside the app (**Settings → App Updates**). You can also install and update OpenFile through **Orion Store** or **Obtainium**.

---

## 🔒 Privacy & Security
- **Zero Telemetry:** No analytics, no crash-reporting SDKs, and no advertising libraries.
- **Hardware-Backed Secrets:** All FTP, SFTP, and SMB credentials are encrypted using `AES-256-GCM` keys in the Android Keystore (`KeystoreCredentialVault`).
- **100% On-Device Processing:** OCR, subject segmentation, duplicate hashing, and document parsing run locally—your files never leave your device.
- **Encrypted File Containers:** Password-protected `.oflock` files and secured PDFs stay encrypted at rest until unlocked.

---

## 🤝 Contributing & License

Contributions, bug reports, and feature ideas are welcome—see [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md), and [SECURITY.md](SECURITY.md).

Copyright (C) 2026 sumon317.

OpenFile is free software: you can redistribute it and/or modify it under the terms of the **GNU General Public License v3.0** as published by the Free Software Foundation. See [LICENSE](LICENSE) for the full text.

This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.
