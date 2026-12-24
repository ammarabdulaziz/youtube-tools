package app.yttools.desktop

import app.yttools.core.*
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.zip.ZipInputStream

class MacPlatform(private val home: File = File(System.getProperty("user.home"))) : Platform {
    var window: Frame? = null

    override val desktop = true
    override val dataDir = File(home, "Library/Application Support/YouTube Tools")
    override val workDir = File(home, "Library/Caches/YouTube Tools")
    private val saveDir = File(home, "Downloads/YouTube Tools")
    override val saveLocation = "Downloads/YouTube Tools"
    override val appVersion = "1.0.0"
    override val engineAsset = "yt-dlp_macos.zip"

    private val engineDir get() = File(dataDir, "engine")
    private val engineBinary get() = File(engineDir, "yt-dlp_macos")
    override val hasEngine get() = engineBinary.exists()

    // Apps opened from Finder do not inherit the shell's PATH, so Homebrew's folders are checked directly.
    private val places = listOf("/opt/homebrew/bin", "/usr/local/bin", File(home, ".deno/bin").path)
    private fun find(name: String) = places.map { File(it, name) }.firstOrNull { it.canExecute() }

    override fun prepareTools(): Toolchain {
        val ffmpeg = find("ffmpeg")
        val ffprobe = find("ffprobe")
        if (ffmpeg == null || ffprobe == null) throw EngineException("ffmpeg is missing. Run “brew install ffmpeg deno” in Terminal, then try again.")
        val js = find("deno")?.let { "deno:$it" } ?: find("node")?.let { "node:$it" } ?: find("qjs")?.let { "quickjs:$it" }
            ?: throw EngineException("YouTube needs a JavaScript engine. Run “brew install deno” in Terminal, then try again.")
        return Toolchain(
            listOf(engineBinary.path), ffmpeg.path, ffprobe.path, ffmpeg.parentFile, js,
            mapOf("PATH" to (places + listOf("/usr/bin", "/bin")).joinToString(":"), "PYTHONUTF8" to "1", "LC_ALL" to "en_US.UTF-8"),
        )
    }

    override fun installEngine(download: File, version: String) {
        val fresh = File(dataDir, "engine-new").apply { deleteRecursively(); mkdirs() }
        ZipInputStream(download.inputStream().buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val out = File(fresh, e.name)
                if (!out.canonicalPath.startsWith(fresh.canonicalPath + File.separator)) throw IOException("Unsafe path in engine file")
                if (e.isDirectory) out.mkdirs() else { out.parentFile.mkdirs(); out.outputStream().use { zip.copyTo(it) } }
            }
        }
        val binary = File(fresh, "yt-dlp_macos")
        if (!binary.exists()) throw IOException("The engine file is incomplete.")
        binary.setExecutable(true)
        engineDir.deleteRecursively()
        if (!fresh.renameTo(engineDir)) throw IOException("Could not install the engine")
    }

    override fun publish(file: File, ringtone: Boolean): SavedFile {
        saveDir.mkdirs()
        var out = File(saveDir, file.name)
        var n = 2
        while (out.exists()) out = File(saveDir, "${file.nameWithoutExtension} ${n++}.${file.extension}")
        if (!file.renameTo(out)) file.copyTo(out)
        return SavedFile(out.name, out.path, out.length(), mimeOf(out.name))
    }

    override fun open(file: SavedFile) = File(file.ref).exists().also { if (it) ProcessBuilder("open", "-R", file.ref).start() }
    override fun share(files: List<SavedFile>) { files.firstOrNull()?.let(::open) }
    override fun openUrl(url: String) = Desktop.getDesktop().browse(URI(url))

    private val clipboard get() = Toolkit.getDefaultToolkit().systemClipboard
    override fun copyText(text: String) = clipboard.setContents(StringSelection(text), null)
    override fun readClipboard() = runCatching { clipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull()

    override fun pick(kind: PickKind, onPicked: (File) -> Unit, onError: (String) -> Unit) {
        val d = FileDialog(window, if (kind == PickKind.MEDIA) "Choose a video or audio file" else "Choose cookies.txt", FileDialog.LOAD)
        d.isVisible = true
        d.files.firstOrNull()?.let(onPicked) ?: onError("")
    }

    override fun killTree(process: Process) {
        process.toHandle().descendants().forEach { it.destroyForcibly() }
        process.destroyForcibly()
    }

    override fun onQueueChanged(active: List<Job>) {
        runCatching { java.awt.Taskbar.getTaskbar().setIconBadge(if (active.isEmpty()) "" else "${active.size}") }
    }
}
