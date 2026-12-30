# SU Android

Native Android (Kotlin + Jetpack Compose) private chat app. Not an HTML/PWA.

## Build APK
Push this project to a GitHub repository. The included GitHub Actions workflow builds a debug APK on every push to `main` and lets you download it from Actions > latest run > Artifacts > SU-debug-apk.

For local build, use Android Studio with JDK 17 and Android SDK 35, then run `gradle assembleDebug`.

## First launch
Open Settings and paste your Gemini API key. It is stored in this app's private preferences on this device. Chat history is also stored locally on this device. Do not share the API key.

Model: gemini-2.5-flash.
