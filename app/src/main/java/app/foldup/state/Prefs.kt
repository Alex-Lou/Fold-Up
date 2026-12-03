package app.foldup.state

import android.content.Context
import android.os.Environment
import app.foldup.files.FileOps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class Settings(
    val theme: String = "neo",
    /** Follow WuOS's theme and fonts when WuOS is there (else [theme]). */
    val followWuos: Boolean = true,
    val sort: FileOps.Sort = FileOps.Sort.NAME,
    val ascending: Boolean = true,
    val showHidden: Boolean = false,
    val favorites: List<String> = emptyList(),
    /** The last folders things were copied or moved to, newest first. */
    val recentTargets: List<String> = emptyList(),
)

/** The few things remembered between launches, in SharedPreferences. */
object Prefs {
    private const val FILE = "foldup"
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()
    private lateinit var appContext: Context

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        val p = appContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val favs = if (p.contains("favorites")) {
            p.getString("favorites", "").orEmpty().split('\n').filter { it.isNotBlank() }
        } else defaultFavorites()
        _settings.value = Settings(
            theme = p.getString("theme", "neo") ?: "neo",
            followWuos = p.getBoolean("followWuos", true),
            sort = runCatching { FileOps.Sort.valueOf(p.getString("sort", "NAME")!!) }.getOrDefault(FileOps.Sort.NAME),
            ascending = p.getBoolean("ascending", true),
            showHidden = p.getBoolean("showHidden", false),
            favorites = favs,
            recentTargets = p.getString("recentTargets", "").orEmpty().split('\n').filter { it.isNotBlank() },
        )
    }

    /** First launch: the folders people open most, when they exist. */
    private fun defaultFavorites(): List<String> {
        val root = Environment.getExternalStorageDirectory()
        return listOf("DCIM/Camera", "Download", "Pictures/Screenshots", "DCIM/Screenshots", "Android/media/com.whatsapp/WhatsApp/Media")
            .map { File(root, it) }.filter { it.isDirectory }.map { it.absolutePath }
    }

    fun update(change: (Settings) -> Settings) {
        val s = change(_settings.value)
        _settings.value = s
        appContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("theme", s.theme)
            .putBoolean("followWuos", s.followWuos)
            .putString("sort", s.sort.name)
            .putBoolean("ascending", s.ascending)
            .putBoolean("showHidden", s.showHidden)
            .putString("favorites", s.favorites.joinToString("\n"))
            .putString("recentTargets", s.recentTargets.joinToString("\n"))
            .apply()
    }

    fun isFavorite(f: File) = f.absolutePath in _settings.value.favorites

    fun rememberTarget(dir: File) = update { it.copy(recentTargets = app.foldup.files.Targets.remember(it.recentTargets, dir)) }

    fun toggleFavorite(f: File) = update { s ->
        val p = f.absolutePath
        s.copy(favorites = if (p in s.favorites) s.favorites - p else s.favorites + p)
    }
}
