package de.fishingpvalues.pegel.ui.meter

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.dsp.FLOOR_DB
import de.fishingpvalues.pegel.ui.common.dbText
import de.fishingpvalues.pegel.ui.theme.ReadingStyle
import kotlin.math.cos
import kotlin.math.sin

/** Range of the ring: 20 dB (quiet room) to 110 dB (film peaks at reference). */
private const val GAUGE_MIN = 20.0
private const val GAUGE_MAX = 110.0

/**
 * The live reading inside a Material 3 Expressive wavy ring. The ring fills with the level and
 * its wave grows near the target level, so "on target" is visible from across the room.
 */
@Composable
fun LevelGauge(level: Double, caption: String, targetDb: Double, modifier: Modifier = Modifier) {
    val hasLevel = level > FLOOR_DB
    val fraction = if (hasLevel) ((level - GAUGE_MIN) / (GAUGE_MAX - GAUGE_MIN)).toFloat().coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(fraction, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "level")
    val nearTarget = level > FLOOR_DB && kotlin.math.abs(level - targetDb) <= 1.0
    val strokePx = with(LocalDensity.current) { 10.dp.toPx() }
    val targetFraction = ((targetDb - GAUGE_MIN) / (GAUGE_MAX - GAUGE_MIN)).toFloat().coerceIn(0f, 1f)
    val tickColor = MaterialTheme.colorScheme.tertiary
    val text = dbText(level)
    val description = if (hasLevel) {
        stringResource(R.string.meter_gauge_desc, text, caption)
    } else {
        stringResource(R.string.meter_gauge_empty)
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .semantics {
                // no liveRegion: the value changes ten times a second and would flood TalkBack
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        // target tick just outside the ring (top = 20 dB, clockwise)
        Canvas(Modifier.fillMaxSize()) {
            val angle = Math.toRadians(-90.0 + 360.0 * targetFraction)
            val r = size.minDimension / 2
            val c = center
            val inner = r - 12.dp.toPx()
            drawLine(
                color = tickColor,
                start = Offset(c.x + (inner * cos(angle)).toFloat(), c.y + (inner * sin(angle)).toFloat()),
                end = Offset(c.x + (r * cos(angle)).toFloat(), c.y + (r * sin(angle)).toFloat()),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        CircularWavyProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            color = if (nearTarget) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
            trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
            // flat while measuring; the wave appears only when the level sits on the target
            amplitude = { if (nearTarget) 1f else 0f },
            wavelength = 40.dp,
            gapSize = WavyProgressIndicatorDefaults.CircularIndicatorTrackGapSize,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = text,
                style = ReadingStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
