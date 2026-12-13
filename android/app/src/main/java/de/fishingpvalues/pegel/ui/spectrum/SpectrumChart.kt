package de.fishingpvalues.pegel.ui.spectrum

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.dsp.FLOOR_DB
import de.fishingpvalues.pegel.dsp.ThirdOctaveBands
import kotlin.math.ceil
import kotlin.math.floor

/** Bands below this are drawn faded: phone microphones roll off there. */
const val UNRELIABLE_BELOW_HZ = 80.0

/** Labels shown under the axis (octave centres). */
private val axisLabels = setOf("31.5", "63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

enum class SpectrumMode { LEVELS, DIFFERENCE }

/**
 * 1/3-octave bars. In [SpectrumMode.LEVELS] the held reference is a dashed step line; in
 * [SpectrumMode.DIFFERENCE] bars grow up or down from 0 dB (live minus reference).
 */
@Composable
fun SpectrumChart(
    bands: List<Double>,
    reference: List<Double>?,
    mode: SpectrumMode,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val text: TextMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = colors.onSurfaceVariant)
    val n = ThirdOctaveBands.bands.size
    val diff = mode == SpectrumMode.DIFFERENCE && reference != null && bands.isNotEmpty()
    val description = stringResource(R.string.spectrum_content_desc)

    // Axis range: levels span 60 dB below a rounded top; difference is +/-12 dB.
    val valid = (bands + (reference ?: emptyList())).filter { it > FLOOR_DB }
    val top = if (valid.isEmpty()) 90.0 else ceil((valid.max() + 3) / 10) * 10
    val bottom = if (diff) -12.0 else top - 60
    val topAxis = if (diff) 12.0 else top

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(280.dp)
            .semantics { contentDescription = description }
            .pointerInput(n) {
                detectTapGestures { p ->
                    val i = floor(p.x / (size.width / n.toFloat())).toInt().coerceIn(0, n - 1)
                    onSelect(i)
                }
            },
    ) {
        val labelH = 18.dp.toPx()
        val plotH = size.height - labelH
        val slot = size.width / n
        val gap = 2.dp.toPx()
        fun y(v: Double): Float = (plotH * (1 - ((v - bottom) / (topAxis - bottom)).coerceIn(0.0, 1.0))).toFloat()

        // grid every 10 dB (6 dB in difference mode)
        val step = if (diff) 6.0 else 10.0
        var g = bottom
        while (g <= topAxis + 0.01) {
            drawLine(colors.outlineVariant, Offset(0f, y(g)), Offset(size.width, y(g)), strokeWidth = 1f)
            g += step
        }
        if (diff) drawLine(colors.outline, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), strokeWidth = 2f)

        for (i in 0 until n) {
            val band = ThirdOctaveBands.bands[i]
            val faded = band.centre < UNRELIABLE_BELOW_HZ
            val x = i * slot + gap / 2
            val v = if (diff) {
                val a = bands[i]
                val b = reference!![i]
                if (a <= FLOOR_DB || b <= FLOOR_DB) null else a - b
            } else {
                bands.getOrNull(i)?.takeIf { it > FLOOR_DB }
            }
            if (v != null) {
                val base = if (diff) y(0.0) else plotH
                val yt = y(v)
                val color = when {
                    i == selected -> colors.tertiary
                    diff && kotlin.math.abs(v) > 1.0 -> colors.error
                    else -> colors.primary
                }.copy(alpha = if (faded) 0.35f else 1f)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, minOf(base, yt)),
                    size = Size(slot - gap, kotlin.math.abs(base - yt).coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(slot / 3, slot / 3),
                )
            }
            if (band.label in axisLabels) {
                val layout = text.measure(band.label, labelStyle)
                drawText(layout, topLeft = Offset(i * slot + slot / 2 - layout.size.width / 2, plotH + 2.dp.toPx()))
            }
        }

        if (!diff && reference != null) {
            val path = Path()
            var started = false
            for (i in 0 until n) {
                val v = reference.getOrNull(i)?.takeIf { it > FLOOR_DB } ?: continue
                val yy = y(v)
                if (!started) {
                    path.moveTo(i * slot, yy)
                    started = true
                } else {
                    path.lineTo(i * slot, yy)
                }
                path.lineTo((i + 1) * slot, yy)
            }
            drawPath(
                path,
                colors.tertiary,
                style = Stroke(width = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))),
            )
        }

        // scale labels at the left
        val first = text.measure("${topAxis.toInt()} dB", labelStyle)
        drawText(first, topLeft = Offset(4.dp.toPx(), y(topAxis) + 2.dp.toPx()))
        val last = text.measure("${bottom.toInt()}", labelStyle)
        drawText(last, topLeft = Offset(4.dp.toPx(), y(bottom) - last.size.height - 2.dp.toPx()))
    }
}
