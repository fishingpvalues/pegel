# Pegel privacy policy

Last updated: 2026-12-13

Pegel is an offline sound level meter for Android. It has no user accounts, no ads and
no network permission. This page describes exactly what the app does with data.

## Microphone

Pegel requests the `RECORD_AUDIO` permission because measuring sound is the whole point
of the app. Microphone audio is analysed in memory while the app is open and is then
discarded. The app does not record audio to a file, does not store audio after analysis,
and cannot send audio anywhere: it has no `INTERNET` permission.

The microphone is released when you leave the app or stop the meter.

## What is stored on the device

Pegel stores the following locally with Android DataStore:

- settings: weighting, time weighting, calibration offset and date, target level,
  reading length and keep-screen-on;
- the level-match readings you capture: name, level, weighting and time;
- one held spectrum reference: name and band levels.

This data stays in the app's private storage on your phone. There is no account and no
server to sync it to.

If Android's system backup is enabled on your phone, the operating system may include
this app data in your device backup. That backup is controlled by Android and your
Google account settings, not by Pegel; Pegel itself has no network access and cannot
read, upload or restore a backup. Clearing the app's storage or uninstalling Pegel
deletes the local copy.

## What is not collected

- No analytics, crash reporting, advertising or attribution SDKs.
- No advertising ID or other device identifiers are read or stored.
- No location, contacts, files, photos or other personal data are accessed.
- No data is sold or shared with third parties.
- No account, email address or phone number is required.

## Permissions

`RECORD_AUDIO` is the only permission in the manifest. In particular, Pegel does not
request `INTERNET`, so it cannot transmit audio, readings or settings.

## Children

Pegel is a measurement tool for home audio systems and is not directed at children
under 13. It does not knowingly collect personal information from anyone.

## Changes

If the app's data handling changes, this policy is updated in the same repository and
the date above changes. The current version is always at
https://fishingpvalues.github.io/pegel/privacy.html.

## Contact

Questions and issues: https://github.com/fishingpvalues/pegel/issues

Pegel is free software under GPL-3.0-or-later. The source code is available at the same
repository.
