# ConerZone Movie Recap Studio

Native Android movie recap application built with Kotlin and Jetpack Compose.

## Implemented
- Import local videos into app-private storage.
- Preview imported movies using AndroidX Media3 ExoPlayer.
- Keep local project history and generated text with each project.
- Extract AAC audio tracks into M4A files using Android MediaExtractor and MediaMuxer.
- Upload extracted audio to AssemblyAI and poll for a speech-to-text transcript.
- Generate a Burmese movie recap narration from the transcript using Gemini 2.5 Flash.
- Store AssemblyAI and Gemini API keys encrypted with an Android Keystore AES-GCM key.

## Current limitations
- Audio extraction currently supports AAC audio tracks only.
- Transcription and recap generation require the user's own AssemblyAI and Gemini API keys, network access, and available provider quota.
- Transcription is based on the audio track; this stage does not yet perform visual scene understanding or automatic scene selection.
- Burmese text-to-speech, subtitle timing/editing, timeline assembly, and final MP4 rendering are not implemented yet.
- Generated transcripts and recaps are stored locally with project history.

## Build
GitHub Actions builds the debug APK using Java 17 and Gradle 8.11.1.


### Audio conversion
- Uses AndroidX Media3 Transformer to remove the video track and export audio as AAC in an M4A container.
- Media3 decodes supported input audio formats and encodes AAC; actual input support depends on the Android device's available decoders and the input container.
- This does not guarantee support for every codec or damaged/unsupported media file.


### Burmese voice and subtitles
- Uses the Android device's installed Text-to-Speech engine with the Myanmar (Burmese) locale to synthesize a WAV narration file.
- Creates an SRT subtitle file from the recap script. Subtitle timing is estimated from text length, not aligned to spoken-word timestamps.
- Burmese voice generation requires a compatible Burmese TTS voice installed on the device. This is not the Nara ONNX offline voice model yet.
- Generated WAV and SRT files are stored in the app's private exports directory. They are not yet muxed into the final MP4.
