package com.kajon.conerzone

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object VoiceSubtitleService {
    suspend fun createMyanmarVoice(context: Context, text: String, output: File): String {
        require(text.isNotBlank()) { "Recap စာသားမရှိပါ။" }
        output.parentFile?.mkdirs()
        if (output.exists()) output.delete()

        val workDir = File(output.parentFile, output.nameWithoutExtension + "_chunks").apply {
            deleteRecursively()
            mkdirs()
        }
        val chunks = splitForTts(text, TextToSpeech.getMaxSpeechInputLength() - 100)
        require(chunks.isNotEmpty()) { "Recap စာသားမရှိပါ။" }

        val chunkFiles = mutableListOf<File>()
        try {
            chunks.forEachIndexed { index, chunk ->
                val chunkFile = File(workDir, "part_${index.toString().padStart(3, '0')}.wav")
                synthesizeChunk(context, chunk, chunkFile)
                chunkFiles += chunkFile
            }
            combineWavFiles(chunkFiles, output)
            check(output.exists() && output.length() > 44L) { "TTS အသံဖိုင် မထုတ်နိုင်ပါ။" }
            return output.absolutePath
        } catch (error: Exception) {
            output.delete()
            throw error
        } finally {
            workDir.deleteRecursively()
        }
    }

    private suspend fun synthesizeChunk(context: Context, text: String, output: File) =
        suspendCancellableCoroutine<Unit> { continuation ->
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
                                continuation.resume(Unit)
                            } else {
                                continuation.resumeWithException(
                                    IllegalStateException("TTS အသံအပိုင်း မထုတ်နိုင်ပါ။")
                                )
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) {
                            fail(IllegalStateException("မြန်မာ TTS အသံထုတ်မှု မအောင်မြင်ပါ။"))
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) {
                            fail(IllegalStateException("TTS Error: $errorCode"))
                        }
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

    private fun splitForTts(text: String, limit: Int): List<String> {
        val safeLimit = limit.coerceAtLeast(500)
        val sentences = text.replace("\r", "")
            .split(Regex("(?<=[။.!?])\\s*"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        var current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                result += current.toString().trim()
                current = StringBuilder()
            }
        }

        sentences.forEach { sentence ->
            if (sentence.length <= safeLimit) {
                if (current.isNotEmpty() && current.length + sentence.length + 1 > safeLimit) flush()
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            } else {
                flush()
                var start = 0
                while (start < sentence.length) {
                    var end = (start + safeLimit).coerceAtMost(sentence.length)
                    if (end < sentence.length) {
                        val boundary = sentence.lastIndexOf(' ', end)
                        if (boundary > start + safeLimit / 2) end = boundary
                    }
                    result += sentence.substring(start, end).trim()
                    start = end
                    while (start < sentence.length && sentence[start].isWhitespace()) start++
                }
            }
        }
        flush()
        return result.filter { it.isNotBlank() }
    }

    private fun combineWavFiles(parts: List<File>, output: File) {
        require(parts.isNotEmpty()) { "TTS အသံအပိုင်း မရှိပါ။" }
        val firstHeader = ByteArray(44)
        FileInputStream(parts.first()).use { input ->
            require(input.read(firstHeader) == firstHeader.size) { "WAV Header မမှန်ပါ။" }
        }
        require(String(firstHeader, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(firstHeader, 8, 4, Charsets.US_ASCII) == "WAVE" &&
            String(firstHeader, 36, 4, Charsets.US_ASCII) == "data") {
            "ဖုန်း TTS က ပံ့ပိုးမထားသော WAV ပုံစံကို ထုတ်ပေးထားသည်။"
        }

        var totalDataBytes = 0L
        parts.forEach { part ->
            require(part.exists() && part.length() > 44L) { "TTS အသံအပိုင်း ပျက်နေပါသည်။" }
            val header = ByteArray(44)
            FileInputStream(part).use { input ->
                require(input.read(header) == header.size) { "WAV Header ဖတ်မရပါ။" }
            }
            require(header.copyOfRange(8, 40).contentEquals(firstHeader.copyOfRange(8, 40))) {
                "TTS အသံအပိုင်းများ၏ Audio Format မတူညီပါ။"
            }
            totalDataBytes += part.length() - 44L
        }
        require(totalDataBytes <= Int.MAX_VALUE - 36L) { "TTS အသံဖိုင် အရွယ်အစား အလွန်ကြီးနေပါသည်။" }

        FileOutputStream(output).use { stream ->
            stream.write(firstHeader)
            parts.forEach { part ->
                FileInputStream(part).use { input ->
                    input.skip(44L)
                    input.copyTo(stream, 64 * 1024)
                }
            }
        }
        RandomAccessFile(output, "rw").use { file ->
            file.seek(4L)
            writeLittleEndianInt(file, (totalDataBytes + 36L).toInt())
            file.seek(40L)
            writeLittleEndianInt(file, totalDataBytes.toInt())
        }
    }

    private fun writeLittleEndianInt(file: RandomAccessFile, value: Int) {
        file.write(value and 0xff)
        file.write((value ushr 8) and 0xff)
        file.write((value ushr 16) and 0xff)
        file.write((value ushr 24) and 0xff)
    }

    fun createEstimatedSrt(text: String, output: File): String {
        require(text.isNotBlank()) { "Recap စာသားမရှိပါ။" }
        val sentences = text.replace("\r", "")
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

    fun createTimedSrt(text: String, narration: File, output: File): String {
        require(text.isNotBlank()) { "Recap စာသားမရှိပါ။" }
        require(narration.exists() && narration.length() > 44L) { "မြန်မာ Voice WAV ဖိုင် မရှိပါ။" }
        val header = ByteArray(44)
        FileInputStream(narration).use { input ->
            require(input.read(header) == header.size) { "Voice WAV Header ဖတ်မရပါ။" }
        }
        require(String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(header, 8, 4, Charsets.US_ASCII) == "WAVE") { "Voice WAV ပုံစံ မမှန်ပါ။" }
        fun littleEndianInt(offset: Int): Long =
            (header[offset].toLong() and 0xffL) or
                ((header[offset + 1].toLong() and 0xffL) shl 8) or
                ((header[offset + 2].toLong() and 0xffL) shl 16) or
                ((header[offset + 3].toLong() and 0xffL) shl 24)
        val byteRate = littleEndianInt(28)
        val dataBytes = littleEndianInt(40)
        require(byteRate > 0L && dataBytes > 0L) { "Voice WAV ရဲ့ ကြာချိန်ကို မတွက်ချက်နိုင်ပါ။" }
        val totalMs = (dataBytes * 1000L / byteRate).coerceAtLeast(1L)
        val sentences = text.replace("\\r", "")
            .split(Regex("(?<=[။.!?])\\\\s*"))
            .flatMap { sentence ->
                val clean = sentence.trim()
                if (clean.length <= 90) listOf(clean)
                else clean.chunked(75).map { it.trim() }
            }.filter { it.isNotBlank() }
        require(sentences.isNotEmpty()) { "Subtitle စာသား မရှိပါ။" }
        val gapMs = if (sentences.size > 1) 80L else 0L
        val availableMs = (totalMs - gapMs * (sentences.size - 1)).coerceAtLeast(sentences.size.toLong())
        val totalWeight = sentences.sumOf { it.length.coerceAtLeast(1) }.toLong()
        var cursorMs = 0L
        val entries = sentences.mapIndexed { index, sentence ->
            val start = cursorMs
            val duration = if (index == sentences.lastIndex) {
                (totalMs - start).coerceAtLeast(1L)
            } else {
                (availableMs * sentence.length.coerceAtLeast(1) / totalWeight).coerceAtLeast(1L)
            }
            val end = (start + duration).coerceAtMost(totalMs)
            cursorMs = (end + gapMs).coerceAtMost(totalMs)
            "${index + 1}\\n${timestamp(start)} --> ${timestamp(end)}\\n$sentence"
        }
        output.parentFile?.mkdirs()
        output.writeText(entries.joinToString("\\n\\n") + "\\n", Charsets.UTF_8)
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
