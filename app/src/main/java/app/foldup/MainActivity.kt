package app.foldup

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.foldup.files.Readable
import app.foldup.state.OpResult
import app.foldup.state.Ops
import app.foldup.state.Prefs
import app.foldup.storage.Category
import app.foldup.storage.Media
import app.foldup.storage.Storage
import app.foldup.ui.AppBackground
import app.foldup.ui.AppModel
import app.foldup.ui.CleanScreen
import app.foldup.ui.FilesScreen
import app.foldup.ui.Fonts
import app.foldup.ui.HomeScreen
import app.foldup.ui.IconBtn
import app.foldup.ui.Icons
import app.foldup.ui.ListSpec
import app.foldup.ui.MemoClockTheme
import app.foldup.wu.WuLook
import app.foldup.wu.WuViewer
import app.foldup.ui.MemoTheme
import app.foldup.ui.PillButton
import app.foldup.ui.Screen
import app.foldup.ui.ToastState
import app.foldup.ui.TrashScreen
import app.foldup.files.FileOps
import app.foldup.files.ShowFile
import java.io.File

class MainActivity : ComponentActivity() {
    companion object {
        /** Extra another app (WuOS) sets to open a screen directly: [OPEN_PHOTOS]. */
        const val EXTRA_OPEN = "app.foldup.extra.OPEN"
        const val OPEN_PHOTOS = "photos"
        private const val KEY_HANDED = "wuos.viewer.handed"
    }

    /** The paths last handed to WuOS's viewer: only these can come back to be put in the trash. */
    private var handed = ArrayList<String>()

    /** Images WuOS's viewer asked to delete (« Supprimer »): put in the trash once shown, with « Annuler ». */
    private var toTrash by mutableStateOf<List<File>>(emptyList())

