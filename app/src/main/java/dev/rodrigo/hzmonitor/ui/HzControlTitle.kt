package dev.rodrigo.hzmonitor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import dev.rodrigo.hzmonitor.R

@Composable
fun HzControlTitle(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.app_name)
    val accent = MaterialTheme.colorScheme.primary
    Text(buildAnnotatedString {
        append(name)
        addStyle(SpanStyle(color = accent, fontWeight = FontWeight.ExtraBold), 0, 2)
    }, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
}
