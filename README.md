<div align="center">

<img src="docs/logo.svg" width="84" height="84" alt="Asura Reader icon" />

# Asura Reader

Native Android reader for [Asura Scans](https://asurascans.com) — built with Kotlin & Jetpack Compose.

<p>
  <a href="https://github.com/japhethLG/asura-reader/releases/latest">
    <img src="https://img.shields.io/github/v/release/japhethLG/asura-reader?style=flat-square&label=release&color=913FE2" alt="Latest release" />
  </a>
  <img src="https://img.shields.io/badge/Android-9.0%2B-1E182B?style=flat-square&labelColor=13111A&color=3DDC84" alt="Android 9+" />
  <img src="https://img.shields.io/badge/ABI-arm64%20%7C%20armv7-1E182B?style=flat-square&labelColor=13111A&color=A78BFA" alt="ARM64 / ARMv7" />
  <img src="https://img.shields.io/badge/Kotlin-Compose-1E182B?style=flat-square&labelColor=13111A&color=7F52FF" alt="Kotlin & Jetpack Compose" />
</p>

<p>
  <a href="#features">Features</a> &nbsp;·&nbsp;
  <a href="#smart-auto-scroll--gaze-pause">Smart Scroll</a> &nbsp;·&nbsp;
  <a href="#install">Install</a> &nbsp;·&nbsp;
  <a href="#privacy">Privacy</a> &nbsp;·&nbsp;
  <a href="#build">Build</a>
</p>

</div>

---

## Features

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Reader</h3>
      <ul>
        <li><b>Webtoon</b> (tiled long-strip), <b>Paged LTR</b>, and <b>Manga RTL</b> modes</li>
        <li>Progressive first-panel loading &amp; next-chapter preloading</li>
        <li>Live read-percentage tracking &amp; auto-hiding controls</li>
        <li>Pinch zoom, volume-key &amp; tap-zone navigation</li>
        <li>Warm / Sepia / Night filters, dimmer, brightness, width &amp; margin crop</li>
        <li>Panel save/share and Incognito mode</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Library &amp; Offline</h3>
      <ul>
        <li>Home feed, collapsible Browse filters, Search &amp; Series details</li>
        <li>Background foreground-service downloads grouped by series</li>
        <li>Adaptive update checks, Wi-Fi rules &amp; auto-download</li>
        <li>Auto-cleanup of read chapters &amp; offline storage stats</li>
        <li><b>Continue Reading</b> home widget &amp; deep links</li>
        <li>JSON backup/restore &amp; SHA-256 verified OTA updates</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Account &amp; Community</h3>
      <ul>
        <li>Two-way sync for bookmarks, reading statuses &amp; history</li>
        <li>Notifications inbox with persistent read/delete state</li>
        <li>Comments with rich text, spoilers, images/GIFs &amp; nested replies</li>
        <li>Direct messages, friends, public profiles &amp; <i>For You</i> feed</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Tokens &amp; Early Access</h3>
      <ul>
        <li>Automatic daily free token claiming</li>
        <li>In-app Early Access unlocking with live countdowns</li>
        <li>Token balance tracking &amp; instant access check for unlocked chapters</li>
        <li>Background permissions card for battery, alerts &amp; updates</li>
      </ul>
    </td>
  </tr>
</table>

---

## Smart Auto-Scroll & Gaze Pause

Text-aware auto-scroll runs **offline on-device** using ML Kit text recognition and 32-band blank-gutter analysis, paired with native display refresh-rate (60/90/120Hz) sub-pixel scrolling.

| State | Behavior | Configurable |
| :--- | :--- | :--- |
| **`Skip`** | Accelerates through blank and fade gutters | `1.0x – 4.0x` |
| **`Art`** | Glides across artwork and SFX-only panels | `0.5x – 2.5x` |
| **`Light`** | Moderate pace for short speech bubbles | `0.4x – 1.5x` |
| **`Read`** | Slows down for dense dialogue | `0.15x – 1.0x` |
| **`Hold`** | Instant pause while touching the screen | Toggle |
| **`Away`** | Pauses automatically when looking away or eyes closed | Opt-in |

- **Reading Focus Zone:** Independent top & bottom border sliders (`0%–45%`) with live preview and optional dashed guide lines so speed only reacts inside your reading band.
- **Tuning:** Transition easing (`Snappy` / `Balanced` / `Gentle`) and giant/vertical SFX discounting.
- **Dual Gaze Engines (Opt-In):** Switch between **ML Kit (Head)** for lightest battery use and **MediaPipe (Eyes)** (478-landmark iris & blendshapes) to also detect eye glances with a still head — with configurable away delay, head/eye tolerance, scan rate (`Fast` / `Balanced` / `Eco`), dark-room fallback, and automatic low-battery camera shutoff.

---

## Install

1. Download **`AsuraReader.apk`** from [Releases](https://github.com/japhethLG/asura-reader/releases/latest) (Android 9.0+, `arm64-v8a` / `armeabi-v7a`).
2. Install the APK. Release builds check for updates automatically, download in the background, verify SHA-256, and notify when ready to install.
3. For uninterrupted background downloads and update checks, open **Settings → Background Activity & Permissions** to grant unrestricted battery and notifications.

---

## Privacy

- **Offline ML:** OCR and gaze detection run locally on your device. Camera frames are never stored or sent off-device.
- **On-Demand Camera:** Camera permission is only requested if you enable Gaze Pause, and the front camera releases immediately when auto-scroll pauses, stops, or leaves the reader.

---

## Build

<details>
<summary><b>Build from source &amp; tech stack</b></summary>

Requires **JDK 17** and **Android SDK (API 36)**.

```bash
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest   # JVM unit tests
./gradlew :app:lintVitalRelease    # Release lint
```

**Stack:** Kotlin · Jetpack Compose · Material 3 · WorkManager · Coil · OkHttp · SQLite · ML Kit · MediaPipe Tasks Vision · CameraX

For release signing and GitHub Actions OTA publishing, see [docs/releasing.md](docs/releasing.md).

</details>

---

<div align="center">
  <sub>Personal offline reader · Not affiliated with Asura Scans</sub>
</div>
