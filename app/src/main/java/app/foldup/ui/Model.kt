package app.foldup.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.foldup.storage.Category
import app.foldup.wu.WuViewer
import java.io.File

/** Where the user is. Screens stack up; Back pops one. */
sealed interface Screen {
    data object Home : Screen
    data class Folder(val dir: File) : Screen
    data class Files(val category: Category) : Screen
    data class Search(val query: String) : Screen
    data object Clean : Screen
    data object Trash : Screen
}

/** Files waiting to be pasted somewhere: copied or moved. */
data class Clipboard(val files: List<File>, val move: Boolean)

/**
 * The app's navigation and selection, observed by Compose.
 * [pick] is set when another app asked for a file ("choose a file"):
 * touching a file then hands it back instead of opening it. [accepts]:
 * the files that app can take (the others are not shown); [texts]: it asked
 * only for text (Kit-nNote), the recent texts come first. [viewImages]: opens
 * images in WuOS's viewer (false: not there, they open as any other file).
 */
class AppModel(
    val pick: ((File) -> Unit)? = null,
    val accepts: (File) -> Boolean = { true },
    val texts: Boolean = false,
    val viewImages: (WuViewer.Siblings) -> Boolean = { false },
) {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()

    /** Selected files (long-press to start). */
    val selection = mutableStateListOf<File>()
    var clipboard by mutableStateOf<Clipboard?>(null)

    /** A file another app asked to show (ShowFile): its folder's list scrolls to it, once. */
    var focus by mutableStateOf<File?>(null)

    /** Files another app handed over: outlined (not selected) until each is opened once. */
    val highlighted = mutableStateListOf<File>()

    fun go(s: Screen) {
        selection.clear()
        stack.add(s)
    }

    /** Back: first leave selection mode, then go up one screen. Returns false at the top. */
    fun back(): Boolean = when {
        selection.isNotEmpty() -> { selection.clear(); true }
        stack.size > 1 -> { stack.removeAt(stack.lastIndex); true }
        else -> false
    }

    /**
     * Breadcrumb tap: back to [dir] if it was opened on the way here,
     * otherwise it replaces the folders opened since the last other screen.
     */
    fun jumpTo(dir: File) {
        selection.clear()
        val i = stack.indexOfLast { it == Screen.Folder(dir) }
        if (i >= 0) {
            while (stack.lastIndex > i) stack.removeAt(stack.lastIndex)
            return
        }
        while (stack.size > 1 && stack.last() is Screen.Folder) stack.removeAt(stack.lastIndex)
        stack.add(Screen.Folder(dir))
    }

    fun toggle(f: File) {
        if (f in selection) selection.remove(f) else selection.add(f)
    }
}
