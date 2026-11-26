# SynthGrid Studio

> **Portable Multi-Track MIDI Editor, Polyphonic Synth & SoundFont (.sf2) Workstation, Live Drum Stage, and Multi-Agent AI DAW for Android.**

[![Build & Release Android APK](../../actions/workflows/android-build-apk.yml/badge.svg)](../../actions/workflows/android-build-apk.yml)
![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%E2%80%9336)-00E5FF?style=flat)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-A855F7?style=flat)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-10B981?style=flat)

**Language:** 🇺🇸 English | [🇮🇩 Bahasa Indonesia](README.id.md)

---

## Overview

**SynthGrid Studio** is a modern, Dark Neon Studio Android DAW built with **Kotlin** and **Jetpack Compose (Material 3)**. Designed for mobile music producers, beatmakers, and MIDI composers, it combines a multi-track Piano Roll, an overhead multi-touch Live Drum Kit, a custom 44.1 kHz polyphonic synth + persistent SoundFont (`.sf2`) manager, external USB/BLE MIDI hardware I/O, Standard MIDI File (`.mid`) import/export, and Multi-Agent AI composition & transcription tools.

---

## Key Features

### 1. Multi-Track Piano Roll & Expression Lanes
- **Staggered Vertical Piano Keyboard**: Interlocking white and raised black keys with press-and-hold real-time audio auditioning.
- **Touch Sequencing**: Tap empty grid cells to add notes, tap notes to delete or select, drag to reposition/resize, and preview live pitch ghosts while dragging.
- **Velocity & 14-Bit Pitch Bend Lanes**: Switch bottom lanes between **Velocity** bars and **Pitch Bend** (`-8192..+8191`) automation curves.
- **Live Pitch Bend Wheel**: Spring-loaded live pitch bend wheel alongside melodic tracks with configurable track sensitivity (`±2`, `±5`, `±7`, or `±12` semitones) and full SMF `0xE0` / RPN export & import.

### 2. Channel 10 Drum Sequencer & Overhead Live Drum Kit
- **GM Channel 10 Alignment**: Drum tracks route to MIDI wire channel `9` (`0x09`) and display consistently as **Channel 10**.
- **Dual Mode Toggle (`Grid MIDI` | `Kit Drum Live`)**:
  - **Grid MIDI**: Dedicated drum lane rows with descriptive GM drum labels (`Kick 808`, `Snare`, `Closed/Open Hat`, `Splash`, `Crash L/R`, `Floor Tom`, `Ride`).
  - **Kit Drum Live**: 12-piece overhead multi-touch stage with metallic bronze cymbals, neon-accented drumheads, velocity-sensitive radial hit zones, Open/Closed Hi-Hat choking, and quantized real-time grid recording when Record is armed.

### 3. Polyphonic Synth Engine & Persistent `.sf2` SoundFont Manager
- **Built-In Synthesis Engines**: `Warm Analog`, `FM Electric / Bell`, `Wavetable Pluck`, `Atmosphere Pad`, `Sub & Acid Bass`, and `808 / GM Drum Kit` with ADSR envelope, resonant LPF, detune, chorus, delay, and reverb controls.
- **Persistent SoundFont (`.sf2`) Manager** *(inside App Settings)*:
  - Imports `.sf2` files into app-private persistent storage backed by Room database metadata.
  - Real-time preset search, Bank filtering (including Bank 128 percussion kits), instant melodic/drum audition pads, rename/delete management, and one-tap swapping across any MIDI track.
  - Automatically restores assigned `.sf2` banks when reopening saved projects.

### 4. Standard MIDI File (`.mid`) & Hardware MIDI I/O
- **Type-1 SMF Codec**: Export and import multi-track `.mid` files preserving tempo, time signature, channels, note velocities, RPN pitch bend sensitivity, and `0xE0` pitch bend curves.
- **Android `MidiManager` Integration**: Connect external USB or Bluetooth LE MIDI keyboards/controllers for live auditioning, quantized recording, pitch bend input, and per-track hardware MIDI output routing.

### 5. Multi-Agent AI Music Studio
- **Specialist AI Personas**: Melody & Riff Composer, Chord & Harmony Architect, Drum Groove Designer, Synth Sound Designer, and Arrangement Producer.
- **Flexible Providers**: Supports **Gemini via Firebase AI Logic** (with App Check attestation—no client API key required), plus optional user-supplied OpenAI, Anthropic Claude, or OpenAI-compatible endpoints.
- **Audio & Reference Transcription**: Transcribe local audio files or reference ideas directly into multi-stem MIDI tracks.

---

## Tech Stack & Architecture

