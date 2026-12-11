package app.foldup.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.foldup.files.Names
import app.foldup.state.Ops
import app.foldup.state.Prefs
import app.foldup.state.Settings
import app.foldup.storage.Category
import app.foldup.storage.CategoryStats
import app.foldup.storage.Media
import app.foldup.storage.Storage
import app.foldup.storage.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class HomeData(
    val volumes: List<Volume>,
    val stats: Map<Category, CategoryStats>,
    val recent: List<Item>,
    val trashCount: Int,
)

private fun iconOf(c: Category): ImageVector = when (c) {
    Category.PHOTOS -> Icons.image
    Category.VIDEOS -> Icons.video
    Category.MUSIC -> Icons.music
    Category.DOCUMENTS -> Icons.doc
    Category.DOWNLOADS -> Icons.download
    Category.APKS -> Icons.apk
}

@Composable
fun HomeScreen(model: AppModel, ops: Ops, settings: Settings, toast: ToastState) {
    val context = LocalContext.current
    val c = MemoTheme.colors
    val version by ops.version.collectAsState()
    val busy by ops.busy.collectAsState()
    var data by remember { mutableStateOf<HomeData?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(version) {
        data = withContext(Dispatchers.IO) {
            val volumes = Storage.volumes(context)
            HomeData(
                volumes = volumes,
                stats = Category.entries.associateWith { Media.stats(context, it) },
                // Asked for texts (Kit-nNote): the recent texts instead.
                recent = (if (model.texts) Media.texts(context) else Media.recent(context, 12).filter(model.accepts))
                    .map { Item(it, subtitle(it, showPath = true)) },
                trashCount = volumes.sumOf { runCatching { ops.trashFor(it.root).list().size }.getOrDefault(0) },
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
            item {
                TopBar("Fold-Up", onBack = null) {
                    var updating by remember { mutableStateOf(false) }
                    IconBtn(Icons.update, "Vérifier les mises à jour", { updating = true })
                    if (updating) UpdateDialog { updating = false }
                    IconBtn(Icons.trash, "Corbeille", { model.go(Screen.Trash) })
                    ThemeToggle(settings.theme)
                }
            }
            item { UpdatePill() }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Chercher dans tout le téléphone") },
                    leadingIcon = { Icon(Icons.search, null, tint = c.muted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) model.go(Screen.Search(query.trim())) }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.primary, unfocusedBorderColor = c.border, focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surface, focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.primary,
                    ),
                )
            }

            val d = data
            if (d != null) {
                // Asked for a text (Kit-nNote): the recent texts first, one touch away.
                if (model.texts) {
                    item { SectionLabel("Textes récents") }
                    if (d.recent.isEmpty()) item {
                        Text("Aucun fichier texte trouvé : parcours un dossier ci-dessous.", color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 20.dp))
                    }
                    items(d.recent, key = { "t" + it.file.absolutePath }) { item ->
                        FileRow(item.file, item.info, selected = false, selecting = false, onOpen = { model.pick?.invoke(item.file) },
                            onToggle = { model.go(Screen.Folder(item.file.parentFile!!)) })
                    }
                }
                items(d.volumes, key = { it.root.path }) { v ->
                    VolumeCard(v, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), onOpen = { model.go(Screen.Folder(v.root)) }, onClean = if (!v.removable) ({ model.go(Screen.Clean) }) else null)
                }

                item { SectionLabel("Favoris") }
                item { Favorites(settings, model, toast) }

                item { SectionLabel("Catégories") }
                item {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // For a text: only where texts are (no photos, videos, music, APK).
                        val shown = if (model.texts) listOf(Category.DOCUMENTS, Category.DOWNLOADS) else Category.entries
                        shown.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { cat ->
                                    CategoryTile(cat, d.stats[cat], Modifier.weight(1f)) { model.go(Screen.Files(cat)) }
                                }
                            }
                        }
                    }
                }

                if (d.recent.isNotEmpty() && !model.texts) {
                    item { SectionLabel("Récents") }
                    items(d.recent, key = { "r" + it.file.absolutePath }) { item ->
                        FileRow(item.file, item.info, selected = false, selecting = false, onOpen = {
                            if (model.pick != null) model.pick.invoke(item.file)
                            else if (!Storage.open(context, item.file)) toast.show("Aucune app ne sait ouvrir ce fichier", error = true)
                        }, onToggle = { model.go(Screen.Folder(item.file.parentFile!!)) })
                    }
                }

                item {
                    Row(
                        Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                            .clickable { model.go(Screen.Trash) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.trash, null, tint = c.muted, modifier = Modifier.size(22.dp))
                        Text("Corbeille", color = c.text, fontFamily = Fonts.body, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        Text(if (d.trashCount == 0) "Vide" else "${d.trashCount} élément${if (d.trashCount > 1) "s" else ""}", color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp)
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            MemoToast(toast, Modifier.padding(16.dp))
            busy?.let { BusyBar(it) }
        }
    }
}

