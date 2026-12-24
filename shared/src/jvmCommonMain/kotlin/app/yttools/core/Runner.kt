package app.yttools.core

import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RunResult(val code: Int, val out: String, val err: String)

/** Runs a command, streaming stdout lines to [onLine] and stderr lines to [onError]. Cancelling the coroutine kills the whole process tree. */
suspend fun Platform.run(cmd: List<String>, env: Map<String, String>, keepOutput: Boolean = true, onError: ((String) -> Unit)? = null, onLine: ((String) -> Unit)? = null): RunResult =
    withContext(Dispatchers.IO) {
        val process = ProcessBuilder(cmd).apply { environment().putAll(env); directory(workDir.apply { mkdirs() }) }.start()
        process.outputStream.close()
        // This thread blocks on reading output, so a second coroutine waits for cancellation and does the killing.
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { if (process.isAlive) killTree(process) } }
        val err = StringBuilder()
        val errThread = thread(isDaemon = true) {
            runCatching {
                process.errorStream.bufferedReader().forEachLine { onError?.invoke(it); synchronized(err) { err.appendLine(it); if (err.length > 40_000) err.delete(0, 20_000) } }
            }
        }
        val out = StringBuilder()
        try {
            runCatching { process.inputStream.bufferedReader().forEachLine { if (keepOutput) out.appendLine(it); onLine?.invoke(it) } }
            val code = process.waitFor()
            errThread.join(2000)
            ensureActive()
            RunResult(code, out.toString(), synchronized(err) { err.toString() })
        } finally {
            watcher.cancel()
        }
    }
