package app.yttools.core

import androidx.compose.runtime.*
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

enum class Tab { HOME, QUEUE, CONVERT, SETTINGS }
enum class Tool(val label: String) { VIDEO("Video"), AUDIO("Audio"), CLIP("Clip"), TRANSCRIPT("Transcript"), THUMBNAIL("Thumbnail"), INFO("Info") }

sealed interface Page {
    data object None : Page
    data class Loading(val url: String, val preview: ListItem? = null) : Page
    data class Failed(val url: String, val message: String, val detail: String) : Page
    data class Video(val info: VideoInfo) : Page
    data class Listing(val info: ListInfo) : Page {
        /** Kept with the page so the selection survives a visit to Downloads. */
        val picked = mutableStateListOf<String>().apply { addAll(info.items.map { it.id }) }
    }
}

sealed interface EngineState { data object Starting : EngineState; data class Ready(val version: String) : EngineState; data class Broken(val message: String) : EngineState }

class AppModel(val p: Platform) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val store = File(p.dataDir.apply { mkdirs() }, "state.json")
    private val saved = runCatching { json.decodeFromString<Saved>(store.readText()) }.getOrDefault(Saved())

    var settings by mutableStateOf(saved.settings); private set
    val engine = Engine(p) { settings }

    var tab by mutableStateOf(Tab.HOME)
    var tool by mutableStateOf(Tool.VIDEO)
    var page by mutableStateOf<Page>(Page.None); private set
    var input by mutableStateOf("")
    var engineState by mutableStateOf<EngineState>(EngineState.Starting); private set
    var updating by mutableStateOf(false); private set
    var toast by mutableStateOf<String?>(null); private set
    val jobs = mutableStateListOf<Job>()
    val recents = mutableStateListOf<ListItem>().apply { addAll(saved.recents) }
    val activeCount by derivedStateOf { jobs.count { it.active } }

    var localFile by mutableStateOf<File?>(null); private set
    var localProbe by mutableStateOf<MediaProbe?>(null); private set
    var picking by mutableStateOf(false); private set

    private val running = mutableMapOf<String, kotlinx.coroutines.Job>()
    private var loading: kotlinx.coroutines.Job? = null
    private var toastJob: kotlinx.coroutines.Job? = null
    private var saveJob: kotlinx.coroutines.Job? = null

    init {
        jobs += saved.jobs.map { if (it.active) it.copy(status = JobStatus.FAILED, error = "The app closed before this finished. Retry to continue.", speed = "") else it }
        val keep = jobs.map { "job-${it.id}" }.toSet()
        val inputs = jobs.filter { it.status != JobStatus.DONE }.mapNotNull { it.spec.input }.toSet()
        scope.launch(Dispatchers.IO) {
            p.workDir.listFiles()?.filter { it.name !in keep && it.name != "picked" }?.forEach { it.deleteRecursively() }
            File(p.workDir, "picked").listFiles()?.filter { d -> inputs.none { it.startsWith(d.path) } }?.forEach { it.deleteRecursively() }
        }
        checkEngine()
    }

    fun checkEngine() = scope.launch {
        engineState = EngineState.Starting
        engineState = try { EngineState.Ready(engine.version()) } catch (e: CancellationException) { throw e } catch (e: Exception) { EngineState.Broken(e.message ?: "The engine did not start.") }
    }

    fun updateEngine() {
        if (updating) return
        if (jobs.any { it.status == JobStatus.RUNNING }) return say("Wait for downloads to finish, then update.")
        scope.launch {
            updating = true
            try {
                val v = engine.updateEngine()
                say(if (v == null) "The engine is already up to date." else "Engine updated to $v.")
                checkEngine()
            } catch (e: Exception) { say(friendly(e)) } finally { updating = false }
        }
    }

    // Opening links

    fun openText(text: String, with: Tool? = null) {
        with?.let { tool = it }
        val links = findLinks(text)
        when {
            links.isEmpty() -> say("Paste a YouTube link first.")
            links.size > 1 -> { input = ""; start(links.joinToString("\n")) { Page.Listing(engine.batch(links)) } }
            else -> open(links.first())
        }
    }

    fun open(url: String, wholeList: Boolean = isListUrl(url)) = start(url) {
        when (val r = engine.load(url, wholeList)) {
            is Engine.Loaded.Video -> { remember(r.info, url); Page.Video(r.info) }
            is Engine.Loaded.Listing -> if (r.info.items.isEmpty()) throw EngineException("This playlist is empty or private.") else Page.Listing(r.info)
        }
    }

    /** The link that produced the current page; used to offer "open the whole playlist". */
    var source by mutableStateOf(""); private set

    private fun start(url: String, block: suspend () -> Page) {
        loading?.cancel()
        tab = Tab.HOME
        source = url
        page = Page.Loading(url)
        loading = scope.launch {
            val hint = if ('\n' in url) null else launch { engine.preview(url)?.let { (page as? Page.Loading)?.takeIf { l -> l.url == url }?.let { l -> page = l.copy(preview = it) } } }
            page = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { Page.Failed(url, friendly(e), (e as? EngineException)?.detail ?: "") }
            hint?.cancel()
        }
    }

    private fun remember(v: VideoInfo, url: String) {
        input = ""
        recents.removeAll { it.id == v.id }
        recents.add(0, ListItem(v.id, url, v.title, v.channel, v.duration, thumb = v.thumb))
        while (recents.size > 20) recents.removeAt(recents.lastIndex)
        save()
    }

    fun clearRecents() { recents.clear(); save() }

    val canGoBack get() = page != Page.None || tab != Tab.HOME
    fun back() { if (tab != Tab.HOME) tab = Tab.HOME else { loading?.cancel(); page = Page.None } }
    fun home() { loading?.cancel(); page = Page.None; tab = Tab.HOME }

    // Queue

    fun enqueue(vararg specs: JobSpec) {
        jobs.addAll(0, specs.map { Job(UUID.randomUUID().toString().take(8), it) }.reversed())
        say(if (specs.size == 1) "Added to downloads" else "${specs.size} added to downloads")
        pump()
    }

    private fun edit(id: String, f: (Job) -> Job) { val i = jobs.indexOfFirst { it.id == id }; if (i >= 0) jobs[i] = f(jobs[i]) }

    private fun pump() {
        while (running.size < settings.parallel) {
            // New jobs go on top of the list, so the oldest waiting job is the last one.
            val next = jobs.lastOrNull { it.status == JobStatus.QUEUED && it.id !in running } ?: break
            edit(next.id) { it.copy(status = JobStatus.RUNNING, stage = "Starting", progress = 0f, error = null) }
            running[next.id] = scope.launch { work(next) }
        }
        save()
        p.onQueueChanged(jobs.filter { it.active })
    }

    private suspend fun work(job: Job) {
        try {
            var last = 0L
            val files = engine.execute(job) { u ->
                val now = System.nanoTime()
                // A fast download reports hundreds of times a second; the screen needs about five.
                if (now - last > 200_000_000 || u.speed.isEmpty()) {
                    last = now
                    scope.launch { edit(job.id) { if (it.status == JobStatus.RUNNING) it.copy(progress = u.progress, stage = u.stage, speed = u.speed) else it } }
                }
            }
            edit(job.id) { it.copy(stage = "Saving", progress = 0.99f, speed = "") }
            val out = withContext(Dispatchers.IO) { files.map { p.publish(it, job.spec.clipFormat == ClipFormat.RINGTONE && job.spec.kind == JobKind.CLIP) }.also { engine.clean(job.id) } }
            edit(job.id) { it.copy(status = JobStatus.DONE, progress = 1f, stage = "Done", speed = "", files = out) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            edit(job.id) { it.copy(status = JobStatus.FAILED, error = friendly(e), speed = "") }
        } finally {
            withContext(NonCancellable) { running.remove(job.id); pump() }
        }
    }

    fun cancel(id: String) {
        edit(id) { it.copy(status = JobStatus.CANCELLED, stage = "Cancelled", speed = "") }
        val r = running[id]
        if (r != null) r.cancel() else pump()
    }

    fun retry(id: String) { edit(id) { it.copy(status = JobStatus.QUEUED, stage = "Waiting", progress = 0f, error = null) }; pump() }

    /** Removes the entry only. Saved files stay where they are. */
    fun remove(id: String) { jobs.removeAll { it.id == id && !it.active }; save(); scope.launch(Dispatchers.IO) { engine.clean(id) } }

    fun clearFinished() { val ids = jobs.filter { !it.active }.map { it.id }; jobs.removeAll { it.id in ids }; save(); scope.launch(Dispatchers.IO) { ids.forEach(engine::clean) } }

    fun openFile(f: SavedFile) { if (!p.open(f)) say("That file was moved or deleted.") }

    // Exports that do not need the queue

    fun saveText(name: String, text: String) = saveBytes(name, text.toByteArray())

    fun saveBytes(name: String, data: ByteArray) = scope.launch {
        try {
            withContext(Dispatchers.IO) { File(p.workDir.apply { mkdirs() }, name).let { it.writeBytes(data); p.publish(it).also { _ -> it.delete() } } }
            say("Saved to ${p.folderFor(name)}")
        } catch (e: Exception) { say(friendly(e)) }
    }

    fun saveImage(name: String, url: String) = scope.launch {
        try { saveBytes(name + if (".webp" in url) ".webp" else if (".png" in url) ".png" else ".jpg", engine.bytes(url)) } catch (e: Exception) { say(friendly(e)) }
    }

    fun copy(text: String, what: String) { p.copyText(text); say("$what copied") }

    // Local files

    fun pickMedia() {
        picking = true
        p.pick(PickKind.MEDIA, { f -> scope.launch { useLocal(f) } }, { m -> scope.launch { picking = false; if (m.isNotEmpty()) say(m) } })
    }

    suspend fun useLocal(f: File) {
        try { localProbe = engine.probe(f); localFile = f } catch (e: Exception) { say(friendly(e)) } finally { picking = false }
    }

    fun clearLocal() { localFile = null; localProbe = null }

    fun pickCookies() = p.pick(PickKind.COOKIES, { f ->
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { f.readText() }.getOrDefault("") }
            if ("youtube.com" !in text || "\t" !in text) say("That is not a cookies.txt file with YouTube cookies in it.")
            else { withContext(Dispatchers.IO) { engine.cookiesFile.writeText(text); if (!p.desktop) f.delete() }; change { copy(cookies = true) }; say("Cookies added") }
        }
    }, { m -> scope.launch { if (m.isNotEmpty()) say(m) } })

    fun removeCookies() { engine.cookiesFile.delete(); change { copy(cookies = false) }; say("Cookies removed") }

    // Shared bits

    fun change(f: Settings.() -> Settings) { settings = settings.f(); pump() }

    fun say(text: String) {
        toast = text
        toastJob?.cancel()
        toastJob = scope.launch { delay(3200); toast = null }
    }

    private fun friendly(e: Exception) = when (e) {
        is EngineException -> e.message!!
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException -> "No connection. Check your internet and try again."
        is IOException -> if ("ENOSPC" in "${e.message}") "There is not enough free storage to finish this." else "Could not finish: ${e.message}"
        else -> e.message ?: "Something went wrong."
    }

    private fun save() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(250); val now = snapshot(); withContext(Dispatchers.IO + NonCancellable) { write(now) } }
    }

    /** Writes any pending change at once. Called when the Mac app quits. */
    fun saveNow() { saveJob?.cancel(); write(snapshot()) }

    private fun snapshot() = Saved(settings, jobs.take(200).toList(), recents.toList())

    @Synchronized private fun write(s: Saved) { val tmp = File(store.path + ".tmp"); tmp.writeText(json.encodeToString(s)); tmp.renameTo(store) }
}

fun VideoInfo.toJson(): String {
    val pretty = Json { prettyPrint = true; encodeDefaults = true }
    // Caption links expire within hours, so exporting them would only mislead.
    return pretty.encodeToString(copy(captions = captions.map { it.copy(url = null) }))
}
