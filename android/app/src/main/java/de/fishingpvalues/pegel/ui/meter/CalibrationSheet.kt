package de.fishingpvalues.pegel.ui.meter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.data.NOMINAL_OFFSET_DB
import de.fishingpvalues.pegel.ui.UiState
import de.fishingpvalues.pegel.ui.WindowPurpose
import de.fishingpvalues.pegel.ui.common.dbText

@Composable
fun CalibrationSheet(
    state: UiState,
    onDismiss: () -> Unit,
    onCalibrate: () -> Unit,
    onCancel: () -> Unit,
    onTarget: (Double) -> Unit,
    onNudge: (Double) -> Unit,
    onResetCalibration: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        CalibrationContent(state, onCalibrate, onCancel, onTarget, onNudge, onResetCalibration)
    }
}

@Composable
fun CalibrationContent(
    state: UiState,
    onCalibrate: () -> Unit,
    onCancel: () -> Unit,
    onTarget: (Double) -> Unit,
    onNudge: (Double) -> Unit,
    onResetCalibration: () -> Unit,
) {
    val s = state.settings
    val busy = state.window == WindowPurpose.Calibrate
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Calibrate to a test tone", style = MaterialTheme.typography.headlineSmall)
        Text(
            "1. Run Audyssey, then set the receiver to master volume 0 dB.\n" +
                "2. Start its test tone on Front L (Setup, Speakers, Manual Setup, Levels).\n" +
                "3. Hold the phone at your seat, at ear height, microphone end up.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("The tone should read", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            FilledTonalIconButton(onClick = { onTarget(s.targetDb - 0.5) }, enabled = !busy) {
                Icon(Icons.Rounded.Remove, contentDescription = "Lower target by 0.5 dB")
            }
            Text(
                "${dbText(s.targetDb)} dB",
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            )
            FilledTonalIconButton(onClick = { onTarget(s.targetDb + 0.5) }, enabled = !busy) {
                Icon(Icons.Rounded.Add, contentDescription = "Raise target by 0.5 dB")
            }
        }
        if (busy) {
            LinearWavyProgressIndicator(
                progress = { state.windowProgress },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
        } else {
            Button(
                onClick = onCalibrate,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibrate"),
            ) { Text("Measure ${s.captureSeconds} s and calibrate") }
        }
        Text(
            "Current offset ${dbText(s.offsetDb)} dB" +
                if (s.isCalibrated) "" else " (Android's nominal ${dbText(NOMINAL_OFFSET_DB)} dB)",
            style = MaterialTheme.typography.titleMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Fine-tune", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            FilledTonalIconButton(onClick = { onNudge(-0.1) }) { Icon(Icons.Rounded.Remove, "Offset minus 0.1 dB") }
            FilledTonalIconButton(onClick = { onNudge(0.1) }) { Icon(Icons.Rounded.Add, "Offset plus 0.1 dB") }
            TextButton(onClick = onResetCalibration, enabled = s.isCalibrated) { Text("Reset") }
        }
        Text(
            "Calibration shifts every reading by the same amount. Differences between readings, " +
                "which is what level matching uses, are right without it. A phone microphone is not " +
                "trustworthy below about 80 Hz.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
