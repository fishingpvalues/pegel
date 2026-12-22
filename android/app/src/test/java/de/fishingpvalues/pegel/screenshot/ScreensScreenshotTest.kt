package de.fishingpvalues.pegel.screenshot

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import de.fishingpvalues.pegel.audio.EngineStatus
import de.fishingpvalues.pegel.audio.MicFailure
import de.fishingpvalues.pegel.audio.MicInfo
import de.fishingpvalues.pegel.audio.MicPath
import de.fishingpvalues.pegel.data.Capture
import de.fishingpvalues.pegel.data.Labels
import de.fishingpvalues.pegel.data.MatchSession
import de.fishingpvalues.pegel.data.Settings
import de.fishingpvalues.pegel.data.SpectrumReference
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.ThirdOctaveBands
import de.fishingpvalues.pegel.ui.Destination
import de.fishingpvalues.pegel.ui.PegelActions
import de.fishingpvalues.pegel.ui.PegelApp
import de.fishingpvalues.pegel.ui.SelfCalStep
import de.fishingpvalues.pegel.ui.UiState
import de.fishingpvalues.pegel.ui.WindowPurpose
import de.fishingpvalues.pegel.ui.meter.CalibrationContent
import de.fishingpvalues.pegel.ui.theme.PegelTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import kotlin.math.log10

/**
 * Roborazzi screenshots of every destination on four device scenarios (JVM only).
 * Record: ./gradlew recordRoborazziDebug   Verify: ./gradlew verifyRoborazziDebug
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensScreenshotTest(private val scenario: Scenario) {
    data class Scenario(
        val name: String,
        val qualifiers: String,
        val dark: Boolean = false,
        val fontScale: Float = 1f
    ) {
        override fun toString() = name
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun scenarios() = listOf(
            Scenario("phone", "w411dp-h891dp-xxhdpi"),
            Scenario("phone_dark", "w411dp-h891dp-night-xxhdpi", dark = true),
            Scenario("phone_largefont", "w411dp-h891dp-xxhdpi", fontScale = 1.3f),
            Scenario("tablet_landscape", "w1280dp-h800dp-land-mdpi"),
        )

        private const val T0 = 1_796_000_000_000L
        private val mic = MicInfo(MicPath.RAW, 48_000, listOf("AGC"))

        // pink noise at 75 dB C: -3 dB per octave around 1 kHz, room boost and roll-off at the ends
        private val bands = ThirdOctaveBands.bands.map { b ->
            val tilt = -10 * log10(b.centre / 1000.0)
            val room = if (b.centre in 40.0..90.0) 6.0 else 0.0
            val roll = if (b.centre > 12_000) -8.0 else 0.0
            60.0 + tilt + room + roll
        }

        private val captures = listOf(
            Capture(1, "Front L", 75.1, FrequencyWeighting.C, T0),
            Capture(2, "Center", 74.6, FrequencyWeighting.C, T0 + 30_000),
            Capture(3, "Front R", 75.0, FrequencyWeighting.C, T0 + 60_000),
            Capture(4, "Surround R", 72.8, FrequencyWeighting.C, T0 + 90_000),
            Capture(5, "Surround L", 75.4, FrequencyWeighting.C, T0 + 120_000),
            Capture(6, "Sub 1", 77.9, FrequencyWeighting.C, T0 + 150_000),
        )

        val live = UiState(
            settings = Settings(calibratedAt = T0, offsetDb = 113.1),
            status = EngineStatus.Running,
            mic = mic,
            hasSignal = true,
            level = 75.3,
            leq = 75.1,
            min = 74.2,
            max = 76.0,
            measuredSeconds = 42.0,
            bands = bands,
            session = MatchSession(captures),
            nextLabel = "Sub 2",
            nextPreset = Labels.nextPreset(captures),
        )
    }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(scenario.qualifiers)
        if (scenario.fontScale != 1f) RuntimeEnvironment.setFontScale(scenario.fontScale)
        compose.setContent { PegelTheme(darkTheme = scenario.dark, dynamicColor = false) { content() } }
        compose.onRoot().captureRoboImage("src/test/screenshots/${scenario.name}_$name.png")
    }

    private fun app(name: String, state: UiState, at: Destination) =
        shot(name) { PegelApp(state, PegelActions(), initial = at) }

    @Test fun meterLive() = app("meter", live, Destination.METER)

    @Test fun meterUncalibrated() =
        app("meter_uncalibrated", live.copy(settings = Settings(), level = 61.8), Destination.METER)

    @Test fun meterFailed() = app(
        "meter_failed",
        UiState(status = EngineStatus.Failed(MicFailure.UNAVAILABLE)),
        Destination.METER,
    )

    @Test fun matchReadings() = app("match", live, Destination.MATCH)

    @Test fun matchEmpty() = app(
        "match_empty",
        live.copy(session = MatchSession(), nextLabel = "Front L", nextPreset = Labels.channels.first()),
        Destination.MATCH
    )

    @Test fun spectrum() = app("spectrum", live, Destination.SPECTRUM)

    @Test fun spectrumHeld() = app(
        "spectrum_held",
        live.copy(spectrumReference = SpectrumReference("Before Audyssey", bands.map { it + 3.0 })),
        Destination.SPECTRUM,
    )

    @Test fun settings() = app("settings", live, Destination.SETTINGS)

    @Test fun calibration() = shot("calibration") {
        Surface { CalibrationContent(live.copy(canSelfCalibrate = true), {}, {}, {}, {}, {}, {}) }
    }

    @Test fun calibrationSelfRunning() = shot("calibration_self_running") {
        Surface {
            CalibrationContent(
                live.copy(
                    canSelfCalibrate = true,
                    window = WindowPurpose.SelfCalibrate(SelfCalStep.MEASURE),
                    windowProgress = 0.4f,
                ),
                {},
                {},
                {},
                {},
                {},
                {},
            )
        }
    }
}
