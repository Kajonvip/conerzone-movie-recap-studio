package com.kajon.conerzone

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object AiServices {
    fun transcribe(audioFile: File, apiKey: String, onProgress: (String) -> Unit): String {
        require(audioFile.exists() && audioFile.length() > 0) { "Audio ဖိုင်ကို ရှာမတွေ့ပါ။" }
        onProgress("AssemblyAI သို့ Audio Upload လုပ်နေသည်...")
        val upload = URL("https://api.assemblyai.com/v2/upload").openConnection() as HttpURLConnection
        upload.requestMethod = "POST"
        upload.connectTimeout = 30_000
        upload.readTimeout = 120_000
        upload.doOutput = true
        upload.setFixedLengthStreamingMode(audioFile.length())
        upload.setRequestProperty("authorization", apiKey)
        upload.setRequestProperty("content-type", "application/octet-stream")
        try {
            audioFile.inputStream().use { input ->
                upload.outputStream.use { output -> input.copyTo(output, 64 * 1024) }
            }
            val uploaded = JSONObject(readResponse(upload))
            val audioUrl = uploaded.optString("upload_url")
            check(audioUrl.isNotBlank()) { "AssemblyAI Upload URL မရရှိပါ။" }

            onProgress("အသံကို စာသားပြောင်းရန် စတင်နေသည်...")
            val requestBody = JSONObject().put("audio_url", audioUrl).put("language_detection", true)
            val create = request("https://api.assemblyai.com/v2/transcript", apiKey, "POST", requestBody.toString())
            val transcriptId = JSONObject(create).optString("id")
            check(transcriptId.isNotBlank()) { "Transcription ID မရရှိပါ။" }

            repeat(360) { attempt ->
                Thread.sleep(5_000)
                onProgress("Speech-to-text လုပ်ဆောင်နေသည်... ${attempt + 1}/360")
                val response = request("https://api.assemblyai.com/v2/transcript/$transcriptId", apiKey, "GET")
                val result = JSONObject(response)
                when (result.optString("status")) {
                    "completed" -> {
                        val text = result.optString("text")
                        check(text.isNotBlank()) { "အသံထဲမှ စာသားမရရှိပါ။" }
                        return text
                    }
                    "error" -> error("AssemblyAI: " + result.optString("error", "Transcription မအောင်မြင်ပါ။"))
                }
            }
            error("Transcription အချိန်ကြာလွန်းနေပါတယ်။ နောက်မှ ပြန်စမ်းပါ။")
        } finally {
            upload.disconnect()
        }
    }

    fun generateMyanmarRecap(
        transcript: String,
        apiKey: String,
        onProgress: (String) -> Unit = {}
    ): String {
        require(transcript.isNotBlank()) { "Transcript မရှိသေးပါ။" }
        val chunks = splitTranscript(transcript, 10_000)
        val summaries = ArrayList<String>(chunks.size)
        chunks.forEachIndexed { index, chunk ->
            onProgress("Gemini က ဇာတ်လမ်းအပိုင်း ${index + 1}/${chunks.size} ကို အကျဉ်းချုပ်နေသည်...")
            val prompt = """
                You are preparing chronological notes for a Burmese movie recap.
                Summarize ONLY the events in this transcript segment in natural Burmese.
                Keep character names, important actions, causes and consequences.
                Do not invent events or conclusions. Do not add an introduction or ending.
                Preserve the order of events. This is segment ${index + 1} of ${chunks.size}.

                TRANSCRIPT SEGMENT:
                $chunk
            """.trimIndent()
            summaries += generateGeminiText(prompt, apiKey, 2500)
        }
        onProgress("ဇာတ်လမ်းအပိုင်းများကို ပေါင်းစပ်ပြီး မြန်မာ Recap ရေးသားနေသည်...")
        val combinedNotes = summaries.mapIndexed { index, summary ->
            "ဇာတ်လမ်းအပိုင်း ${index + 1}:\n$summary"
        }.joinToString("\n\n")
        val finalPrompt = """
            You are a professional movie recap scriptwriter for a Burmese-speaking audience.
            Turn the following chronological story notes into one complete, engaging Burmese voice-over script.
            Requirements:
            - Preserve the original event order and continuity between segments.
            - Use fluent, natural spoken Burmese suitable for narration.
            - Explain motivations only when supported by the notes.
            - Do not invent scenes, names, facts, or an ending.
            - Remove repeated information caused by segment summaries.
            - Use short paragraphs and smooth transitions.
            - Start with an engaging hook and finish only with the ending supported by the notes.
            - Output only the Burmese recap script, without analysis or markdown headings.

            CHRONOLOGICAL STORY NOTES:
            $combinedNotes
        """.trimIndent()
        return generateGeminiText(finalPrompt, apiKey, 8192)
    }

    fun reviewRecapOriginality(script: String, apiKey: String, onProgress: (String) -> Unit = {}): String {
        require(script.isNotBlank()) { "Recap Script မရှိသေးပါ။" }
        onProgress("Gemini က Recap ရဲ့ originality နဲ့ editorial quality ကို စစ်ဆေးနေသည်...")
        val prompt = """
            You are an editorial reviewer for a movie-recap creator. Review the supplied Burmese voice-over script for originality and responsible, transformative commentary.
            This is NOT a legal copyright determination and you cannot inspect the source movie or verify ownership.
            Do not give advice about evading copyright filters, Content ID, platform detection, or disguising copied material.
            Evaluate only what is visible in the script:
            1. Does it add original explanation, context, critique, interpretation, or meaningful commentary beyond merely retelling events?
            2. Does it appear to rely heavily on dialogue-like quotations or scene-by-scene substitution? Flag passages only when the text itself supports that concern.
            3. Does it contain unsupported claims, invented details, or repetitive filler?
            4. Give 3-5 concrete edits that would make the narration more independently authored and valuable to viewers.
            Be cautious: do not claim that a script is copyright-safe or infringement-free. Distinguish observations from uncertainty.
            Respond in clear Burmese with these headings: "အနှစ်ချုပ်", "သတိပြုရန်", "ပြင်ဆင်ရန် အကြံပြုချက်များ", "အရေးကြီးသော ကန့်သတ်ချက်".
            Keep the review concise and actionable.

            RECAP SCRIPT:
            $script
        """.trimIndent()
        return generateGeminiText(prompt, apiKey, 2500)
    }

    private fun splitTranscript(text: String, maxChars: Int): List<String> {
        val result = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = (start + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val newline = text.lastIndexOf('\n', end)
                val sentence = text.lastIndexOfAny(charArrayOf('။', '.', '!', '?'), end)
                val boundary = maxOf(newline, sentence)
                if (boundary > start + maxChars / 2) end = boundary + 1
                else {
                    val space = text.lastIndexOf(' ', end)
                    if (space > start + maxChars / 2) end = space
                }
            }
            result += text.substring(start, end).trim()
            start = end
            while (start < text.length && text[start].isWhitespace()) start++
        }
        return result.filter { it.isNotBlank() }
    }

    private fun generateGeminiText(prompt: String, apiKey: String, maxOutputTokens: Int): String {
        val body = JSONObject()
            .put("contents", org.json.JSONArray().put(JSONObject().put("parts",
                org.json.JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("temperature", 0.55).put("maxOutputTokens", maxOutputTokens))
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
        val response = request(endpoint, apiKey, "POST", body.toString(), "x-goog-api-key")
        val candidates = JSONObject(response).optJSONArray("candidates")
            ?: error("Gemini မှ စာသားမရရှိပါ။")
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: error("Gemini Response ပုံစံ မမှန်ပါ။")
        val output = buildString {
            for (i in 0 until parts.length()) append(parts.optJSONObject(i)?.optString("text").orEmpty())
        }.trim()
        check(output.isNotBlank()) { "Gemini က စာသားမပြန်ပေးပါ။" }
        return output
    }

    private fun request(
        url: String,
        apiKey: String?,
        method: String,
        body: String? = null,
        apiKeyHeader: String = "authorization"
    ): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 30_000
        connection.readTimeout = 120_000
        connection.setRequestProperty("content-type", "application/json")
        if (apiKey != null) connection.setRequestProperty(apiKeyHeader, apiKey)
        if (body != null) {
            connection.doOutput = true
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body) }
        }
        return try { readResponse(connection) } finally { connection.disconnect() }
    }

    private fun readResponse(connection: HttpURLConnection): String {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val detail = try { JSONObject(response).optString("error").ifBlank { response } } catch (_: Exception) { response }
            error("API Error ($code): " + detail.take(500))
        }
        return response
    }
}