/** One storage: its name, a gradient bar of what is used, what is left. */
@Composable
private fun VolumeCard(v: Volume, modifier: Modifier, onOpen: () -> Unit, onClean: (() -> Unit)?) {
    val c = MemoTheme.colors
    val total = v.total.coerceAtLeast(1)
    val used = total - v.free
    MemoCard(modifier.fillMaxWidth(), onClick = onOpen) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.folder, null, tint = c.accent, modifier = Modifier.size(22.dp))
                Text(v.label, color = c.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
                Icon(Icons.chevron, null, tint = c.muted, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.surface2)) {
                Box(Modifier.fillMaxWidth((used.toFloat() / total).coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(c.grad)))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${Names.size(v.free)} libres sur ${Names.size(total)}", color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (onClean != null) {
                    Row(
                        Modifier.clip(CircleShape).background(c.primary.copy(alpha = 0.14f)).clickable(role = Role.Button, onClick = onClean)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.broom, null, tint = c.primary, modifier = Modifier.size(16.dp))
                        Text("Faire de la place", color = c.primary, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(cat: Category, stats: CategoryStats?, modifier: Modifier, onClick: () -> Unit) {
    val c = MemoTheme.colors
    MemoCard(modifier, onClick = onClick) {
        Column(Modifier.padding(14.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(c.grad.map { it.copy(alpha = 0.22f) })), contentAlignment = Alignment.Center) {
                Icon(iconOf(cat), null, tint = c.primary, modifier = Modifier.size(22.dp))
            }
            Text(cat.label, color = c.text, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stats?.let { if (it.count == 0) "Aucun" else "${it.count} · ${Names.size(it.bytes)}" } ?: "…",
                color = c.muted, fontFamily = Fonts.body, fontSize = 12.sp,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Favorites(settings: Settings, model: AppModel, toast: ToastState) {
    val c = MemoTheme.colors
    // WuTorrent's downloads: always pinned first, as soon as the folder exists.
    val torrents = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "WuTorrent")
        .takeIf { it.isDirectory }
    val favs = settings.favorites.map(::File).filter { it.isDirectory && it != torrents }
    if (torrents != null) {
        Row(
            Modifier.padding(start = 16.dp, bottom = if (favs.isEmpty()) 0.dp else 8.dp).clip(CircleShape).background(c.surface)
                .clickable(onClickLabel = "Ouvrir les téléchargements de WuTorrent") { model.go(Screen.Folder(torrents)) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.download, null, tint = c.primary, modifier = Modifier.size(16.dp))
            Text("Torrents", color = c.text, fontFamily = Fonts.body, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
        }
        if (favs.isEmpty()) return
    }
    if (favs.isEmpty()) {
        Text("Touche ☆ dans un dossier pour l'épingler ici.", color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(favs, key = { it.absolutePath }) { f ->
            Row(
                Modifier.clip(CircleShape).background(c.surface)
                    .combinedClickable(
                        onClick = { model.go(Screen.Folder(f)) },
                        onLongClick = {
                            Prefs.toggleFavorite(f)
                            toast.show("« ${f.name} » retiré des favoris", "Annuler" to { Prefs.toggleFavorite(f) })
                        },
                        onLongClickLabel = "Retirer des favoris",
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Paw(16.dp, c.primary)
                Text(f.name, color = c.text, fontFamily = Fonts.body, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
