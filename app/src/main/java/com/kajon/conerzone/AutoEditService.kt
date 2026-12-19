package com.kajon.conerzone

import android.media.MediaMetadataRetriever
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.android.gms.tasks.Tasks
import java.io.File
import java.util.Locale

data class TrackingAnalysisResult(
    val report: String,
    val selectedPath: List<CameraTrackingPoint>
)

/** Samples ML Kit object tracks and returns a path for the export camera planner. */
object AutoEditService {
    fun analyzeCharacterTracking(
        videoPath: String,
        onProgress: (String) -> Unit
    ): TrackingAnalysisResult {
        val video = File(videoPath)
        require(video.exists()) { "Video ဖိုင်ကို ရှာမတွေ့ပါ။" }
        val retriever = MediaMetadataRetriever()
        val detector = ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build()
        )
        try {
            retriever.setDataSource(video.absolutePath)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            require(durationMs > 0L) { "Video ကြာချိန်ကို မဖတ်နိုင်ပါ။" }
            val tracks = linkedMapOf<Int, MutableList<Observation>>()
            // Sample the full movie, keeping at most 240 frames for bounded analysis cost.
            val intervalMs = maxOf(1_000L, (durationMs + 239L) / 240L)
            val sampleCount = ((durationMs + intervalMs - 1L) / intervalMs)
                .coerceAtMost(240L).toInt()
            for (index in 0 until sampleCount) {
                val timeMs = index * intervalMs
                onProgress("AI Character Tracking: ${index + 1}/$sampleCount frames")
                val bitmap = retriever.getFrameAtTime(
                    timeMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: continue
                try {
                    val detected = Tasks.await(detector.process(InputImage.fromBitmap(bitmap, 0)))
                    detected.forEach { item ->
                        val id = item.trackingId ?: return@forEach
                        val rect = item.boundingBox
                        val w = bitmap.width.coerceAtLeast(1)
                        val h = bitmap.height.coerceAtLeast(1)
                        val label = item.labels.maxByOrNull { it.confidence }?.text ?: "object"
                        tracks.getOrPut(id) { mutableListOf() }.add(
                            Observation(
                                timeMs,
                                (rect.centerX().toFloat() / w).coerceIn(0f, 1f),
                                (rect.centerY().toFloat() / h).coerceIn(0f, 1f),
                                rect.width().toFloat() * rect.height().toFloat() / (w.toFloat() * h),
                                label
                            )
                        )
                    }
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            val ranked = tracks.entries.filter { it.value.size >= 2 }
                .sortedByDescending { it.value.size }.take(5)
            if (ranked.isEmpty()) {
                return TrackingAnalysisResult(
                    "AI Tracking စစ်ဆေးပြီးပါပြီ။ ဆက်တိုက်တွေ့ရှိနိုင်တဲ့ object မတွေ့ပါ။\n" +
                        "မှတ်ချက် - ဒီအဆင့်က detection analysis သာဖြစ်ပြီး video framing မပြောင်းရသေးပါ။",
                    emptyList()
                )
            }
            val selected = ranked.first().value.sortedBy { it.timeMs }
            val report = buildString {
                appendLine("AI CHARACTER TRACKING REPORT")
                appendLine("စစ်ဆေးမှု: $sampleCount frames · 1 second interval")
                ranked.forEachIndexed { index, entry ->
                    val obs = entry.value
                    val averageArea = obs.map { it.area }.average()
                    val first = obs.first()
                    val last = obs.last()
                    val hint = when {
                        averageArea < 0.08 -> "အနည်းငယ် Zoom In စဉ်းစားရန်"
                        averageArea > 0.48 -> "Zoom Out / Wider framing စဉ်းစားရန်"
                        else -> "လက်ရှိ framing ကို ထိန်းရန်"
                    }
                    appendLine("${index + 1}. ${first.label} · Track #${entry.key} · ${obs.size} frames")
                    appendLine("   ${String.format(Locale.US, "%.1f", first.timeMs / 1000.0)}s–${String.format(Locale.US, "%.1f", last.timeMs / 1000.0)}s")
                    appendLine("   နောက်ဆုံးတည်နေရာ: X ${String.format(Locale.US, "%.2f", last.centerX)}, Y ${String.format(Locale.US, "%.2f", last.centerY)}")
                    appendLine("   Framing hint: $hint")
                }
                append("AI camera path: ${selected.size} tracking points · smoothed during MP4 export.")
                append("\nမှတ်ချက်: ML Kit object detection သည် ဇာတ်ကောင်ဟု အတည်မပြုနိုင်ပါ။")
            }
            return TrackingAnalysisResult(
                report,
                selected.map { CameraTrackingPoint(it.timeMs, it.centerX, it.centerY) }
            )
        } finally {
            detector.close()
            retriever.release()
        }
    }

    private data class Observation(
        val timeMs: Long, val centerX: Float, val centerY: Float,
        val area: Float, val label: String
    )
}
