package app.yttools.android

import android.content.*
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.Os
import app.yttools.core.*
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

class AndroidPlatform(private val c: Context) : Platform {
    var activity: MainActivity? = null

    override val desktop = false
    override val dataDir = File(c.noBackupFilesDir, "tools")
    // Large partial files belong on shared storage's quota, still private to this app.
    override val workDir get() = File(c.getExternalFilesDir(null) ?: c.cacheDir, "work")
    override val saveLocation = "your Movies, Music, Pictures and Download folders"
    override fun folderFor(name: String) = mimeOf(name).let { if (it.startsWith("video/")) "Movies" else if (it.startsWith("audio/")) "Music" else if (it.startsWith("image/")) "Pictures" else "Download" } + "/YouTube Tools"
    override val appVersion: String get() = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
    override val engineAsset = "yt-dlp"

    override fun prepareTools(): Toolchain {
        // This library only supplies the binaries and unpacks them. The app runs them itself.
        YoutubeDL.init(c)
        FFmpeg.init(c)
        val native = File(c.applicationInfo.nativeLibraryDir)
        val packages = File(c.noBackupFilesDir, "youtubedl-android/packages")
        val python = File(packages, "python/usr")

        // The install path changes with every app update, so these links are rebuilt on each start.
        val bin = File(dataDir, "bin").apply { deleteRecursively(); mkdirs() }
        for ((name, lib) in mapOf("ffmpeg" to "libffmpeg.so", "ffprobe" to "libffprobe.so", "qjs" to "libqjs.so")) Os.symlink(File(native, lib).path, File(bin, name).path)

        val marker = File(dataDir, "engine-version")
        if (!marker.exists() || !File(engineDir, "__main__.py").exists()) { c.assets.open("yt-dlp.zip").use { unpack(it.readBytes()) }; marker.writeText("bundled") }

        return Toolchain(
            ytDlp = listOf(File(native, "libpython.so").path, engineDir.path),
            ffmpeg = File(bin, "ffmpeg").path, ffprobe = File(bin, "ffprobe").path, binDir = bin, jsRuntime = "quickjs:${File(bin, "qjs").path}",
            env = mapOf(
                "LD_LIBRARY_PATH" to "$python/lib:${File(packages, "ffmpeg/usr/lib")}",
                "PYTHONHOME" to python.path, "PYTHONUTF8" to "1", "HOME" to dataDir.path, "TMPDIR" to c.cacheDir.path,
                "SSL_CERT_FILE" to "$python/etc/tls/cert.pem",
                "PATH" to "${bin.path}:${native.path}:${System.getenv("PATH")}",
            ),
        )
    }

    private val engineDir get() = File(dataDir, "engine")

