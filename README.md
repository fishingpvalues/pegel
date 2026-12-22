# Pegel

Pegel is a sound level meter for Android. It is built for one job: setting every speaker in a
home cinema or hifi system to the same level, with the phone in your hand.

No account, no ads, no network permission. GPL-3.0.

[![CI](https://github.com/fishingpvalues/pegel/actions/workflows/ci.yml/badge.svg)](https://github.com/fishingpvalues/pegel/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/fishingpvalues/pegel)](https://github.com/fishingpvalues/pegel/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

<p>
  <img src="docs/img/meter.png" width="200" alt="Meter showing 75.3 dB C on a slow average">
  <img src="docs/img/match.png" width="200" alt="Six channel readings compared with Front L">
  <img src="docs/img/spectrum.png" width="200" alt="Third-octave spectrum with a held reference">
  <img src="docs/img/calibrate.png" width="200" alt="Calibration sheet for a 75 dB test tone">
</p>

## What it is for

Level matching. The receiver's test tone plays on one channel, Pegel measures it, and the next
channel is compared with the first. If a reading is 2 dB low, the Match screen says so and gives
the correction to dial into the receiver. The same reading can be repeated after the change.

The app defaults to C weighting and slow averaging because that is what a receiver's test tone
needs. Every reading is named (Front L, Center, Sub 1, Film, Music, or anything you type), so the
list still makes sense after a break.

## Five steps

1. Run Audyssey, Dirac, YPAO or your receiver's own room correction first.
2. Calibrate Pegel to the receiver's test tone at master volume 0 dB. 75 dB is the usual reference
   for Audyssey and THX.
3. On Match, capture each channel's test tone from the main seat. Anything more than 1 dB off:
   change that channel by the shown amount and capture it again.
4. Before comparing listening modes, play the same pink noise in each and set the volume so the
   readings agree. Louder always sounds better.
5. For subwoofers, compare the subs with each other. Below about 80 Hz a phone is not a measuring
   instrument.

## The screens

| Screen | What it does |
|---|---|
| Meter | Live level in dB A, C or Z, fast (125 ms) or slow (1 s); Leq, min and max since reset; the ring turns into a wave within 1 dB of the target |
| Calibrate | Measure the receiver's test tone for 3 s, or let Pegel play its own reference noise to the receiver and record it (see Self-calibration); every reading shifts so it shows 75 dB; fine-tune in 0.1 dB steps |
| Match | Named captures, an energy average for each, the difference to a pinned reference, the spread, and the correction for the worst channel |
| Spectrum | 30 third-octave bands from 25 Hz to 20 kHz, with one measurement held as a reference; bands below 80 Hz are faded because phone microphones roll off there |
| Settings | Reading length, screen-on, the microphone input in use, and the level-matching guide |

Material 3 Expressive, dynamic colour, light and dark, navigation bar on phones and rail on
tablets. English, German, French, Spanish, Italian, Portuguese, Dutch, Polish, Swedish, Danish,
Russian, Turkish, Japanese, Korean, Simplified Chinese, Hindi and Arabic.

## How it measures

The microphone is opened at 48 kHz as float. Pegel asks for `UNPROCESSED` first, then
`VOICE_RECOGNITION`, then `MIC`; automatic gain control, noise suppression and echo cancellation
are switched off explicitly. A and C weighting come from the IEC 61672-1 analogue poles via the
bilinear transform and are within 0.1 dB of the standard's table up to 4 kHz. Z is flat with a
2 Hz DC blocker. Fast and slow are exponential averages, Leq is the energy average. The spectrum
is an 8192-point FFT with a Hann window and 50 % overlap, summed into third-octave bands.

Before calibration the absolute offset comes from the phone maker's microphone sensitivity when
Android reports it (`MicrophoneInfo.getSensitivity`, dBFS at 94 dB SPL and 1 kHz), otherwise it
is 112.4 dB, from the Android compatibility definition (90 dB SPL at 1 kHz reads as 2500 RMS on
16-bit samples). Differences between readings are the
useful part for level matching and are right without calibration. A phone is not a class 1 or
class 2 meter; above 100 Hz and between 40 and 100 dB it is good enough to match channels to
within 1 dB.

## Self-calibration

Pegel can play a sound, record it and calibrate itself, but only through the receiver:

1. Connect the phone to the receiver digitally (Bluetooth, USB or HDMI), media volume at maximum,
   then the receiver at master volume 0 dB in Stereo or Direct mode.
2. Pegel records 1.5 s of room background, then plays pink noise band-limited to 500 Hz to 2 kHz
   at -30 dBFS RMS on the left channel only. That is the level of the receivers' own test noise,
   which a calibrated system plays at 75 dB C at the seat.
3. After 2 s of settling it records the noise for the reading length, checks that it is at least
   10 dB above the room and that at least half of the recorded power lies in the noise band
   (catches an upmixer, a wrong input or another sound), subtracts the room's energy and sets the
   offset so the noise reads the target.

The phone's own speaker cannot do this: its acoustic output is unknown and differs between
models, so a speaker-to-microphone loop can only check the microphone, never its absolute level.
Pegel checks where the audio is routed and refuses the phone speaker and analog outputs. The
result relies on the receiver playing -30 dBFS at 75 dB at master volume 0 dB; when in doubt, the
receiver's own test tone stays the reference.

## Install

- Download the APK from [Releases](https://github.com/fishingpvalues/pegel/releases) and open it
  on the phone. Android 12 or newer. The `v0.2.0-preview` prerelease contains the localized
  build; `v0.1.0` is the original English-only release.
- Build it yourself:

```bash
cd android
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

The Play Store listing is prepared in `fastlane/metadata` and `docs/PLAY_STORE.md`; the upload
needs the developer account and signing key described there.

## Build and test

Requirements: JDK 21 and the Android SDK with platform 37.2.

```bash
make check          # ktlint, Android lint, unit tests, screenshot verification
make device-test    # end-to-end test on a running emulator or phone
make screenshots    # re-record the Roborazzi goldens after an intended UI change
```

The JVM suite covers the DSP against the IEC tables, the match model, the ViewModel and eight
screens on four device profiles. The instrumented test drives the real activity with a synthetic
1 kHz tone: calibrate to 75.0 dB, capture two channels 2 dB apart, read `Spread 2.0 dB`. CI runs
both, including an emulator matrix on API 31 and 36.

## Privacy

The only permission is `RECORD_AUDIO`. The app has no `INTERNET` permission. Audio is analysed
frame by frame and discarded; settings and the match list stay in the app's private data store.
See [PRIVACY.md](PRIVACY.md).

## Translations

`android/app/src/main/res/values-*/strings.xml` holds the translations.
[`docs/TRANSLATION_GLOSSARY.md`](docs/TRANSLATION_GLOSSARY.md) explains the tone and the terms
that stay in English, and `scripts/check-translations.py` checks keys and placeholders:

```bash
python3 scripts/check-translations.py
```

## Licence

GPL-3.0-or-later. See [LICENSE](LICENSE).
