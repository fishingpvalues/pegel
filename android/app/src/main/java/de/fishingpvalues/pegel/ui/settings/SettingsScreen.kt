package de.fishingpvalues.pegel.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.BuildConfig
import de.fishingpvalues.pegel.audio.MicPath
import de.fishingpvalues.pegel.ui.UiState
import de.fishingpvalues.pegel.ui.common.dbText

@Composable
fun SettingsScreen(
    state: UiState,
    onKeepScreenOn: (Boolean) -> Unit,
    onCaptureSeconds: (Int) -> Unit,
    onOpenCalibration: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val s = state.settings
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { Header("Measuring") }
        item {
            ListItem(
                headlineContent = { Text("Calibration") },
                supportingContent = {
                    Text(
                        if (s.isCalibrated) {
                            "Offset ${dbText(
                                s.offsetDb
                            )} dB, target ${dbText(s.targetDb)} dB"
                        } else {
                            "Not calibrated, nominal offset"
                        },
                    )
                },
                trailingContent = { TextButton(onClick = onOpenCalibration) { Text("Open") } },
            )
        }
        item {
            ListItem(
                headlineContent = { Text("Reading length: ${s.captureSeconds} s") },
                supportingContent = {
                    Column {
                        Text("How long a capture or a calibration averages. Longer is steadier with noise.")
                        Slider(
                            value = s.captureSeconds.toFloat(),
                            onValueChange = { onCaptureSeconds(it.toInt()) },
                            valueRange = 1f..10f,
                            steps = 8,
                        )
                    }
                },
            )
        }
        item {
            ListItem(
                headlineContent = { Text("Keep the screen on") },
                supportingContent = { Text("While Pegel is open") },
                trailingContent = { Switch(checked = s.keepScreenOn, onCheckedChange = onKeepScreenOn) },
            )
        }
        item { Header("Microphone") }
        item {
            val mic = state.mic
            ListItem(
                headlineContent = {
                    Text(
                        when (mic?.path) {
                            MicPath.RAW -> "Raw input (UNPROCESSED)"
                            MicPath.VOICE_RECOGNITION -> "Voice-recognition input"
                            MicPath.DEFAULT -> "Standard input"
                            null -> "Not started"
                        },
                    )
                },
                supportingContent = {
                    Text(
                        buildString {
                            append(
                                when (mic?.path) {
                                    MicPath.RAW -> "No gain control and no filtering: the best a phone offers."
                                    MicPath.VOICE_RECOGNITION ->
                                        "Android requires gain control and noise reduction off on this input."
                                    MicPath.DEFAULT ->
                                        "The phone may change the gain. Compare readings taken close together."
                                    null -> "Opens when the meter runs."
                                },
                            )
                            if (!mic?.effectsDisabled.isNullOrEmpty()) {
                                append(" Switched off: ${mic!!.effectsDisabled.joinToString(", ")}.")
                            }
                            mic?.let { append(" ${it.sampleRate} Hz.") }
                        },
                    )
                },
            )
        }
        item { Header("Level matching a hifi") }
        item {
            Text(
                "1. Run Audyssey (or your receiver's room correction) first.\n" +
                    "2. Calibrate Pegel to the receiver's test tone at master 0 dB: 75 dB.\n" +
                    "3. On Match, capture each channel's test tone from the main seat. Anything more than " +
                    "1 dB off: change that channel level by the shown amount and capture again.\n" +
                    "4. Before comparing listening modes, play the same pink noise in each and set the volume " +
                    "so they read the same; louder always sounds better.\n" +
                    "5. Subwoofers: compare levels only. Below about 80 Hz a phone is no measuring instrument.",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item { Header("About") }
        item {
            ListItem(
                headlineContent = { Text("Pegel ${BuildConfig.VERSION_NAME}") },
                supportingContent = {
                    Text(
                        "Free software (GPL-3.0). A, C and Z weighting per IEC 61672-1, Fast and Slow time " +
                            "weighting, 1/3-octave bands per IEC 61260-1. No network permission: nothing leaves " +
                            "this phone. Not a certified sound level meter.",
                    )
                },
            )
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}
