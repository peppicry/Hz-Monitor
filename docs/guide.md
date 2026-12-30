[Hz Monitor](../README.md) / User guide

# Using Hz Monitor

Under **Settings → App language**, choose **System language**, **English**, **Deutsch**, or **Português**. The steps below use the English labels. In German, look for **Einstellungen → App-Sprache**. In Portuguese, use **Ajustes → Idioma do app**.

## Updates

Version 1.6.0 has no built-in updater. To switch to 1.7.0, install the [signed APK](https://github.com/peppicry/Hz-Monitor/releases/download/v1.7.0/Hz-Monitor-1.7.0.apk) over your existing copy. Android checks that the package and signing key match. If Android refuses an update, check where you installed the app before removing anything.

Hz Monitor checks the public GitHub release feed when you first open it and schedules a daily check. Android can delay checks while offline or to conserve power. To stop automatic requests, turn off **Settings → Updates → Check automatically**. **Check for updates** works independently.

1. Tap the update notification or open **Settings → Updates**. Update alerts have a separate notification channel from the status bar monitor.
2. Tap **Download update**. The app checks the download size and SHA-256 digest, then compares the package, version, and signing certificate with the installed app.
3. If prompted, allow installs from Hz Monitor in Android settings. Return to the app, tap **Install update**, and confirm in the Android installer.

The monitor works offline. Update checks and downloads connect directly to GitHub. Hz Monitor sends no display readings, app profiles, or list of installed apps with those requests.

## Keep the reading in the status bar

1. Open **Monitor** and turn on **Show Hz in the status bar**.
2. Allow notifications if Android asks. The indicator uses the **Refresh rate monitor** notification channel.
3. For quicker access, go to **Settings → Quick Settings** and add the tile. You can also look for Hz Monitor in the Quick Settings editor.

For a value like 59.94 Hz, the status bar shows **Hz**. Pull down the notification shade to see the decimal reading. If the icon disappears, check **Settings → Permissions → Notifications** and your system’s status bar icon settings.

Under **Settings → Appearance**, choose a theme, palette, and app font. **Indicator font** changes the digits in the status bar independently.

## Read the history

Tap **History** below the session statistics to open the 60-second chart. Gaps mark periods without a reading. Those periods do not count toward the average. Use the reset button next to **Session statistics** to begin a new comparison.

The app reads `Display.getRefreshRate()` for the default display. Android may report a rate specific to the calling process. This reading cannot tell you a game’s frame rate or every physical refresh cycle of a variable-rate panel.

## Set a refresh rate

Start Shizuku and authorize Hz Monitor under **Settings → Permissions → Shizuku**. Open **Control**. The requested limits apply across the device.

| Choose | Effect |
| --- | --- |
| **Adaptive** | Android can vary the rate up to the highest available value at the current resolution. |
| A rate such as **60 Hz** | Requests the same minimum and maximum. |
| **Manual range** | Sets the lower and upper limits independently. |
| **Restore previous settings** | Restores the values saved before the first manual change, when available. |

**Limits unconfirmed** means the app could not verify the current limits. Check the Shizuku connection before changing them again. The gauge on **Monitor** shows the rate Android reports, which can differ from the requested value.

## Use a different rate for one app

This feature is experimental. It requires Shizuku and Usage Access so Hz Monitor can identify the foreground app.

1. Enable the status bar monitor. In **Settings → Permissions**, grant **Usage access**.
2. Open **Control → App profiles**. Search by app name or package.
3. Choose **Fixed rate**, **Adaptive**, or **Range**, then tap **Save**.
4. Turn on **Enable profiles**. Profiles run while the monitor is active.

## Resolution and density

Open **Control → Resolution and density**. Use **Save without applying** to store a preset without changing the display.

> [!WARNING]
> **Test settings** changes the entire system, including the size of the controls you need to undo the change. Keep Shizuku running throughout the test.

Tap **Keep** within 20 seconds to keep the change or **Revert now** to undo it immediately. If time runs out, the Shizuku service attempts to restore the previous values. Recovery depends on that process remaining available.

## Screen examples

<p align="center">
  <img src="images/rates.png" width="31%" alt="Adaptive mode and available rates from 10 to 144 Hz on a narrow screen">
  <img src="images/appearance.png" width="31%" alt="Theme, font, and color palette controls">
  <img src="images/resolution.png" width="31%" alt="Resolution and density editor with separate test and save actions">
</p>

These screenshots come from the Android emulator. The rate and resolution examples use test values. The options on your device depend on the display modes Android exposes.
