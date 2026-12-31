package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.advanced.RefreshRateControlState
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess
import dev.rodrigo.hzmonitor.display.DisplayRates
import dev.rodrigo.hzmonitor.profiles.*
import dev.rodrigo.hzmonitor.util.RateFormat

@Composable
fun ProfilesRoute(onOpenPermissions: () -> Unit, modifier: Modifier = Modifier,
                  vm: ProfilesViewModel = viewModel()) {
    val config by vm.configuration.collectAsStateWithLifecycle()
    val runtime by vm.runtime.collectAsStateWithLifecycle()
    val environment by vm.environment.collectAsStateWithLifecycle()
    val control by vm.control.collectAsStateWithLifecycle()
    val display by vm.display.forModeControls()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editingPackage by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = catalog.apps.firstOrNull { it.packageName == editingPackage }
    val rates = remember(display.snapshot?.activeMode, display.snapshot?.supportedModes) {
        DisplayRates.available(display.snapshot)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    val resources = LocalResources.current
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(resources.getString(it))
            vm.clearMessage()
        }
    }
    Box(modifier) {
        ProfilesScreen(config, runtime, environment, control, catalog, busy,
            onEnabled = vm::setEnabled, onOpenPermissions = onOpenPermissions,
            onRetry = vm::retry, onReload = vm::refresh,
            onEdit = { editingPackage = it.packageName }, icon = vm::icon,
            modifier = Modifier.fillMaxSize())
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (editing != null) ProfileEditor(editing, config.profiles[editing.packageName], rates, busy,
        onDismiss = { editingPackage = null },
        onSave = { vm.save(editing.packageName, it) { editingPackage = null } },
        onGeneral = { vm.remove(editing.packageName) { editingPackage = null } })
}

