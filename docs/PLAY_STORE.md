# Publishing Pegel on Google Play

This is the human runbook for the first Play upload and for the automation that follows
it. The repository contains no Play credentials, no keystore and no service-account
JSON. CI can build and sign with the keystore you put in GitHub Actions secrets; it
cannot create the Play Console app or complete the store declarations for you.

- Package name / applicationId: `de.fishingpvalues.pegel`
- Default listing language: English (US); German, plus French, Spanish, Italian, Portuguese (BR and PT), Dutch, Polish, Japanese and Simplified Chinese listings are in `fastlane/metadata`
- Privacy policy: https://fishingpvalues.github.io/pegel/privacy.html

## What is blocked without your Play account

- Creating the Play Console account, accepting the developer agreement and completing
  identity verification. Registration is a one-time US$25 fee and can take a few days.
- Creating the app entry, claiming `de.fishingpvalues.pegel` with the first AAB and
  choosing Play App Signing.
- The **first upload**. A new app cannot be created through the Play Developer API, so
  the first AAB must be uploaded in the Play Console by hand. Only after that can a
  service account publish builds.
- Inviting the CI service account and granting it release permissions.
- Every Play Console declaration: data safety, content rating, target audience, ads,
  in-app purchases, countries and the production rollout review.
- The upload keystore. Create it yourself and keep two offline backups. Losing it means
  a new package name or a Play App Signing reset.

Once the signing secrets are configured, the release workflow builds and publishes the
signed APK/AAB on GitHub. The Play upload step is skipped when `PLAY_STORE_JSON_KEY` is
absent and never makes the release fail.

## 1. Create the Play Console account and app

1. Register at https://play.google.com/console with the developer account that should
   own the app (US$25 one-time). Complete identity verification and enable 2FA.
2. In Play Console choose **Create app**.
   - App name: `Pegel`
   - Default language: English (United States)
   - App or game: App
   - Free or paid: Free
3. Accept the developer programme policies and the US export declaration.
4. Do not create a package name by hand; it comes from the first AAB. It must be
   `de.fishingpvalues.pegel` and cannot be changed after the first upload.

## 2. Build the first AAB and upload it by hand

Use the release keystore on your own machine. The helper on macOS is
`scripts/make-keystore.sh`; on any OS a PKCS12 keystore works:

```bash
keytool -genkeypair -keystore release.jks -storetype PKCS12 -alias pegel \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Pegel, O=fishingpvalues"
```

Back up `release.jks` and its password somewhere offline before the first upload.

Build the first AAB with versionCode 1; the first tagged CI release uses versionCode
100 (`v0.1.0`) and therefore stays higher:

```bash
export PEGEL_KEYSTORE="$PWD/release.jks"
export PEGEL_KEYSTORE_PASSWORD='...'   # from your password manager, not shell history
export PEGEL_KEY_ALIAS=pegel           # optional; this is the default
export PEGEL_KEY_PASSWORD="$PEGEL_KEYSTORE_PASSWORD"  # optional; defaults to the store password
cd android
./gradlew bundleRelease --no-daemon \
  -Ppegel.versionName=0.1.0 -Ppegel.versionCode=1
```

The AAB is `android/app/build/outputs/bundle/release/app-release.aab`.
Use this same keystore for `PEGEL_KEYSTORE_BASE64` in CI; Play ties future uploads to
the upload key from the first release.

Upload it manually:

1. Play Console > **Test and release** > **Testing** > **Internal testing** >
   **Create new release**.
2. Accept **Play App Signing** if Play offers it. Pegel's upload key stays yours; Google
   holds the app signing key. Keep the upload keystore safe either way.
3. Upload the AAB, add release notes if you want, then **Save** and **Review release**.
4. **Start rollout to Internal testing**. Add testers under the **Testers** tab if you
   want to install the build from Google Play.
5. Wait until Play has processed the AAB and the app exists under **All apps**.

The versionCode scheme is `MAJOR * 10000 + MINOR * 100 + PATCH`, the same as
`scripts/release.sh` and `.github/workflows/release.yml`. For example `v0.1.0` is
versionCode 100 and `v0.2.0` is 200. Version codes must always increase.

