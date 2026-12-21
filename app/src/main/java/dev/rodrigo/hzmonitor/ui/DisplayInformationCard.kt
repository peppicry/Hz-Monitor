package dev.rodrigo.hzmonitor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import dev.rodrigo.hzmonitor.display.DisplayDetails
import dev.rodrigo.hzmonitor.display.RefreshMode
import dev.rodrigo.hzmonitor.model.DisplayState

@Composable
fun DisplayInformationCard(state: DisplayState, details: DisplayDetails, refreshMode: RefreshMode) {
    val applied = details.resolution
    val resolution = applied?.dimensions?.label ?: state.snapshot?.activeMode?.resolution
    SectionCard("Informações da tela") {
        val label = when {
            applied?.forced == true -> "Resolução forçada"
            applied == null && resolution != null -> "Resolução do modo de vídeo"
            else -> "Resolução"
        }
        DetailRow(label, resolution?.let { "$it px" } ?: "Não informada")
        DetailRow("Modo do sistema", refreshMode.label)
        DetailRow("Formatos HDR", details.hdrLabel)
        DetailRow("Densidade", details.densityDpi?.let { "$it dpi" } ?: "Não informada")
        DetailRow("Largura mínima", details.smallestWidthDp?.let { "$it dp" } ?: "Não informada")
        DetailRow("Brilho", details.brightness.label)
        if (state.error != null) Text("Tela indisponível", color = MaterialTheme.colorScheme.error)
    }
}
