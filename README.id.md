# SynthGrid Studio

> **DAW & Editor MIDI Multi-Track Portabel, Synthesizer Polyphonic & Manajer SoundFont (.sf2), Stage Drum Live Multi-Touch, serta Asisten Musik Multi-Agent AI untuk Android.**

[![Build & Release Android APK](../../actions/workflows/android-build-apk.yml/badge.svg)](../../actions/workflows/android-build-apk.yml)
![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%E2%80%9336)-00E5FF?style=flat)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-A855F7?style=flat)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-10B981?style=flat)

**Bahasa:** [🇺🇸 English](README.md) | 🇮🇩 Bahasa Indonesia

---

## Ringkasan

**SynthGrid Studio** adalah aplikasi DAW & MIDI Editor Android bergaya *Dark Neon Studio* yang dibangun menggunakan **Kotlin** dan **Jetpack Compose (Material 3)**. Dirancang untuk produser musik mobile, beatmaker, dan komposer MIDI, aplikasi ini menggabungkan Piano Roll multi-track, layout rekaman Kit Drum Live multi-touch, mesin synth polyphonic 44,1 kHz + manajer SoundFont (`.sf2`) persisten, konektivitas MIDI eksternal USB/BLE, ekspor/impor Standard MIDI File (`.mid`), serta asisten komposisi dan transkripsi AI Multi-Agent.

---

## Fitur Utama

### 1. Piano Roll Multi-Track & Lane Ekspresi
- **Keyboard Piano Vertikal Bertingkat**: Tuts putih bertautan dengan tuts hitam menonjol serta audisi suara real-time saat tuts ditekan dan ditahan.
- **Sequencing Berbasis Sentuhan**: Ketuk area grid kosong untuk menambah not, ketuk not untuk menghapus atau memilih, seret untuk menggeser/mengubah durasi, disertai pratinjau nada saat digeser.
- **Lane Velocity & Pitch Bend 14-Bit**: Beralih antar lane **Velocity** dan kurva automasi **Pitch Bend** (`-8192..+8191`) di bagian bawah Piano Roll.
- **Live Pitch Bend Wheel**: Wheel pitch bend pegas real-time di samping Piano Roll untuk track melodik dengan sensitivitas yang dapat diatur (`±2`, `±5`, `±7`, atau `±12` semitone) serta dukungan penuh ekspor/impor SMF `0xE0` dan RPN.

### 2. Sequencer Drum Channel 10 & Kit Drum Live Overhead
- **Standar MIDI Channel 10**: Track drum diarahkan ke channel wire `9` (`0x09`) dan ditampilkan secara konsisten sebagai **Channel 10**.
- **Toggle Mode (`Grid MIDI` | `Kit Drum Live`)**:
  - **Grid MIDI**: Baris khusus instrumen perkusi GM (`Kick 808`, `Snare`, `Closed/Open Hat`, `Splash`, `Crash L/R`, `Floor Tom`, `Ride`).
  - **Kit Drum Live**: Stage overhead 12-komponen dengan simbal metalik perunggu, drumhead aksen neon, respons velocity berbasis titik sentuh, *choke* otomatis Open/Closed Hi-Hat, dan perekaman terkuantisasi langsung ke grid saat tombol Rekam aktif.

### 3. Mesin Synth Polyphonic & Manajer SoundFont (`.sf2`) Persisten
- **Mesin Synth Bawaan**: `Warm Analog`, `FM Electric / Bell`, `Wavetable Pluck`, `Atmosphere Pad`, `Sub & Acid Bass`, dan `808 / GM Drum Kit` dengan kontrol ADSR, resonant LPF, detune, chorus, delay, dan reverb.
- **Manajer File SoundFont (`.sf2`) Persisten** *(di dalam Panel Pengaturan Aplikasi)*:
  - Mengimpor file `.sf2` ke penyimpanan privat aplikasi secara persisten lengkap dengan indeks database Room.
  - Pencarian preset real-time, filter Bank (termasuk Bank 128 perkusi), pad audisi cepat (nada tunggal, akor, dan drum), ganti nama/hapus file, serta penukaran instan ke track MIDI mana pun.
  - Otomatis memuat ulang `.sf2` yang terpasang saat proyek dibuka kembali.

### 4. Standard MIDI File (`.mid`) & Hardware MIDI I/O
- **Codec SMF Type-1**: Ekspor dan impor file `.mid` multi-track lengkap dengan tempo, birama, channel, velocity, sensitivitas RPN pitch bend, dan kurva pitch bend `0xE0`.
- **Integrasi `MidiManager` Android**: Hubungkan keyboard atau kontroler MIDI eksternal via USB atau Bluetooth LE untuk audisi langsung, perekaman, input pitch bend, dan perutean output MIDI per track.

### 5. Studio Musik AI Multi-Agent
- **Persona Spesialis AI**: Melody & Riff Composer, Chord & Harmony Architect, Drum Groove Designer, Synth Sound Designer, dan Arrangement Producer.
- **Pilihan Provider Fleksibel**: Mendukung **Gemini melalui Firebase AI Logic** (dengan App Check—tanpa perlu API key di sisi klien), serta opsi kredensial pengguna untuk OpenAI, Anthropic Claude, atau endpoint OpenAI-compatible kustom.
- **Transkripsi Audio & Referensi**: Mengekstrak ide nada atau audio lokal langsung menjadi stem track MIDI di dalam studio.

---

## Teknologi & Arsitektur

