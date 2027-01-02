# 🎙️ Lecture Recorder

An unofficial Android app around [KIT's live-transcription site](https://lt2srv.iar.kit.edu/)
that keeps recording for the whole lecture.

> ⚠️ **Not affiliated with or endorsed by KIT.** A personal project.

**📥 [Download the latest APK](https://github.com/Craeckie/lecture-recorder/releases/latest)** (Android 8+)

## ⚡ Fast, even late in a lecture

- 🚀 **No more slowdown as the transcript grows.** The site's renderer was quadratic; the
  app patches it. In a benchmark (20-minute transcript, 6× throttled CPU), total render
  time dropped from **58 s to 0.4 s**.
- 🎚️ **Native 16 kHz capture.** The WebView resamples the audio off the main thread, instead of
  the page doing it in JavaScript. On a Pixel 9a, the median audio callback went from
  **~253 ms to 0–3 ms**.

## 🎤 USB microphones

- 🔌 Records from a **USB headset or audio interface** (Android 12+)
- ⏱️ Plug it in **before** you start recording. Plugged in mid-recording, it's used from the
  next recording on, so the running one isn't cut off.
- ℹ️ USB mics with no headphone output aren't picked up.

## ✨ Also

- 🔒 Keeps recording with the screen locked or another app in front
- 🔄 Rotating or switching day/night doesn't end the session
- 🛟 Asks before "back" leaves a live recording, and warns if Android silences the mic
- 🔗 Opens and remembers session links (tap, share or QR code)
- 🌙 Dark mode, via [Dark Reader](https://github.com/darkreader/darkreader)

## 🛠️ Build

JDK 17 and Android SDK 35:

```sh
./gradlew testReleaseUnitTest assembleRelease
```

CI runs this on every push. With the `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` secrets set,
the APK is signed (`app-release-signed`), otherwise it's `app-release-unsigned`. Key alias
(`my-key`) and key password (= store password) can be overridden locally with `KEY_ALIAS` /
`KEY_PASSWORD`.

🏷️ **Releasing:** raise `versionName` and `versionCode` in `app/build.gradle.kts` and push to
`master`. CI creates the tag and the GitHub release.

## ✍️ Sign with your own key

```sh
KEYSTORE=/path/to/your.jks KEY_ALIAS=your-alias scripts/release.sh <keystore-password>
```

## 📄 License

[MIT](LICENSE). The bundled Dark Reader code in `app/src/main/assets/` has its own MIT license.