| Layer | Technologies |
| :--- | :--- |
| **Language & UI** | Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge, Adaptive Compact/Expanded layouts |
| **Architecture** | MVVM (`StateFlow` + `ViewModel`), Manual Dependency Container (`SynthGridContainer`) |
| **Persistence** | Room Database (Schema v3 with non-destructive migrations `1→2→3`), DataStore Preferences, App-private `.sf2` storage |
| **Audio & MIDI** | Custom 24-voice 44.1 kHz `AudioTrack` PCM synth & SF2 sampler, Custom RIFF/sfbk `.sf2` & SMF `.mid` codecs, `android.media.midi.MidiManager` |
| **AI Integration** | Firebase AI Logic (`firebase-ai`), Firebase App Check, OkHttp, Moshi |
| **Testing** | JUnit 4 (`ExampleUnitTest`), Robolectric (`ExampleRobolectricTest`) |

---

## Local Setup & Build

### Prerequisites
- **JDK 17** (or higher)
- **Android SDK** with API Level **36** (`compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`)
- **Gradle 9.3.1** (defined in `gradle/wrapper/gradle-wrapper.properties`)

### Steps
1. **Clone the repository**
   ```bash
   git clone <your-repository-url>
   cd <repository-folder>
   ```
2. **Prepare `.env` and debug keystore**
   ```bash
   cp .env.example .env
   base64 --decode debug.keystore.base64 > debug.keystore
   ```
   *(On macOS use `base64 -D -i debug.keystore.base64 -o debug.keystore`.)*
3. **Run unit tests**
   ```bash
   gradle :app:testDebugUnitTest
   ```
   *(In offline environments without cached Robolectric SDK jars, run pure JVM tests with `gradle :app:testDebugUnitTest --tests "com.example.ExampleUnitTest"`.)*
4. **Build Debug APK**
   ```bash
   gradle :app:assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`

---

## GitHub Actions CI/CD (APK Build & Release)

The workflow file `.github/workflows/android-build-apk.yml` automates testing, APK building, artifact uploads, and GitHub Releases.

### Triggers
- **Push to `main`**: Runs unit tests, builds APKs, uploads Artifacts, and updates the rolling `latest-main` pre-release.
- **Push tag `v*`** (e.g. `v1.0.0`): Runs unit tests, builds APKs, and creates a full versioned **GitHub Release** with generated release notes.
- **Pull Request to `main`**: Runs unit tests, builds Debug APK, and uploads `synthgrid-debug-apk` artifact for verification.
- **Manual (`workflow_dispatch`)**: Lets you choose `both`, `debug`, or `release`, and optionally publish a GitHub Release.

### Configuring Signed Release APK Secrets
`app/build.gradle.kts` reads release signing credentials from environment variables using the key alias **`upload`**. To enable signed Release APK builds in GitHub Actions, go to **Settings → Secrets and variables → Actions** in your repository and add:

| Secret Name | Required | Description |
| :--- | :--- | :--- |
| `KEYSTORE_BASE64` | For Release APK | Base64-encoded `.jks` / `.keystore` upload keystore containing key alias `upload` |
| `STORE_PASSWORD` | For Release APK | Keystore password |
| `KEY_PASSWORD` | For Release APK | Key password for alias `upload` |
| `GOOGLE_SERVICES_JSON_BASE64` | Optional | Base64-encoded `app/google-services.json` if omitted from version control |

#### Generating & Encoding an Upload Keystore
```bash
keytool -genkeypair -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
base64 -w 0 my-upload-key.jks
```
*(If Release signing secrets are not set yet, Debug APK builds and Pull Request checks still run and pass while Release APK steps are safely skipped.)*

---

## Project Structure Overview

- `app/src/main/java/com/example/audio/` — 44.1 kHz polyphonic synth engine, sequencer loop, and `.sf2` SoundFont parser
- `app/src/main/java/com/example/midi/` — Standard MIDI File (`.mid`) Type-1 codec and USB/BLE `MidiManager` hardware bridge
- `app/src/main/java/com/example/data/` — Room database (`v3`), DAOs, project & SoundFont library repositories, DataStore preferences
- `app/src/main/java/com/example/ai/` — Multi-Agent AI music repository and JSON-to-MIDI stem mapper
- `app/src/main/java/com/example/viewmodel/` — `ProjectListViewModel` and `StudioViewModel` state management
- `app/src/main/java/com/example/ui/` — Jetpack Compose screens (`ProjectHubScreen`, `StudioScreen`), Piano Roll, Live Drum Kit, Pitch Bend Wheel, Instrument Rack, and App Settings `.sf2` Manager
- `.github/workflows/android-build-apk.yml` — Automated Android APK build & release CI/CD pipeline
