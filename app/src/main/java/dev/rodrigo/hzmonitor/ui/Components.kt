package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import dev.rodrigo.hzmonitor.R
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading(title)
            content()
        }
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodyMedium
    val numeric = style.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    BoxWithConstraints(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        val scale = LocalDensity.current.fontScale
        if (maxWidth < 250.dp * scale || (value.length > 21 && maxWidth < 390.dp * scale)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, style = style, color = ink)
                Text(value, style = numeric)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = style, color = ink)
                Text(value, Modifier.weight(1.1f), style = numeric, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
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
    Surface(onClick = onClick, color = colors.surfaceContainerLow, enabled = enabled,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.semantics { stateDescription = subtitle }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            HzIcon(status.icon, tint = tint)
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
