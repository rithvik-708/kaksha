# Kaksha: an offline AI tutor in your pocket

**iQOO Builders Cup, India Edition · Track: Smart Education · Round 2 prototype**

Point the phone at a textbook page, notebook or classroom board. Kaksha reads it on the phone, explains it in
English, Hindi or Telugu, turns it into flashcards and a 5-question quiz, answers spoken doubts out loud, and
brings weak topics back with spaced repetition. It works offline, and no student data leaves the phone.

| Home | Learn (Hindi) | Quiz | Router under heat |
|---|---|---|---|
| ![](docs/home.png) | ![](docs/learn-hindi.png) | ![](docs/quiz.png) | ![](docs/router-hot.png) |

## Install

Download `Kaksha-0.1.0.apk` from the [Releases](../../releases) page, open it on the phone and allow
"install unknown apps". Android 8.0+ on arm64 (every iQOO phone).

The app works straight away with its built-in lite engine. To get full model-written explanations:

1. Download **Gemma 3 1B int4** for MediaPipe (`gemma3-1b-it-int4.task`, about 550 MB) from
   [Hugging Face `litert-community/Gemma3-1B-IT`](https://huggingface.co/litert-community/Gemma3-1B-IT)
   (accept the Gemma licence first) and copy it to the phone.
2. In Kaksha: **Settings → On-device model → Import model** and pick the file.

Optional cloud help: **Settings → Cloud help**: turn it on and paste an Anthropic API key. It stays off by default.

## What works

| Feature | How |
|---|---|
| **Snap** | System camera or gallery photo → ML Kit text recognition, Latin + Devanagari, bundled models (offline from first launch). The photo is deleted after reading; only text is kept. Blurry or empty photos are flagged with tips to retake. |
| **Learn** | Key points in the chosen language, read aloud with Android text-to-speech (`en-IN`, `hi-IN`, `te-IN`). |
| **Practise** | 5+ flashcards (flip cards) and a 5-question multiple-choice quiz with explanations. |
| **Ask** | Speak (Android speech recogniser, prefers offline) or type a doubt; the answer is read aloud. |
| **Revise** | SM-2 spaced repetition ("Today's revision"). A quiz score under 60% puts the topic's cards back in today's revision. |
| **Hybrid router** | Decides per request where it runs (on-device model, on-device lite engine or cloud) and logs where it ran, why, latency and battery cost (mAh). |
| **Router demo switches** | Settings → simulate *hot phone*, *low battery*, *offline*: watch the router react live without cooking the phone. |
| **Sample pages** | Photosynthesis (English and Hindi) and Ohm's law built in, so it can be tried without a textbook. |

### Three engines, one ladder

| Engine | When | Notes |
|---|---|---|
| 📱 **On-device model**: Gemma 3 1B int4 via MediaPipe LLM Inference | Default for explanations, flashcards, quizzes and easy doubts once the model is imported | Structured JSON output; reads the first ~2,500 characters of a long page |
| 📱 **On-device lite**: rule-based extractor | No model imported, phone hot or low with no cloud, or as the last fallback | Instant, ~0 battery; key-sentence extraction, definition flashcards, fill-in-the-blank quizzes. Keeps the page's own language (cannot translate). Offline doubts are answered from the student's saved pages. |
| ☁ **Cloud**: Claude (`claude-opus-5-5`, editable) via the Anthropic Java SDK | Hard multi-step doubts, or when the phone is hot / battery low, **only if the student opted in and the phone is online** | Text only: never photos, scores or history. Server-side refusal fallback enabled. |

If an engine fails (bad JSON, model load error, network error), the request falls down the ladder
cloud → on-device model → lite, and each attempt is logged.

### Routing policy (`RoutePolicy` in `app/src/main/java/in/kaksha/app/ai/Router.kt`)

1. **OCR always runs on the phone.** Photos never leave it.
2. **Stressed phone** (thermal status ≥ severe, battery ≥ 42 °C, thermal headroom ≥ 0.9, or battery ≤ 20% and not
   charging) → cloud if allowed, else the lite engine. The heavy model is never loaded on a hot or flat phone.
3. **Hard doubt** (complexity ≥ 0.5: "why/how/prove/derive/compare", maths, several questions; Hindi and Telugu
   cue words included) → cloud if allowed, else on-device.
4. **Warm phone** (thermal moderate or ≥ 38 °C) → quizzes, the heaviest generation, go to the cloud if allowed.
5. **Otherwise on-device**: the model if imported and there is >900 MB free memory, else lite.

Inputs come from `PowerManager.currentThermalStatus` and `getThermalHeadroom`, the battery broadcast (level,
temperature, charging), `ActivityManager.MemoryInfo` and `ConnectivityManager`. Energy per request comes from
`BatteryManager` charge counter / current draw.

## Build

```bash
# JDK 17 + Android SDK 35
./gradlew testDebugUnitTest      # routing policy, lite engine, SM-2, JSON parsing
./gradlew assembleDebug          # arm64 + x86_64 (emulator)
./gradlew assembleRelease        # arm64, R8-shrunk; signs if keystore.properties exists
./gradlew assembleRelease -Pemu  # release build that also runs on an x86_64 emulator
```

Release signing reads `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), which is
gitignored.

## Code map

```
app/src/main/java/in/kaksha/app/
  ai/Ocr.kt         ML Kit Latin + Devanagari recognition
  ai/LocalLlm.kt    MediaPipe LLM Inference wrapper (import, load, generate)
  ai/LiteEngine.kt  rule-based offline floor
  ai/CloudLlm.kt    Anthropic Java SDK client (text only)
  ai/Router.kt      device sampling, RoutePolicy, energy meter, router log
  ai/Tutor.kt       prompts + orchestration + fallback ladder
  data/             SQLite store, models, SM-2
  ui/               Jetpack Compose screens
```

## Tested

- 10 JVM unit tests (routing decisions, lite engine on every sample page, SM-2 intervals, lenient JSON parsing).
- The R8-shrunk release build run on an Android 14 emulator: sample page → study pack → quiz → weak topic back in
  revision → revision grading → offline doubt → cloud doubt (bad key: the API's 401 is caught and the router falls
  back to on-device) → hot-phone simulation offloads to the cloud.
- **Not yet tested on a real phone:** the camera, the Gemma model (needs a real arm64 device), voice input and
  Hindi/Telugu TTS voices (depend on the phone's installed speech packs).

## Honest limits

- The lite engine extracts rather than writes: without the model or the cloud, explanations stay in the page's
  language and quizzes are fill-in-the-blank.
- On-device generation of a full pack with a 1B model takes tens of seconds; quizzes can be routed to the cloud
  when the phone is warm (this is the plan's fallback).
- The cloud API key is stored in app-private storage; a production build would go through a school/backend proxy.

Roadmap: handwritten-answer grading, teacher dashboard and class quiz mode, more Indian languages, iOS.

Built by Manne Rithvik (IIT Hyderabad). AI-assisted development (Claude Code).
