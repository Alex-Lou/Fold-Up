package app.foldup.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.foldup.files.Trash
import app.foldup.state.OpResult
import app.foldup.state.Ops
import app.foldup.storage.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything deleted in the last 30 days, on every storage: restore, or erase for good. */
@Composable
fun TrashScreen(model: AppModel, ops: Ops, theme: String, toast: ToastState) {
    val context = LocalContext.current
    val c = MemoTheme.colors
    val version by ops.version.collectAsState()
    val busy by ops.busy.collectAsState()
    var entries by remember { mutableStateOf<List<Pair<Trash, Trash.Entry>>?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmOne by remember { mutableStateOf<Pair<Trash, Trash.Entry>?>(null) }

    LaunchedEffect(version) {
        entries = withContext(Dispatchers.IO) {
            Storage.volumes(context).flatMap { v -> val t = ops.trashFor(v.root); t.list().map { t to it } }
                .sortedByDescending { it.second.deletedAt }
        }
    }
    fun result(r: OpResult) = when (r) {
        is OpResult.Ok -> toast.show(r.message)
        is OpResult.Failed -> toast.show(r.message, error = true)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
            item { TopBar("Corbeille", onBack = { model.back() }) }
            item {
                Text(
                    "Les éléments supprimés restent ici ${Trash.KEEP_DAYS} jours, puis s'effacent tout seuls.",
                    color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            val list = entries
            if (list != null && list.isEmpty()) item { Empty(theme, "La corbeille est vide.", "Rien à récupérer.") }
            if (list != null) items(list, key = { it.second.item.absolutePath }) { pair ->
                val (_, e) = pair
                val left = e.daysLeft(System.currentTimeMillis())
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        FileRow(
                            e.item, "Effacé dans $left jour${if (left > 1) "s" else ""} · ${e.originalPath.substringBeforeLast('/').substringAfterLast('/')}",
                            selected = false, selecting = false, onOpen = {}, onToggle = {},
                        )
                    }
                    IconBtn(Icons.restore, "Restaurer « ${e.name} »", { ops.restore(listOf(pair), ::result) }, tint = c.primary)
                    IconBtn(Icons.trash, "Effacer « ${e.name} » définitivement", { confirmOne = pair })
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            MemoToast(toast, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            busy?.let { BusyBar(it) }
            if (!entries.isNullOrEmpty()) {
                PillButton("Vider la corbeille", { confirmEmpty = true }, Modifier.padding(16.dp).fillMaxWidth(), primary = false, icon = Icons.trash)
            }
        }
    }

    if (confirmEmpty) {
        val n = entries?.size ?: 0
        ConfirmDialog("Vider la corbeille ?", "$n élément${if (n > 1) "s" else ""} sera effacé définitivement. Impossible de revenir en arrière.", "Effacer", { confirmEmpty = false }) {
            confirmEmpty = false
            ops.purge(entries.orEmpty(), ::result)
        }
    }
    confirmOne?.let { pair ->
        ConfirmDialog("Effacer définitivement ?", "« ${pair.second.name} » ne pourra plus être récupéré.", "Effacer", { confirmOne = null }) {
            confirmOne = null
            ops.purge(listOf(pair), ::result)
        }
    }
}
