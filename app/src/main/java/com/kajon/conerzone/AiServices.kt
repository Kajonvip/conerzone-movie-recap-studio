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

    fun generateMyanmarRecap(transcript: String, apiKey: String): String {
        require(transcript.isNotBlank()) { "Transcript မရှိသေးပါ။" }
        val prompt = """
            You are a professional movie recap scriptwriter for a Burmese-speaking audience.
            Rewrite the following movie dialogue transcript as a clear, engaging, natural Burmese (Myanmar) movie recap narration.
            Requirements:
            - Use fluent spoken Burmese suitable for voice-over.
            - Follow the events in the transcript's order.
            - Explain character actions and motivations only when supported by the transcript.
            - Do not invent scenes, names, facts, or an ending that is not present.
            - Avoid translating every dialogue line literally; tell the story smoothly.
            - Use short paragraphs and natural transitions.
            - Start with an engaging hook, then narrate the story.
            - Output only the Burmese recap script, without analysis or markdown headings.

            TRANSCRIPT:
            $transcript
        """.trimIndent()
        val body = JSONObject()
            .put("contents", org.json.JSONArray().put(JSONObject().put("parts",
                org.json.JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("temperature", 0.65).put("maxOutputTokens", 8192))
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
        val response = request(endpoint, apiKey, "POST", body.toString(), "x-goog-api-key")
        val candidates = JSONObject(response).optJSONArray("candidates")
            ?: error("Gemini မှ Recap မရရှိပါ။")
        val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: error("Gemini Response ပုံစံ မမှန်ပါ။")
        val output = buildString {
            for (i in 0 until parts.length()) append(parts.optJSONObject(i)?.optString("text").orEmpty())
        }.trim()
        check(output.isNotBlank()) { "Gemini က Recap စာသားမပြန်ပေးပါ။" }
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
