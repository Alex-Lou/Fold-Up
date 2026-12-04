package app.foldup

import android.app.Application
import app.foldup.wu.WuJournal
import app.foldup.files.Trash
import app.foldup.state.Prefs
import app.foldup.storage.Storage
import app.foldup.wu.WuLook
import kotlin.concurrent.thread

class FoldUpApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WuJournal.catchCrashes(this)
        Prefs.init(this)
        WuLook.start(this)
        // Erase what has waited 30 days in the trash (quietly, off the main thread).
        if (Storage.hasAccess(this)) thread(name = "trash-purge") {
            runCatching { Storage.volumes(this).forEach { Trash(it.root).purgeExpired() } }
        }
    }
}
