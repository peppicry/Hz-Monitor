// Adapted for Hz Monitor from peppicry/Spectra (7eacff5), Apache-2.0.
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp

import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.rodrigo.hzmonitor.BuildConfig
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.model.DiagnosticState
import dev.rodrigo.hzmonitor.settings.*

internal val Facet.title get() = when (this) {
    Facet.PALETTE -> R.string.appearance
    Facet.GENERAL -> R.string.x_general
    Facet.ACCESS -> R.string.permissions
    Facet.DISPLAY -> R.string.resolution_density
    Facet.STATUS -> R.string.x_status
    Facet.MONITOR -> R.string.x_monitor
    Facet.UPDATES -> R.string.updates
    Facet.PROFILES -> R.string.app_profiles
    Facet.ABOUT -> R.string.x_about
}

internal val Facet.icon get() = when (this) {
    Facet.PALETTE -> R.drawable.ex_palette
    Facet.GENERAL -> R.drawable.ic_hz_control
    Facet.ACCESS -> R.drawable.ex_shield
    Facet.DISPLAY -> R.drawable.sym_aspect_ratio
    Facet.STATUS -> R.drawable.ex_visibility
    Facet.MONITOR -> R.drawable.ic_hz_monitor
    Facet.UPDATES -> R.drawable.ex_file_download
    Facet.PROFILES -> R.drawable.sym_apps
    Facet.ABOUT -> R.drawable.ex_info
}

