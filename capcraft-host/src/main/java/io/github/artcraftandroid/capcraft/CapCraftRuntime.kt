package io.github.artcraftandroid.capcraft

import android.content.Context
import android.system.Os
import io.github.artcraftandroid.capcraft.core.init
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/** Starts the CapCraft engine once without replacing NexCut's KinetiFrame Application class. */
internal object CapCraftRuntime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var startup: Deferred<Result<Unit>>? = null

    fun engine(context: Context): Deferred<Result<Unit>> = synchronized(this) {
        startup ?: scope.async {
            runCatching {
                val app = context.applicationContext
                Os.setenv("TMPDIR", app.cacheDir.absolutePath, true)
                Os.setenv("HOME", app.filesDir.absolutePath, true)
                File(app.cacheDir, "exports").mkdirs()
                init(app.filesDir.absolutePath, app.cacheDir.absolutePath)
                NativeContext.start(app)
            }
        }.also { startup = it }
    }
}
