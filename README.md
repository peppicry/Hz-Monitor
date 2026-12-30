<p align="center">
  <img src="app/src/main/res/drawable-nodpi/app_brand.png" width="80" height="80" alt="">
</p>

<h1 align="center">Hz Monitor</h1>

<p align="center">
  See how your screen’s refresh rate changes as you scroll, pause, and switch apps.
</p>

<p align="center">
  <strong><a href="https://github.com/peppicry/Hz-Monitor/releases/download/v1.7.0/Hz-Monitor-1.7.0.apk">Download APK</a></strong>
  &nbsp; · &nbsp;
  <a href="https://github.com/peppicry/Hz-Monitor/releases/tag/v1.7.0">Release notes</a>
  &nbsp; · &nbsp;
  <a href="docs/guide.md">User guide</a>
  &nbsp; · &nbsp;
  <a href="docs/build.md">Build from source</a>
</p>

<p align="center">
  <img src="docs/images/monitor.png" width="31%" alt="Monitor showing 60 Hz and session statistics in dark mode">
  <img src="docs/images/preferences.png" width="31%" alt="Preferences with the app language set to follow Android">
  <img src="docs/images/indicator.png" width="31%" alt="Status bar font picker showing five previews of 120 Hz">
</p>

<p align="center"><sub>Version 1.7.0 &nbsp; · &nbsp; Android 8.0+ &nbsp; · &nbsp; English · Deutsch · Português</sub></p>

## Reading the number

Hz Monitor shows the refresh rate Android reports for the main display. A game can draw 45 frames per second while Android reports 90 Hz. In that case, the gauge reads **90 Hz**.

Turn on **Show Hz in the status bar** to keep the reading visible in other apps. You can start and stop the indicator from Quick Settings. Monitoring works without Shizuku.

The chart covers the last **60 seconds**. The minimum, average, and maximum cover the whole session. The average accounts for time spent at each rate, so 45 seconds at 60 Hz and 15 seconds at 120 Hz give an average of **75 Hz**.

## Display controls

With Shizuku running and authorized, open **Control** to request a fixed rate, let Android choose up to a ceiling, or set a minimum and maximum. The available rates depend on the current display resolution. Android can still adjust the rate to conserve power.

### Experimental features

- **App profiles** apply a different range when a selected app comes to the foreground. They require Usage Access and an active monitor.
- **Resolution and density** presets can be saved without applying them. Testing a preset changes the whole system. [Read about the 20-second confirmation window](docs/guide.md#resolution-and-density) before trying one.

## Languages and updates

Hz Monitor follows your device language. Choose English, German, or Portuguese in **Settings → App language**.

**Settings → Updates** checks GitHub for new releases. You can turn off daily checks and check manually instead. Downloads start only when you tap **Download update**. Hz Monitor verifies the APK before handing it to Android for confirmation. [How updates work](docs/guide.md#updates)

## Project

Hz Monitor uses Kotlin and Jetpack Compose. See the [build guide](docs/build.md) for local builds, tests, and signature verification.

## License

The original code of Hz Monitor is licensed under the [Apache License 2.0](LICENSE).
Third-party components retain their own licenses. See [Material Symbols](app/src/main/assets/material-symbols/), the [bundled typefaces](app/src/main/assets/font-licenses/) and the [Shizuku client SDK](app/src/main/assets/shizuku-sdk/).