@Composable
fun ProfilesScreen(
    config: ProfileConfiguration, runtime: ProfileRuntimeState, environment: ProfileEnvironmentState,
    control: RefreshRateControlState, catalog: ProfileCatalogState, busy: Boolean,
    onEnabled: (Boolean) -> Unit, onOpenPermissions: () -> Unit,
    onRetry: () -> Unit, onReload: () -> Unit, onEdit: (ProfileApp) -> Unit,
    modifier: Modifier = Modifier, icon: suspend (String) -> Bitmap? = { null },
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(catalog.apps, config.profiles.keys, query) {
        ProfileAppList.group(catalog.apps, config.profiles.keys, query)
    }
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        OutlinedTextField(
            query, onValueChange = { query = it }, singleLine = true,
            label = { Text(stringResource(R.string.search_apps)) }, leadingIcon = { HzIcon(R.drawable.sym_search) },
            trailingIcon = if (query.isEmpty()) null else ({
                IconButton(onClick = { query = "" }) {
                    HzIcon(R.drawable.sym_close, description = stringResource(R.string.clear_search))
                }
            }),
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedContainerColor = colors.surfaceContainerHigh,
                focusedContainerColor = colors.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("profile_search"),
        )
        LazyColumn(Modifier.weight(1f).testTag("profile_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item(key = "profile_settings") {
                Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                    .background(tones(Facet.PROFILES).surface).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleRow(stringResource(R.string.enable_profiles), stringResource(R.string.profiles_monitor_required), config.enabled, onEnabled,
                        enabled = !busy && config.error == null)
                    if (config.enabled || config.error != null || runtime.error || runtime.restorationPending) {
                        val status = when {
                            config.error != null -> stringResource(config.error)
                            runtime.activePackage != null -> stringResource(R.string.active_profile,
                                config.profiles[runtime.activePackage]?.summary(context) ?: runtime.activePackage)
                            runtime.restorationPending && !runtime.error && runtime.message != R.string.restore_pending ->
                                stringResource(R.string.profile_pending, stringResource(runtime.message))
                            else -> stringResource(runtime.message)
                        }
                        Text(status, style = MaterialTheme.typography.bodyMedium,
                            color = if (runtime.error || config.error != null) colors.error else colors.onSurfaceVariant)
                    }
                    if (!environment.usageGranted || control.access != ShizukuAccess.READY) {
                        FilledTonalButton(onOpenPermissions) {
                            HzIcon(R.drawable.sym_key, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.open_permissions))
                        }
                    }
                    if (runtime.restorationPending || runtime.error) {
                        TextButton(onRetry, enabled = !control.busy) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
            if (catalog.loading) item(key = "loading") { LoadingBar() }
            if (catalog.error != null) item(key = "load_error") {
                Text(stringResource(catalog.error), color = colors.error)
                TextButton(onReload) { Text(stringResource(R.string.retry)) }
            }
            if (groups.configured.isEmpty() && groups.others.isEmpty() && !catalog.loading && catalog.error == null) {
                item(key = "empty") {
                    ToneMark(R.drawable.sym_search, Facet.PROFILES, 42)
                    Text(if (query.isBlank()) stringResource(R.string.no_apps) else stringResource(R.string.search_empty),
                        Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            listOf(resources.getString(R.string.with_profile) to groups.configured, resources.getString(R.string.without_profile) to groups.others).forEach { (title, apps) ->
                if (apps.isNotEmpty()) item(key = "group:$title") {
                    Heading("$title (${apps.size})", Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
                }
                items(apps, key = { "app:${it.packageName}" }) { app ->
                    val bitmap by produceState<Bitmap?>(null, app.packageName) { value = icon(app.packageName) }
                    val profile = config.profiles[app.packageName]
                    val pulse = feedback()
                    val interaction = remember { MutableInteractionSource() }
                    val down by interaction.collectIsPressedAsState()
                    Surface(onClick = { pulse(); onEdit(app) }, enabled = !busy && config.error == null,
                        interactionSource = interaction,
                        modifier = Modifier.fillMaxWidth().pressMotion(interaction).testTag("profile_app_${app.packageName}"),
                        shape = MaterialTheme.shapes.medium,
                        color = if (profile == null) colors.background else tones(Facet.GENERAL).surface) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            val image = bitmap
                            if (image != null) Image(image.asImageBitmap(), null, Modifier.size(44.dp))
                            else ToneMark(R.drawable.sym_apps, Facet.PROFILES, 44, !down)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(app.label, style = MaterialTheme.typography.bodyLarge)
                                if (profile != null) Text(profile.summary(context), style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant)
                                if (runtime.activePackage == app.packageName) {
                                    Text(stringResource(R.string.in_use), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                                }
                            }
                            HzIcon(if (profile == null) R.drawable.sym_keyboard_arrow_right else R.drawable.sym_edit,
                                Modifier.size(20.dp), colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileEditor(app: ProfileApp, saved: AppProfile?, rates: List<Float>, busy: Boolean,
                  onDismiss: () -> Unit, onSave: (AppProfile) -> Unit, onGeneral: () -> Unit) {
    var modeName by rememberSaveable(app.packageName) { mutableStateOf((saved?.mode ?: ProfileMode.FIXED).name) }
    var minimum by rememberSaveable(app.packageName) { mutableFloatStateOf(saved?.minimumHz ?: rates.firstOrNull() ?: 0f) }
    var maximum by rememberSaveable(app.packageName) { mutableFloatStateOf(saved?.maximumHz ?: rates.firstOrNull() ?: 0f) }
    val mode = ProfileMode.valueOf(modeName)
    val actionPulse = feedback()
    val draft = AppProfile(mode, minimum, maximum)
    val valid = draft.isAvailable(rates)
    val sorted = remember(rates) { rates.sorted() }
    val colors = MaterialTheme.colorScheme
    HzSheet(Facet.PROFILES, onDismissRequest = { if (!busy) onDismiss() }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column {
                    FacetTitle(app.label, Facet.PROFILES, Facet.PROFILES.icon)
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                ChoiceGrid(ProfileMode.entries.map { choice ->
                    Choice(stringResource(choice.labelRes), mode == choice, !busy) {
                        modeName = choice.name
                        when (choice) {
                            ProfileMode.FIXED -> minimum = maximum
                            ProfileMode.ADAPTIVE -> minimum = 0f
                            ProfileMode.RANGE -> Unit
                        }
                    }
                }, segmented = true)
                if (rates.isEmpty()) Text(stringResource(R.string.rates_unavailable))
                if (mode == ProfileMode.RANGE) {
                    Heading(stringResource(R.string.minimum))
                    ChoiceGrid(buildList {
                        add(Choice(stringResource(R.string.no_minimum), minimum == 0f, !busy) { minimum = 0f })
                        sorted.forEach { rate ->
                            add(Choice(RateFormat.hz(rate), AppProfile.sameRate(minimum, rate), !busy,
                                "profile_min_${RateFormat.number(rate)}") { minimum = rate })
                        }
                    })
                }
                if (sorted.isNotEmpty()) {
                    Heading(if (mode == ProfileMode.FIXED) stringResource(R.string.rate) else stringResource(R.string.maximum))
                    ChoiceGrid(sorted.map { rate ->
                        Choice(RateFormat.hz(rate), AppProfile.sameRate(maximum, rate), !busy,
                            "profile_max_${RateFormat.number(rate)}") {
                            maximum = rate
                            if (mode == ProfileMode.FIXED) minimum = rate
                        }
                    })
                }
                if (!valid && rates.isNotEmpty()) Text(
                    if (minimum > maximum) stringResource(R.string.minimum_too_high)
                    else stringResource(R.string.choose_available),
                    color = colors.error, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.rate_caveat),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (saved != null) TextButton({ actionPulse(); onGeneral() }, enabled = !busy) { Text(stringResource(R.string.use_global)) }
            }
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                FilledTonalButton(onDismiss, enabled = !busy, shape = actionShape(true)) { Text(stringResource(R.string.cancel)) }
                Button(onClick = { actionPulse(); onSave(draft) }, enabled = valid && !busy, shape = actionShape(false)) { Text(stringResource(R.string.save)) }
            }
        }
    }
}
