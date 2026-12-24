package app.yttools

import app.yttools.core.*
import kotlin.test.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class CoreTest {
    @Test fun clocks() {
        assertEquals("1:15", clock(75.4)); assertEquals("1:02:03", clock(3723.0))
        assertEquals(75.0, parseClock("1:15")); assertEquals(3723.0, parseClock("1:02:03")); assertEquals(75.5, parseClock("1:15.5"))
        for (bad in listOf("", "abc", "1:75", "1:2:3:4", "-5", "1:")) assertNull(parseClock(bad), bad)
    }

    @Test fun links() {
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ", "https://www.youtube.com/watch?v=aqz-KE-bpKQ"), findLinks("see https://youtu.be/dQw4w9WgXcQ, and\nwww.youtube.com/watch?v=aqz-KE-bpKQ ok https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(findLinks("no links").isEmpty())
        for (u in listOf("https://youtu.be/dQw4w9WgXcQ?si=x", "https://m.youtube.com/watch?list=a&v=dQw4w9WgXcQ", "https://youtube.com/shorts/dQw4w9WgXcQ")) assertEquals("dQw4w9WgXcQ", videoId(u), u)
        assertTrue(isListUrl("https://www.youtube.com/@somebody/videos")); assertTrue(isListUrl("https://www.youtube.com/playlist?list=PL1"))
        assertFalse(isListUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1"))
    }

    @Test fun captions() {
        val cues = Captions.parse("""{"events":[{"tStartMs":0,"dDurationMs":5000,"segs":[{"utf8":"Hello "},{"utf8":"there"}]},{"tStartMs":2000,"dDurationMs":10,"segs":[{"utf8":"\n"}]},{"tStartMs":2500,"dDurationMs":3000,"segs":[{"utf8":"again"}]},{"tStartMs":9000}]}""")
        assertEquals(listOf(Cue(0.0, 2.5, "Hello there"), Cue(2.5, 5.5, "again")), cues)
        assertEquals("1\n00:00:00,000 --> 00:00:02,500\nHello there\n\n2\n00:00:02,500 --> 00:00:05,500\nagain\n", Captions.srt(cues))
        assertTrue(Captions.vtt(cues).startsWith("WEBVTT\n\n00:00:00.000 --> 00:00:02.500\n"))
        assertEquals("[0:00] Hello there again", Captions.txt(cues, true))
    }

    @Test fun picksHumanCaptionsFirst() {
        fun t(c: String, k: CaptionKind) = CaptionTrack(c, c, k, null)
        val auto = t("en-orig", CaptionKind.AUTO); val man = t("en", CaptionKind.MANUAL); val fr = t("fr", CaptionKind.MANUAL)
        assertEquals(man, Captions.pick(listOf(fr, man, auto), "en"))
        assertEquals(auto, Captions.pick(listOf(fr, auto), "de"), "original speech beats an unrelated translation")
        assertNull(Captions.pick(emptyList()))
    }

    @Test fun videoArgs() {
        val a = Args.download(JobSpec(JobKind.VIDEO, "https://youtu.be/x", "t", res = 1080, skipSponsors = true, splitChapters = true))
        assertEquals("lang,res:1080,fps,vcodec:h264,acodec:aac", a[a.indexOf("-S") + 1])
        assertTrue("--split-chapters" in a && "--sponsorblock-remove" in a && "-x" !in a)
    }

    @Test fun audioAndClipArgs() {
        val wav = Args.download(JobSpec(JobKind.AUDIO, "u", "t", audioFormat = "wav"))
        assertTrue("-x" in wav && "--embed-thumbnail" !in wav, "WAV cannot hold cover art")
        val clip = Args.download(JobSpec(JobKind.CLIP, "u", "t", start = 5.0, end = 9.5, splitChapters = true))
        assertEquals("*5.0-9.5", clip[clip.indexOf("--download-sections") + 1])
        assertTrue("--split-chapters" !in clip)
    }

    @Test fun qualitiesUseShortSide() {
        val v = InfoParser.video(Json.parseToJsonElement("""{"id":"x","title":"T","formats":[
            {"vcodec":"none","acodec":"mp4a","ext":"m4a","filesize":100},{"vcodec":"avc1","acodec":"none","width":1080,"height":1920,"fps":30,"filesize":1000},
            {"vcodec":"vp9","acodec":"none","width":2160,"height":3840,"fps":60,"filesize":9000},{"vcodec":"none","acodec":"none","width":48,"height":27}],
            "automatic_captions":{"en-orig":[{"ext":"json3","url":"a","name":"English (Original)"}],"en":[{"ext":"json3","url":"b","name":"English"}],"fr":[{"ext":"json3","url":"c","name":"French"}]}}""").jsonObject)
        assertEquals(listOf("2160p60" to 9100L, "1080p" to 1100L), v.qualities.map { it.label to it.bytes })
        assertEquals(listOf("en-orig" to CaptionKind.AUTO, "fr" to CaptionKind.TRANSLATED), v.captions.map { it.code to it.kind })
    }

    @Test fun csvEscapes() = assertEquals("\uFEFF\"a,\"\"b\"\"\",'=1+1,5\r\n,x,", csv(listOf(listOf("a,\"b\"", "=1+1", 5), listOf(null, "x", null))))

    @Test fun errorsAreReadable() {
        assertTrue("cookies" in Engine.explain("ERROR: [youtube] x: Sign in to confirm you’re not a bot.").message!!)
        assertEquals("This video is private.", Engine.explain("ERROR: [youtube] x: Private video. Sign in").message)
        assertTrue("removed" in Engine.explain("ERROR: [youtube] xxxxxxxxxxx: This video is unavailable").message!!)
        assertTrue("internet" in Engine.explain("ERROR: Unable to download: Failed to resolve 'www.youtube.com'").message!!)
    }

    @Test fun namesAreSafe() { assertEquals("a b c", safeName("a/b:c?")); assertEquals("video", safeName("///")) }
}
