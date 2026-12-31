// Adapted for Hz Monitor from peppicry/Spectra (7eacff5), Apache-2.0.
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package dev.rodrigo.hzmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.settings.ThemeMode

// Popups inherit the color family of the sheet that opened them, including
// nested selectors. Keep the Material components in charge of focus and insets.
internal val LocalFacet = compositionLocalOf<Facet?> { null }

@Composable
internal fun HzSheet(facet: Facet, onDismissRequest: () -> Unit, sheetState: SheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
                          content: @Composable ColumnScope.() -> Unit) {
    val styled = !LocalOptions.current.amoled
    val color = if (styled) lerp(cs.surfaceContainerLow,tones(facet).surface,.22f)
        else Color.Black
    ModalBottomSheet(onDismissRequest=onDismissRequest,sheetState=sheetState,
        containerColor=color,contentColor=cs.onSurface,
        shape=RoundedCornerShape(topStart=32.dp,topEnd=32.dp),
        dragHandle={
            if (styled) BottomSheetDefaults.DragHandle(color=tones(facet).accent)
            else BottomSheetDefaults.DragHandle()
        }) {
        SheetSystemBars()
        CompositionLocalProvider(LocalFacet provides facet) { content() }
    }
}

@Composable
internal fun ToneMark(icon: Int, facet: Facet, size: Int=36, formed: Boolean=true,
                      color: Color=tones(facet).accent) {
    Box(Modifier.size(size.dp).facetBackground(facet,color,formed),contentAlignment=Alignment.Center) {
        HzIcon(icon,tint=ink(color),modifier=Modifier.size((size*.56f).dp))
    }
}

@Composable
internal fun ThemeMark(index: Int) {
    val theme=ThemeMode.entries[index]
    val fill=when (theme) {
        ThemeMode.SYSTEM -> cs.primary
        ThemeMode.LIGHT -> Color.White
        ThemeMode.DARK -> Color(0xFF303136)
        ThemeMode.AMOLED -> Color.Black
    }
    val outline=RoundedCornerShape(12.dp)
    Box(Modifier.size(32.dp).background(fill,outline).border(1.dp,cs.outline,outline),
        contentAlignment=Alignment.Center) {
        HzIcon(if (theme == ThemeMode.SYSTEM) R.drawable.ex_dynamic else R.drawable.ex_contrast,
            tint=ink(fill),modifier=Modifier.size(18.dp))
    }
}

@Composable
internal fun HzMenu(expanded: Boolean, onDismissRequest: () -> Unit,
                         facet: Facet=LocalFacet.current ?: Facet.GENERAL,
                         content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(expanded,onDismissRequest,shape=RoundedCornerShape(26.dp),
        containerColor=if (LocalOptions.current.amoled) Color.Black else lerp(cs.surfaceContainerHigh,tones(facet).surface,.26f),shadowElevation=3.dp) {
        CompositionLocalProvider(LocalFacet provides facet) { content() }
    }
}

@Composable
internal fun HzItem(text: @Composable () -> Unit, onClick: () -> Unit,
                         modifier: Modifier=Modifier, leadingIcon: (@Composable () -> Unit)?=null,
                         trailingIcon: (@Composable () -> Unit)?=null, enabled: Boolean=true,
                         icon: Int?=null, facet: Facet=LocalFacet.current ?: Facet.GENERAL,
                         chosen: Boolean?=null, destructive: Boolean=false) {
    val t=tones(facet)
    val highlighted = chosen == true
    val surface = if (highlighted) t.surface else Color.Transparent
    val mark = if (destructive) cs.error else t.accent
    val color = if (highlighted) t.text else cs.onSurface
    val pulse = feedback()
    DropdownMenuItem(text=text,onClick={ pulse(); onClick() },enabled=enabled,
        modifier=modifier.padding(horizontal=7.dp,vertical=1.dp).clip(RoundedCornerShape(18.dp))
            .background(surface).heightIn(min=50.dp).semantics { if (chosen!=null) selected=chosen },
        contentPadding=PaddingValues(horizontal=11.dp,vertical=5.dp),
        colors=MenuDefaults.itemColors(textColor=color,trailingIconColor=t.accent),
        leadingIcon=leadingIcon ?: icon?.let { id ->
            { ToneMark(id,facet,32,color=if (enabled) mark else cs.outline) }
        },
        trailingIcon=trailingIcon ?: if (highlighted) ({ HzIcon(R.drawable.sym_check,tint=t.accent) }) else null)
}

@Composable
internal fun HzDialog(onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit,
                           title: @Composable () -> Unit, text: @Composable () -> Unit,
                           dismissButton: (@Composable () -> Unit)?=null,
                           facet: Facet=LocalFacet.current ?: Facet.DISPLAY,
                           icon: Int=R.drawable.ex_info) {
    AlertDialog(onDismissRequest=onDismissRequest,confirmButton=confirmButton,dismissButton=dismissButton,
        containerColor=if (!LocalOptions.current.amoled) lerp(cs.surfaceContainerHigh,tones(facet).surface,.3f)
            else Color.Black,
        title={
            Row(verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                ToneMark(icon,facet,38)
                Box(Modifier.weight(1f)) { title() }
            }
        },text=text)
}
