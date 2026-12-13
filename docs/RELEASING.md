# Releasing Pegel

## Version numbers

Release tags are `vMAJOR.MINOR.PATCH`, for example `v0.2.0`.

- `versionName`: the numeric core `MAJOR.MINOR.PATCH` (a pre-release tag such as
  `v0.2.0-beta.1` still builds versionName `0.2.0`);
- `versionCode`: `MAJOR * 10000 + MINOR * 100 + PATCH`, so `v0.1.0` is 100 and
  `v1.4.2` is 10402. Keep MINOR and PATCH below 100. Never reuse or decrease a
  versionCode.
- The GitHub Release name uses the tag without the leading `v`, so `v0.2.0-beta.1`
  becomes `Pegel 0.2.0-beta.1`.

A pre-release and the final release with the same numeric core share a versionCode;
upload only one of them to Play.

`android/app/build.gradle.kts` reads `-Ppegel.versionName` and
`-Ppegel.versionCode`; without them a local build is `0.1.0-dev` versionCode 1.

## Local release

The macOS release script builds, checks, tags and publishes to the Forgejo remote:

```bash
scripts/release.sh 0.2.0 [notes-file]
```

It expects the release keystore at `~/.config/pegel/release.jks`, its password in the
macOS Keychain (`scripts/make-keystore.sh` creates both) and a Forgejo token. It writes
`SHA256SUMS` and attaches the APK, the debug APK and the checksums to a Forgejo release.
The script requires a clean working tree and pushes the tag.

For a local Play upload, build the AAB with the signing environment and let fastlane
upload it:

```bash
export PEGEL_KEYSTORE="$HOME/.config/pegel/release.jks"
export PEGEL_KEYSTORE_PASSWORD='...'   # from the password manager
export GOOGLE_PLAY_JSON_KEY_FILE="$HOME/.config/pegel/play-service-account.json"
fastlane android beta      # internal track
fastlane android promote to:beta
```

Run these from the repository root; prefix `bundle exec` when fastlane is installed
through Bundler.

## CI release

`.github/workflows/release.yml` runs on `v*` tags and on manual dispatch.

```bash
git tag -a v0.2.0 -m "Pegel 0.2.0"
git push origin v0.2.0
```

The workflow:

1. derives versionName, versionCode and the release version from the tag (manual runs
   accept a `version` input and default to the latest `v*` tag);
2. decodes `PEGEL_KEYSTORE_BASE64` into `$RUNNER_TEMP/release.jks` and signs with
   `PEGEL_KEYSTORE_PASSWORD`, `PEGEL_KEY_ALIAS` (default `pegel`) and
   `PEGEL_KEY_PASSWORD` (default: the keystore password);
3. builds `assembleRelease`, `bundleRelease` and `assembleDebug`, verifies the APK with
   apksigner when the runner has it, and writes `SHA256SUMS`;
4. publishes a GitHub Release with the APK, AAB, debug APK and `SHA256SUMS` for tag
   pushes, with generated release notes;
5. uploads the AAB to the Play track from the dispatch input (default `internal`) only
   when `PLAY_STORE_JSON_KEY` is set, with status `completed`. Without the secret the
   step is skipped and the release still succeeds.

The first Play upload must be manual; see [PLAY_STORE.md](PLAY_STORE.md) for the
account, service-account and data-safety steps.

## Play tracks

Use the narrowest track first:

| Track | Purpose |
|---|---|
| `internal` | up to 100 testers, fastest processing; build and smoke-test here |
| `alpha` | closed testing with a wider group |
| `beta` | open testing if public testers are wanted |
| `production` | reviewed by Google; visible to everyone |

Promote the same build in Play Console or run
`fastlane android promote to:production`. The CI upload uses
`status: completed`, which rolls the build out completely on the selected track.

## Changelogs and checks

Fastlane release notes live in `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`.
The repository currently carries `1.txt` (the first manual Play upload) and `100.txt`
(`v0.1.0`); add the new versionCode whenever it changes.

Before tagging, the CI gate must pass: `ktlintCheck`, `lintDebug`,
`testDebugUnitTest`, `verifyRoborazziDebug`, `python3 scripts/check-translations.py`,
`assembleDebug` and the instrumented test on API 31 and 36.

Never commit a keystore, a service-account JSON or a token. All signing and Play
credentials are GitHub Actions secrets.
