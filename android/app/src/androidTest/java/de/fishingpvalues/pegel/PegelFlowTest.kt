package de.fishingpvalues.pegel

import android.Manifest
import android.media.AudioManager
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import de.fishingpvalues.pegel.audio.AndroidSignalPlayer
import de.fishingpvalues.pegel.audio.MicSource
import de.fishingpvalues.pegel.audio.OutputKind
import de.fishingpvalues.pegel.audio.OutputRoute
import de.fishingpvalues.pegel.audio.SignalPlayer
import de.fishingpvalues.pegel.audio.SyntheticMicSource
import de.fishingpvalues.pegel.data.MatchSession
import de.fishingpvalues.pegel.data.NOMINAL_OFFSET_DB
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End to end on a device: a synthetic 1 kHz tone stands in for the receiver's test tone.
 * Calibrate to 75 dB, then capture two channels on Match and read the difference.
 */
@RunWith(AndroidJUnit4::class)
class PegelFlowTest {
    @get:Rule val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    @get:Rule val compose = createEmptyComposeRule()

    private val tone = SyntheticMicSource(rmsDbfs = -40.0)
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val repo = AppGraph.settings(app)
        runBlocking {
            repo.setSession(MatchSession())
            repo.setOffset(NOMINAL_OFFSET_DB, 0L)
            repo.setTarget(75.0)
            repo.setWeighting(FrequencyWeighting.C)
            repo.setCaptureSeconds(2)
            repo.setSpectrumReference(null)
        }
        AppGraph.micFactory = { tone }
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
        AppGraph.playerFactory = { AndroidSignalPlayer(it) }
    }

    private fun waitFor(matcher: SemanticsMatcher, timeoutMs: Long = 15_000) = compose.waitUntil(timeoutMs) {
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun calibrateThenMatchTwoChannels() {
        // the meter runs: uncalibrated reading of a -40 dBFS tone with the nominal offset is 72.4 dB
        waitFor(hasTestTag("gauge") and hasContentDescription("72.", substring = true))

        compose.onNodeWithTag("open-calibration").performClick()
        compose.onNodeWithTag("calibrate").performClick()
        waitFor(hasText("Calibrated: the tone now reads 75.0 dB", substring = true))
        waitFor(hasTestTag("gauge") and hasContentDescription("75.0 decibels", substring = true))

        compose.onNodeWithTag("nav-match").performClick()
        compose.onNodeWithTag("label").performTextReplacement("Front L")
        compose.onNodeWithTag("capture").performClick()
        waitFor(hasTestTag("capture-Front L"))

        // the second speaker plays 2 dB quieter
        tone.levelDbfs = -42.0
        Thread.sleep(3_000) // slow time weighting settles
        compose.onNodeWithTag("label").performTextReplacement("Center")
        compose.onNodeWithTag("capture").performClick()
        waitFor(hasTestTag("capture-Center"))
        waitFor(hasText("-2.0"))
        compose.onNodeWithText("Spread 2.0 dB", substring = true).assertExists()
    }

    /** A room where the played noise reaches the microphone 12 dB down, over a pretend receiver. */
    private class Loopback {
        @Volatile var playing: FloatArray? = null
        private var pos = 0
        val player = object : SignalPlayer {
            override fun mediaVolumeIsMax() = true
            override fun start(samples: FloatArray, sampleRate: Int): OutputRoute {
                pos = 0
                playing = samples
                return OutputRoute(OutputKind.DIGITAL, "AVR-X3800H")
            }
            override fun stop() {
                playing = null
            }
        }
        val mic = object : MicSource {
            private val quiet = SyntheticMicSource(rmsDbfs = -80.0, noise = true)
            override val info = quiet.info
            override fun start() = quiet.start()
            override fun read(buffer: FloatArray): Int {
                val n = quiet.read(buffer)
                val p = playing ?: return n
                for (i in 0 until n) {
                    buffer[i] += p[pos] * 0.25f // -12 dB
                    pos = (pos + 1) % p.size
                }
                return n
            }
            override fun stop() = quiet.stop()
        }
    }

    private fun relaunch() {
        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @Test
    fun selfCalibrationThroughALoopback() {
        val rig = Loopback()
        AppGraph.micFactory = { rig.mic }
        AppGraph.playerFactory = { rig.player }
        relaunch()
        waitFor(hasTestTag("gauge"))
        compose.onNodeWithTag("open-calibration").performClick()
        compose.onNodeWithTag("self-calibrate").performScrollTo().performClick()
        waitFor(hasText("Calibrated from AVR-X3800H", substring = true), 30_000)
        // the noise records at -42 dBFS: 75 dB needs an offset of 117
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val offset = runBlocking { AppGraph.settings(app).settings.first().offsetDb }
        assertEquals(117.0, offset, 0.3)
    }

    @Test
    fun realPlayerRefusesTheEmulatorSpeaker() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val am = ctx.getSystemService(AudioManager::class.java)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        relaunch()
        waitFor(hasTestTag("gauge"))
        compose.onNodeWithTag("open-calibration").performClick()
        compose.onNodeWithTag("self-calibrate").performScrollTo().performClick()
        waitFor(hasText("phone's own speaker", substring = true), 30_000)
    }
}
