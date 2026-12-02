package app.foldup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.foldup.files.FileOps
import app.foldup.files.Names
import app.foldup.files.Zip
import app.foldup.storage.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(f: File, onDismiss: () -> Unit) {
    val c = MemoTheme.colors
    var size by remember { mutableStateOf<Long?>(null) }
    var count by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(f) {
        withContext(Dispatchers.IO) {
            size = FileOps.sizeOf(f)
            if (f.isDirectory) count = f.walkTopDown().count { it.isFile }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg2, contentColor = c.text) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileIcon(f, 56.dp)
                Text(f.name, color = c.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(start = 14.dp))
            }
            Spacer(Modifier.height(16.dp))
            InfoLine("Taille", size?.let { s -> Names.size(s) + (count?.let { " · $it fichier${if (it > 1) "s" else ""}" } ?: "") } ?: "Calcul…")
            InfoLine("Modifié", DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT, Locale.FRENCH).format(Date(f.lastModified())))
            if (f.isFile) InfoLine("Type", Storage.mime(f))
            InfoLine("Emplacement", f.parent ?: "")
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val c = MemoTheme.colors
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = c.muted, fontFamily = Fonts.body, fontSize = 12.sp)
        Text(value, color = c.text, fontFamily = Fonts.body, fontSize = 15.sp)
    }
}

/** A .zip: what it holds, then extract it here or open it with another app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipSheet(zip: File, onDismiss: () -> Unit, onExtract: () -> Unit, onOpenWith: () -> Unit) {
    val c = MemoTheme.colors
    var entries by remember { mutableStateOf<List<Zip.Item>?>(null) }
    var broken by remember { mutableStateOf(false) }
    LaunchedEffect(zip) {
        withContext(Dispatchers.IO) {
            runCatching { Zip.entries(zip) }.onSuccess { entries = it }.onFailure { broken = true }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg2, contentColor = c.text) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(zip.name, color = c.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val list = entries
            Text(
                when {
                    broken -> "Cette archive est illisible ou abîmée."
                    list == null -> "Lecture…"
                    else -> "${list.count { !it.isDirectory }} fichier(s) · ${Names.size(list.sumOf { it.size.coerceAtLeast(0) })} une fois extrait"
                },
                color = if (broken) c.danger else c.muted, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            )
            if (list != null) {
                LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(list.filter { !it.isDirectory }.take(200)) { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(e.name, color = c.text, fontFamily = Fonts.body, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(Names.size(e.size.coerceAtLeast(0)), color = c.muted, fontFamily = Fonts.body, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            PillButton("Extraire ici", onExtract, Modifier.fillMaxWidth(), icon = Icons.folder, enabled = list != null && !broken)
            Spacer(Modifier.height(8.dp))
            PillButton("Ouvrir avec une autre app", onOpenWith, Modifier.fillMaxWidth(), primary = false)
        }
    }
}
