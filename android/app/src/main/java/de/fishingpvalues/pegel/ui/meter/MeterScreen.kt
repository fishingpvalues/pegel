package de.fishingpvalues.pegel.ui.meter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.audio.EngineStatus
import de.fishingpvalues.pegel.audio.MicPath
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.TimeWeighting
import de.fishingpvalues.pegel.ui.UiState
import de.fishingpvalues.pegel.ui.common.TimeChoice
import de.fishingpvalues.pegel.ui.common.WeightingChoice
import de.fishingpvalues.pegel.ui.common.dbText
import de.fishingpvalues.pegel.ui.common.timeName
import de.fishingpvalues.pegel.ui.common.weightingName
import java.text.DateFormat
import java.util.Date

@Composable
fun MeterScreen(
    state: UiState,
    onWeighting: (FrequencyWeighting) -> Unit,
    onTime: (TimeWeighting) -> Unit,
    onReset: () -> Unit,
    onOpenCalibration: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp && maxWidth > maxHeight
        val gauge: @Composable (Modifier) -> Unit = { m ->
            LevelGauge(
                level = state.level,
                caption = "${weightingName(state.settings.weighting)}, ${timeName(state.settings.timeWeighting)}",
                targetDb = state.settings.targetDb,
                modifier = m.testTag("gauge"),
            )
        }
        val controls: @Composable () -> Unit = {
            Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WeightingChoice(state.settings.weighting, onWeighting)
                TimeChoice(state.settings.timeWeighting, onTime)
            }
            StatsRow(state, onReset, Modifier.widthIn(max = 420.dp))
            MicLine(state)
        }
        if (wide) {
            // expanded landscape: gauge left, everything you touch on the right
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = 32.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(48.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                gauge(Modifier.weight(1f, fill = false).widthIn(max = 420.dp).fillMaxHeight())
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CalibrationChip(state, onOpenCalibration)
                    (state.status as? EngineStatus.Failed)?.let { FailureCard(it.message, onRetry) }
                    controls()
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CalibrationChip(state, onOpenCalibration)
                (state.status as? EngineStatus.Failed)?.let { FailureCard(it.message, onRetry) }
                gauge(
                    Modifier
                        .widthIn(max = 340.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                )
                controls()
            }
        }
        ExtendedFloatingActionButton(
            onClick = onOpenCalibration,
            icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
            text = { Text("Calibrate") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(contentPadding)
                .padding(16.dp)
                .testTag("open-calibration"),
        )
    }
}

@Composable
private fun FailureCard(message: String, onRetry: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$message. Another app may be using the microphone.",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text("Try again") }
        }
    }
}

@Composable
private fun CalibrationChip(state: UiState, onClick: () -> Unit) {
    val s = state.settings
    if (s.isCalibrated) {
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.calibratedAt))
        AssistChip(
            onClick = onClick,
            label = { Text("Calibrated $date, offset ${dbText(s.offsetDb)} dB") },
            leadingIcon = { Icon(Icons.Rounded.Tune, null, Modifier.padding(0.dp)) },
        )
    } else {
        AssistChip(
            onClick = onClick,
            label = { Text("Not calibrated: readings are relative") },
            leadingIcon = { Icon(Icons.Rounded.Warning, null) },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                labelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                leadingIconContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
            border = null,
        )
    }
}

@Composable
private fun StatsRow(state: UiState, onReset: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Stat("Leq", state.leq, Modifier.weight(1f))
            Stat("Min", state.min, Modifier.weight(1f))
            Stat("Max", state.max, Modifier.weight(1f))
            IconButton(onClick = onReset) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset Leq, min and max")
            }
        }
    }
}

@Composable
private fun Stat(name: String, value: Double, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            dbText(value),
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun MicLine(state: UiState) {
    val mic = state.mic ?: return
    val text = when (mic.path) {
        MicPath.RAW -> "Raw microphone, ${mic.sampleRate / 1000} kHz, no processing"
        MicPath.VOICE_RECOGNITION ->
            "Voice-recognition microphone, ${mic.sampleRate / 1000} kHz: this phone has no raw input"
        MicPath.DEFAULT -> "Standard microphone: the phone may adjust its gain, keep readings relative"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Mic, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(4.dp))
}
