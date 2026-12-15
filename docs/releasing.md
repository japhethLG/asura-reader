# Releasing and OTA updates

Releases are built and signed by GitHub Actions and published as GitHub releases. Installed
apps check for them automatically, download and verify the APK, and hand it to Android's
package installer.

## Cutting a release

**Actions › Release › Run workflow** (on `main`), or:

```sh
gh workflow run release.yml --ref main
```

The workflow (`.github/workflows/release.yml`):

1. takes the version from the commit count: `versionCode` *N*, `versionName` `0.N`, tag `v0.N`.
   It stops if that tag already exists (commit something first);
2. writes the release keystore from repository secrets into `signing/`;
3. runs `:app:testDebugUnitTest :app:assembleRelease`;
4. checks `AsuraReader.apk`: it must be signed with the pinned release key (`SIGNER_SHA256`)
   and carry `versionCode` *N*;
5. publishes release `v0.N` with `AsuraReader.apk` and `version.json`, marked latest.

`version.json`:

```json
{"versionCode":3,"versionName":"0.3","size":21600000,"sha256":"…","apk":"AsuraReader.apk","notes":["…"]}
```

`notes` are the commit subjects since the previous `v0.*` tag.

CI (`.github/workflows/ci.yml`) runs `:app:testDebugUnitTest :app:assembleDebug` on every
push to `main` and every pull request.

## How installed apps update

```mermaid
sequenceDiagram
  participant App as Asura Reader
  participant GH as GitHub releases
  participant Pkg as Android PackageInstaller
  App->>GH: GET releases/latest/download/version.json (on resume, and every 15 min in background)
  GH-->>App: versionCode, sha256, size
  Note over App: newer and not skipped → banner above bottom bar
  Note over App: found in background → notification, once per release
  App->>GH: Update: GET releases/download/v0.N/AsuraReader.apk
  Note over App: exact size and SHA-256 must match version.json
  App->>Pkg: ACTION_VIEW (FileProvider, read-only)
  Pkg->>Pkg: in-place upgrade (same signing key)
```

- **When it checks.** Every time the app resumes (debounced to once a minute), and every
  15 minutes in the background via WorkManager (`UpdateWorker`, network-constrained; Android
  may stretch this during Doze). Background finds post a notification once per release.
- **Notifications** ask for permission once on Android 13+ at first launch. If denied, the
  in-app banner still offers the update on open.
- **Manual check.** Tap the update icon in the Library top bar to see the installed version
  and check GitHub immediately. Checking manually also re-offers a version previously
  dismissed from the banner.
- **Debug builds** (`app.asura.reader.debug`) skip automatic checks because a release APK
  installs alongside them rather than over them.
- `version.json` is fetched as a direct release download, avoiding `api.github.com`'s
  60 requests/hour unauthenticated limit.

## Secrets

| Secret | What |
| --- | --- |
| `ANDROID_KEYSTORE_B64` | `signing/release.jks`, base64 |
| `ANDROID_KEYSTORE_PASSWORD` | its `storePassword` |
| `ANDROID_KEY_ALIAS` | its `keyAlias` |
| `ANDROID_KEY_PASSWORD` | its `keyPassword` |

Keep a backup of `signing/release.jks` and `signing/keystore.properties` outside GitHub:
losing the key means installed apps cannot be updated in place.

## Building a release locally

`./gradlew :app:assembleRelease` uses `signing/keystore.properties` and `signing/release.jks`
(both gitignored) and writes `AsuraReader.apk` at the project root.

## Testing an OTA update locally

Pass `-PversionCode` to build a signed release APK that reports an older version than the
published release:

```sh
./gradlew :app:assembleRelease -PversionCode=1
adb install -r -d AsuraReader.apk
```

Open the app: the banner should offer the latest GitHub release and install it in place.
