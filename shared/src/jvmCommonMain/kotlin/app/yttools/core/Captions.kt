package app.yttools.core

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

object Captions {
    /** Parses YouTube's json3 caption format. Auto captions overlap, so each cue is cut where the next begins. */
    fun parse(json3: String): List<Cue> {
        val events = Json.parseToJsonElement(json3).jsonObject.arr("events") ?: return emptyList()
        val raw = events.mapNotNull { e ->
            val o = e.jsonObject
            val text = o.arr("segs")?.joinToString("") { it.jsonObject.str("utf8") ?: "" }?.replace(Regex("\\s+"), " ")?.trim()
            if (text.isNullOrEmpty()) return@mapNotNull null
            val start = (o.num("tStartMs") ?: 0.0) / 1000
            Cue(start, start + (o.num("dDurationMs") ?: 2000.0) / 1000, text)
        }.sortedBy { it.start }
        return raw.mapIndexed { i, c -> raw.getOrNull(i + 1)?.takeIf { it.start in c.start..c.end && it.start > c.start }?.let { c.copy(end = it.start) } ?: c }
    }

    private fun stamp(s: Double, sep: Char): String {
        val ms = Math.round(s * 1000)
        return "%02d:%02d:%02d%c%03d".format(Locale.US, ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, sep, ms % 1000)
    }

    fun srt(cues: List<Cue>) = cues.mapIndexed { i, c -> "${i + 1}\n${stamp(c.start, ',')} --> ${stamp(c.end, ',')}\n${c.text}\n" }.joinToString("\n")
    fun vtt(cues: List<Cue>) = "WEBVTT\n\n" + cues.joinToString("\n") { "${stamp(it.start, '.')} --> ${stamp(it.end, '.')}\n${it.text}\n" }

    /** Readable paragraphs: breaks on long pauses, or on a sentence end once a paragraph is long enough. */
    fun paragraphs(cues: List<Cue>): List<Cue> {
        val out = mutableListOf<Cue>()
        for (c in cues) {
            val last = out.lastOrNull()
            val gap = last?.let { c.start - it.end } ?: 0.0
            val full = last != null && (last.text.length > 600 || last.text.length > 260 && last.text.last() in ".?!…。؟")
            if (last == null || gap > 3 || full) out += c else out[out.lastIndex] = last.copy(end = c.end, text = last.text + " " + c.text)
        }
        return out
    }

    fun txt(cues: List<Cue>, times: Boolean) = paragraphs(cues).joinToString("\n\n") { (if (times) "[${clock(it.start)}] " else "") + it.text }

    /** The best default: a human transcript in the user's language, then the original auto captions. */
    fun pick(tracks: List<CaptionTrack>, language: String = Locale.getDefault().language): CaptionTrack? {
        val manual = tracks.filter { it.kind == CaptionKind.MANUAL }
        val auto = tracks.filter { it.kind == CaptionKind.AUTO }
        val spoken = auto.firstOrNull()?.code?.removeSuffix("-orig")
        return manual.firstOrNull { it.code.startsWith(language) } ?: manual.firstOrNull { spoken != null && it.code.startsWith(spoken) }
            ?: auto.firstOrNull() ?: manual.firstOrNull { it.code.startsWith("en") } ?: manual.firstOrNull() ?: tracks.firstOrNull()
    }
}
