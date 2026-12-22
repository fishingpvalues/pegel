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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.R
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
    onSelfCalibrate: () -> Unit = {},
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        CalibrationContent(state, onCalibrate, onCancel, onTarget, onNudge, onResetCalibration, onSelfCalibrate)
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
    onSelfCalibrate: () -> Unit = {},
) {
    val s = state.settings
    val win = state.window
    val busy = win == WindowPurpose.Calibrate || win is WindowPurpose.SelfCalibrate
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.calibration_title), style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.calibration_target),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(onClick = { onTarget(s.targetDb - 0.5) }, enabled = !busy) {
                Icon(
                    Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.calibration_lower),
                )
            }
            Text(
                "${dbText(s.targetDb)} dB",
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            )
            FilledTonalIconButton(onClick = { onTarget(s.targetDb + 0.5) }, enabled = !busy) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.calibration_raise),
                )
            }
        }
        if (busy) {
            Text(
                stringResource(
                    if (win is WindowPurpose.SelfCalibrate) win.step.textRes else R.string.calibration_measuring_tone,
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            LinearWavyProgressIndicator(
                progress = { state.windowProgress },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.match_cancel))
            }
        }

        Text(stringResource(R.string.calibration_tone_heading), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.calibration_steps),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (!busy) {
            Button(
                onClick = onCalibrate,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibrate"),
            ) { Text(stringResource(R.string.calibration_measure, s.captureSeconds)) }
        }

        if (state.canSelfCalibrate) {
            Text(stringResource(R.string.calibration_self_heading), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.calibration_self_steps), style = MaterialTheme.typography.bodyLarge)
            if (!busy) {
                OutlinedButton(
                    onClick = onSelfCalibrate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("self-calibrate"),
                ) { Text(stringResource(R.string.calibration_self_button)) }
            }
            Text(
                stringResource(R.string.calibration_self_speaker_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            stringResource(R.string.calibration_current_offset, dbText(state.offsetDb)) +
                when {
                    s.isCalibrated -> ""
                    state.mic?.factoryOffsetDb != null -> " " + stringResource(R.string.calibration_factory_suffix)
                    else -> " " + stringResource(R.string.calibration_nominal_suffix, dbText(NOMINAL_OFFSET_DB))
                },
            style = MaterialTheme.typography.titleMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.calibration_fine_tune),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(onClick = { onNudge(-0.1) }) {
                Icon(
                    Icons.Rounded.Remove,
                    stringResource(R.string.calibration_offset_minus),
                )
            }
            FilledTonalIconButton(onClick = { onNudge(0.1) }) {
                Icon(
                    Icons.Rounded.Add,
                    stringResource(R.string.calibration_offset_plus),
                )
            }
            TextButton(onClick = onResetCalibration, enabled = s.isCalibrated) {
                Text(stringResource(R.string.action_reset))
            }
        }
        Text(
            stringResource(R.string.calibration_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
