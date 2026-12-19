package com.kajon.conerzone

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import java.io.File

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@UnstableApi
class SrtSubtitleOverlay(
    private val cues: List<SubtitleCue>
) : CanvasOverlay(true) {
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(205, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 42f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        isSubpixelText = true
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val timeMs = presentationTimeUs / 1_000L
        val cue = cues.firstOrNull { timeMs >= it.startMs && timeMs < it.endMs } ?: return
        val frameWidth = canvas.width.toFloat()
        val frameHeight = canvas.height.toFloat()
        if (frameWidth <= 0f || frameHeight <= 0f) return

        val horizontalMargin = frameWidth * 0.07f
        val horizontalPadding = frameWidth * 0.025f
        val verticalPadding = frameHeight * 0.012f
        val boxWidth = frameWidth - horizontalMargin * 2f
        textPaint.textSize = (frameWidth * 0.041f).coerceIn(24f, 54f)

        val layout = StaticLayout.Builder.obtain(
            cue.text,
            0,
            cue.text.length,
            textPaint,
            (boxWidth - horizontalPadding * 2f).toInt().coerceAtLeast(1)
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setLineSpacing(0f, 1.12f)
            .build()

        val boxHeight = layout.height + verticalPadding * 2f
        val left = horizontalMargin
        val top = frameHeight - frameHeight * 0.075f - boxHeight
        val right = frameWidth - horizontalMargin
        val bottom = top + boxHeight
        canvas.drawRoundRect(
            RectF(left, top, right, bottom),
            frameWidth * 0.018f,
            frameWidth * 0.018f,
            backgroundPaint
        )
        canvas.save()
        canvas.translate(left + horizontalPadding, top + verticalPadding)
        layout.draw(canvas)
        canvas.restore()
    }

    companion object {
        private val TIMING = Regex(
            """(\\d{2}):(\\d{2}):(\\d{2}),(\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2}),(\\d{3})"""
        )

        fun readSrt(file: File): List<SubtitleCue> {
            if (!file.exists() || file.length() == 0L) return emptyList()
            val content = file.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            return content.split(Regex("""\\r?\\n\\s*\\r?\\n"""))
                .mapNotNull { block ->
                    val lines = block.lines()
                    val timingIndex = lines.indexOfFirst { TIMING.containsMatchIn(it) }
                    if (timingIndex < 0) return@mapNotNull null
                    val match = TIMING.find(lines[timingIndex]) ?: return@mapNotNull null
                    val values = (1..8).map { match.groupValues[it].toLongOrNull() ?: 0L }
                    fun toMs(offset: Int): Long =
                        values[offset] * 3_600_000L +
                            values[offset + 1] * 60_000L +
                            values[offset + 2] * 1_000L +
                            values[offset + 3]
                    val start = toMs(0)
                    val end = toMs(4)
                    val text = lines.drop(timingIndex + 1).joinToString("\n").trim()
                    if (end <= start || text.isBlank()) null
                    else SubtitleCue(start, end, text)
                }
                .sortedBy { it.startMs }
        }
    }
}
