package app.yttools.core

import java.util.Locale
import kotlin.math.roundToInt

fun clock(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0).toLong()
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.US, s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(Locale.US, s / 60, s % 60)
}

/** Accepts "75", "1:15", "1:02:03" and "1:15.5". Returns null for anything else. */
fun parseClock(text: String): Double? {
    val parts = text.trim().split(":")
    if (parts.size !in 1..3) return null
    val nums = parts.map { it.toDoubleOrNull() ?: return null }
    if (nums.any { it < 0 || !it.isFinite() } || nums.drop(1).any { it >= 60 }) return null
    return nums.fold(0.0) { acc, n -> acc * 60 + n }
}

fun bytesText(b: Long): String = when {
    b >= 1_000_000_000 -> "%.1f GB".format(Locale.US, b / 1e9)
    b >= 1_000_000 -> "${(b / 1e6).roundToInt()} MB"
    else -> "${(b / 1000).coerceAtLeast(1)} KB"
}

fun countText(n: Long): String {
    fun f(v: Double, u: String) = (if (v >= 100) v.toInt().toString() else "%.1f".format(Locale.US, v).removeSuffix(".0")) + u
    return when { n >= 1_000_000_000 -> f(n / 1e9, "B"); n >= 1_000_000 -> f(n / 1e6, "M"); n >= 1_000 -> f(n / 1e3, "K"); else -> "$n" }
}

fun dateText(yyyymmdd: String?): String? {
    if (yyyymmdd == null || yyyymmdd.length != 8) return null
    val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").getOrNull((yyyymmdd.substring(4, 6).toIntOrNull() ?: 0) - 1)
    return month?.let { "${yyyymmdd.substring(6).trimStart('0')} $it ${yyyymmdd.take(4)}" }
}

fun safeName(s: String, max: Int = 90) = s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().trim('.').take(max).trim().ifEmpty { "video" }

private val urlRegex = Regex("""https?://[^\s<>"']+|(?<![\w./])(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/[^\s<>"']+""", RegexOption.IGNORE_CASE)

/** Finds every link in pasted text, whether separated by lines, spaces or commas. */
fun findLinks(text: String): List<String> = urlRegex.findAll(text.replace(",http", " http"))
    .map { it.value.trimEnd(',', '.', ')', ';') }.map { if (it.startsWith("http", true)) it else "https://$it" }.distinct().toList()

fun videoId(url: String): String? =
    Regex("""(?:youtu\.be/|[?&]v=|/shorts/|/live/|/embed/)([\w-]{11})(?![\w-])""").find(url)?.groupValues?.get(1)

fun playlistIdIn(url: String): String? = Regex("""[?&]list=([\w-]+)""").find(url)?.groupValues?.get(1)

fun isListUrl(url: String): Boolean = videoId(url) == null && Regex("""youtube\.com/(playlist|@|channel/|c/|user/|feed/)""").containsMatchIn(url)

fun csv(rows: List<List<Any?>>): String = "\uFEFF" + rows.joinToString("\r\n") { row ->
    row.joinToString(",") { cell ->
        var s = cell?.toString() ?: ""
        // Text starting with these would run as a formula in Excel or Sheets.
        if (cell is String && s.firstOrNull() in listOf('=', '+', '-', '@')) s = "'$s"
        if (s.any { it in ",\"\r\n" }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
}
