package app.foldup.state

import android.content.Context
import app.foldup.files.FileOps
import app.foldup.files.Trash
import app.foldup.files.Zip
import app.foldup.storage.Storage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** What the UI shows while something runs, and when it is done. */
data class Busy(val label: String, val done: Int, val total: Int)

sealed interface OpResult {
    data class Ok(val message: String, val undo: (() -> Unit)? = null) : OpResult
    data class Failed(val message: String) : OpResult
}

/**
 * Runs file operations one after the other, off the main thread, with
 * progress. Every change is reported to Android's media index (old and new
 * paths), and [version] ticks so screens reload what they show.
 */
class Ops(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()

    private val _busy = MutableStateFlow<Busy?>(null)
    val busy: StateFlow<Busy?> = _busy.asStateFlow()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun trashFor(f: File) = Trash(Storage.rootOf(context, f))

    /** Every path under [f] before it moves, so the index forgets the old ones. */
    private fun pathsOf(f: File): List<File> = if (f.isDirectory) f.walkTopDown().toList() else listOf(f)

    private fun run(
        label: String,
        items: List<File>,
        onResult: (OpResult) -> Unit,
        each: (File) -> File?,
        message: (Int) -> String,
        undo: ((List<File>) -> Unit)? = null,
    ) {
        scope.launch {
            lock.withLock {
                val changed = ArrayList<File>()
                val produced = ArrayList<File>()
                var error: String? = null
                withContext(Dispatchers.IO) {
                    for ((i, f) in items.withIndex()) {
                        _busy.value = Busy(label, i, items.size)
                        try {
                            changed += pathsOf(f)
                            each(f)?.let { produced += it; changed += pathsOf(it) }
                        } catch (e: Exception) {
                            error = e.message ?: "Une erreur est survenue"
                            break
                        }
                    }
                    Storage.rescan(context, changed)
                }
                _busy.value = null
                _version.value++
                error?.let { app.foldup.wu.WuJournal.warn(context, "$label : $it") }
                onResult(
                    error?.let { OpResult.Failed(if (produced.isEmpty()) it else "${produced.size} fait(s), puis : $it") }
                        ?: OpResult.Ok(message(produced.size), undo?.let { u -> { u(produced) } }),
                )
            }
        }
    }

    private fun plural(n: Int, one: String, many: String) = if (n > 1) "$n $many" else "$n $one"

    fun copy(items: List<File>, dst: File, onResult: (OpResult) -> Unit) =
        run("Copie", items, onResult, { FileOps.copyInto(it, dst) }, { "${plural(it, "élément copié", "éléments copiés")}" })

    fun move(items: List<File>, dst: File, onResult: (OpResult) -> Unit) =
        run("Déplacement", items, onResult, { FileOps.moveInto(it, dst) }, { "${plural(it, "élément déplacé", "éléments déplacés")}" })

    /** To the trash; the result carries an undo that puts everything back. */
    fun delete(items: List<File>, onResult: (OpResult) -> Unit) {
        val entries = ArrayList<Pair<Trash, Trash.Entry>>()
        run(
            "Mise à la corbeille", items, onResult,
            { f -> val t = trashFor(f); entries += t to t.put(f); null },
            { "${plural(items.size, "élément", "éléments")} à la corbeille" },
            undo = { restore(entries.toList()) { } },
        )
    }

    fun restore(entries: List<Pair<Trash, Trash.Entry>>, onResult: (OpResult) -> Unit) {
        val byItem = entries.associateBy { it.second.item }
        run("Restauration", entries.map { it.second.item }, onResult,
            { item -> byItem.getValue(item).let { (t, e) -> t.restore(e) } },
            { "${plural(it, "élément restauré", "éléments restaurés")}" })
    }

    fun purge(entries: List<Pair<Trash, Trash.Entry>>, onResult: (OpResult) -> Unit) {
        val byItem = entries.associateBy { it.second.item }
        run("Suppression", entries.map { it.second.item }, onResult,
            { item -> byItem.getValue(item).let { (t, e) -> t.purge(e) }; null },
            { "${plural(entries.size, "élément effacé", "éléments effacés")} définitivement" })
    }

    fun rename(f: File, name: String, onResult: (OpResult) -> Unit) =
        run("Renommage", listOf(f), onResult, { FileOps.rename(it, name) }, { "Renommé" })

    fun newFolder(parent: File, name: String, onResult: (OpResult) -> Unit) =
        run("Création", listOf(parent), onResult, { FileOps.newFolder(it, name) }, { "Dossier créé" })

    fun extract(zip: File, onResult: (OpResult) -> Unit) =
        run("Extraction", listOf(zip), onResult, { Zip.extract(it) }, { "Archive extraite" })

    fun compress(items: List<File>, dir: File, onResult: (OpResult) -> Unit) {
        // One archive for all the items: run once, on the first.
        run("Compression", items.take(1), onResult, { Zip.compress(items, dir) }, { "Archive créée" })
    }
}