@Composable
fun SettingsScreen(settings: AppSettings, permissions: DiagnosticState,
                   update: ((AppSettings) -> AppSettings) -> Unit,
                   openNotifications: () -> Unit, openBattery: () -> Unit,
                   addTile: () -> Unit, modifier: Modifier = Modifier, tileAdded: Boolean? = null,
                   control: RefreshRateControlState = RefreshRateControlState(),
                   usageGranted: Boolean = false, openUsage: () -> Unit = {},
                   onShizuku: () -> Unit = {}, refreshShizuku: () -> Unit = {},
                   scrollToPermissions: Boolean = false, onPermissionsShown: () -> Unit = {},
                   scrollToUpdates: Boolean = false, onUpdatesShown: () -> Unit = {}) {
    val permissionsKnown = permissions.checkedAtMillis != null && permissions.error == null
    val notifications = when {
        !permissionsKnown -> AccessStatus.UNKNOWN
        permissions.canShowNotification -> AccessStatus.ALLOWED
        else -> AccessStatus.BLOCKED
    }
    val battery = when {
        !permissionsKnown -> AccessStatus.UNKNOWN
        permissions.backgroundRestricted -> AccessStatus.ATTENTION
        permissions.ignoringBatteryOptimizations -> AccessStatus.ALLOWED
        else -> AccessStatus.NORMAL
    }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val supportsDynamic = remember(context, configuration) { systemPalette(context, false) != null }
    val language = AppLanguage.names[AppLanguage.selected(context)] ?: stringResource(R.string.follow_system)
    val version by remember(context) { context.appGraph.updates.state.map { it.release?.version }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = null)
    var detail by rememberSaveable { mutableStateOf<Facet?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(scrollToPermissions, scrollToUpdates) {
        if (scrollToUpdates) { detail = Facet.UPDATES; onUpdatesShown() }
        else if (scrollToPermissions) { detail = Facet.ACCESS; onPermissionsShown() }
    }
    val theme = stringResource(settings.theme.labelRes)
    BoxWithConstraints(modifier) {
        val width = maxWidth - 32.dp
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val pairs = width >= 282.dp * scale
        val columns = if (width >= 630.dp * scale) 4 else if (pairs) 2 else 1
        LazyColumn(Modifier.fillMaxSize().testTag("expressiveSettings"), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item("shortcuts") {
                Heading(stringResource(R.string.x_shortcuts), Modifier.padding(start = 5.dp, bottom = 10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (start in 0..3 step columns) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (i in start until start + columns) {
                                val m = Modifier.weight(1f).fillMaxHeight()
                                when (i) {
                                    0 -> ThemeShortcut(ThemeMode.entries.map { it.labelRes }, settings.theme, theme, m) { mode ->
                                        update { it.copy(theme = mode) }
                                    }
                                    1 -> Shortcut(R.drawable.ex_dynamic, R.string.x_dynamic,
                                        settings.palette == ColorPalette.DYNAMIC && supportsDynamic,
                                        m.testTag("quick_dynamic"), enabled = supportsDynamic) {
                                        update { it.selectPalette(if (it.palette == ColorPalette.DYNAMIC)
                                            it.manualPalette else ColorPalette.DYNAMIC) }
                                    }
                                    2 -> Shortcut(R.drawable.ex_motion, R.string.x_motion, settings.motion,
                                        m.testTag("quick_motion")) { update { it.copy(motion = !it.motion) } }
                                    3 -> Shortcut(R.drawable.ex_haptic, R.string.x_haptic, settings.haptics,
                                        m.testTag("quick_haptic")) { update { it.copy(haptics = !it.haptics) } }
                                }
                            }
                        }
                    }
                }
            }
            @Composable fun tile(f: Facet, m: Modifier, wide: Boolean) {
                val note = when (f) {
                    Facet.PALETTE -> stringResource(R.string.x_color_font)
                    Facet.GENERAL -> language
                    Facet.ACCESS -> stringResource(when (notifications) {
                        AccessStatus.UNKNOWN -> R.string.check_failed
                        AccessStatus.ALLOWED -> R.string.x_allowed
                        else -> R.string.x_blocked
                    })
                    Facet.STATUS -> stringResource(R.string.x_indicator, settings.statusBarFont.displayName())
                    Facet.MONITOR -> stringResource(if (settings.autoStart) R.string.x_auto_resume else R.string.x_manual)
                    Facet.UPDATES -> version?.let { stringResource(R.string.x_new, it) } ?: BuildConfig.VERSION_NAME
                    Facet.ABOUT -> stringResource(R.string.app_name)
                    else -> null
                }
                SettingsTile(f, m, note, wide, colorPreview = width >= 328.dp) { detail = f }
            }
            fun pair(a: Facet, b: Facet) {
                item(a.name) {
                    if (pairs) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tile(a, Modifier.weight(1f).fillMaxHeight(), false)
                        tile(b, Modifier.weight(1f).fillMaxHeight(), false)
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tile(a, Modifier.fillMaxWidth(), true)
                        tile(b, Modifier.fillMaxWidth(), true)
                    }
                }
            }
            item("appearance") { tile(Facet.PALETTE, Modifier.fillMaxWidth().padding(top = 8.dp), true) }
            pair(Facet.GENERAL, Facet.ACCESS)
            item("status") { tile(Facet.STATUS, Modifier.fillMaxWidth(), true) }
            pair(Facet.MONITOR, Facet.UPDATES)
            item("about") { tile(Facet.ABOUT, Modifier.fillMaxWidth(), true) }
        }
    }

    detail?.let { facet ->
        val close = { detail = null }
        HzSheet(facet, onDismissRequest = close) {
            Column(Modifier.fillMaxWidth().testTag("sheet_" + facet.name).padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FacetTitle(stringResource(facet.title), facet, facet.icon, Modifier.weight(1f))
                    IconButton(onClick = close, modifier = Modifier.testTag("close_category")) {
                        HzIcon(R.drawable.sym_close, description = stringResource(R.string.close))
                    }
                }
                Column(Modifier.testTag("category_content").verticalScroll(rememberScrollState())
                    .fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (facet) {
                        Facet.PALETTE -> AppearanceControls(settings, update)
                        Facet.GENERAL -> {
                            LanguagePicker()
                            val (label, state) = when (tileAdded) {
                                true -> stringResource(R.string.tile_added) to AccessStatus.ALLOWED
                                false -> stringResource(R.string.tile_add) to AccessStatus.ADD
                                null -> stringResource(R.string.tile_check) to AccessStatus.UNKNOWN
                            }
                            SettingsAction(stringResource(R.string.quick_settings), label, {
                                close()
                                addTile()
                            }, state)
                        }
                        Facet.ACCESS -> PermissionControls(control, permissions, usageGranted, notifications, battery,
                            openNotifications, openBattery, openUsage, onShizuku, refreshShizuku)
                        Facet.STATUS -> {
                            StatusBarFontPicker(settings.statusBarFont) { font -> update { it.copy(statusBarFont = font) } }
                            SettingsAction(stringResource(R.string.notifications), stringResource(
                                if (!permissionsKnown) R.string.check_failed else if (permissions.canShowNotification)
                                    R.string.notifications_allowed else if (permissions.channelImportance == 0)
                                    R.string.channel_blocked else R.string.blocked), openNotifications, notifications)
                        }
                        Facet.MONITOR -> {
                            ToggleRow(stringResource(R.string.resume_auto), stringResource(R.string.resume_hint), settings.autoStart,
                                { value -> update { it.copy(autoStart = value) } })
                            ToggleRow(stringResource(R.string.show_changes), "", settings.showHistory,
                                { value -> update { it.copy(showHistory = value) } })
                        }
                        Facet.UPDATES -> UpdatePanel()
                        Facet.ABOUT -> {
                            HzControlTitle()
                            Text(stringResource(R.string.x_version, BuildConfig.VERSION_NAME), color = cs.primary)
                            for (id in listOf(R.string.x_about_text, R.string.x_stat_note, R.string.x_history_note)) {
                                Text(stringResource(id), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.PermissionControls(control: RefreshRateControlState, permissions: DiagnosticState,
    usageGranted: Boolean, notifications: AccessStatus, battery: AccessStatus, openNotifications: () -> Unit,
    openBattery: () -> Unit, openUsage: () -> Unit, onShizuku: () -> Unit, refreshShizuku: () -> Unit) {
    val permissionsKnown = notifications != AccessStatus.UNKNOWN
    SettingsAction(stringResource(R.string.notifications), when {
        !permissionsKnown -> stringResource(R.string.check_failed)
        permissions.canShowNotification -> stringResource(R.string.notifications_allowed)
        permissions.channelImportance == 0 -> stringResource(R.string.channel_blocked)
        else -> stringResource(R.string.blocked)
    }, openNotifications, notifications)
    SettingsAction(stringResource(R.string.battery), when (battery) {
        AccessStatus.UNKNOWN -> stringResource(R.string.check_failed)
        AccessStatus.ATTENTION -> stringResource(R.string.background_restricted)
        AccessStatus.ALLOWED -> stringResource(R.string.unrestricted)
        else -> stringResource(R.string.optimized)
    }, openBattery, battery)
    SettingsAction(stringResource(R.string.usage_access), if (usageGranted) stringResource(R.string.allowed) else stringResource(R.string.profiles_required),
        openUsage, if (usageGranted) AccessStatus.ALLOWED else AccessStatus.PENDING)
    ShizukuPermission(control, onShizuku, refreshShizuku)
}

@Composable
private fun AppearanceControls(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    Heading(stringResource(R.string.x_theme))
    ChoiceGrid(ThemeMode.entries.map { theme ->
        Choice(stringResource(theme.labelRes), settings.theme == theme, tag = "theme_" + theme.name) {
            update { it.copy(theme = theme) }
        }
    }, segmented = true)
    Heading(stringResource(R.string.font_app))
    ChoiceGrid(AppFont.entries.map { font ->
        Choice(stringResource(font.labelRes), settings.appFont == font, tag = "font_" + font.name) {
            update { it.copy(appFont = font) }
        }
    }, segmented = true)
    Heading(stringResource(R.string.colors))
    PalettePicker(settings.palette, settings.theme) { palette -> update { it.selectPalette(palette) } }
    StatusBarFontPicker(settings.statusBarFont) { font -> update { it.copy(statusBarFont = font) } }
}

@Composable
private fun ThemeShortcut(themes: List<Int>, selected: ThemeMode, text: String, modifier: Modifier,
                          pick: (ThemeMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Shortcut(R.drawable.ex_contrast,R.string.x_theme,selected != ThemeMode.SYSTEM,Modifier.fillMaxSize().testTag("quick_theme"),
            state=text) { open=true }
        HzMenu(open,{open=false},Facet.PALETTE) {
            themes.forEachIndexed { index, label ->
                val current = selected.ordinal == index
                HzItem(text={ Text(stringResource(label)) },modifier=Modifier.testTag("quick_theme_"+ThemeMode.entries[index].name),chosen=current,leadingIcon={ ThemeMark(index) },
                    trailingIcon=if (current) ({ HzIcon(R.drawable.sym_check,tint=cs.primary) }) else null,
                    onClick={ open=false; pick(ThemeMode.entries[index]) })
            }
        }
    }
}

@Composable
private fun Shortcut(icon: Int, title: Int, active: Boolean, modifier: Modifier, enabled: Boolean=true,
                     state: String?=null, click: () -> Unit) {
    val context = remember { MutableInteractionSource() }
    val pulse = feedback()
    val pressed by context.collectIsPressedAsState()
    val motion = LocalOptions.current.motion
    val scheme = MaterialTheme.motionScheme
    val radius by animateDpAsState(if (active) 36.dp else 20.dp,
        if (motion) scheme.fastSpatialSpec() else snap(),label="toggle corners")
    val paint = if (motion) scheme.fastEffectsSpec<Color>() else snap()
    val fill by animateColorAsState(if (active) cs.primary else cs.surfaceContainerHigh,paint,label="toggle fill")
    val ink by animateColorAsState(if (active) cs.onPrimary else cs.onSurface,paint,label="toggle text")
    val scale by animateFloatAsState(if (pressed) .82f else if (active) 1.06f else 1f,
        if (motion) scheme.fastSpatialSpec() else snap(),label="shortcut")
    val onClick = { pulse(); click() }
    val behavior = if (state!=null) Modifier.clickable(context,ripple(),role=Role.Button,onClick=onClick)
        else Modifier.toggleable(active,context,ripple(),enabled,Role.Switch) { onClick() }
    val enlarged = LocalDensity.current.fontScale > 1.15f
    Row(modifier.heightIn(min=76.dp).pressMotion(context).clip(RoundedCornerShape(radius))
        .background(fill).then(behavior).padding(horizontal=if (enlarged) 11.dp else 15.dp,vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(if (enlarged) 6.dp else 10.dp)) {
        HzIcon(icon,tint=if (enabled) ink else cs.onSurfaceVariant,
            modifier=Modifier.graphicsLayer { scaleX=scale; scaleY=scale })
        Column(Modifier.weight(1f)) {
            Text(stringResource(title),style=MaterialTheme.typography.titleSmall,color=if (enabled) ink else cs.onSurfaceVariant)
            val note = state ?: stringResource(when {
                !enabled -> R.string.x_system_missing
                title==R.string.x_haptic -> if (active) R.string.x_on else R.string.x_off
                active -> R.string.x_yes
                else -> R.string.x_no
            })
            Text(note,style=detailStyle.copy(lineBreak=LineBreak.Heading),
                color=legible(ink.copy(alpha=.78f).compositeOver(fill),fill))
        }
    }
}

@Composable
internal fun SettingsTile(facet: Facet, modifier: Modifier, note: String?, wide: Boolean,
                         title: String = stringResource(facet.title), mark: Int = facet.icon, colorPreview: Boolean = false,
                         click: () -> Unit) {
    val palette = tones(facet)
    val pulse = feedback()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val largeText = LocalDensity.current.fontScale > 1.15f
    Box(modifier.pressMotion(interaction).clip(RoundedCornerShape(28.dp)).background(palette.surface)
        .testTag(when (facet) {
            Facet.DISPLAY -> "open_screen_configuration"
            Facet.PROFILES -> "open_app_profiles"
            else -> "category_" + facet.name
        })
        .clickable(interaction,ripple(),role=Role.Button) { pulse(); click() }) {
        CornerMark(facet, palette.accent, wide)
        val icon: @Composable () -> Unit = {
            Box(Modifier.size(if (wide) 48.dp else 42.dp)
                .facetBackground(facet,palette.accent,!pressed),contentAlignment=Alignment.Center) {
                HzIcon(mark,tint=ink(palette.accent))
            }
        }
        val label: @Composable () -> Unit = {
            Text(title,color=palette.text,style=if (wide && !largeText) MaterialTheme.typography.titleLarge
                else MaterialTheme.typography.titleMedium,
                minLines = if (!wide && (facet == Facet.PROFILES || facet == Facet.DISPLAY)) 2 else 1)
            if (note!=null) Text(note,Modifier.padding(top=2.dp),color=palette.detail,style=detailStyle)
        }
        if (wide) Row(Modifier.fillMaxWidth().padding(18.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            icon()
            Column(Modifier.weight(1f)) { label() }
            if (facet == Facet.PALETTE && !largeText && colorPreview)
                Row(horizontalArrangement=Arrangement.spacedBy((-6).dp)) {
                    for (color in listOf(cs.primary,tones(Facet.ACCESS).accent,tones(Facet.STATUS).accent))
                        Box(Modifier.size(24.dp).background(color,CircleShape).border(2.dp,palette.surface,CircleShape))
                }
            else if (!largeText) HzIcon(R.drawable.sym_keyboard_arrow_right,tint=palette.text)
        } else Column(Modifier.fillMaxWidth().padding(16.dp)) {
            icon()
            Spacer(Modifier.height(12.dp))
            label()
        }
    }
}
