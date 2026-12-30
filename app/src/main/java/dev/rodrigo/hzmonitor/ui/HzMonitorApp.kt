package dev.rodrigo.hzmonitor.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.quicksettings.TilePlacement
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HzMonitorApp(vm: MonitorViewModel = viewModel(), startRequested: Boolean = false, onStartRequestHandled: () -> Unit = {},
                 showUpdates: Boolean = false, onUpdatesShown: () -> Unit = {}) {
    val display by vm.display.collectAsStateWithLifecycle()
    val service by vm.service.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tileAdded by vm.tilePresence.collectAsStateWithLifecycle()
    val diagnostics by vm.diagnostics.collectAsStateWithLifecycle()
    val refreshControl by vm.refreshControl.collectAsStateWithLifecycle()
    val profileEnvironment by vm.profileEnvironment.collectAsStateWithLifecycle()
    val refreshMode by vm.refreshMode.collectAsStateWithLifecycle()
    val displayDetails by vm.displayDetails.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var selectedScreen by rememberSaveable { mutableIntStateOf(0) }
    var profilesOpen by rememberSaveable { mutableStateOf(false) }
    var screenConfigurationOpen by rememberSaveable { mutableStateOf(false) }
    var showPermissions by rememberSaveable { mutableStateOf(false) }
    val screen = selectedScreen.coerceIn(0, 2)
    val screenState = rememberSaveableStateHolder()
    fun openNotifications() {
        try {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        } catch (error: Exception) {
            context.appGraph.log.event("NOTIFICATION_SETTINGS_FAILED", error = error)
            scope.launch { snackbar.showSnackbar(context.getString(R.string.open_permissions_failed)) }
        }
    }
    fun openPermissions() {
        screenConfigurationOpen = false
        profilesOpen = false
        showPermissions = true
        selectedScreen = 2
    }
    var updatesRequested by rememberSaveable { mutableStateOf(false) }
    fun openUpdates() {
        profilesOpen = false
        screenConfigurationOpen = false
        showPermissions = false
        updatesRequested = true
        selectedScreen = 2
    }
    LaunchedEffect(showUpdates) {
        if (showUpdates) {
            openUpdates()
            onUpdatesShown()
        }
    }
    val updates = context.appGraph.updates
    val available by remember(updates) {
        updates.state.map { if (it.automatic) it.release?.version else null }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    var shownVersion by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(available) {
        val version = available ?: return@LaunchedEffect
        if (version != shownVersion && !updates.alertsEnabled() && !screenConfigurationOpen) {
            shownVersion = version
            if (snackbar.showSnackbar(context.getString(R.string.update_available, version),
                actionLabel = context.getString(R.string.update_view), duration = SnackbarDuration.Long)
                == SnackbarResult.ActionPerformed) openUpdates()
        }
    }
    fun requestMonitor() {
        vm.refreshDiagnostics()
        if (vm.diagnostics.value.canShowNotification) vm.start()
        else {
            openPermissions()
            scope.launch { snackbar.showSnackbar(context.getString(R.string.notifications_needed)) }
        }
    }
    val toggle: (Boolean) -> Unit = { enabled -> if (enabled) requestMonitor() else vm.stop() }
    LaunchedEffect(startRequested) {
        if (startRequested) {
            onStartRequestHandled()
            toggle(true)
        }
    }
    fun openSettings(intent: Intent) {
        try { context.startActivity(intent) }
        catch (e: Exception) {
            context.appGraph.log.event("SETTINGS_OPEN_FAILED", intent.action.orEmpty(), e)
            scope.launch { snackbar.showSnackbar(context.getString(R.string.open_settings_failed)) }
        }
    }
    fun openShizuku() {
        val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launch != null) {
            try {
                context.startActivity(launch)
            } catch (e: Exception) {
                context.appGraph.log.event("SHIZUKU_OPEN_FAILED", error = e)
                scope.launch { snackbar.showSnackbar(context.getString(R.string.shizuku_open_failed)) }
            }
        } else {
            scope.launch { snackbar.showSnackbar(context.getString(R.string.shizuku_missing)) }
        }
    }

    fun shizukuAction() {
        when (refreshControl.access) {
            ShizukuAccess.PERMISSION_REQUIRED -> vm.requestShizukuPermission()
            ShizukuAccess.NOT_INSTALLED, ShizukuAccess.ERROR -> vm.refreshAdvancedControls()
            else -> openShizuku()
        }
    }
    fun runAdvanced(action: () -> Unit) {
        if (refreshControl.access == ShizukuAccess.READY) action() else openPermissions()
    }

    LaunchedEffect(screen) {
        vm.refreshDiagnostics()
        if (screen == 1 || screen == 2) vm.refreshAdvancedControls()
    }
    if (screen == 2) LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshProfileAccess() }
    BackHandler(screen != 0) {
        if (screenConfigurationOpen) screenConfigurationOpen = false
        else if (profilesOpen) profilesOpen = false else selectedScreen = 0
    }

    HzTheme(settings) {
        val title = when {
            screen == 1 && screenConfigurationOpen -> stringResource(R.string.resolution_density)
            screen == 1 && profilesOpen -> stringResource(R.string.app_profiles)
            screen == 1 -> stringResource(R.string.display_controls)
            else -> stringResource(R.string.hz_nav_settings)
        }
        val showingControlSubpage = screen == 1 && (profilesOpen || screenConfigurationOpen)

        fun selectScreen(index: Int) {
            profilesOpen = false
            screenConfigurationOpen = false
            showPermissions = false
            selectedScreen = index
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 840.dp || (maxWidth >= 640.dp && maxHeight < 500.dp)
            Scaffold(
                modifier = Modifier.imePadding(),
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    Row(
                        Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)
                            .heightIn(min = 56.dp).testTag("app_top_bar")
                            .padding(start = if (showingControlSubpage) 4.dp else 20.dp,
                                end = 20.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showingControlSubpage) {
                            IconButton(onClick = { profilesOpen = false; screenConfigurationOpen = false }) {
                                HzIcon(R.drawable.ic_hz_back, description = stringResource(R.string.hz_back_to_control))
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        if (screen == 0) HzControlTitle()
                        else Text(title, Modifier.semantics { heading() },
                            style = if (showingControlSubpage) MaterialTheme.typography.titleLarge
                                else MaterialTheme.typography.headlineSmall)
                    }
                },
                bottomBar = { if (!useNavigationRail) HzNavigationBar(screen, ::selectScreen) },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    if (useNavigationRail) HzNavigationRail(screen, ::selectScreen)
                    val change = remember(screen, profilesOpen, screenConfigurationOpen, settings.theme, settings.palette) {
                        listOf(screen, profilesOpen, screenConfigurationOpen, settings.theme, settings.palette)
                    }
                    val reveal = remember { Animatable(1f) }
                    var previous by remember { mutableStateOf(change) }
                    LaunchedEffect(change) {
                        if (change != previous) {
                            previous = change
                            reveal.snapTo(0.78f)
                            reveal.animateTo(1f, tween(145))
                        }
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().testTag("app_screen_content")
                            .graphicsLayer { alpha = reveal.value },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        screenState.SaveableStateProvider(screen) {
                            val modifier = Modifier.widthIn(max = if (screen == 0) 920.dp else 640.dp).fillMaxSize()
                            when (screen) {
                                0 -> HomeScreen(
                                    display, service, settings, diagnostics, toggle, modifier, ::openPermissions,
                                    refreshMode = refreshMode, details = displayDetails, statistics = vm.statistics,
                                )
                                1 -> when {
                                    screenConfigurationOpen -> ScreenConfigurationRoute(
                                        onOpenPermissions = ::openPermissions, modifier = modifier,
                                    )
                                    profilesOpen -> ProfilesRoute(
                                        onOpenPermissions = ::openPermissions, modifier = modifier,
                                    )
                                    else -> ModesScreen(
                                        state = display,
                                        control = refreshControl,
                                        onAdaptive = { rate -> runAdvanced { vm.applyAdaptive(rate) } },
                                        onFixed = { rate -> runAdvanced { vm.applyFixed(rate) } },
                                        onMinimum = { min -> runAdvanced { vm.applyMinimum(min) } },
                                        onMaximum = { max -> runAdvanced { vm.applyMaximum(max) } },
                                        onRestore = { runAdvanced { vm.restoreRefreshSettings() } },
                                        onOpenProfiles = { profilesOpen = true },
                                        onOpenPermissions = ::openPermissions,
                                        onOpenScreenConfiguration = { screenConfigurationOpen = true },
                                        modifier = modifier,
                                    )
                                }
                                else -> SettingsScreen(
                                    settings, diagnostics, vm::updateSettings,
                                    openNotifications = ::openNotifications,
                                    openBattery = {
                                        openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            "package:${context.packageName}".toUri()))
                                    },
                                    addTile = {
                                        TilePlacement.request(context) { message ->
                                            scope.launch { snackbar.showSnackbar(message) }
                                        }
                                    },
                                    modifier = modifier, tileAdded = tileAdded,
                                    control = refreshControl, usageGranted = profileEnvironment.usageGranted,
                                    openUsage = {
                                        openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,
                                            "package:${context.packageName}".toUri()))
                                    },
                                    onShizuku = ::shizukuAction, refreshShizuku = vm::refreshAdvancedControls,
                                    scrollToUpdates = updatesRequested, onUpdatesShown = { updatesRequested = false },
                                    scrollToPermissions = showPermissions,
                                    onPermissionsShown = { showPermissions = false },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Destination(val title: Int, val outline: Int, val filled: Int)

private val navigationDestinations = listOf(
    Destination(R.string.hz_nav_monitor, R.drawable.ic_hz_monitor, R.drawable.sym_speed_filled),
    Destination(R.string.hz_nav_control, R.drawable.ic_hz_control, R.drawable.sym_tune_filled),
    Destination(R.string.hz_nav_settings, R.drawable.ic_hz_settings, R.drawable.sym_settings_filled),
)

@Composable
private fun DestinationLabel(label: Int, selected: Boolean) {
    Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun HzNavigationBar(screen: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(containerColor = colors.surfaceContainerLow, tonalElevation = 0.dp) {
        navigationDestinations.forEachIndexed { index, item ->
            val selected = screen == index
            NavigationBarItem(
                selected, { onSelect(index) },
                icon = { HzIcon(if (selected) item.filled else item.outline) },
                label = { DestinationLabel(item.title, selected) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = colors.primaryContainer, selectedIconColor = colors.onPrimaryContainer,
                    selectedTextColor = colors.primary, unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
private fun HzNavigationRail(screen: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationRail(containerColor = colors.surfaceContainerLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).width(92.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.65f)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            navigationDestinations.forEachIndexed { index, item ->
                val selected = screen == index
                NavigationRailItem(
                    selected, { onSelect(index) },
                    icon = { HzIcon(if (selected) item.filled else item.outline) },
                    label = { DestinationLabel(item.title, selected) },
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = colors.primaryContainer, selectedIconColor = colors.onPrimaryContainer,
                        selectedTextColor = colors.primary, unselectedTextColor = colors.onSurfaceVariant),
                )
            }
        }
    }
}
