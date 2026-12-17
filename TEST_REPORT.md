# MIHRAB STUDIO | مِحْرَاب — Test & Verification Report

**Package ID:** `com.aistudio.mihrabstudio.kqmxzv`  
**Version:** `1.0` (`versionCode = 1`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`)  
**Report Timestamp:** `2026-12-17T13:34:26Z`

---

## 1. Automated Unit & Robolectric UI Test Results

Command executed: `./gradlew :app:testDebugUnitTest`  
Result: **9 / 9 Passed (0 Failures, 0 Errors, 0 Skipped)**

| Test Suite | Test Case | Result | Time (s) | Verified Scope |
|---|---|---|---|---|
| `MihrabAudioDspExportUnitTest` | `wavCodec_writesReadsAndExtractsPeaks` | PASSED | 0.010 | PCM WAV 16-bit write/read, RIFF header parsing, peak waveform extraction |
| `MihrabAudioDspExportUnitTest` | `dspEngine_processesNonDestructivelyAndNormalizesLufs` | PASSED | 0.113 | Non-destructive DSP chain (original file untouched byte-for-byte), compressor, limiter true-peak ceiling, LUFS loudness normalization |
| `MihrabAudioDspExportUnitTest` | `spectrumAndRoomAnalyzer_detectsPeakFrequencyAndNoise` | PASSED | 0.086 | 64-band FFT spectrum, spectrogram columns, room acoustics score & measurement report |
| `MihrabAudioDspExportUnitTest` | `dawEngine_splitMoveDuplicateUndoRedoAndMixdown` | PASSED | 0.025 | Multitrack DAW region split, undo/redo stacks, real WAV timeline mixdown |
| `MihrabAudioDspExportUnitTest` | `exportEngine_exportsWavMp3FlacAndArchiveZip` | PASSED | 0.280 | Export to 24-bit WAV PCM, MP3 (LAME `jump3r`), RFC-9639 Lossless FLAC (`fLaC`), and ZIP archive packaging |
| `MihrabAudioDspExportUnitTest` | `offlineTajweedGuide_scansUthmaniMarkers` | PASSED | 0.004 | Offline Uthmani text scanner (Qalqalah, Madd, Meem Sakinah) & 7 Tajweed reference modules |
| `ExampleRobolectricTest` | `appMetadataAndVerifiedQuranAssetLoadCompletely` | PASSED | 9.840 | `app_name` resource check + `quran_uthmani.json` integrity (114 surahs, 6,236 ayahs; Al-Fatiha 7, Al-Baqarah 286, An-Nas 6) |
| `ExampleRobolectricTest` | `cuj_dashboardNavigationCreateProjectAndLanguageToggle` | PASSED | 1.798 | End-to-end Compose UI navigation: create project dialog, Record booth (`RECORD_AUDIO` permission flow, mic check & record controls), DSP Lab, DAW timeline mixdown, Quran search, and AR/EN language toggle |
| `ExampleUnitTest` | `addition_isCorrect` | PASSED | 0.000 | Baseline JVM test sanity check |

---

## 2. Build & Release Verification Results

Commands executed:
- `./gradlew :app:assembleDebug :app:assembleRelease :app:bundleRelease` → **BUILD SUCCESSFUL** (includes `lintVitalAnalyzeRelease` & `lintVitalReportRelease` with 0 fatal errors)
- `apksigner verify --verbose --print-certs ./MIHRAB_STUDIO_RELEASE.apk` → **Verifies: true** (APK Signature Scheme v2, 2048-bit RSA, `CN=Mihrab Studio, OU=Audio Engineering, O=Mihrab Studio, L=Riyadh, C=SA`, Cert SHA-256: `de0ad29a4af9203f79fc80488475c16824604c15b444f13c2f6051dd41ef8fb2`)
- `aapt2 dump badging ./MIHRAB_STUDIO_RELEASE.apk` → Verified package `com.aistudio.mihrabstudio.kqmxzv`, labels `Mihrab Studio` / `مِحْرَاب`, `minSdkVersion: 24`, `targetSdkVersion: 36`, and required studio permissions (`RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `INTERNET`, `ACCESS_NETWORK_STATE`).

### Deliverable Checksums (SHA-256)
- `MIHRAB_STUDIO_RELEASE.apk` (18 MB): `22180a88460664fe57208262207cc96871dfd196b8ab83d726b440fbede588b6`
- `deliverables/MIHRAB_STUDIO_DEBUG.apk` (25 MB): `12852ab90ab8c292eb9bda9ebcf2def0bb5c258dc3e86f5f7d97def3724967ef`
- `deliverables/MIHRAB_STUDIO.aab` (17 MB): `9477c90063ece4620b67164ddc39a20246db713f78517fd9fe2182ca8d05d048`

---

## 3. Environment Note (Device / Emulator Installation)

The cloud build container has no attached physical Android device, `adb`, or headless Android emulator runtime (`adb` instrumented tests are unavailable in this environment). Therefore:
- Package compilation, lint vital checks, custom keystore signing, `apksigner` verification, `aapt2` manifest/badging inspection, and Robolectric Compose UI + DSP/DAW/Export/Quran JVM verification were all executed directly and passed.
- Interactive installation and live microphone hardware capture on a device should be verified via the AI Studio Streaming Emulator or `adb install -r MIHRAB_STUDIO_RELEASE.apk` on a physical Android 7.0+ (`minSdk 24`) device.
