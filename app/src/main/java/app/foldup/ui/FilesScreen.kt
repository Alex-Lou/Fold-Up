package app.foldup.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.foldup.files.FileOps
import app.foldup.files.Names
import app.foldup.files.Targets
import app.foldup.state.Busy
import app.foldup.state.Ops
import app.foldup.state.OpResult
import app.foldup.state.Prefs
import app.foldup.state.Settings
import app.foldup.storage.Storage
import app.foldup.wu.WuViewer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A file shown in a list, with its subtitle computed off the main thread. */
data class Item(val file: File, val info: String)

/** What a list screen shows, and what it allows. */
data class ListSpec(
    val title: String,
    /** The folder shown, for a real folder (breadcrumb, paste, new folder, favorite). */
    val dir: File? = null,
    val grid: Boolean = false,
    val showPath: Boolean = false,
    val emptyTitle: String = "Rien ici…",
    val emptyHint: String = "",
    val load: suspend () -> List<File>,
)

@Composable
fun FilesScreen(spec: ListSpec, model: AppModel, ops: Ops, settings: Settings, toast: ToastState) {
    val context = LocalContext.current
    val c = MemoTheme.colors
    val version by ops.version.collectAsState()
    val busy by ops.busy.collectAsState()
    var items by remember(spec) { mutableStateOf<List<Item>?>(null) }
    var filter by remember(spec) { mutableStateOf<String?>(null) } // null: search closed
    var sortOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<File?>(null) }
    var zip by remember { mutableStateOf<File?>(null) }
    // Files waiting for a destination (Déplacer / Copier), and whether it is a move.
    var target by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) }

    LaunchedEffect(spec, version, settings.sort, settings.ascending, settings.showHidden, filter) {
        val query = filter
        items = withContext(Dispatchers.IO) {
            val files = if (spec.dir != null && !query.isNullOrBlank()) FileOps.search(spec.dir, query, settings.showHidden) else spec.load()
            // Chosen for another app: only what it can take (folders always, to go through).
            files.filter { it.isDirectory || model.accepts(it) }.map { Item(it, subtitle(it, spec.showPath || !query.isNullOrBlank())) }
        }
    }

    // A new list for each folder (as before), scrolled once to the file another app asked to show.
    val listState = rememberSaveable(spec, saver = LazyListState.Saver) { LazyListState() }
    LaunchedEffect(items) {
        val focus = model.focus ?: return@LaunchedEffect
        val list = items ?: return@LaunchedEffect
        model.focus = null
        val i = list.indexOfFirst { it.file == focus }
        if (i >= 0) listState.scrollToItem(i)
    }

    fun result(r: OpResult) = when (r) {
        is OpResult.Ok -> toast.show(r.message, r.undo?.let { "Annuler" to it })
        is OpResult.Failed -> toast.show(r.message, error = true)
    }
    /** Copy or move [files] into [dir]; the message offers to open it. */
    fun sendTo(files: List<File>, dir: File, move: Boolean) {
        Prefs.rememberTarget(dir)
        val done: (OpResult) -> Unit = { r ->
            when (r) {
                is OpResult.Ok -> toast.show("${r.message} · ${dir.name}", "Ouvrir" to { model.go(Screen.Folder(dir)) })
                is OpResult.Failed -> toast.show(r.message, error = true)
            }
        }
        if (move) ops.move(files, dir, done) else ops.copy(files, dir, done)
    }

    fun open(f: File) {
        model.highlighted.remove(f) // opened once: no longer outlined
        when {
            f.isDirectory -> model.go(Screen.Folder(f))
            model.pick != null -> model.pick.invoke(f)
            Names.extension(f) == "zip" -> zip = f
            // An image: WuOS's viewer, with the folder's other images to swipe through (as listed here).
            WuViewer.isImage(f) && model.viewImages(WuViewer.siblings(items.orEmpty().map { it.file }, f)) -> Unit
            !Storage.open(context, f) -> toast.show("Aucune app ne sait ouvrir ce fichier", error = true)
            else -> Unit
        }
    }

    val selecting = model.selection.isNotEmpty()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (selecting) {
                SelectionTop(model, items.orEmpty().map { it.file })
            } else {
                TopBar(spec.title, onBack = { model.back() }) {
                    if (spec.dir != null) {
                        IconBtn(Icons.search, "Chercher dans ce dossier", { filter = if (filter == null) "" else null })
                        val fav = Prefs.isFavorite(spec.dir)
                        IconBtn(Icons.star, if (fav) "Retirer des favoris" else "Ajouter aux favoris", {
                            Prefs.toggleFavorite(spec.dir)
                            toast.show(if (fav) "Retiré des favoris" else "Ajouté aux favoris")
                        }, tint = if (fav) c.primary else c.muted)
                        Box {
                            IconBtn(Icons.sort, "Trier", { sortOpen = true })
                            SortMenu(sortOpen, settings) { sortOpen = false }
                        }
                    }
                }
            }
            spec.dir?.let { Breadcrumb(it, model) }
            filter?.let { q ->
                OutlinedTextField(
                    value = q, onValueChange = { filter = it }, singleLine = true, placeholder = { Text("Chercher dans ce dossier") },
                    leadingIcon = { Icon(Icons.search, null, tint = c.muted) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.primary, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.primary),
                )
            }

            val list = items
            when {
                list == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.primary) }
                list.isEmpty() -> Empty(settings.theme, if (filter.isNullOrBlank()) spec.emptyTitle else "Rien trouvé…", if (filter.isNullOrBlank()) spec.emptyHint else "Essaie un autre mot.")
                spec.grid -> LazyVerticalGrid(
                    GridCells.Adaptive(108.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 160.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(list, key = { it.file.absolutePath }) { item ->
                        GridCell(item.file, item.file in model.selection, selecting, { open(item.file) }, { model.toggle(item.file) }, highlighted = item.file in model.highlighted)
                    }
                }
                else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 160.dp)) {
                    items(list, key = { it.file.absolutePath }) { item ->
                        FileRow(
                            item.file, item.info, item.file in model.selection, selecting,
                            onOpen = { open(item.file) }, onToggle = { model.toggle(item.file) },
                            favorite = item.file.isDirectory && item.file.absolutePath in settings.favorites,
                            highlighted = item.file in model.highlighted,
                        )
                    }
                }
            }
        }

        // Bottom: progress, then selection actions, paste bar, or the new-folder button.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            MemoToast(toast, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            busy?.let { BusyBar(it) }
            val clip = model.clipboard
            when {
                selecting -> ActionBar(
                    model = model,
                    onCopy = { target = model.selection.toList() to false },
                    onMove = { target = model.selection.toList() to true },
                    onOpenWith = { if (!Storage.openWith(context, model.selection.single())) toast.show("Aucune app ne sait ouvrir ce fichier", error = true) },
                    onShare = { Storage.share(context, model.selection.filter { it.isFile }) },
                    onDelete = { val sel = model.selection.toList(); model.selection.clear(); ops.delete(sel, ::result) },
                    onRename = { renaming = model.selection.single() },
                    onZip = { val sel = model.selection.toList(); model.selection.clear(); ops.compress(sel, spec.dir ?: sel.first().parentFile!!, ::result) },
                    onInfo = { info = model.selection.first() },
                )
                clip != null && spec.dir != null -> PasteBar(clip, spec.dir, onCancel = { model.clipboard = null }) {
                    model.clipboard = null
                    Prefs.rememberTarget(spec.dir)
                    if (clip.move) ops.move(clip.files, spec.dir, ::result) else ops.copy(clip.files, spec.dir, ::result)
                }
                clip != null -> HintBar("Ouvre un dossier pour y ${if (clip.move) "déplacer" else "coller"} ${clip.files.size} élément(s)") { model.clipboard = null }
                spec.dir != null -> Row(Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                    CatFab(onClick = { newFolder = true }, contentDescription = "Nouveau dossier", icon = Icons.newFolder)
                }
            }
        }
    }

    renaming?.let { f ->
        NameDialog("Renommer", f.name, "Renommer", onDismiss = { renaming = null }) { name ->
            renaming = null; model.selection.clear(); ops.rename(f, name, ::result)
        }
    }
    if (newFolder && spec.dir != null) {
        NameDialog("Nouveau dossier", "Nouveau dossier", "Créer", onDismiss = { newFolder = false }) { name ->
            newFolder = false; ops.newFolder(spec.dir, name, ::result)
        }
    }
    info?.let { InfoSheet(it) { info = null } }
    target?.let { (files, move) ->
        val targets = remember(files, settings.recentTargets, settings.favorites) {
            Targets.list(android.os.Environment.getExternalStorageDirectory(), settings.recentTargets, settings.favorites, files)
        }
        TargetSheet(
            move = move, count = files.size, targets = targets,
            onPick = { dir -> target = null; model.selection.clear(); sendTo(files, dir, move) },
            onOther = {
                target = null
                model.clipboard = Clipboard(files, move)
                model.selection.clear()
                toast.show("Ouvre le dossier voulu, puis « ${if (move) "Déplacer" else "Coller"} ici »")
            },
            onDismiss = { target = null },
        )
    }
    zip?.let { z -> ZipSheet(z, onDismiss = { zip = null }, onExtract = { zip = null; ops.extract(z, ::result) }, onOpenWith = { zip = null; if (!Storage.openWith(context, z)) toast.show("Aucune autre app pour ce fichier", error = true) }) }
}

