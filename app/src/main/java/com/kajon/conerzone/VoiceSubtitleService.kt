package com.kajon.conerzone

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object VoiceSubtitleService {
    suspend fun createMyanmarVoice(context: Context, text: String, output: File): String =
        suspendCancellableCoroutine { continuation ->
            require(text.isNotBlank()) { "Recap စာသားမရှိပါ။" }
            require(text.length <= TextToSpeech.getMaxSpeechInputLength()) {
                "Recap စာသားရှည်လွန်းနေပါတယ်။ လက်ရှိ TTS Engine က တစ်ကြိမ်တည်း မဖတ်နိုင်ပါ။"
            }
            output.parentFile?.mkdirs()
            if (output.exists()) output.delete()
            var engine: TextToSpeech? = null
            var finished = false
            fun fail(error: Throwable) {
                if (!finished && continuation.isActive) {
                    finished = true
                    engine?.shutdown()
                    continuation.resumeWithException(error)
                }
            }
            engine = TextToSpeech(context.applicationContext) { status ->
                val tts = engine ?: return@TextToSpeech
                if (status != TextToSpeech.SUCCESS) {
                    fail(IllegalStateException("ဖုန်း TTS Engine စတင်မရပါ။"))
                    return@TextToSpeech
                }
                val languageStatus = tts.setLanguage(Locale("my", "MM"))
                if (languageStatus == TextToSpeech.LANG_MISSING_DATA ||
                    languageStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                    fail(IllegalStateException("ဖုန်းတွင် မြန်မာ (Burmese) TTS Voice မရှိပါ။"))
                    return@TextToSpeech
                }
                val utteranceId = UUID.randomUUID().toString()
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId && !finished && continuation.isActive) {
                            finished = true
                            tts.shutdown()
                            if (output.exists() && output.length() > 44L) {
                                continuation.resume(output.absolutePath)
                            } else {
                                continuation.resumeWithException(
                                    IllegalStateException("TTS အသံဖိုင် မထုတ်နိုင်ပါ။")
                                )
                            }
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) fail(IllegalStateException("မြန်မာ TTS အသံထုတ်မှု မအောင်မြင်ပါ။"))
                    }
                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) fail(IllegalStateException("TTS Error: $errorCode"))
                    }
                })
                val result = tts.synthesizeToFile(text, Bundle(), output, utteranceId)
                if (result == TextToSpeech.ERROR) {
                    fail(IllegalStateException("TTS Engine က စာသားကို အသံပြောင်းရန် ငြင်းပယ်ခဲ့သည်။"))
                }
            }
            continuation.invokeOnCancellation {
                engine?.stop()
                engine?.shutdown()
                output.delete()
            }
        }

    fun createEstimatedSrt(text: String, output: File): String {
        require(text.isNotBlank()) { "Recap စာသားမရှိပါ။" }
        val sentences = text.replace("\\r", "")
            .split(Regex("(?<=[။.!?])\\s*"))
            .flatMap { sentence ->
                if (sentence.length <= 90) listOf(sentence.trim())
                else sentence.chunked(75).map { it.trim() }
            }
            .filter { it.isNotBlank() }
        var cursorMs = 0L
        val entries = sentences.mapIndexed { index, sentence ->
            val duration = ((sentence.length / 8.0) * 1000).toLong().coerceIn(1800L, 8000L)
            val start = cursorMs
            val end = start + duration
            cursorMs = end + 120L
            "${index + 1}\n${timestamp(start)} --> ${timestamp(end)}\n$sentence"
        }
        output.parentFile?.mkdirs()
        output.writeText(entries.joinToString("\n\n") + "\n", Charsets.UTF_8)
        return output.absolutePath
    }

    private fun timestamp(milliseconds: Long): String {
        val hours = milliseconds / 3_600_000
        val minutes = (milliseconds % 3_600_000) / 60_000
        val seconds = (milliseconds % 60_000) / 1000
        val millis = milliseconds % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }
}