## 3. Create the service account for CI

1. Open https://console.cloud.google.com and create or select a project (for example
   `pegel-play`).
2. **APIs & Services > Library**, search for **Google Play Android Developer API** and
   enable it.
3. **IAM & Admin > Service accounts > Create service account**. Name it
   `pegel-play-publisher`; no Google Cloud role is needed. Create a JSON key
   (**Keys > Add key > Create new key > JSON**) and download it.
4. In Play Console open **Users and permissions > Invite new users** and paste the
   service-account email (`pegel-play-publisher@....iam.gserviceaccount.com`).
   Under **App permissions** select only **Pegel** and grant:
   - **View app information and download bulk reports (read-only)**
   - **Release to testing tracks**
   - **Release to production, exclude devices, and use Play App Signing** only if CI
     should publish to production

   The exact labels move between Play Console versions; the point is release permission
   for this app, not account administration.
5. Invite the user. Service accounts do not have to accept an email.
6. Delete the downloaded JSON after storing it as a GitHub secret. Never commit it,
   never paste it into an issue or a chat, and do not leave it in the repository.

## 4. GitHub Actions secrets

Set these on `fishingpvalues/pegel` (repository settings > **Secrets and variables** >
**Actions**, or `gh secret set`):

| Secret | Required | Value |
|---|---|---|
| `PEGEL_KEYSTORE_BASE64` | yes | base64 of the release keystore, one line |
| `PEGEL_KEYSTORE_PASSWORD` | yes | keystore password |
| `PEGEL_KEY_ALIAS` | no | key alias, default `pegel` |
| `PEGEL_KEY_PASSWORD` | no | key password, defaults to `PEGEL_KEYSTORE_PASSWORD` |
| `PLAY_STORE_JSON_KEY` | no | full service-account JSON; enables the Play upload |

Base64-encode and set the keystore without putting the password on a command line:

```bash
umask 077
base64 -w0 release.jks > /tmp/pegel-release.jks.b64    # macOS: base64 -i release.jks | tr -d '\n' > /tmp/pegel-release.jks.b64
gh secret set PEGEL_KEYSTORE_BASE64 --repo fishingpvalues/pegel < /tmp/pegel-release.jks.b64
rm -f /tmp/pegel-release.jks.b64
gh secret set PEGEL_KEYSTORE_PASSWORD --repo fishingpvalues/pegel   # prompts for the value
gh secret set PLAY_STORE_JSON_KEY --repo fishingpvalues/pegel < pegel-play-publisher.json
rm -f pegel-play-publisher.json
```

`PEGEL_KEY_ALIAS` and `PEGEL_KEY_PASSWORD` are only needed if the keystore does not use
the alias `pegel` and the same password for the store and the key.

`GOOGLE_PLAY_JSON_KEY_FILE` is the local equivalent for fastlane; it is an environment
variable on your machine, not a GitHub secret:

```bash
export GOOGLE_PLAY_JSON_KEY_FILE="$HOME/.config/pegel/play-service-account.json"
fastlane android beta
```

Run fastlane from the repository root; if it is installed through Bundler, prefix the
commands with `bundle exec`.

## 5. Store listing metadata and screenshots

Fastlane metadata is in `fastlane/metadata/android/`:

| Path | Content |
|---|---|
| `en-US/`, `de-DE/`, `fr-FR/`, `es-ES/`, `it-IT/`, `pt-BR/`, `pt-PT/`, `nl-NL/`, `pl-PL/`, `ja-JP/`, `zh-CN/` | title, short description, full description |
| `*/changelogs/1.txt`, `*/changelogs/100.txt` | first-release notes for versionCode 1 and 100 |
| `*/images/icon.png`, `*/images/featureGraphic.png` | Play icon 512x512 and feature graphic 1024x500 |
| `*/images/phoneScreenshots/` | 7 JPEGs, 1080 px wide, generated from the Roborazzi goldens |
| `*/images/tenInchScreenshots/` | 4 JPEGs, 1280x800, from the tablet landscape goldens |

