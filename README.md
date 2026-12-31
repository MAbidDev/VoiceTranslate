# VoiceTranslate — Offline Android Voice Keyboard & Translator

An Android **System Voice Keyboard (IME)** + Companion App powered by:
- **[TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)** (`dkaraush/tinyasr` C API v10) for fast, 100% offline on-device speech recognition (~31–38 MB per language pack, including Urdu, Hindi, English, Arabic, and 70+ more).
- **Google ML Kit On-Device Translation** for 100% offline translation (~30 MB per language pack, free, no API keys).

## Features
- **System-Wide Voice Keyboard**: Use in WhatsApp, Instagram, Notes, Chrome, SMS — anywhere you can type.
- **Configurable Typing Mode** (in Settings & 1-tap toggle right on the keyboard):
  - **Original Text Only** — types exactly what you speak.
  - **Translated Text Only** — translates your speech into your chosen target language and types it.
  - **Original + Translated** — types both together.
- **1-Tap Language Swap**: Swap Spoken ↔ Target language directly from the keyboard bar.
- **In-App Model Manager**: Download/delete TinyASR `.tzf.gz` packs (auto-gunzipped with `silero_vad.onnx`) and ML Kit offline translation models.
- **Live Playground**: Test voice typing and offline text translation inside the app.

## How to Build the APK

### Option 1: GitHub Actions (Easiest — No local NDK/Rust needed)
1. Push this repository to GitHub.
2. Open the **Actions** tab → run **Build VoiceTranslate Android APK**.
3. Download `VoiceTranslate-debug-apk` from the workflow artifacts and install `app-debug.apk` on your phone.

### Option 2: Local Build (Android Studio + Rust + NDK)
1. Install [Android Studio](https://developer.android.com/studio) (with Android SDK 35, NDK, and CMake 3.22.1) and [Rust](https://rustup.rs).
2. Build `libtinyasr.a` for Android ARM64 & ARMv7:
   ```powershell
   .\scripts\build-tinyasr-android.ps1
   ```
3. Open this folder in Android Studio and click **Run** (or run `gradle assembleDebug`).

> Note: If you build in Android Studio *before* running `build-tinyasr-android.ps1`, CMake automatically compiles a safe diagnostic stub so you can test the UI, Keyboard IME, and offline ML Kit translation right away. Once `libtinyasr.a` is placed in `app/src/main/jniLibs/<abi>/`, CMake links the full TinyASR native engine automatically.

## Setup on Your Phone
1. Install and open **VoiceTranslate**.
2. Grant **Microphone Permission**.
3. Go to the **Models** tab:
   - Under **Speech (TinyASR)**, download your spoken language pack (e.g., *Urdu, Hindi & Marathi — 32 MB*).
   - Under **Translate (ML Kit)**, download your source and target languages (e.g., *Urdu* and *English*).
4. Go to **Settings** to pick your Spoken Language, Target Language, and **What Should Be Typed** (`Original` / `Translated` / `Both`).
5. On the **Home** tab, tap **Enable Keyboard** → toggle on **VoiceTranslate Keyboard**, then tap **Select Keyboard**.
6. Open WhatsApp (or any app), tap **MIC**, and start speaking!
