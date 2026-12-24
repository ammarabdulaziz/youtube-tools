package app.yttools.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import app.yttools.core.*
import app.yttools.ui.App
import java.io.File
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.swing.Swing

/** Real downloads from YouTube. Run with: ./gradlew :desktopApp:test -Plive=/some/folder */
class LiveTest {
    private val dir = System.getProperty("live")

    @Test fun everything() = runBlocking {
        if (dir.isNullOrEmpty()) return@runBlocking println("Skipped: pass -Plive=<folder>")
        val home = File(dir).apply { mkdirs() }
        // Keep the downloaded engine, but start with an empty queue.
        File(home, "Library/Application Support/YouTube Tools/state.json").delete()
        withContext(Dispatchers.Swing) {
            val m = AppModel(MacPlatform(home))
            suspend fun until(what: String, seconds: Int = 60, test: () -> Boolean) {
                val t = System.nanoTime()
                while (!test()) { check(System.nanoTime() - t < seconds * 1_000_000_000L) { "Timed out: $what ${m.page} ${m.jobs.map { it.status to it.error }}" }; delay(50) }
                println("$what: ${(System.nanoTime() - t) / 1_000_000} ms")
            }
            val scene = ImageComposeScene(2240, 1560, Density(2f)) { App(m) }
            suspend fun shot(name: String) {
                repeat(25) { scene.render(System.nanoTime()); delay(40) }
                File(home, "$name.png").writeBytes(scene.render(System.nanoTime()).encodeToData()!!.bytes)
            }
            until("engine ready") { m.engineState !is EngineState.Starting }
            assertIs<EngineState.Ready>(m.engineState)
            shot("home")
            m.openText("https://www.youtube.com/watch?v=NxYEzbbpk-4")
            until("load") { m.page is Page.Video || m.page is Page.Failed }
            val v = assertIs<Page.Video>(m.page).info
            shot("video")
            val base = JobSpec(JobKind.VIDEO, v.url, v.title, v.thumb, duration = v.duration)
            m.settings.let { m.change { copy(parallel = 3) } }
            m.enqueue(
                base.copy(res = 720), base.copy(kind = JobKind.AUDIO), base.copy(kind = JobKind.AUDIO, audioFormat = "m4a"),
                base.copy(kind = JobKind.CLIP, start = 3.0, end = 8.0, res = 1080), base.copy(kind = JobKind.CLIP, start = 3.0, end = 6.0, clipFormat = ClipFormat.GIF),
                base.copy(kind = JobKind.CLIP, start = 0.0, end = 20.0, clipFormat = ClipFormat.RINGTONE), base.copy(kind = JobKind.TRANSCRIPT),
            )
            delay(2500); m.tab = Tab.QUEUE; shot("queue")
            until("7 jobs", 110) { m.activeCount == 0 }
            for (j in m.jobs) println("${j.status} ${j.spec.summary} ${j.error ?: ""} ${j.files.map { it.name to it.bytes }}")
            assertTrue(m.jobs.all { it.status == JobStatus.DONE })
            m.tab = Tab.HOME; m.tool = Tool.TRANSCRIPT; delay(1500); shot("transcript")
            val src = File(m.jobs.first { it.spec.kind == JobKind.VIDEO }.files.first().ref)
            m.useLocal(src); m.tab = Tab.CONVERT; shot("convert")
            m.enqueue(JobSpec(JobKind.LOCAL, title = "converted", input = src.path, target = "webm", res = 480, crf = 29, start = 1.0, end = 4.0, duration = v.duration))
            until("convert") { m.activeCount == 0 }
            assertEquals(JobStatus.DONE, m.jobs.first().status, m.jobs.first().error)
            val zoo = JobSpec(JobKind.AUDIO, "https://www.youtube.com/watch?v=jNQXAC9IVRw", "zoo", splitChapters = true, skipSponsors = true)
            m.enqueue(zoo, zoo.copy(kind = JobKind.VIDEO, res = 240, subLang = "en", container = "mkv", splitChapters = false))
            until("chapters and subtitles") { m.activeCount == 0 }
            for (j in m.jobs.take(2)) println("${j.status} ${j.spec.summary} ${j.error ?: ""} ${j.files.map { it.name }}")
            assertTrue(m.jobs.take(2).all { it.status == JobStatus.DONE }); assertEquals(3, m.jobs.maxOf { it.files.size })
            scene.close()
        }
    }
}