    /** WuOS's viewer, opened for its answer (registered here: it still arrives if Fold-Up was rebuilt meanwhile). */
    private val viewer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val answer = runCatching { r.data?.getStringArrayListExtra(WuViewer.EXTRA_DELETE) }.getOrNull()
        toTrash = runCatching { WuViewer.toTrash(r.resultCode, answer, handed, Storage.volumes(this).map { it.root }) }.getOrDefault(emptyList())
        handed = ArrayList()
    }

    /** The images in WuOS's viewer; false when it is not there (or refused): opened as any other file then. */
    private fun viewImages(s: WuViewer.Siblings): Boolean {
        if (!WuViewer.available(this)) return false
        val intent = runCatching { WuViewer.intent(this, s) }.getOrNull() ?: return false
        return try {
            handed = ArrayList(intent.getStringArrayExtra(WuViewer.EXTRA_PATHS).orEmpty().toList())
            viewer.launch(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (handed.isNotEmpty()) outState.putStringArrayList(KEY_HANDED, handed)
    }

    /** Another app asked for a file ("choose a file", e.g. Kit-nNote's "Ouvrir"). */
    private val picking get() = intent?.action == Intent.ACTION_GET_CONTENT

    /** Hand [file] back to the app that asked, read only, and close. */
    private fun giveBack(file: File) {
        val uri = Storage.uri(this, file)
        val result = Intent()
            .setDataAndType(uri, Storage.mime(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        result.clipData = ClipData.newRawUri(file.name, uri)
        setResult(RESULT_OK, result)
        finish()
    }

    /** Another app asked to show one of its files (MemoChat's "Voir dans Fold-Up"). */
    private fun shown(): ShowFile.Target? {
        val roots = Storage.volumes(this).map { it.root }
        val downloads = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
        return when (intent?.action) {
            ShowFile.ACTION -> ShowFile.resolve(intent.getStringExtra(ShowFile.EXTRA_PATH), roots)
            // Android's downloads notification: the Download folder.
            android.app.DownloadManager.ACTION_VIEW_DOWNLOADS -> ShowFile.resolve(downloads.path, roots)
            // A file to open: where it is, found from its link; else the Download folder (where downloads land).
            Intent.ACTION_VIEW -> runCatching { pathOf(intent.data) }.getOrNull()?.let { ShowFile.resolve(it, roots) }
                ?: ShowFile.resolve(downloads.path, roots)
            else -> null
        }
    }

    /**
     * The real path behind a link another app gave: a file:// path as it is; a content:// link by
     * its « _data » column when the app shares it, else by its name in the Download folder (Nyx's
     * downloads). Null when it can't be found (only a copy could be read then).
     */
    private fun pathOf(uri: android.net.Uri?): String? {
        if (uri == null) return null
        if (uri.scheme == "file") return uri.path
        if (uri.scheme != "content") return null
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            c.getColumnIndex("_data").takeIf { it >= 0 }?.let { i -> c.getString(i)?.takeIf { it.startsWith("/") && File(it).exists() }?.let { return it } }
            val name = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { c.getString(it) }
            if (!name.isNullOrBlank() && '/' !in name) {
                val inDownloads = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), name)
                if (inDownloads.exists()) return inDownloads.path
            }
        }
        return null
    }

    /** The types asked: the intent's, and its list of several (EXTRA_MIME_TYPES). */
    private fun askedTypes(): List<String> =
        (listOfNotNull(intent?.type) + intent?.getStringArrayExtra(Intent.EXTRA_MIME_TYPES).orEmpty()).distinct()

    /** The name of the app that asked for a file, for the banner. */
    private fun askingApp(): String? = callingActivity?.packageName?.let { pkg ->
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
    }

    override fun onResume() {
        super.onResume()
        WuLook.refresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getStringArrayList(KEY_HANDED)?.let { handed = it }
        enableEdgeToEdge()
        val ops = Ops(applicationContext)
        val picking = picking
        val asking = if (picking) askingApp() else null
        // The types the asking app can take (Kit-nNote: texts only).
        val asked = if (picking) askedTypes() else emptyList()
        val shown = shown()
        // WuOS's "Photos" button: start on all the photos (not on a rotation).
        val openPhotos = savedInstanceState == null && intent?.getStringExtra(EXTRA_OPEN) == OPEN_PHOTOS
        setContent {
            val settings by Prefs.settings.collectAsStateWithLifecycle()
            val model = remember {
                AppModel(
                    pick = if (picking) ::giveBack else null,
                    accepts = { f -> !picking || Readable.accepts(asked, Storage.mime(f)) },
                    texts = picking && Readable.onlyText(asked),
                    viewImages = ::viewImages,
                ).also { m ->
                    // Its folder, above Home (Back leads there), the file outlined: one tap opens it.
                    shown?.let { t ->
                        m.go(Screen.Folder(t.dir))
                        t.file?.let { m.highlighted.add(it); m.focus = it }
                    }
                    if (shown == null && openPhotos) m.go(Screen.Files(Category.PHOTOS))
                }
            }
            val toast = remember { ToastState() }
            // « Supprimer » in WuOS's viewer: to the trash, as Fold-Up's own « Supprimer » does.
            LaunchedEffect(toTrash) {
                val files = toTrash
                if (files.isEmpty()) return@LaunchedEffect
                toTrash = emptyList()
                ops.delete(files) { r ->
                    when (r) {
                        is OpResult.Ok -> toast.show(r.message, r.undo?.let { "Annuler" to it })
                        is OpResult.Failed -> toast.show(r.message, error = true)
                    }
                }
            }
            var access by remember { mutableStateOf(Storage.hasAccess(this)) }
            LifecycleResumeEffect(Unit) {
                access = Storage.hasAccess(this@MainActivity)
                onPauseOrDispose { }
            }
            BackHandler(enabled = model.selection.isNotEmpty() || model.stack.size > 1) { model.back() }

            MemoClockTheme(settings.theme, settings.followWuos) {
                AppBackground {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        if (picking) PickBanner(asking) { finish() }
                        Box(Modifier.fillMaxSize()) {
                            if (!access) {
                                AccessScreen(settings.theme) { access = Storage.hasAccess(this@MainActivity) }
                            } else {
                                val context = LocalContext.current
                                when (val s = model.current) {
                                    Screen.Home -> HomeScreen(model, ops, settings, toast)
                                    is Screen.Folder -> FilesScreen(
                                        remember(s.dir) {
                                            ListSpec(
                                                title = s.dir.name, dir = s.dir, emptyTitle = "Dossier vide…", emptyHint = "Touche le + pour y créer un dossier.",
                                                load = { FileOps.list(s.dir, Prefs.settings.value.sort, Prefs.settings.value.ascending, Prefs.settings.value.showHidden) },
                                            )
                                        },
                                        model, ops, settings, toast,
                                    )
                                    is Screen.Files -> FilesScreen(
                                        remember(s.category) {
                                            ListSpec(
                                                title = s.category.label,
                                                grid = s.category == Category.PHOTOS || s.category == Category.VIDEOS,
                                                showPath = true, emptyTitle = "Rien par ici…",
                                                load = { Media.list(context, s.category) },
                                            )
                                        },
                                        model, ops, settings, toast,
                                    )
                                    is Screen.Search -> FilesScreen(
                                        remember(s.query) {
                                            ListSpec(title = "« ${s.query} »", showPath = true, emptyTitle = "Rien trouvé…", emptyHint = "Essaie un autre mot.", load = { Media.search(context, s.query) })
                                        },
                                        model, ops, settings, toast,
                                    )
                                    Screen.Clean -> CleanScreen(model, ops, toast)
                                    Screen.Trash -> TrashScreen(model, ops, settings.theme, toast)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Shown while another app waits for a file: what to do, and a way out. */
@Composable
private fun PickBanner(asking: String?, onCancel: () -> Unit) {
    val c = MemoTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(16.dp))
            .background(c.surface).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (asking != null) "Choisis un fichier pour $asking" else "Choisis un fichier",
            color = c.primary, fontFamily = Fonts.body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
            modifier = Modifier.weight(1f),
        )
        IconBtn(Icons.x, "Annuler", onCancel)
    }
}

/** First launch: explain why, then send to the "All files access" setting. */
@Composable
private fun AccessScreen(theme: String, onChecked: () -> Unit) {
    val c = MemoTheme.colors
    val context = LocalContext.current
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChecked() }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painterResource(if (theme == "scrapbook") R.drawable.buddy_wave_paper else R.drawable.buddy_wave_neo), null,
            modifier = Modifier.widthIn(max = 220.dp).fillMaxWidth(),
        )
        Text("Bonjour !", color = c.primary, fontFamily = Fonts.script, fontSize = 40.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pour ranger tes fichiers, Fold-Up a besoin de les voir. Android appelle ça « Accès à tous les fichiers ». " +
                "Rien ne quitte ton téléphone : l'app n'envoie aucun fichier nulle part.",
            color = c.text, fontFamily = Fonts.body, fontSize = 16.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        PillButton("Autoriser", {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.startActivity(Storage.accessSettings(context))
            else legacy.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Text("Dans la page qui s'ouvre, active l'interrupteur, puis reviens ici.", color = c.muted, fontFamily = Fonts.body, fontSize = 13.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Normal)
    }
}