/** Photos and videos as a grid of thumbnails. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridCell(f: File, selected: Boolean, selecting: Boolean, onOpen: () -> Unit, onToggle: () -> Unit, highlighted: Boolean = false) {
    val c = MemoTheme.colors
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
            .then(if (highlighted && !selected) Modifier.border(2.dp, c.primary, RoundedCornerShape(12.dp)) else Modifier)
            .combinedClickable(onClick = { if (selecting) onToggle() else onOpen() }, onLongClick = onToggle),
    ) {
        Box(Modifier.fillMaxSize()) { FileIconFill(f) }
        if (selected) {
            Box(Modifier.fillMaxSize().background(c.primary.copy(alpha = 0.30f)))
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.check, "Sélectionné", tint = c.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun FileIconFill(f: File) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) { FileIcon(f, maxWidth) }
}

/** "Stockage interne › DCIM › Camera": each part opens that folder. */
@Composable
private fun Breadcrumb(dir: File, model: AppModel) {
    val context = LocalContext.current
    val c = MemoTheme.colors
    val root = remember(dir) { Storage.rootOf(context, dir) }
    val label = remember(root) { Storage.volumes(context).firstOrNull { it.root == root }?.label ?: "Stockage" }
    val parts = remember(dir, root) {
        generateSequence(dir) { it.parentFile }.takeWhile { it.absolutePath.length >= root.absolutePath.length }.toList().reversed()
    }
    val scroll = rememberScrollState()
    LaunchedEffect(dir) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, f ->
            val last = i == parts.lastIndex
            Text(
                if (i == 0) label else f.name,
                color = if (last) c.primary else c.muted, fontFamily = Fonts.body,
                fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp,
                modifier = Modifier.clip(CircleShape).clickable(enabled = !last) { model.jumpTo(f) }.padding(horizontal = 8.dp, vertical = 6.dp),
            )
            if (!last) Icon(Icons.chevron, null, tint = c.muted.copy(alpha = 0.5f), modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun SelectionTop(model: AppModel, all: List<File>) {
    val c = MemoTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.x, "Annuler la sélection", { model.selection.clear() })
        Text(
            "${model.selection.size} sélectionné${if (model.selection.size > 1) "s" else ""}",
            color = c.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        IconBtn(Icons.selectAll, "Tout sélectionner", {
            if (model.selection.size == all.size) model.selection.clear()
            else { model.selection.clear(); model.selection.addAll(all) }
        })
    }
}

@Composable
private fun ActionBar(
    model: AppModel, onCopy: () -> Unit, onMove: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit,
    onOpenWith: () -> Unit, onRename: () -> Unit, onZip: () -> Unit, onInfo: () -> Unit,
) {
    val c = MemoTheme.colors
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface2)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Action(Icons.copy, "Copier", onCopy)
        Action(Icons.move, "Déplacer", onMove)
        Action(Icons.share, "Partager", onShare, enabled = model.selection.any { it.isFile })
        Action(Icons.trash, "Supprimer", onDelete, tint = c.danger)
        Box {
            Action(Icons.more, "Plus", { more = true })
            DropdownMenu(more, onDismissRequest = { more = false }, containerColor = c.surface) {
                if (model.selection.size == 1 && model.selection[0].isFile) DropdownMenuItem(text = { Text("Ouvrir avec…", color = c.text) }, leadingIcon = { Icon(Icons.share, null, tint = c.muted) }, onClick = { more = false; onOpenWith() })
                if (model.selection.size == 1) DropdownMenuItem(text = { Text("Renommer", color = c.text) }, leadingIcon = { Icon(Icons.edit, null, tint = c.muted) }, onClick = { more = false; onRename() })
                DropdownMenuItem(text = { Text("Compresser en .zip", color = c.text) }, leadingIcon = { Icon(Icons.zip, null, tint = c.muted) }, onClick = { more = false; onZip() })
                DropdownMenuItem(text = { Text("Infos", color = c.text) }, leadingIcon = { Icon(Icons.info, null, tint = c.muted) }, onClick = { more = false; onInfo() })
            }
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = MemoTheme.colors.text, enabled: Boolean = true) {
    val t = if (enabled) tint else tint.copy(alpha = 0.3f)
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = t, modifier = Modifier.size(22.dp))
        Text(label, color = t, fontFamily = Fonts.body, fontSize = 11.sp)
    }
}

