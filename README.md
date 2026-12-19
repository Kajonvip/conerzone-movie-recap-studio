# ConerZone Movie Recap Studio

Native Android-only movie-recap application built with Kotlin and Jetpack Compose.

## Current workflow

1. Import a local video into app-private storage and preview it with AndroidX Media3 ExoPlayer.
2. Extract the video's audio track and convert it to AAC in an M4A container with Media3 Transformer.
3. Upload the audio to AssemblyAI and create a speech-to-text transcript.
4. Send transcript segments to Gemini 2.5 Flash and generate a chronological Burmese recap script.
5. Generate Burmese narration using the device's installed Android Text-to-Speech engine. Long scripts are split into smaller utterances and their WAV audio data is combined into one WAV file.
6. Generate an SRT subtitle file from the recap script.
- When a transcript or recap is regenerated, dependent narration, subtitle, and rendered-video outputs are invalidated so an older result cannot be mistaken for the new script.
7. Export an MP4 with the source audio removed and Burmese narration added, using Media3 Transformer. When an SRT exists, timed Burmese subtitle cues are rendered into the video frames during export.
8. Save the exported MP4 to Movies/ConerZone and open Android's share chooser.

## Editing and AI analysis

- Manual export zoom (1.0x–1.6x) and horizontal flip.
- ML Kit object detection samples video frames and reports persistent tracked objects.
- ML Kit tracking observations are smoothed into a camera path and applied to consecutive export segments, so framing can follow a persistent detected object through the video.
- Analysis samples the full movie with a maximum of 240 frames; export also uses at most 240 segments and covers the full source duration.
- Tracking is generic object tracking, not reliable character identity recognition or person re-identification. It may follow the wrong object or lose a subject when detector tracking IDs change.
- The object-analysis report is advisory; verify the result with a real video on the target device.
- Gemini can review the recap script for visible signs of original commentary, repetitive plot retelling, dialogue-like passages, and unsupported claims, then suggest editorial improvements.
- This originality review is guidance only. It does not compare the script against a complete movie, determine legal fair use, guarantee copyright clearance, or bypass platform copyright-detection systems.

## Important limitations

- This is an early functional pipeline, not yet feature-equivalent to the reference Recap app.
- Audio extraction and video export depend on codecs supported by the Android device.
- AssemblyAI transcription and Gemini recap generation require the user's own API keys, network access, and provider quota.
- Transcription uses the movie's audio track. Visual scene understanding and automatic scene selection are not implemented.
- Burmese voice quality and availability depend on a Burmese voice installed in the phone's TTS engine. This is not the Nara ONNX offline voice model.
- When Burmese TTS succeeds, SRT cue timing is scaled to the generated WAV duration and distributed by sentence length; it is still approximate and is not word-level speech alignment. If TTS is unavailable, the app falls back to text-length estimates.
- SRT remains available as a separate file. During MP4 export, its timed cues are also burned into the video using Media3 frame overlays; cue timing remains approximate because it is based on sentence-length distribution, not word-level speech alignment.
- Anti-copyright support must focus on originality, rights awareness, and transformative editing; no feature can guarantee copyright clearance or bypass platform detection.
- Device playback, export quality, and share behavior still require real-device testing. A successful CI build alone does not verify runtime behavior.

## API key security

AssemblyAI and Gemini API keys are encrypted with an AES-GCM key held in Android Keystore and stored in app-private preferences.

## Build

GitHub Actions builds the debug APK with Java 17 and Gradle 8.11.1.
