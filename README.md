# ConerZone Movie Recap Studio

ConerZone is an Android-first movie recap creator. This rebuild uses the public Recap app as a feature/workflow reference while keeping ConerZone's own brand, source code, and implementation.

## Brand asset

- `Conerzonelogo.png` is the original ConerZone logo and must be retained.
- The app uses a dark studio interface with a green accent and four main areas: Studio, Projects, Tools, and Settings.

## Target feature workflow

1. Import a movie and create a local project.
2. Extract audio and transcribe dialogue with timestamps.
3. Analyze the story and generate a Burmese recap script with Gemini.
4. Generate Burmese narration using an evaluated on-device ONNX voice model.
5. Edit subtitles and synchronize narration with the video.
6. Render and export the final MP4 locally on Android.
7. Provide supporting thumbnail, clip, and project-history tools.

## Current rebuild milestone

- New ConerZone Studio navigation and dashboard.
- New Projects, Tools, and Settings sections.
- Movie import and app-private project storage.
- Project list persistence.
- Gemini API key stored using Android secure storage.
- GitHub Actions workflow for Flutter analysis, widget tests, and Android release APK.

The Tools page currently identifies planned modules. Transcription, Gemini movie analysis, Burmese ONNX TTS, subtitle editing, native video rendering, downloader, and thumbnail/clip processing are not yet implemented in this milestone.

## Architecture direction

- Flutter/Dart: application UI, navigation, project workflow, and settings.
- Kotlin/Android native: platform-specific audio/video processing, ONNX Runtime integration, and Media3-based rendering where appropriate.
- Platform channels: communication between Flutter and Android native modules.
- Gemini: story understanding and recap writing.
- User-supplied API keys: no API secrets are committed to the repository.

## Build and verification

The GitHub Actions workflow generates the Android host project in CI, runs `flutter analyze`, runs `flutter test`, and builds a release APK.

A successful CI build verifies compilation and packaging only. Real-device testing is still required for media codecs, large files, audio routing, ONNX inference, and final video rendering.
