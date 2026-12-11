package app.foldup.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.foldup.wu.WuLook
import app.foldup.R
import app.foldup.files.Names
import app.foldup.state.Prefs
import app.foldup.storage.rememberThumb
import app.foldup.update.UpdateCheck
import kotlinx.coroutines.delay
import java.io.File

// ---------------------------------------------------------------- Header --

/** A top bar: optional back, a title (or any content), trailing actions. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconBtn(Icons.back, "Retour", onBack)
        if (onBack == null) ScreenTitle(title, Modifier.weight(1f))
        else Text(
            title, color = MemoTheme.colors.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold,
            fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        actions()
    }
}

@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = MemoTheme.colors.muted, enabled: Boolean = true) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(22.dp)) }
}

/** Night → paper → WuOS's theme (when WuOS is there) → night. */
@Composable
fun ThemeToggle(theme: String) {
    val wuThere = WuLook.look != null
    val follow = Prefs.settings.value.followWuos && wuThere
    val (icon, label) = when {
        follow -> Icons.moon to "Thème de WuOS ; passer au thème nuit"
        theme == "neo" -> Icons.sun to "Passer au thème papier"
        wuThere -> Icons.link to "Suivre le thème de WuOS"
        else -> Icons.moon to "Passer au thème nuit"
    }
    IconBtn(icon, label, {
        Prefs.update {
            when {
                follow -> it.copy(followWuos = false, theme = "neo")
                theme == "neo" -> it.copy(followWuos = false, theme = "scrapbook")
                wuThere -> it.copy(followWuos = true)
                else -> it.copy(followWuos = false, theme = "neo")
            }
        }
    })
}

/** A small uppercase section label (as Kit-nNote's "ÉPINGLÉES"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = MemoTheme.colors.muted, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp, letterSpacing = 1.sp, modifier = modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp),
    )
}

// ---------------------------------------------------------------- Toast --

class ToastState {
    var message by mutableStateOf<String?>(null); private set
    var action by mutableStateOf<Pair<String, () -> Unit>?>(null); private set
    var error by mutableStateOf(false); private set
    var id by mutableIntStateOf(0); private set

    fun show(message: String, action: Pair<String, () -> Unit>? = null, error: Boolean = false) {
        this.message = message; this.action = action; this.error = error; id++
    }
    fun hide() { message = null; action = null }
}

@Composable
fun MemoToast(state: ToastState, modifier: Modifier = Modifier) {
    val c = MemoTheme.colors
    LaunchedEffect(state.id) {
        if (state.message != null) { delay(if (state.action != null) 6000 else 3000); state.hide() }
    }
    AnimatedVisibility(state.message != null, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        Row(
            Modifier.widthIn(max = 440.dp).clip(CircleShape).background(c.surface2).border(1.dp, c.border, CircleShape)
                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                state.message.orEmpty(), color = if (state.error) c.danger else c.text, fontFamily = Fonts.body, fontSize = 14.sp,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp),
            )
            state.action?.let { (label, run) ->
                Text(
                    label, color = c.primary, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 8.dp).clip(CircleShape).clickable(role = Role.Button) { run(); state.hide() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

// ----------------------------------------------------------- File rows --

private val IMG = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg")
private val VID = setOf("mp4", "mkv", "webm", "3gp", "mov", "avi")
private val AUD = setOf("mp3", "m4a", "ogg", "opus", "flac", "wav", "aac")
private val DOCS = setOf("pdf", "doc", "docx", "odt", "txt", "rtf", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp", "md")

/** Icon and accent colour for a file, by type. */
@Composable
fun typeOf(f: File): Pair<ImageVector, Color> {
    val c = MemoTheme.colors
    if (f.isDirectory) return Icons.folder to c.accent
    return when (Names.extension(f)) {
        in IMG -> Icons.image to c.primary
        in VID -> Icons.video to c.accent2
        in AUD -> Icons.music to c.accent
        in DOCS -> Icons.doc to c.accent2
        "zip" -> Icons.zip to c.primary
        "apk" -> Icons.apk to c.accent
        else -> Icons.file to c.muted
    }
}

