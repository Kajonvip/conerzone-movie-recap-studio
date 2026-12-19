# ConerZone Movie Recap Studio

Native Android movie-recap application built with Kotlin and Jetpack Compose.

## Current workflow

1. Import a local video into app-private storage and preview it with AndroidX Media3 ExoPlayer.
2. Extract the video's audio track and convert it to AAC in an M4A container with Media3 Transformer.
3. Upload the audio to AssemblyAI and create a speech-to-text transcript.
4. Send transcript segments to Gemini 2.5 Flash and generate a chronological Burmese recap script.
5. Generate Burmese narration using the device's installed Android Text-to-Speech engine. Long scripts are split into smaller utterances and their WAV audio data is combined into one WAV file.
6. Generate an SRT subtitle file from the recap script.
7. Combine the source video (with its original audio removed) and the generated Burmese narration into an MP4 using Media3 Transformer.

## Important limitations

- This build is a functional early pipeline, not yet feature-equivalent to the reference Recap app.
- Audio extraction and video export depend on codecs supported by the Android device.
- AssemblyAI transcription and Gemini recap generation require the user's own API keys, network access, and provider quota.
- Transcription uses the movie's audio track. Visual scene understanding and automatic scene selection are not implemented.
- Burmese voice quality and availability depend on a Burmese voice installed in the phone's TTS engine. This is not the Nara ONNX offline voice model.
- SRT timestamps are estimated from text length. They are not aligned to the generated speech's actual word timings.
- The generated SRT is a separate file; subtitles are not burned into the exported MP4.
- The exported MP4 is currently stored in app-private storage. An in-app save/share-to-Downloads action is still needed.

## API key security

AssemblyAI and Gemini API keys are encrypted with an AES-GCM key held in Android Keystore and stored in app-private preferences.

## Build

GitHub Actions builds the debug APK with Java 17 and Gradle 8.11.1.
