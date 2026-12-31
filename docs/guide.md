[Hz Monitor](../README.md) / User guide

# Using Hz Monitor

Under **Settings → General → App language**, choose **System language**, **English**, **Deutsch**, or **Português**. The steps below use the English labels. In German, look for **Einstellungen → Allgemein → App-Sprache**. In Portuguese, use **Configurações → Geral → Idioma do app**.

## Updates

If you use 1.7.0 or later, go to **Settings → Updates → Check for updates**. On 1.6.0, install the [signed APK](https://github.com/peppicry/Hz-Monitor/releases/download/v1.8.1/Hz-Monitor-1.8.1.apk) over your existing copy. Android checks that the package and signing key match. If Android refuses an update, check where you installed the app before removing anything.

Hz Monitor checks the public GitHub release feed when you first open it and schedules a daily check. Android can delay checks while offline or to conserve power. To stop automatic requests, turn off **Settings → Updates → Check automatically**. **Check for updates** works independently.

1. Tap the update notification or open **Settings → Updates**. Update alerts have a separate notification channel from the status bar monitor.
2. Tap **Download update**. The app checks the download size and SHA-256 digest, then compares the package, version, and signing certificate with the installed app.
3. If prompted, allow installs from Hz Monitor in Android settings. Return to the app, tap **Install update**, and confirm in the Android installer.

The monitor works offline. Update checks and downloads connect directly to GitHub. Hz Monitor sends no display readings, app profiles, or list of installed apps with those requests.

## Keep the reading in the status bar

1. Open **Monitor** and turn on **Show Hz in the status bar**.
2. Allow notifications if Android asks. The indicator uses the **Refresh rate monitor** notification channel.
3. For quicker access, go to **Settings → General → Quick Settings** and add the tile. You can also look for Hz Monitor in the Quick Settings editor.

For a value like 59.94 Hz, the status bar shows **Hz**. Pull down the notification shade to see the decimal reading. If the icon disappears, check **Settings → Permissions → Notifications** and your system’s status bar icon settings.

Under **Settings → Appearance**, choose a theme, palette, and app font. For the status bar digits, use **Settings → Status bar → Indicator font**. The shortcuts at the top of **Settings** let you switch themes, dynamic colors, animations and haptics.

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

A clock beside a rate means a change is pending. A check mark identifies the confirmed setting. **Limits unconfirmed** means the app could not verify the current limits. Check the Shizuku connection before changing them again. The gauge on **Monitor** shows the rate Android reports, which can differ from the requested value.

## Use a different rate for one app

This feature is experimental. It requires Shizuku and Usage Access so Hz Monitor can identify the foreground app.

1. Enable the status bar monitor. In **Settings → Permissions**, grant **Usage access**.
2. Open **Control → App profiles**. Search by app name or package.
3. Choose **Fixed rate**, **Adaptive**, or **Range**, then tap **Save**.
4. Turn on **Enable profiles**. Profiles run while the monitor is active.

## Resolution and density

Open **Control → Resolution and density**. The top card compares the last reading with the system defaults. Tap the refresh icon to read them again. If Shizuku disconnects, treat the last reading as a reference.

### Edit and preview

1. Turn on the parameters you want to change. Turning one off keeps your entry in the editor and leaves it out of the preset.
2. Choose a size reported by the display or enter the width and height in pixels. The shortcuts use physical modes as a reference. The app changes the logical size Android uses to lay out the interface. **Keep original aspect ratio** calculates the other dimension as you type.
3. Drag the density slider, type a value or hold **+** or **−** for one-dpi steps. The marker shows the default density. Tapping the default value changes the editor only.
4. Compare the two previews. At 1080 × 2340 px, for example, 384 dpi gives an estimated smallest width of 450 dp. At 544 dpi it drops to about 318 dp. The illustrations approximate how much content fits on screen. Individual apps can lay out their controls differently.

### Save a preset

**Save without applying** stores a name, an optional note and the selected parameters. Saving leaves the display unchanged. A density-only preset keeps the resolution in effect when you test it.

Tap a saved preset to load its values into the editor. To change the original, open its menu, choose **Edit** and save your changes. Choose **Duplicate** to keep both versions. The same menu lets you rename, test or delete the preset. **Matches current settings** compares only the parameters in that preset.

### Test or restore

> [!WARNING]
> **Test settings** changes the entire system, including the size of the controls you need to undo the change. Keep Shizuku running throughout the test.

Once Android reports the new values, the 20-second timer starts. Tap **Confirm changes** to keep them or **Revert now** to undo them. If time runs out, the Shizuku service attempts to restore the previous values. Recovery depends on that process remaining available.

- **Revert to previous settings** restores the values saved before the last confirmed change, when available.
- **Restore system defaults** removes both resolution and density overrides after you confirm. Your saved presets stay in the app.

## Screen examples

<p align="center">
  <img src="images/history.png" width="31%" alt="Session statistics and the last minute of refresh rate readings">
  <img src="images/appearance.png" width="31%" alt="Theme, font and color palette controls">
  <img src="images/indicator.png" width="31%" alt="Five status bar fonts using the same sample rate">
</p>

The screenshots use an Android emulator with sample readings. The available rates depend on the display modes Android reports.
