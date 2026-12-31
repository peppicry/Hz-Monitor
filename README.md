<p align="center">
  <img src="app/src/main/res/drawable-nodpi/app_brand.png" width="80" height="80" alt="">
</p>

<h1 align="center">Hz Monitor</h1>

<p align="center">
  Watch your screen’s refresh rate change as you scroll, pause and switch apps.
</p>

<p align="center">
  <strong><a href="https://github.com/peppicry/Hz-Monitor/releases/download/v1.8.1/Hz-Monitor-1.8.1.apk">Download APK</a></strong>
  &nbsp; · &nbsp;
  <a href="https://github.com/peppicry/Hz-Monitor/releases/tag/v1.8.1">Release notes</a>
  &nbsp; · &nbsp;
  <a href="docs/guide.md">User guide</a>
  &nbsp; · &nbsp;
  <a href="docs/build.md">Build from source</a>
</p>

<p align="center">
  <img src="docs/images/monitor.png" width="31%" alt="Monitor showing 60 Hz and session statistics">
  <img src="docs/images/rates.png" width="31%" alt="Control with a confirmed fixed rate of 60 Hz and two manual limits">
  <img src="docs/images/preferences.png" width="31%" alt="Settings shortcuts for theme, dynamic colors, animations and haptics">
</p>

<p align="center"><sub>Version 1.8.1 &nbsp; · &nbsp; Android 8.0+ &nbsp; · &nbsp; English · Deutsch · Português</sub></p>

## What the dial measures

Hz Monitor shows the refresh rate Android reports for the main display. A game can draw 45 frames per second while Android reports 90 Hz. In that case the dial reads **90 Hz**.

Turn on **Show Hz in the status bar** to keep an eye on the reading in other apps. A Quick Settings tile turns the indicator on and off. Monitoring works offline and needs no Shizuku access.

Expand **History** for the last 60 seconds. Session statistics cover the time since you started or reset the session. The average accounts for time at each rate, so 45 seconds at 60 Hz and 15 seconds at 120 Hz give an average of **75 Hz**.

## Display controls

With Shizuku running, authorize Hz Monitor under **Settings → Permissions**. In **Control**, choose **Adaptive**, request a fixed rate or set the minimum and maximum separately. The selected option reflects the limits Android confirmed. The live reading can still vary with power use and app activity.

**App profiles** let you set different limits for individual apps. This experimental feature needs Usage Access and an active monitor.

## Preview a different screen size

<p align="center">
  <img src="docs/images/resolution.png" width="31%" alt="Current and system values with a logical resolution editor">
  <img src="docs/images/preview.png" width="31%" alt="Side-by-side preview comparing two densities at the same resolution">
  <img src="docs/images/presets.png" width="31%" alt="Saved presets and separate actions for restoring previous settings or system defaults">
</p>

Open **Control → Resolution and density**. At a fixed resolution, higher density makes controls larger and leaves less room for content. The preview estimates the difference as you edit. Save a preset for later or compare it with your current settings.

> [!WARNING]
> **Test settings** changes the entire system. Keep Shizuku running and [review the 20-second confirmation window](docs/guide.md#resolution-and-density) before testing.

The screenshots use an Android emulator with sample readings and presets. Your available resolutions and refresh rates depend on the display modes Android reports.

## Languages and updates

Choose a language under **Settings → General → App language**. The app follows Android’s language by default.

**Settings → Updates** checks GitHub for new releases. You can turn off automatic checks. Downloads start only when you tap **Download update**. Hz Monitor verifies the APK before handing it to Android for confirmation. [How updates work](docs/guide.md#updates)

## Project and license

Hz Monitor uses Kotlin and Jetpack Compose. The [build guide](docs/build.md) covers local builds, tests and signature verification.

The original code is licensed under the [Apache License 2.0](LICENSE). The Expressive interface includes components adapted from [Spectra](app/src/main/assets/spectra/NOTICE.txt). Third-party components retain their own licenses. See [Material Symbols](app/src/main/assets/material-symbols/), the [bundled typefaces](app/src/main/assets/font-licenses/) and the [Shizuku client SDK](app/src/main/assets/shizuku-sdk/).
