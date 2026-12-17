# MIHRAB STUDIO | مِحْرَاب — Build, Signing & User Guide

## 1. Deliverables Produced

- **`./MIHRAB_STUDIO_RELEASE.apk`** (and `./deliverables/MIHRAB_STUDIO_RELEASE.apk`): Signed Android Release APK ready for installation on Android 7.0+ (`API 24`–`36`).
- **`./deliverables/MIHRAB_STUDIO_DEBUG.apk`**: Debug APK for local testing and development.
- **`./deliverables/MIHRAB_STUDIO.aab`**: Signed Android App Bundle for Google Play distribution.
- **`./deliverables/MIHRAB_STUDIO_SOURCE.zip`**: Clean source archive (excludes `.git`, `build/`, `.gradle/`, keystores, and compiled outputs).
- **`./TEST_REPORT.md`**: Automated test results, APK signature verification, and SHA-256 checksums.

> **Security Note:** No signing keystore files (`.jks`) or keystore passwords are committed or stored anywhere in the repository or source code. Release builds read signing credentials exclusively from environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) in `app/build.gradle.kts`.

---

## 2. How to Rebuild & Sign Locally

### A. Create your own persistent Release Keystore (one-time)
Keep this file **outside** the git repository:

```bash
keytool -genkeypair -v \
  -keystore ~/mihrab-upload-key.jks \
  -storetype PKCS12 \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -dname "CN=Mihrab Studio, O=Mihrab Studio, C=SA"
```

### B. Build Release APK, Debug APK, and AAB

```bash
export KEYSTORE_PATH="$HOME/mihrab-upload-key.jks"
export STORE_PASSWORD="YOUR_STORE_PASSWORD"
export KEY_PASSWORD="YOUR_KEY_PASSWORD"

./gradlew :app:assembleDebug :app:assembleRelease :app:bundleRelease
```

Outputs are generated at:
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/bundle/release/app-release.aab`

### C. Verify APK Signature & Install via ADB

```bash
apksigner verify --verbose --print-certs MIHRAB_STUDIO_RELEASE.apk
adb install -r MIHRAB_STUDIO_RELEASE.apk
```

### D. Run Automated Tests

```bash
./gradlew :app:testDebugUnitTest
```

---

## 3. Studio Quick Start Guide (دليل التشغيل السريع)

1. **Dashboard (لوحة الاستوديو):** Create a recitation project (linked to a Surah & Ayah range or full Mushaf session) and launch any module directly.
2. **Recording Booth (غرفة التسجيل):**
   - Grant `RECORD_AUDIO` permission when prompted.
   - Select your mic source (Built-in, Wired Headset, USB Audio Interface, Bluetooth), sample rate (`44.1 / 48 / 96 kHz`), bit depth (`16 / 24-bit`), and channel mode.
   - Run **AI Room Analyzer** before recording to inspect room noise floor and hum.
   - Use **Mic Check** to verify input gain without clipping, read from the built-in **Uthmani Teleprompter**, add timestamp markers, and save lossless WAV takes.
3. **DSP & Mastering Lab (معمل الصوت والماسترينغ):**
   - Every DSP chain is **non-destructive**: your original raw WAV take stays untouched while new processed/master versions are created.
   - Audition **Original (A) vs Processed (B)** in real time, apply 6-band Parametric EQ, Noise Reduction, De-Esser, De-Click, Compressor, Limiter, and target LUFS (`-16` / `-14` / `-19` LUFS) using Quran-focused mastering presets (Studio Clean, Haramain Warmth, Broadcast Standard, Intimate Fajr).
4. **Multitrack DAW & FFT Analyzers:**
   - Split, trim, move, duplicate, mute/solo tracks with full Undo/Redo, then render a stereo/mono mixdown WAV.
   - Inspect 64-band FFT spectrum and spectrogram heatmaps.
5. **Verified Quran & AI Coach (المصحف ومساعد مِحْرَاب):**
   - Browse/search all 114 surahs / 6,236 verified Uthmani ayahs offline.
   - Run instant offline Tajweed & Waqf inspection on any ayah, or enable the explicit **Cloud AI Consent** switch to invoke Firebase AI Logic (`MIHRAB QURAN AI` / `MIHRAB AI STUDIO ASSISTANT`) for Tajweed guidance and studio assistance.
6. **114-Surah Mushaf Manager & Export Center:**
   - Track completion across Juz (1–30) and all 114 Surahs, link takes to specific ayahs, and export final masters to **WAV PCM (16/24-bit)**, **MP3 (LAME)**, **M4A/AAC**, **Lossless FLAC**, or a complete **ZIP production archive**.
