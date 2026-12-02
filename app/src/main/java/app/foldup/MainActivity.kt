package app.foldup

import android.Manifest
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import app.foldup.ui.ListSpec
import app.foldup.ui.MemoClockTheme
import app.foldup.ui.MemoTheme
import app.foldup.ui.PillButton
import app.foldup.ui.Screen
import app.foldup.ui.ToastState
import app.foldup.ui.TrashScreen
import app.foldup.files.FileOps

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val ops = Ops(applicationContext)
        setContent {
            val settings by Prefs.settings.collectAsStateWithLifecycle()
            val model = remember { AppModel() }
            val toast = remember { ToastState() }
            var access by remember { mutableStateOf(Storage.hasAccess(this)) }
            LifecycleResumeEffect(Unit) {
                access = Storage.hasAccess(this@MainActivity)
                onPauseOrDispose { }
            }
            BackHandler(enabled = model.selection.isNotEmpty() || model.stack.size > 1) { model.back() }

            MemoClockTheme(settings.theme) {
                AppBackground {
                    Box(Modifier.fillMaxSize().statusBarsPadding()) {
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
