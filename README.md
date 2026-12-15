# Asura Reader

A native Android reader for [Asura Scans](https://asurascans.com) with offline downloads.
Kotlin + Jetpack Compose, no WebView anywhere: series pages and chapter pages are fetched
over plain HTTP and parsed from the Astro islands they ship in the HTML.

## What it does

- **Browse / search** the catalog (`/api/series`, `/api/search`).
- **Series page** with metadata and the full chapter list, read straight from the series
  HTML — the same 201-row list the site renders, no pagination.
- **Continuous vertical reader**, which suits Asura's long-strip pages (roughly 900 × 16000).
  Each strip is cut into 2048-pixel slices and decoded per slice, so no bitmap ever
  approaches a GPU texture limit.
- **Downloads**: one chapter or every available chapter of a series, queued through
  WorkManager, readable with the radio off.
- **Library** of followed series with reading progress, and a **Downloads** tab that shows
  in-flight, failed and finished downloads.
- **OTA updates** from GitHub releases (`docs/releasing.md`): automatic checks on open and in
  the background, SHA-256 verified APK download, and in-place install.

## Build

The toolchain is the shared one used by the other projects on this machine:

```bash
export JAVA_HOME=$HOME/Projects/box-head-reloaded/tools/jdk/Contents/Home
cd ~/Projects/asura-reader
./gradlew :app:assembleDebug
```

`local.properties` already points at
`~/Projects/box-head-reloaded/tools/android-sdk`. The APK lands in
`app/build/outputs/apk/debug/app-debug.apk`.

```bash
$HOME/Projects/box-head-reloaded/tools/android-sdk/platform-tools/adb install -r \
  app/build/outputs/apk/debug/app-debug.apk
```

Unit tests cover the Astro island decoder against the same shapes the live site returns, the
page codec, and the tiler's slice arithmetic:

```bash
./gradlew :app:testDebugUnitTest
```

## How the data path works

The site is an Astro app. Every useful payload is embedded in an `<astro-island>` tag as a
`props` attribute using Astro's `[type, payload]` encoding (`0` = value, `1` = list, no
payload = null). `Astro.kt` extracts the attribute, unescapes HTML entities and decodes the
values into a plain `JsonObject`.

| Screen | Request | Payload |
| --- | --- | --- |
| Browse | `GET /api/series?limit=&offset=&sort=` | JSON list + `meta.has_more` |
| Search | `GET /api/search?q=` | JSON list |
| Series | `GET /comics/<slug>` | `DescriptionModal` + `ChapterListReact` islands |
| Chapter | `GET /comics/<slug>/chapter/<n>` | `ChapterReader` island (`pages[]`) |
| Images | `https://cdn.asurascans.com/.../*.webp` | raw `image/webp` |

The `public_url` in API results carries the constant `-a2cee785` suffix, and that suffixed
slug is what `/comics/...` routes expect; the client keeps it verbatim.

```mermaid
flowchart LR
    browse["Browse / Search\n/api/series · /api/search"] --> summary[SeriesSummary]
    summary --> series["Series page\n/comics/slug-a2cee785"]
    series -->|DescriptionModal| meta[Series metadata]
    series -->|ChapterListReact| chapters[Full chapter list]
    chapters -->|enqueue| worker[DownloadChapterWorker]
    worker --> chapterPage["Chapter page\n/comics/.../chapter/n"]
    chapterPage -->|ChapterReader.pages| files[(files/chapters/id/n/0000.webp)]
    files --> reader[Reader offline]
    chapterPage --> readerOnline[Reader online]
```

## The reader

Asura delivers a whole chapter page as one tall WebP (typically 900 × 16000). Drawing that
as a single bitmap asks the GPU for a texture taller than most devices allow — Android
emulators cap at 8192 px and simply render nothing, and even where it "works" the decode
costs ~57 MB of ARGB. The reader instead:

1. Downloads the page file (from `files/chapters/...` when offline, otherwise into
   `cacheDir/online/...` so a re-read is instant).
2. Splits it into 2048-px slices with `BitmapRegionDecoder`, which only decodes the rows
   that are asked for.
3. Stacks the slices full-width in a `LazyColumn`, reserving each slice's height from the
   page aspect ratio so scrolling does not jump.
4. Keeps recently decoded slices in a 48 MB `LruCache`.

Reading position is stored as a pixel offset rather than a page index, because one page is
several screens tall; the offset is bucketed to 128 px so a fling does not write to SQLite
on every frame.

## Storage

- SQLite (`asura-library.db`, hand-written `SQLiteOpenHelper`, no Room): `series`,
  `chapters` (download state + progress + page metadata), `progress` (last chapter read
  and the scroll offset within it).
- Images live under `files/chapters/<seriesId>/<chapterNumber>/0000.webp`. A chapter is
  only marked downloaded once every page has landed.
- Page dimensions are stored alongside the download so the reader can reserve each strip's
  height before the bitmap decodes.

## Scope and limitations

- Personal offline reading only, no redistribution.
- Early-access (`is_premium`) chapters are locked server-side and skipped by "download all".
- The catalog API's `page` parameter barely works; the client pages with `offset`/`limit`
  and de-duplicates by id, and treats "no new rows" as the end of the list.
- No account features, so nothing that requires a logged-in session (bookmarks, comments,
  premium unlock) is exposed.

## Layout

```
app/src/main/java/app/asura/reader/
  data/remote/        Astro island decoder, HTTP client, models
  data/local/         SQLite schema and store
  data/reader/        page tiler (region decoder + tile cache)
  data/update/        GitHub releases OTA checker, downloader and worker
  data/work/          WorkManager chapter downloader and queue helpers
  data/               repository + manual DI graph
  ui/library|browse|series|reader|downloads
  ui/common|theme
app/src/test/         JVM tests for the parser, page codec, tiler and updater
.github/workflows/    CI (ci.yml) and signed release (release.yml)
docs/releasing.md     release workflow, signing secrets, OTA flow
```
