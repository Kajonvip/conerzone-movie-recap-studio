# ConerZone Movie Recap Studio

An Android-first movie recap application by ConerZone.

## Product direction

The target architecture is **AI + Offline Hybrid**:

- **Gemini API:** movie understanding and recap-script generation.
- **On-device editing:** timeline, subtitles, preview, and project management.
- **Local rendering:** export the finished recap video on the Android device.
- **Voice:** evaluate an offline Burmese voice model only after checking its model files, license, Burmese quality, and Android compatibility.

## Implemented and verified in the current foundation

- Flutter Android project and dark ConerZone Studio home screen.
- Movie file selection through Android's file picker.
- Copy selected videos into app-owned documents storage.
- Basic video preview with play/pause and seek controls.
- Recent-project list persisted with SharedPreferences.
- Gemini API key entry in Settings, stored with Android secure storage.
- GitHub Actions workflow for static analysis, widget tests, and release APK generation.

## Not implemented yet

- Gemini movie-file analysis and recap-script generation (secure API key settings are in place; AI requests are the next implementation step).
- Automatic scene selection.
- Burmese text-to-speech and voice controls.
- Subtitle editing and SRT export.
- Timeline editing and transitions.
- Local FFmpeg-based final MP4 rendering.
- Full project recovery, render progress, and cancellation.

A successful APK build confirms compilation and packaging only. Device testing is still required for movie import, playback, storage persistence, and performance with large video files.

## Build

The GitHub Actions workflow generates the Android platform folder in CI, runs Flutter checks, builds a release APK, and uploads it as the artifact:

`conerzone-movie-recap-studio-apk`

To build locally when Flutter and the Android toolchain are available:

```bash
flutter pub get
flutter analyze
flutter test
flutter build apk --release
```