@Composable
private fun PasteBar(clip: Clipboard, dir: File, onCancel: () -> Unit, onPaste: () -> Unit) {
    val c = MemoTheme.colors
    val n = clip.files.size
    // A folder cannot go inside itself: say so instead of failing later.
    val blocked = clip.files.any { it.isDirectory && FileOps.isInside(dir, it) }
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface2)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (blocked) "Impossible ici : c'est dans le dossier lui-même" else "$n élément${if (n > 1) "s" else ""} à ${if (clip.move) "déplacer" else "copier"}",
            color = if (blocked) c.danger else c.muted, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.weight(1f),
        )
        IconBtn(Icons.x, "Annuler", onCancel)
        PillButton(if (clip.move) "Déplacer ici" else "Coller ici", onPaste, enabled = !blocked)
    }
}

@Composable
private fun HintBar(text: String, onCancel: () -> Unit) {
    val c = MemoTheme.colors
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface2)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.weight(1f))
        IconBtn(Icons.x, "Annuler", onCancel)
    }
}

@Composable
fun BusyBar(b: Busy) {
    val c = MemoTheme.colors
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clip(CircleShape).background(c.surface2).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), color = c.primary, strokeWidth = 2.dp)
        Text(
            if (b.total > 1) "${b.label}… ${b.done + 1}/${b.total}" else "${b.label}…",
            color = c.text, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun SortMenu(open: Boolean, s: Settings, onDismiss: () -> Unit) {
    val c = MemoTheme.colors
    DropdownMenu(open, onDismissRequest = onDismiss, containerColor = c.surface) {
        listOf(FileOps.Sort.NAME to "Nom", FileOps.Sort.DATE to "Date", FileOps.Sort.SIZE to "Taille").forEach { (sort, label) ->
            val on = s.sort == sort
            DropdownMenuItem(
                text = { Text(label + if (on) (if (s.ascending) "  ↑" else "  ↓") else "", color = if (on) c.primary else c.text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) },
                onClick = {
                    // Tap the active one again to flip the order; a new one starts in its natural order.
                    Prefs.update { if (it.sort == sort) it.copy(ascending = !it.ascending) else it.copy(sort = sort, ascending = sort == FileOps.Sort.NAME) }
                    onDismiss()
                },
            )
        }
        DropdownMenuItem(
            text = { Text(if (s.showHidden) "Masquer les fichiers cachés" else "Afficher les fichiers cachés", color = c.text) },
            onClick = { Prefs.update { it.copy(showHidden = !it.showHidden) }; onDismiss() },
        )
    }
}

