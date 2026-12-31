package dev.rodrigo.hzmonitor.ui

import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import dev.rodrigo.hzmonitor.R
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun SectionCard(title: String, facet: Facet = Facet.GENERAL, icon: Int = facet.icon, content: @Composable ColumnScope.() -> Unit) {
    val palette = tones(facet)
    Surface(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        color = androidx.compose.ui.graphics.lerp(cs.surfaceContainerLow, palette.surface, .48f)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToneMark(icon, facet, 38)
                Heading(title)
            }
            content()
        }
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    val type = MaterialTheme.typography
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        val gap = 14.dp
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val valueWidth = remember(measurer, value, type, density) {
            with(density) { measurer.measure(value, type.readout, softWrap = false).size.width.toDp() + 2.dp }
        }
        // Long mode lists get the entire line, with the same end edge as short values.
        if (maxWidth < 236.dp * density.fontScale || valueWidth > maxWidth * .58f) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, style = type.bodyMedium, color = ink)
                Text(value, Modifier.fillMaxWidth(), style = type.readout, textAlign = TextAlign.End)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = type.bodyMedium, color = ink)
                Text(value, style = type.readout, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val pulse = feedback()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { pulse(); onChange(it) }),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

internal enum class AccessStatus(val icon: Int) {
    ALLOWED(R.drawable.sym_check_circle),
    PENDING(R.drawable.sym_key),
    BLOCKED(R.drawable.sym_block),
    UNAVAILABLE(R.drawable.sym_lock),
    ATTENTION(R.drawable.sym_warning),
    NORMAL(R.drawable.sym_battery_full),
    ADD(R.drawable.sym_add),
    UNKNOWN(R.drawable.sym_help),
}

@Composable
internal fun SettingsAction(title: String, subtitle: String, onClick: () -> Unit,
                            status: AccessStatus, enabled: Boolean = true, action: String? = null) {
    val colors = MaterialTheme.colorScheme
    val tint = when (status) {
        AccessStatus.ALLOWED, AccessStatus.PENDING, AccessStatus.ADD -> colors.primary
        AccessStatus.BLOCKED, AccessStatus.ATTENTION -> colors.error
        else -> colors.onSurfaceVariant
    }
    val pulse = feedback()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Surface(onClick = { pulse(); onClick() }, interactionSource = source, color = if (LocalOptions.current.amoled) Color.Black else colors.surfaceContainerLow, enabled = enabled,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.pressMotion(source).semantics { stateDescription = subtitle }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ToneMark(status.icon, LocalFacet.current ?: Facet.ACCESS, 36, formed = !pressed, color = tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
                if (action != null) Text(action, style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            HzIcon(R.drawable.sym_keyboard_arrow_right, Modifier.size(20.dp), colors.onSurfaceVariant)
        }
    }
}

private val historyTimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

fun timeLabel(time: Long?): String = time?.let {
    historyTimeFormat.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it))
} ?: "—"
