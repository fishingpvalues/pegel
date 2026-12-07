# Testing

| Layer | Where | Runs | What it pins |
|---|---|---|---|
| DSP | `app/src/test/.../dsp` | JVM | A/C weighting against the IEC 61672-1 table, digital filter vs analog response, time constants, Leq, FFT and third-octave band power |
| Models | `app/src/test/.../data` | JVM | match deltas, spread, JSON round trips |
| ViewModel | `app/src/test/.../ui/PegelViewModelTest.kt` | JVM | live level from a synthetic mic, calibration maths, captures and deltas, held spectrum follows weighting, mic failure, offset nudge and target clamp |
| Screenshots | `app/src/test/.../screenshot` | JVM (Robolectric + Roborazzi) | 8 screens x 4 devices: phone light, dark, 130 % font, tablet landscape (two-pane meter, navigation rail) |
| End to end | `app/src/androidTest/.../PegelFlowTest.kt` | emulator or phone | real activity, permission granted, synthetic 1 kHz tone: calibrate to 75.0 dB, capture two channels 2 dB apart, read "Spread 2.0 dB" |

```bash
make check          # ktlintCheck lintDebug testDebugUnitTest verifyRoborazziDebug
make screenshots    # re-record after an intended UI change
make device-test    # connectedDebugAndroidTest, needs `adb devices` to list one
```

Emulator used for development: AVD `pegel_API37` (Pixel 9, Android 17, `google_apis_ps16k`
arm64). Its microphone works through the host, which gives the voice-recognition input path.
Debug builds accept `--es demo tone` (1 kHz) or `--es demo noise` (pink noise) on
`am start` to replace the microphone with a synthetic signal.
