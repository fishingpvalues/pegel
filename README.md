# Pegel

Free, offline sound level meter for Android, made for one job: level matching a home cinema or
hifi system with the phone in your hand. C weighting by default, slow time weighting, one
calibration against the receiver's own test tone, and a Match screen that tells you which
channel to change and by how much.

No account, no ads, no network permission. GPL-3.0.

<p>
<img src="docs/img/meter.png" width="200" alt="Meter: 75.3 dB C, slow, on target">
<img src="docs/img/match.png" width="200" alt="Match: six channel readings with their difference to Front L">
<img src="docs/img/spectrum.png" width="200" alt="Spectrum: third-octave bands with a held reference line">
<img src="docs/img/calibrate.png" width="200" alt="Calibration sheet">
</p>

## Features

| Screen | What it does |
|---|---|
| Meter | Live level in dB A, C or Z, fast (125 ms) or slow (1 s); Leq, min and max since reset; the ring turns into a wave when the level sits within 1 dB of your target |
| Calibrate | Play the receiver's test tone, set what it should read (75 dB for Audyssey and THX reference), measure 3 s: every reading is shifted by the offset. Fine-tune in 0.1 dB steps, reset to Android's nominal value |
| Match | Name a reading (Front L, Center, Sub 1, Film, Music ...) and capture an energy average; each reading shows its difference to the reference, the summary gives the spread and the correction for the worst channel; pin any reading as reference, delete with undo |
| Spectrum | 30 third-octave bands (25 Hz to 20 kHz, IEC 61260), hold one as reference and show the difference; bands below 80 Hz are faded because phone microphones roll off there |
| Settings | Reading length (1 to 10 s), keep the screen on, which microphone input is in use, a short level-matching guide |

Material 3 Expressive: dynamic colour, connected button groups, wavy progress, expressive motion,
navigation bar on phones and rail on tablets, two-pane meter in landscape, light and dark.

## How it measures

- Input: `UNPROCESSED` audio source when the phone offers it, otherwise `VOICE_RECOGNITION`
  (Android requires gain control and noise suppression off there), otherwise `MIC`. AGC, noise
  suppressor and echo canceller are switched off explicitly. 48 kHz float.
- Frequency weighting: A and C from the IEC 61672-1 analog poles (20.6 Hz, 107.7 Hz, 737.9 Hz,
  12.2 kHz) via the bilinear transform, normalised at 1 kHz; within 0.1 dB of the standard's
  table up to 4 kHz at 48 kHz. Z is flat with a 2 Hz DC blocker.
- Time weighting: exponential, 125 ms (fast) and 1 s (slow); Leq is the plain energy average.
- Spectrum: 8192-point FFT, Hann window, 50 % overlap, bands summed by power (Parseval), 1 s
  exponential smoothing.
- Uncalibrated offset: 112.4 dB, from the Android CDD rule that 90 dB SPL at 1 kHz reads as
  2500 RMS on 16-bit samples. Treat absolute numbers as rough until you calibrate; differences
  between readings, which is what level matching uses, are right without it.

A phone is not a class 1 or class 2 meter. Above about 100 Hz and between 40 and 100 dB it is
good enough to match channels to within 1 dB, which is the job.

## Level matching in five steps

1. Run Audyssey (or your receiver's room correction) first.
2. Calibrate Pegel to the receiver's test tone at master volume 0 dB: 75 dB.
3. On Match, capture each channel's test tone from the main seat. More than 1 dB off: change that
   channel's level by the shown amount and capture again.
4. Before comparing listening modes, play the same pink noise in each and set the volume so the
   readings match.
5. Subwoofers: compare them with each other, not with the phone's absolute reading.

## Build

Requirements: JDK 21 and the Android SDK (platform 37.2).

```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Tests

```bash
make check          # ktlint, Android lint, unit and screenshot tests
make device-test    # end to end on a running emulator or phone
```

See [docs/TESTING.md](docs/TESTING.md).

## Release

`scripts/release.sh <version>` (or `make release VERSION=<version>`) runs every check, builds a
signed release APK and a debug APK, writes `SHA256SUMS`, tags, and publishes a Forgejo release
with all three attached. The keystore comes from `scripts/make-keystore.sh` (one time; its
password lives in the macOS Keychain only). Back up `~/.config/pegel/release.jks`.

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE).
