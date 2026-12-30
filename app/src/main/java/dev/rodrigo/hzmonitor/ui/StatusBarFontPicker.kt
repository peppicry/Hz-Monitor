package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.notification.StatusBarIcons
import dev.rodrigo.hzmonitor.settings.StatusBarFont

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusBarFontPicker(selected: StatusBarFont, onSelect: (StatusBarFont) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().testTag("status_font_selector"),
        color = colors.surfaceContainerLow, shape = MaterialTheme.shapes.large) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.indicator_font), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.font_caption, selected.displayName()), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            FontSample(selected)
            HzIcon(R.drawable.sym_expand_more, tint = colors.onSurfaceVariant)
        }
    }
    if (expanded) {
        ModalBottomSheet(onDismissRequest = { expanded = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceContainerLow) {
            SheetSystemBars()
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                Column(Modifier.weight(1f, fill = false).testTag("status_font_options")
                    .verticalScroll(rememberScrollState()).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.indicator_font), Modifier.padding(start = 8.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.titleLarge)
                    StatusBarFont.entries.forEach { font ->
                        val chosen = selected == font
                        Surface(shape = MaterialTheme.shapes.medium,
                            color = if (chosen) colors.primaryContainer else colors.surfaceContainerLow,
                            contentColor = if (chosen) colors.onPrimaryContainer else colors.onSurface) {
                            Row(Modifier.fillMaxWidth().testTag("status_font_option_${font.name}")
                                .selectable(chosen, role = Role.RadioButton, onClick = {
                                    onSelect(font)
                                    expanded = false
                                }).heightIn(min = 70.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                FontSample(font)
                                Text(font.displayName(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal)
                                if (chosen) HzIcon(R.drawable.sym_check) else Spacer(Modifier.size(24.dp))
                            }
                        }
                    }
                }
                TextButton({ expanded = false }, Modifier.align(Alignment.End).padding(vertical = 8.dp)) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}

@Composable
private fun StatusBarFont.displayName() = if (this == StatusBarFont.CURRENT) stringResource(R.string.default_font) else label

private val AntonPreviewFamily = FontFamily(Font(R.font.anton_regular))

@Composable
private fun FontSample(font: StatusBarFont) {
    // All five samples depict the same status icon at one optical size, independent of the label scale.
    Box(Modifier.size(width = 56.dp, height = 48.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (font == StatusBarFont.ANTON) {
            val size = with(LocalDensity.current) { 31.dp.toSp() }
            Text("120", fontFamily = AntonPreviewFamily, fontSize = size, lineHeight = size * 1.2f,
                textAlign = TextAlign.Center, maxLines = 1)
        } else {
            Icon(painterResource(StatusBarIcons.resourceFor(120f, font)), contentDescription = null,
                modifier = Modifier.size(46.dp))
        }
    }
}