/** A file's thumbnail if it has one, else its type icon on a soft tile. */
@Composable
fun FileIcon(f: File, size: Dp = 44.dp) {
    val px = with(LocalDensity.current) { size.roundToPx() * 2 }
    val thumb by rememberThumb(f, px)
    val (icon, tint) = typeOf(f)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        val t = thumb
        if (t != null) Image(t, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** "12 éléments · il y a 3 jours" or "1,2 Mo · hier". Reads the disk: call it off the main thread. */
fun subtitle(f: File, showPath: Boolean = false): String {
    val date = Names.date(f.lastModified())
    val what = if (f.isDirectory) {
        val n = f.list()?.count { !it.startsWith(".") } ?: 0
        if (n == 0) "Vide" else if (n == 1) "1 élément" else "$n éléments"
    } else Names.size(f.length())
    val base = "$what · $date"
    return if (showPath) "${f.parentFile?.name ?: ""} · $base" else base
}

/** One file or folder: tap opens, long-press selects (then taps toggle). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(f: File, info: String, selected: Boolean, selecting: Boolean, onOpen: () -> Unit, onToggle: () -> Unit, favorite: Boolean = false, highlighted: Boolean = false) {
    val c = MemoTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) c.primary.copy(alpha = 0.14f) else if (highlighted) c.primary.copy(alpha = 0.07f) else Color.Transparent)
            // Handed over by another app: outlined until opened once (not selected: one tap opens it).
            .then(if (highlighted && !selected) Modifier.border(1.5.dp, c.primary, RoundedCornerShape(14.dp)) else Modifier)
            .combinedClickable(onClick = { if (selecting) onToggle() else onOpen() }, onLongClick = onToggle, onLongClickLabel = "Sélectionner")
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            FileIcon(f)
            if (selected) Box(
                Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(c.primary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.check, null, tint = c.onPrimary, modifier = Modifier.size(14.dp)) }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.name, color = c.text, fontFamily = Fonts.body, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (favorite) Paw(14.dp, c.primary, Modifier.padding(start = 6.dp))
            }
            Text(info, color = c.muted, fontFamily = Fonts.body, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (f.isDirectory && !selecting) Icon(Icons.chevron, null, tint = c.muted.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
    }
}

/** Empty state with the folder buddy, asleep. */
@Composable
fun Empty(theme: String, title: String, hint: String) {
    val c = MemoTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(if (theme == "scrapbook") R.drawable.buddy_sleep_paper else R.drawable.buddy_sleep_neo), null,
            modifier = Modifier.widthIn(max = 180.dp).fillMaxWidth(),
        )
        Text(title, color = c.primary, fontFamily = Fonts.script, fontSize = 30.sp)
        Text(hint, color = c.muted, fontFamily = Fonts.body, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

// --------------------------------------------------------------- Dialogs --

/** A name to type (rename, new folder): the part before the extension is pre-selected. */
@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val c = MemoTheme.colors
    val dot = initial.lastIndexOf('.').takeIf { it > 0 } ?: initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, dot))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val problem = if (value.text.isEmpty()) null else Names.problem(value.text.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg2,
        title = { Text(title, color = c.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = value, onValueChange = { value = it }, singleLine = true, isError = problem != null,
                supportingText = { problem?.let { Text(it) } },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.primary, unfocusedBorderColor = c.border, cursorColor = c.primary,
                    focusedTextColor = c.text, unfocusedTextColor = c.text,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.text.trim()) }, enabled = value.text.isNotBlank() && problem == null) {
                Text(confirm, color = c.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = c.muted) } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = MemoTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg2,
        title = { Text(title, color = c.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold) },
        text = { Text(text, color = c.muted, fontFamily = Fonts.body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = c.danger, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = c.muted) } },
    )
}

// ---------------------------------------------------------- Update pill --

@Composable
fun UpdatePill() {
    val context = LocalContext.current
    var available by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { available = UpdateCheck.isUpdateAvailable() }
    if (!available) return
    val c = MemoTheme.colors
    Row(
        Modifier.padding(start = 16.dp, top = 4.dp).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
            .clickable(role = Role.Button) {
                openUpdate(context)
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.download, null, tint = c.primary, modifier = Modifier.size(14.dp))
        Text("Nouvelle version disponible", color = c.primary, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Through WuOS (it downloads, Android asks « Mettre à jour ? »); else the browser. */
fun openUpdate(context: Context) {
    try {
        context.startActivity(Intent("app.wuos.action.UPDATE_Fold-Up").setPackage("app.wuos").putExtra("package", context.packageName))
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateCheck.APK_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

private sealed interface Check {
    data object Local : Check
    data object Asking : Check
    data object UpToDate : Check
    data class Newer(val build: Int) : Check
    data object Failed : Check
}

/** When the update does not come by itself: asks now, and updates from here (else downloads the latest anyway). */
@Composable
fun UpdateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = MemoTheme.colors
    val mine = app.foldup.BuildConfig.BUILD_NUMBER
    var tries by remember { mutableIntStateOf(0) }
    var check by remember { mutableStateOf<Check>(if (mine <= 1) Check.Local else Check.Asking) }
    LaunchedEffect(tries) {
        if (check == Check.Local) return@LaunchedEffect
        check = Check.Asking
        val latest = UpdateCheck.latestBuild()
        check = when {
            latest == null -> Check.Failed
            latest > mine -> Check.Newer(latest)
            else -> Check.UpToDate
        }
    }
    val text = when (val k = check) {
        Check.Local -> "Build local : il ne cherche pas de mise à jour."
        Check.Asking -> "Vérification…"
        Check.UpToDate -> "Fold-Up est à jour (build $mine)."
        is Check.Newer -> "Le build ${k.build} est disponible (tu as le build $mine)."
        Check.Failed -> "Vérification impossible : pas de réponse en ligne. Réessaie, ou télécharge la dernière version quand même."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg2,
        title = { Text("Mise à jour", color = c.text, fontFamily = MemoTheme.type.display, fontWeight = FontWeight.Bold) },
        text = { Text(text, color = c.muted, fontFamily = Fonts.body) },
        confirmButton = {
            when (check) {
                is Check.Newer -> TextButton(onClick = { openUpdate(context); onDismiss() }) { Text("Mettre à jour", color = c.primary, fontWeight = FontWeight.SemiBold) }
                Check.Failed -> TextButton(onClick = { tries++ }) { Text("Réessayer", color = c.primary, fontWeight = FontWeight.SemiBold) }
                else -> TextButton(onClick = onDismiss) { Text("OK", color = c.primary, fontWeight = FontWeight.SemiBold) }
            }
        },
        dismissButton = when (check) {
            Check.Failed -> ({ TextButton(onClick = { openUpdate(context); onDismiss() }) { Text("Télécharger la dernière version", color = c.muted) } })
            is Check.Newer -> ({ TextButton(onClick = onDismiss) { Text("Plus tard", color = c.muted) } })
            else -> null
        },
    )
}