`changelogs/<versionCode>.txt` is how Play picks release notes. The first manual upload
uses versionCode 1 and `1.txt`; a tag `v0.1.0` builds versionCode 100 and uses `100.txt`.
Add a `<versionCode>.txt` whenever the versionCode changes.

Upload the listing in Play Console, or from fastlane by calling
`upload_to_play_store` without the `skip_upload_metadata`, `skip_upload_images`,
`skip_upload_screenshots` and `skip_upload_changelogs` flags. The `beta` lane uploads
only the AAB and leaves the listing untouched.

The screenshots are genuine captures from `android/app/src/test/screenshots/`. The
German listing currently shares the English screenshots because the screenshot tests
run in the default (English) locale; re-record German goldens before claiming localized
screenshots.

## 6. App content declarations

Fill these in Play Console under **Policy and programmes > App content**. These are the
answers that match the app; the account owner has to submit them.

### Data safety

- **Does your app collect or share any of the required user data types?** No.
- Microphone: the app accesses the microphone only while the user is measuring. Audio is
  analysed in memory and discarded; it is not recorded, stored or transmitted. Under
  Play's definition this is not collection, so no audio data type is declared.
- Settings and level-match readings stay in local app storage and are never sent off the
  device; they are not collected or shared either.
- No data is sold, no data is shared with third parties, no analytics or advertising
  SDKs are present.
- The app has no `INTERNET` permission, so "data encrypted in transit" does not
  apply.

### Other declarations

- **Ads:** No ads.
- **In-app purchases:** No.
- **App access:** All functionality is available without a login. The microphone
  permission is requested at runtime; there is no restricted content.
- **Content rating questionnaire:** Utility/tool; no violence, sexuality, language,
  gambling, drugs, user-generated content or ads. The expected outcome is **Everyone**,
  but the IARC questionnaire result is authoritative.
- **Target audience:** 13+ (select the 13-15, 16-17 and 18+ age bands; do not opt into
  Designed for Families). The app is a measurement tool, not a children's app.
- **News app:** No.
- **Government app:** No.
- **Financial features:** No.
- **Health:** No.
- **Privacy policy URL:** `https://fishingpvalues.github.io/pegel/privacy.html`

### Category and contact

- Category: **Tools** (Music & Audio is a defensible alternative; pick one and keep it).
- Contact email: a developer address you monitor.
- Countries: your choice; the app is fully offline and has no regional restrictions.

## 7. Publish the privacy policy with GitHub Pages

`docs/privacy.html` is static: no tracking, no JavaScript, no external fonts or images.
The workflow `.github/workflows/pages.yml` publishes `docs/` to GitHub Pages.

1. Repository **Settings > Pages > Build and deployment > Source: GitHub Actions**.
2. Push a change under `docs/` or run **Actions > Pages > Run workflow**.
3. Check that https://fishingpvalues.github.io/pegel/privacy.html returns 200 before
   entering it in Play Console.

The URL assumes the public GitHub repository is `fishingpvalues/pegel`. If the owner or
repository name differs, update the URL here, in `PRIVACY.md`, in
`docs/privacy.html` and in Play Console.

## 8. Release with CI

After the first manual upload and the service-account secret exist:

```bash
git tag -a v0.2.0 -m "Pegel 0.2.0"
git push origin v0.2.0
```

`.github/workflows/release.yml` builds the signed APK, AAB and debug APK, verifies the
APK with apksigner when available, writes `SHA256SUMS`, publishes a GitHub Release and,
when `PLAY_STORE_JSON_KEY` is set, uploads the AAB to the selected track with status
`completed`. Manual runs (**Run workflow**) take a version and a track; the version
defaults to the latest `v*` tag.

Use **internal** first, install from Play, then promote:

- internal testing: fast iteration, up to 100 testers by email list;
- alpha: closed testing;
- beta: open testing (if you want public testers);
- production: reviewed by Google.

Promote in Play Console or locally with `fastlane android promote to:beta`.

## What CI will not do

- It will not create the Play Console app, accept agreements or verify your identity.
- It will not upload the first AAB before the app exists.
- It will not grant the service account access.
- It will not fill in data safety, content rating, target audience, pricing or country
  selections.
- It will not commit or print the keystore, its passwords or the service-account JSON.
