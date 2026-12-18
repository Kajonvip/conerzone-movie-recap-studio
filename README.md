# ConerZone Movie Recap Studio

Native Android app built with Kotlin and Jetpack Compose.

## Current implementation
- Import videos with Android's document picker and copy them into app-private storage.
- Preview videos using AndroidX Media3 ExoPlayer.
- Persist project history locally using SharedPreferences.
- Extract AAC audio tracks into M4A files using Android MediaExtractor and MediaMuxer.

## Current audio limitation
Only AAC audio tracks (audio/mp4a-latm) are supported by this first extraction implementation. Other codecs show an unsupported-format message. AI transcription, Gemini recap generation, Burmese TTS, subtitles, and final MP4 rendering are not implemented yet.

## Build
GitHub Actions builds the debug APK using Java 17 and Gradle 8.11.1.
