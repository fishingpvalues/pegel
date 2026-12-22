package de.fishingpvalues.pegel.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.data.Capture
import de.fishingpvalues.pegel.ui.match.MatchScreen
import de.fishingpvalues.pegel.ui.meter.CalibrationSheet
import de.fishingpvalues.pegel.ui.meter.MeterScreen
import de.fishingpvalues.pegel.ui.settings.SettingsScreen
import de.fishingpvalues.pegel.ui.spectrum.SpectrumScreen
import kotlinx.coroutines.launch

enum class Destination(@StringRes val titleRes: Int, val icon: ImageVector) {
    METER(R.string.nav_meter, Icons.Rounded.GraphicEq),
    MATCH(R.string.nav_match, Icons.Rounded.SpeakerGroup),
    SPECTRUM(R.string.nav_spectrum, Icons.Rounded.BarChart),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings),
}

/** Everything the screens can ask the ViewModel to do; kept apart so previews and tests pass lambdas. */
data class PegelActions(
    val onWeighting: (de.fishingpvalues.pegel.dsp.FrequencyWeighting) -> Unit = {},
    val onTime: (de.fishingpvalues.pegel.dsp.TimeWeighting) -> Unit = {},
    val onReset: () -> Unit = {},
    val onCalibrate: () -> Unit = {},
    val onSelfCalibrate: () -> Unit = {},
    val onCancelWindow: () -> Unit = {},
    val onTarget: (Double) -> Unit = {},
    val onNudge: (Double) -> Unit = {},
    val onResetCalibration: () -> Unit = {},
    val onCapture: (String, String?) -> Unit = { _, _ -> },
    val onDelete: (Capture) -> Unit = {},
    val onRestore: (Capture) -> Unit = {},
    val onReference: (Long) -> Unit = {},
    val onClear: () -> Unit = {},
    val onHold: (String) -> Unit = {},
    val onClearHold: () -> Unit = {},
    val onKeepScreenOn: (Boolean) -> Unit = {},
    val onCaptureSeconds: (Int) -> Unit = {},
    val onMessageShown: (Long) -> Unit = {},
    val onRetry: () -> Unit = {},
)

fun PegelViewModel.actions() = PegelActions(
    onWeighting = ::setWeighting,
    onTime = ::setTimeWeighting,
    onReset = ::resetStatistics,
    onCalibrate = ::calibrate,
    onSelfCalibrate = ::selfCalibrate,
    onCancelWindow = ::cancelWindow,
    onTarget = ::setTarget,
    onNudge = ::nudgeOffset,
    onResetCalibration = ::resetCalibration,
    onCapture = { label, presetKey -> capture(label, presetKey) },
    onDelete = { deleteCapture(it.id) },
    onRestore = ::restoreCapture,
    onReference = ::setReference,
    onClear = ::clearCaptures,
    onHold = ::holdSpectrum,
    onClearHold = ::clearSpectrumReference,
    onKeepScreenOn = ::setKeepScreenOn,
    onCaptureSeconds = ::setCaptureSeconds,
    onMessageShown = ::consumeMessage,
    onRetry = ::restart,
)

@Composable
fun PegelApp(
    state: UiState,
    actions: PegelActions,
    modifier: Modifier = Modifier,
    initial: Destination = Destination.METER,
) {
    var current by rememberSaveable { mutableStateOf(initial) }
    var showCalibration by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(resources.getString(it.textRes, *it.args.toTypedArray()))
            actions.onMessageShown(it.id)
        }
    }

    NavigationSuiteScaffold(
        modifier = modifier.fillMaxSize(),
        navigationItems = {
            Destination.entries.forEach { d ->
                NavigationSuiteItem(
                    selected = current == d,
                    onClick = { current = d },
                    icon = { Icon(d.icon, contentDescription = null) },
                    label = { Text(stringResource(d.titleRes)) },
                    modifier = Modifier.testTag("nav-${d.name.lowercase()}"),
                )
            }
        },
    ) {
        val scroll = TopAppBarDefaults.pinnedScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (current == Destination.METER) {
                                stringResource(R.string.app_name)
                            } else {
                                stringResource(current.titleRes)
                            },
                        )
                    },
                    scrollBehavior = scroll,
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            val pad = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
            when (current) {
                Destination.METER -> MeterScreen(
                    state = state,
                    onWeighting = actions.onWeighting,
                    onTime = actions.onTime,
                    onReset = actions.onReset,
                    onOpenCalibration = { showCalibration = true },
                    contentPadding = pad,
                    onRetry = actions.onRetry,
                )
                Destination.MATCH -> MatchScreen(
                    state = state,
                    onCapture = actions.onCapture,
                    onCancel = actions.onCancelWindow,
                    onDelete = { c ->
                        actions.onDelete(c)
                        scope.launch {
                            val r = snackbar.showSnackbar(
                                resources.getString(R.string.match_snack_deleted, c.label),
                                resources.getString(R.string.action_undo),
                                duration = SnackbarDuration.Short
                            )
                            if (r == SnackbarResult.ActionPerformed) actions.onRestore(c)
                        }
                    },
                    onReference = actions.onReference,
                    onClear = actions.onClear,
                    contentPadding = pad,
                )
                Destination.SPECTRUM -> SpectrumScreen(
                    state = state,
                    onWeighting = actions.onWeighting,
                    onHold = actions.onHold,
                    onClearHold = actions.onClearHold,
                    contentPadding = pad,
                )
                Destination.SETTINGS -> SettingsScreen(
                    state = state,
                    onKeepScreenOn = actions.onKeepScreenOn,
                    onCaptureSeconds = actions.onCaptureSeconds,
                    onOpenCalibration = { showCalibration = true },
                    contentPadding = pad,
                )
            }
        }
    }

    if (showCalibration) {
        CalibrationSheet(
            state = state,
            onDismiss = {
                showCalibration = false
                val w = state.window
                if (w == WindowPurpose.Calibrate || w is WindowPurpose.SelfCalibrate) actions.onCancelWindow()
            },
            onCalibrate = actions.onCalibrate,
            onSelfCalibrate = actions.onSelfCalibrate,
            onCancel = actions.onCancelWindow,
            onTarget = actions.onTarget,
            onNudge = actions.onNudge,
            onResetCalibration = actions.onResetCalibration,
        )
    }
}
