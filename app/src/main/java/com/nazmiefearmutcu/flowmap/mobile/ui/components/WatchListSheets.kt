@file:OptIn(ExperimentalMaterial3Api::class)

package com.nazmiefearmutcu.flowmap.mobile.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.WatchList
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

/** How a list is called on screen; the default list is "Favorites" in the active language. */
fun WatchList.title(): String = name ?: tr("Favorites", "Favoriler")

/** Shows a symbol without the "US:" prefix of stocks. */
fun displaySymbol(symbol: String) = symbol.removePrefix("US:")

/** Star tap: with one list it toggles; with several it asks which lists should hold the symbol. */
@Composable
fun rememberWatchToggle(): Pair<(String) -> Unit, @Composable () -> Unit> {
    val lists by AppGraph.settings.watchlists.collectAsState()
    var chooser by remember { mutableStateOf<String?>(null) }
    val onStar: (String) -> Unit = { sym -> if (lists.size <= 1) AppGraph.settings.toggleWatch(sym) else chooser = sym }
    val sheet: @Composable () -> Unit = { chooser?.let { WatchListChooser(it) { chooser = null } } }
    return onStar to sheet
}

@Composable
fun WatchListChooser(symbol: String, onDismiss: () -> Unit) {
    val s = AppGraph.settings
    val lists by s.watchlists.collectAsState()
    var newName by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fm.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(tr("Add ${displaySymbol(symbol)} to lists", "${displaySymbol(symbol)} hangi listelerde olsun?"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.heightIn(min = 6.dp))
            lists.forEachIndexed { i, w ->
                val on = symbol in w.symbols
                Row(Modifier.fillMaxWidth().clickable { s.setInList(i, symbol, !on) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, { s.setInList(i, symbol, it) }, colors = CheckboxDefaults.colors(checkedColor = Fm.cyan, checkmarkColor = Fm.bg))
                    Text(w.title(), color = Fm.text, modifier = Modifier.weight(1f))
                    Text("${w.symbols.size}", color = Fm.textDim, fontSize = 12.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { newName = "" }) { Text(tr("+ New list", "+ Yeni liste"), color = Fm.cyan) }
                TextButton(onClick = onDismiss) { Text(tr("Done", "Tamam"), color = Fm.cyan, fontWeight = FontWeight.Bold) }
            }
        }
    }
    newName?.let {
        NameDialog(tr("New list", "Yeni liste"), "", onDone = { name -> val idx = s.addList(name); s.setInList(idx, symbol, true); newName = null }, onDismiss = { newName = null })
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Fm.surface,
        title = { Text(title, color = Fm.text) },
        text = {
            OutlinedTextField(
                text, { text = it }, singleLine = true, placeholder = { Text(tr("List name", "Liste adı")) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fm.text, unfocusedTextColor = Fm.text, focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline),
            )
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onDone(text) }) { Text(tr("Save", "Kaydet"), color = Fm.cyan, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Vazgeç"), color = Fm.textDim) } },
    )
}

/** Rename, reorder, remove symbols from, or delete a watchlist. */
@Composable
fun EditListSheet(index: Int, allowed: Set<String>, onDismiss: () -> Unit) {
    val s = AppGraph.settings
    val lists by s.watchlists.collectAsState()
    val w = lists.getOrNull(index) ?: return onDismiss()
    val visible = w.symbols.filter { it in allowed }
    fun move(symbol: String, to: Int) {
        val target = visible.getOrNull(to) ?: return
        s.moveInList(index, w.symbols.indexOf(symbol), w.symbols.indexOf(target))
    }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fm.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(w.title(), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { rename = true }) { Text(tr("Rename", "Yeniden adlandır"), color = Fm.cyan) }
            }
            if (visible.isEmpty()) Text(tr("No symbols from this market.", "Bu piyasadan henüz sembol yok."), color = Fm.textDim, modifier = Modifier.padding(vertical = 12.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                itemsIndexed(visible, key = { _, sym -> sym }) { i, sym ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(displaySymbol(sym), color = Fm.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (sym.startsWith("US:")) { Text(tr("Stock", "Hisse"), color = Fm.textDim, fontSize = 12.sp); Spacer(Modifier.width(8.dp)) }
                        IconButton(onClick = { move(sym, i - 1) }, enabled = i > 0) { Icon(Icons.Default.KeyboardArrowUp, tr("Move up", "Yukarı taşı"), tint = if (i > 0) Fm.text else Fm.textFaint) }
                        IconButton(onClick = { move(sym, i + 1) }, enabled = i < visible.size - 1) { Icon(Icons.Default.KeyboardArrowDown, tr("Move down", "Aşağı taşı"), tint = if (i < visible.size - 1) Fm.text else Fm.textFaint) }
                        IconButton(onClick = { s.setInList(index, sym, false) }) { Icon(Icons.Default.Close, tr("Remove", "Çıkar"), tint = Fm.textDim) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (index > 0) TextButton(onClick = { confirmDelete = true }) { Text(tr("Delete list", "Listeyi sil"), color = Fm.red) } else Spacer(Modifier.width(1.dp))
                TextButton(onClick = onDismiss) { Text(tr("Done", "Tamam"), color = Fm.cyan, fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (rename) NameDialog(tr("Rename list", "Listeyi yeniden adlandır"), w.title(), onDone = { s.renameList(index, it); rename = false }, onDismiss = { rename = false })
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Fm.surface,
        title = { Text(tr("Delete “${w.title()}”?", "“${w.title()}” silinsin mi?"), color = Fm.text) },
        text = { Text(tr("The list and its ${w.symbols.size} symbols are removed from this phone. This cannot be undone.", "Liste ve içindeki ${w.symbols.size} sembol bu telefondan silinir. Geri alınamaz."), color = Fm.textDim) },
        confirmButton = { TextButton(onClick = { s.deleteList(index); confirmDelete = false; onDismiss() }) { Text(tr("Delete", "Sil"), color = Fm.red, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel", "Vazgeç"), color = Fm.textDim) } },
    )
}