| Lapisan | Teknologi |
| :--- | :--- |
| **Bahasa & UI** | Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge, Layout Adaptif (Ponsel & Tablet) |
| **Arsitektur** | MVVM (`StateFlow` + `ViewModel`), Container Dependensi Manual (`SynthGridContainer`) |
| **Persistensi** | Room Database (Skema v3 dengan migrasi non-destruktif `1→2→3`), DataStore Preferences, Direktori privat `.sf2` |
| **Audio & MIDI** | Engine synth PCM 24-voice 44,1 kHz & sampler `.sf2`, Parser RIFF/sfbk `.sf2` & Codec SMF `.mid`, `android.media.midi.MidiManager` |
| **Integrasi AI** | Firebase AI Logic (`firebase-ai`), Firebase App Check, OkHttp, Moshi |
| **Pengujian** | JUnit 4 (`ExampleUnitTest`), Robolectric (`ExampleRobolectricTest`) |

---

## Panduan Build Lokal

### Prasyarat
- **JDK 17** (atau lebih baru)
- **Android SDK** API Level **36** (`compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`)
- **Gradle 9.3.1** (sesuai konfigurasi di `gradle/wrapper/gradle-wrapper.properties`)

### Langkah Build
1. **Clone repositori**
   ```bash
   git clone <url-repositori-anda>
   cd <folder-repositori>
   ```
2. **Siapkan `.env` dan debug keystore**
   ```bash
   cp .env.example .env
   base64 --decode debug.keystore.base64 > debug.keystore
   ```
   *(Untuk macOS gunakan `base64 -D -i debug.keystore.base64 -o debug.keystore`.)*
3. **Jalankan unit test**
   ```bash
   gradle :app:testDebugUnitTest
   ```
   *(Jika menjalankan tes secara offline tanpa cache SDK Robolectric, jalankan `gradle :app:testDebugUnitTest --tests "com.example.ExampleUnitTest"`.)*
4. **Build Debug APK**
   ```bash
   gradle :app:assembleDebug
   ```
   Lokasi hasil build: `app/build/outputs/apk/debug/app-debug.apk`

---

## CI/CD GitHub Actions (Build & Release APK)

Workflow `.github/workflows/android-build-apk.yml` mengotomatiskan pengujian, perakitan APK, pengunggahan Build Artifact, dan penerbitan GitHub Release.

### Pemicu Workflow
- **Push ke `main`**: Menjalankan unit test, merakit APK, mengunggah Artifact, dan memperbarui pre-release `latest-main`.
- **Push tag `v*`** (mis. `v1.0.0`): Menjalankan unit test, merakit APK, dan menerbitkan **GitHub Release** versi stabil beserta catatan rilis otomatis.
- **Pull Request ke `main`**: Menjalankan unit test, merakit Debug APK, dan mengunggah artifact `synthgrid-debug-apk`.
- **Manual (`workflow_dispatch`)**: Memilih varian build (`both`, `debug`, atau `release`) serta opsi publikasi GitHub Release.

### Konfigurasi Secrets untuk Signed Release APK
Konfigurasi `app/build.gradle.kts` membaca kredensial penandatanganan rilis dari environment variable dengan alias kunci **`upload`**. Untuk mengaktifkan build **Release APK** bertanda tangan di GitHub Actions, buka **Settings → Secrets and variables → Actions** di repositori GitHub Anda dan tambahkan:

| Nama Secret | Status | Keterangan |
| :--- | :--- | :--- |
| `KEYSTORE_BASE64` | Wajib untuk Release APK | File keystore `.jks` / `.keystore` ber-alias `upload` dalam format Base64 |
| `STORE_PASSWORD` | Wajib untuk Release APK | Password keystore |
| `KEY_PASSWORD` | Wajib untuk Release APK | Password kunci alias `upload` |
| `GOOGLE_SERVICES_JSON_BASE64` | Opsional | Isi `app/google-services.json` dalam Base64 jika tidak disertakan di git |

#### Membuat & Mengonversi Upload Keystore ke Base64
```bash
keytool -genkeypair -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
base64 -w 0 my-upload-key.jks
```
*(Bila Secrets rilis belum diisi, proses build Debug APK dan validasi PR tetap berjalan sukses dan langkah Release APK akan dilewati secara aman.)*

---

## Ringkasan Struktur Proyek

- `app/src/main/java/com/example/audio/` — Engine synth polyphonic 44,1 kHz, sequencer playback, dan parser SoundFont `.sf2`
- `app/src/main/java/com/example/midi/` — Codec Standard MIDI File (`.mid`) Type-1 serta integrasi hardware MIDI USB/BLE
- `app/src/main/java/com/example/data/` — Database Room (`v3`), DAO, repositori proyek & pustaka `.sf2`, serta DataStore Preferences
- `app/src/main/java/com/example/ai/` — Repositori AI Musik Multi-Agent dan mapper JSON ke stem MIDI
- `app/src/main/java/com/example/viewmodel/` — `ProjectListViewModel` dan `StudioViewModel`
- `app/src/main/java/com/example/ui/` — Layar Compose (`ProjectHubScreen`, `StudioScreen`), Piano Roll, Kit Drum Live, Pitch Bend Wheel, Rak Instrumen, dan Manajer `.sf2` di Pengaturan Aplikasi
- `.github/workflows/android-build-apk.yml` — Pipeline CI/CD GitHub Actions untuk build dan rilis APK Android
