package app.foldup.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.foldup.files.Duplicates
import app.foldup.files.Names
import app.foldup.state.OpResult
import app.foldup.state.Ops
import app.foldup.storage.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "Faire de la place": the biggest files, and exact duplicates (the oldest
 * copy of each is kept). Whatever is chosen goes to the trash, never
 * straight away.
 */
@Composable
fun CleanScreen(model: AppModel, ops: Ops, toast: ToastState) {
    val context = LocalContext.current
    val c = MemoTheme.colors
    val scope = rememberCoroutineScope()
    val version by ops.version.collectAsState()
    val busy by ops.busy.collectAsState()
    var biggest by remember { mutableStateOf<List<Item>?>(null) }
    var dupes by remember { mutableStateOf<List<List<File>>?>(null) }
    var scanning by remember { mutableStateOf(false) }
    val chosen = remember { mutableStateListOf<File>() }

    LaunchedEffect(version) {
        biggest = withContext(Dispatchers.IO) { Media.biggest(context, 40).map { Item(it, subtitle(it, showPath = true)) } }
        chosen.retainAll { it.exists() }
        dupes = dupes?.map { g -> g.filter { it.exists() } }?.filter { it.size > 1 }
    }

    fun result(r: OpResult) = when (r) {
        is OpResult.Ok -> toast.show(r.message, r.undo?.let { "Annuler" to it })
        is OpResult.Failed -> toast.show(r.message, error = true)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 180.dp)) {
            item { TopBar("Faire de la place", onBack = { model.back() }) }
            item {
                Text(
                    "Coche ce dont tu n'as plus besoin : tout part dans la corbeille, récupérable 30 jours.",
                    color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            item { SectionLabel("Doublons") }
            val d = dupes
            when {
                scanning -> item {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = c.primary, strokeWidth = 2.dp)
                        Text("Comparaison des fichiers…", color = c.muted, fontFamily = Fonts.body, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                d == null -> item {
                    PillButton("Chercher les doublons", {
                        scanning = true
                        scope.launch {
                            val groups = withContext(Dispatchers.IO) { Duplicates.find(Media.forDuplicates(context)) }
                            dupes = groups
                            // Pre-select every copy but the oldest of each group.
                            chosen.addAll(groups.flatMap { it.drop(1) }.filter { it !in chosen })
                            scanning = false
                        }
                    }, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), primary = false, icon = Icons.search)
                }
                d.isEmpty() -> item { Text("Aucun doublon, bravo !", color = c.accent, fontFamily = Fonts.body, modifier = Modifier.padding(horizontal = 20.dp)) }
                else -> {
                    item {
                        Text(
                            "${d.size} groupe(s) · ${Names.size(Duplicates.wasted(d))} à récupérer. Le plus ancien de chaque groupe est gardé.",
                            color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    d.forEachIndexed { gi, group ->
                        item(key = "g$gi") {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).padding(vertical = 4.dp)) {
                                group.forEachIndexed { i, f ->
                                    FileRow(
                                        f, if (i == 0) "Gardé · ${f.parent}" else "Copie · ${f.parent}",
                                        selected = f in chosen, selecting = true, onOpen = {}, onToggle = { if (f in chosen) chosen.remove(f) else chosen.add(f) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { SectionLabel("Les plus gros fichiers") }
            val b = biggest
            if (b == null) item { CircularProgressIndicator(Modifier.padding(20.dp), color = c.primary) }
            else items(b, key = { "b" + it.file.absolutePath }) { item ->
                FileRow(item.file, item.info, item.file in chosen, selecting = true, onOpen = {}, onToggle = {
                    if (item.file in chosen) chosen.remove(item.file) else chosen.add(item.file)
                })
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            MemoToast(toast, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            busy?.let { BusyBar(it) }
            if (chosen.isNotEmpty()) {
                val bytes = chosen.sumOf { it.length() }
                PillButton(
                    "Mettre ${chosen.size} à la corbeille · ${Names.size(bytes)}",
                    {
                        val list = chosen.toList()
                        chosen.clear()
                        ops.delete(list, ::result)
                    },
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(), icon = Icons.trash,
                )
            }
        }
    }
}

