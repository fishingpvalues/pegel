# Translation glossary

Pegel is a sound level meter for level-matching a home cinema or hifi system.
Translations should read like the app was written in that language, not like a
translated manual. Keep the tone short and practical.

## Do not translate

- `Pegel` (the app name), `Android`, `Audyssey`, `IEC 61672-1`, `IEC 61260-1`,
  `GPL-3.0`, `Leq`, `dB`, `Hz`, `kHz`, `Front L`, `Front R`, `Center`,
  `Surround L`, `Surround R`, `Sub 1`, `Sub 2`, `Pure Direct`.
  These are product, standard or receiver labels. If a receiver's own menu uses
  a localised name for a channel, keep the international label anyway: people
  compare it with the label on the receiver.
- Format placeholders (`%1$s`, `%2$d`, `%1$.1f`), XML tags and `\n` line breaks.
- `UNPROCESSED`, `VOICE_RECOGNITION`, `MIC` inside parentheses: they are Android
  audio source names and are intentionally shown as-is.

## Tone

- Use the imperative for buttons and instructions.
- Use the same form of address throughout a language. German: `du`. French:
  `vous`. Spanish: `tú` (neutral, not regional). Italian: `tu`. Portuguese:
  `você`. Dutch: `je`. Polish: `ty`. Swedish/Danish: `du`. Russian: `вы`
  (polite, standard for apps). Turkish: `siz`. Japanese/Korean: polite neutral
  form. Chinese: neutral, no `您` unless it sounds natural. Hindi: `आप`. Arabic:
  neutral formal.
- Avoid marketing words. No "revolutionary", "ultimate", "seamless".
- Keep technical claims exact: 75 dB reference, 0.1 dB steps, 1/3-octave,
  25 Hz to 20 kHz.

## Terms

| English | Meaning | Suggested handling |
|---|---|---|
| level matching | setting every speaker to the same level | use the local hifi term, e.g. German `Pegelabgleich`, French `calibrage des niveaux` |
| test tone | the receiver's built-in noise | `Testton`, `signal de test`, `tono de prueba` |
| receiver | AV receiver / amplifier | `AV-Receiver`, `ampli`, `receptor` |
| master volume 0 dB | reference volume | keep `0 dB`, translate the words |
| capture | one timed measurement saved in the list | `Messung`, `mesure`, `medición` |
| held reference | a spectrum frozen for comparison | `Referenz`, `référence`, `referencia` |
| spread | difference between highest and lowest reading | `Abweichung`, `écart`, `diferencia` |
| weighting A/C/Z | frequency weighting | keep `A`, `C`, `Z` and the local word for weighting |
| fast/slow | time weighting | `schnell/langsam`, `rapide/lent`, `rápido/lento` |

## Placeholder examples

```xml
<string name="meter_calibrated">Calibrated %1$s, offset %2$s dB</string>
<string name="match_capture">Capture %1$s (%2$d s)</string>
```

Keep the same number and order of arguments. The check script fails otherwise.

## Verify

```bash
python3 scripts/check-translations.py
```

Then open the app in that language (Settings > System > Languages, or the
per-app language picker on Android 13+) and look at Meter, Match, Spectrum and
Settings. Long German and Russian words are the usual layout breakers.
