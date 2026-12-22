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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.BuildConfig
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.audio.MicInfo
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
        item { Header(stringResource(R.string.settings_measuring)) }
        item {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_calibration)) },
                supportingContent = {
                    Text(
                        when {
                            s.isCalibrated -> stringResource(
                                R.string.settings_calibration_calibrated,
                                dbText(state.offsetDb),
                                dbText(s.targetDb),
                            )
                            state.mic?.factoryOffsetDb != null ->
                                stringResource(R.string.settings_calibration_factory, dbText(state.offsetDb))
                            else -> stringResource(R.string.settings_calibration_nominal)
                        },
                    )
                },
                trailingContent = {
                    TextButton(onClick = onOpenCalibration) {
                        Text(stringResource(R.string.action_open))
                    }
                },
            )
        }
        item {
            ListItem(
                headlineContent = {
                    Text(stringResource(R.string.settings_reading_length, s.captureSeconds))
                },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.settings_reading_length_body))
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
                headlineContent = { Text(stringResource(R.string.settings_keep_screen_on)) },
                supportingContent = { Text(stringResource(R.string.settings_keep_screen_on_body)) },
                trailingContent = { Switch(checked = s.keepScreenOn, onCheckedChange = onKeepScreenOn) },
            )
        }
        item { Header(stringResource(R.string.settings_microphone)) }
        item {
            val mic = state.mic
            ListItem(
                headlineContent = {
                    Text(
                        when (mic?.path) {
                            MicPath.RAW -> stringResource(R.string.settings_mic_raw)
                            MicPath.VOICE_RECOGNITION -> stringResource(R.string.settings_mic_voice)
                            MicPath.DEFAULT -> stringResource(R.string.settings_mic_default)
                            null -> stringResource(R.string.settings_mic_not_started)
                        },
                    )
                },
                supportingContent = {
                    Text(micDescription(mic))
                },
            )
        }
        item { Header(stringResource(R.string.settings_matching)) }
        item {
            Text(
                stringResource(R.string.settings_matching_steps),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item { Header(stringResource(R.string.settings_about)) }
        item {
            ListItem(
                headlineContent = {
                    Text(stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME))
                },
                supportingContent = {
                    Text(stringResource(R.string.settings_about_body))
                },
            )
        }
    }
}

@Composable
private fun micDescription(mic: MicInfo?): String {
    if (mic == null) return stringResource(R.string.settings_mic_not_started_body)
    val body = stringResource(
        when (mic.path) {
            MicPath.RAW -> R.string.settings_mic_raw_body
            MicPath.VOICE_RECOGNITION -> R.string.settings_mic_voice_body
            MicPath.DEFAULT -> R.string.settings_mic_default_body
        },
    )
    val agc = stringResource(R.string.mic_effect_agc)
    val noise = stringResource(R.string.mic_effect_ns)
    val echo = stringResource(R.string.mic_effect_aec)
    val effects = mic.effectsDisabled.joinToString(", ") {
        when (it) {
            "Automatic gain control" -> agc
            "Noise suppressor" -> noise
            "Echo canceller" -> echo
            else -> it
        }
    }
    val effectsText = if (effects.isNotEmpty()) stringResource(R.string.settings_mic_effects, effects) else ""
    val rateText = stringResource(R.string.settings_mic_sample_rate, mic.sampleRate)
    return listOf(body, effectsText, rateText).filter { it.isNotBlank() }.joinToString(" ")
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