    /** Unpacked rather than run as a zip, so Python can cache compiled files and start faster next time. */
    private fun unpack(data: ByteArray) {
        val fresh = File(dataDir, "engine-new").apply { deleteRecursively(); mkdirs() }
        // The release is a zip with a "#!" line in front, which ZipInputStream does not skip by itself.
        val at = (0 until minOf(data.size, 4096)).first { data[it] == 'P'.code.toByte() && data[it + 1] == 'K'.code.toByte() }
        ZipInputStream(data.inputStream(at, data.size - at)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val out = File(fresh, e.name)
                if (!out.canonicalPath.startsWith(fresh.canonicalPath + File.separator)) throw IOException("Unsafe path in engine file")
                if (e.isDirectory) out.mkdirs() else { out.parentFile!!.mkdirs(); out.outputStream().use { zip.copyTo(it) } }
            }
        }
        check(File(fresh, "__main__.py").exists()) { "The engine file is incomplete." }
        engineDir.deleteRecursively()
        if (!fresh.renameTo(engineDir)) throw IOException("Could not install the engine")
    }

    override fun installEngine(download: File, version: String) { unpack(download.readBytes()); File(dataDir, "engine-version").writeText(version) }

    override fun publish(file: File, ringtone: Boolean): SavedFile {
        val mime = mimeOf(file.name)
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val (table, folder) = when {
            ringtone -> MediaStore.Audio.Media.getContentUri(volume) to Environment.DIRECTORY_RINGTONES
            mime.startsWith("video/") -> MediaStore.Video.Media.getContentUri(volume) to Environment.DIRECTORY_MOVIES
            mime.startsWith("audio/") -> MediaStore.Audio.Media.getContentUri(volume) to Environment.DIRECTORY_MUSIC
            mime.startsWith("image/") -> MediaStore.Images.Media.getContentUri(volume) to Environment.DIRECTORY_PICTURES
            else -> MediaStore.Downloads.getContentUri(volume) to Environment.DIRECTORY_DOWNLOADS
        }
        return try { insert(file, mime, table, folder) } catch (e: IllegalArgumentException) {
            insert(file, mime, MediaStore.Downloads.getContentUri(volume), Environment.DIRECTORY_DOWNLOADS)
        }
    }

    private fun insert(file: File, mime: String, table: Uri, folder: String): SavedFile {
        val r = c.contentResolver
        val uri = r.insert(table, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name); put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/YouTube Tools"); put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: throw IOException("Android did not allow saving to $folder")
        try {
            r.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out, 1 shl 20) } }
            r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { r.delete(uri, null, null); throw e }
        return SavedFile(file.name, uri.toString(), file.length(), mime)
    }

    private fun launch(i: Intent) = try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false }

    override fun open(file: SavedFile): Boolean {
        val uri = Uri.parse(file.ref)
        runCatching { c.contentResolver.openFileDescriptor(uri, "r")!!.close() }.onFailure { return false }
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, file.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return launch(Intent.createChooser(view, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    override fun share(files: List<SavedFile>) {
        val uris = ArrayList(files.map { Uri.parse(it.ref) })
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.setType(files.first().mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        launch(Intent.createChooser(i, null))
    }

    override fun openUrl(url: String) { launch(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    private val clipboard get() = c.getSystemService(ClipboardManager::class.java)
    override fun copyText(text: String) { clipboard.setPrimaryClip(ClipData.newPlainText("YouTube Tools", text)) }
    override fun readClipboard() = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(c)?.toString()

    override fun pick(kind: PickKind, onPicked: (File) -> Unit, onError: (String) -> Unit) {
        val a = activity ?: return onError("Open the app and try again.")
        a.pick(if (kind == PickKind.MEDIA) arrayOf("video/*", "audio/*") else arrayOf("text/plain", "application/octet-stream")) { uri ->
            if (uri == null) return@pick onError("")
            // ffmpeg needs a real path, so the picked document is copied into private storage first.
            thread {
                try {
                    val name = c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "file"
                    val dir = File(workDir, "picked/${System.currentTimeMillis()}").apply { mkdirs() }
                    val f = File(dir, name.replace('/', ' '))
                    c.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it, 1 shl 20) } }
                    onPicked(f)
                } catch (e: Exception) { onError("That file could not be read.") }
            }
        }
    }

    override fun killTree(process: Process) {
        // Android's Process has no public pid(), but its text form includes it.
        val pid = Regex("pid=(\\d+)").find(process.toString())?.groupValues?.get(1)?.toIntOrNull()
        if (pid != null) children(pid).forEach { android.os.Process.killProcess(it) }
        process.destroyForcibly()
    }

    private fun children(root: Int): List<Int> {
        val parents = File("/proc").listFiles()?.mapNotNull { d ->
            val id = d.name.toIntOrNull() ?: return@mapNotNull null
            val ppid = runCatching { File(d, "stat").readText().substringAfterLast(')').trim().split(' ')[1].toInt() }.getOrNull() ?: return@mapNotNull null
            id to ppid
        }.orEmpty()
        fun below(p: Int): List<Int> = parents.filter { it.second == p }.flatMap { below(it.first) + it.first }
        return below(root)
    }

    override fun onQueueChanged(active: List<Job>) {
        if (active.isEmpty()) return
        activity?.askNotifications()
        DownloadService.start(c)
    }
}
