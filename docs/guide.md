[Hz Monitor](../README.md) / User guide

# Using Hz Monitor

The app is in Portuguese. The names in bold match the controls on screen.

## Keep the reading in the status bar

1. Open **Monitor** and turn on **Mostrar Hz na barra de status**.
2. Allow notifications if Android asks. The indicator uses the **Monitor de frequência** notification channel.
3. For quicker access, go to **Ajustes → Painel rápido** and add the tile. You can also look for Hz Monitor in the Quick Settings editor.

For a value like 59.94 Hz, the status bar shows **Hz**. Pull down the notification shade to see the decimal reading. If the icon disappears, check **Ajustes → Permissões → Notificações** and your system’s status bar icon settings.

Under **Ajustes → Aparência**, choose a theme, palette, and app font. **Fonte do indicador** changes the digits in the status bar independently.

## Read the history

Tap **Histórico** below the session statistics to open the 60-second chart. Gaps mark periods without a reading. Those periods do not count toward the average. Use the reset button next to **Estatísticas da sessão** to begin a new comparison.

The app reads `Display.getRefreshRate()` for the default display. Android may report a rate specific to the calling process. This reading cannot tell you a game’s frame rate or every physical refresh cycle of a variable-rate panel.

## Set a refresh rate

Start Shizuku and authorize Hz Monitor under **Ajustes → Permissões → Shizuku**. Open **Controle**. The requested limits apply across the device.

| Choose | Effect |
| --- | --- |
| **Adaptativo** | Android can vary the rate up to the highest available value at the current resolution. |
| A rate such as **60 Hz** | Requests the same minimum and maximum. |
| **Intervalo manual** | Sets the lower and upper limits independently. |
| **Restaurar configuração anterior** | Restores the values saved before the first manual change, when available. |

**Limites não confirmados** means the app could not verify the current limits. Check the Shizuku connection before changing them again. The gauge on **Monitor** shows the rate Android reports, which can differ from the requested value.

## Use a different rate for one app

This feature is experimental. It requires Shizuku and Usage Access so Hz Monitor can identify the foreground app.

1. Enable the status bar monitor. In **Ajustes → Permissões**, grant **Acesso ao uso**.
2. Open **Controle → Perfis por aplicativo**. Search by app name or package.
3. Choose **Taxa fixa**, **Adaptativo**, or **Intervalo**, then tap **Salvar**.
4. Turn on **Ativar perfis**. Profiles run while the monitor is active.

## Resolution and density

Open **Controle → Resolução e densidade**. Use **Salvar sem aplicar** to store a preset without changing the display.

> [!WARNING]
> **Testar configuração** changes the entire system, including the size of the controls you need to undo the change. Keep Shizuku running throughout the test.

Tap **Manter** within 20 seconds to keep the change or **Reverter agora** to undo it immediately. If time runs out, the Shizuku service attempts to restore the previous values. Recovery depends on that process remaining available.

## Screen examples

<p align="center">
  <img src="images/rates.png" width="31%" alt="Adaptive mode and available rates from 10 to 144 Hz on a narrow screen">
  <img src="images/appearance.png" width="31%" alt="Theme, font, and color palette controls">
  <img src="images/resolution.png" width="31%" alt="Resolution and density editor with separate test and save actions">
</p>

These screenshots come from the Android emulator. The rate and resolution examples use test values. The options on your device depend on the display modes Android exposes.
