package com.krama.core

/**
 * Tiny dependency-free JSON reader/writer. Values are Kotlin types:
 * Map<String, Any?>, List<Any?>, String, Double/Long, Boolean, null.
 */
object Json {

    fun write(value: Any?): String = StringBuilder().also { write(value, it) }.toString()

    private fun write(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null")
            is String -> quote(v, sb)
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v.toString())
            is Float -> sb.append(if (v.isFinite()) v.toDouble().toString() else "0")
            is Double -> sb.append(if (v.isFinite()) v.toString() else "0")
            is Number -> sb.append(v.toString())
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, value) in v) {
                    if (!first) sb.append(',')
                    first = false
                    quote(k.toString(), sb)
                    sb.append(':')
                    write(value, sb)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (e in v) {
                    if (!first) sb.append(',')
                    first = false
                    write(e, sb)
                }
                sb.append(']')
            }
            else -> quote(v.toString(), sb)
        }
    }

    private fun quote(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    class ParseException(message: String) : IllegalArgumentException(message)

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.ws()
        val v = p.value(0)
        p.ws()
        if (!p.atEnd()) throw ParseException("Unexpected trailing content at ${p.pos}")
        return v
    }

    private class Parser(val s: String) {
        var pos = 0
        fun atEnd() = pos >= s.length
        fun ws() { while (pos < s.length && s[pos].isWhitespace()) pos++ }
        fun fail(msg: String): Nothing = throw ParseException("$msg at position $pos")

        fun value(depth: Int): Any? {
            if (depth > 64) fail("Too deeply nested")
            if (atEnd()) fail("Unexpected end")
            return when (val c = s[pos]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else fail("Unexpected '$c'")
            }
        }

        fun lit(word: String, v: Any?): Any? {
            if (!s.startsWith(word, pos)) fail("Invalid literal")
            pos += word.length
            return v
        }

        fun num(): Any {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] in ".eE+-")) pos++
            val t = s.substring(start, pos)
            return t.toLongOrNull() ?: t.toDoubleOrNull() ?: fail("Invalid number '$t'")
        }

        fun str(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) fail("Unterminated string")
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (atEnd()) fail("Bad escape")
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) fail("Bad unicode escape")
                                sb.append(s.substring(pos, pos + 4).toIntOrNull(16)?.toChar() ?: fail("Bad unicode escape"))
                                pos += 4
                            }
                            else -> fail("Bad escape '\\$e'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        fun arr(depth: Int): List<Any?> {
            pos++
            val out = ArrayList<Any?>()
            ws()
            if (!atEnd() && s[pos] == ']') { pos++; return out }
            while (true) {
                ws(); out += value(depth + 1); ws()
                if (atEnd()) fail("Unterminated array")
                when (s[pos++]) { ',' -> continue; ']' -> return out; else -> fail("Expected , or ]") }
            }
        }

        fun obj(depth: Int): Map<String, Any?> {
            pos++
            val out = LinkedHashMap<String, Any?>()
            ws()
            if (!atEnd() && s[pos] == '}') { pos++; return out }
            while (true) {
                ws()
                if (atEnd() || s[pos] != '"') fail("Expected key")
                val k = str(); ws()
                if (atEnd() || s[pos] != ':') fail("Expected :")
                pos++; ws()
                out[k] = value(depth + 1); ws()
                if (atEnd()) fail("Unterminated object")
                when (s[pos++]) { ',' -> continue; '}' -> return out; else -> fail("Expected , or }") }
            }
        }
    }
}

/** Reads typed values from a parsed JSON object, tolerating missing / wrongly typed fields. */
internal class JsonObj(private val m: Map<*, *>) {
    fun str(k: String, def: String = ""): String = m[k] as? String ?: def
    fun strOrNull(k: String): String? = m[k] as? String
    fun int(k: String, def: Int): Int = (m[k] as? Number)?.toDouble()?.let { if (it.isFinite()) it.toLong().coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt() else def } ?: def
    fun long(k: String, def: Long): Long = (m[k] as? Number)?.toLong() ?: def
    fun longOrNull(k: String): Long? = (m[k] as? Number)?.toLong()
    fun float(k: String, def: Float): Float = (m[k] as? Number)?.toFloat() ?: def
    fun bool(k: String, def: Boolean): Boolean = m[k] as? Boolean ?: def
    fun list(k: String): List<*> = m[k] as? List<*> ?: emptyList<Any?>()
    fun has(k: String) = m.containsKey(k)
}

class ImportException(message: String) : Exception(message)

/** Converts sequences and execution state to and from JSON. */
object Codec {
    const val FORMAT = "krama"
    const val FORMAT_VERSION = 1

    fun stepToMap(s: Step): Map<String, Any?> = linkedMapOf(
        "id" to s.id, "type" to s.type.name, "label" to s.label, "durationSec" to s.durationSec,
        "bellSound" to s.bellSound.name, "repetitions" to s.repetitions, "intervalSec" to s.intervalSec,
        "volume" to s.volume, "endBell" to s.endBell, "endVibrate" to s.endVibrate,
        "audioUri" to s.audioUri, "audioName" to s.audioName, "audioRepeat" to s.audioRepeat,
        "waitForAudio" to s.waitForAudio, "repeatCount" to s.repeatCount, "vibrationMs" to s.vibrationMs,
        "children" to s.children.map { stepToMap(it) },
        "text" to s.text, "speakWait" to s.speakWait, "rate" to s.rate, "audioDurSec" to s.audioDurSec, "shuffle" to s.shuffle, "loops" to s.loops, "gapSec" to s.gapSec,
        "tracks" to s.tracks.map { linkedMapOf("id" to it.id, "name" to it.name, "uri" to it.uri, "durSec" to it.durSec) },
    )

    fun stepFromMap(raw: Any?, depth: Int = 0): Step {
        val m = raw as? Map<*, *> ?: throw ImportException("A step is not an object")
        if (depth > Limits.MAX_GROUP_DEPTH) throw ImportException("Repeat groups are nested too deeply")
        val o = JsonObj(m)
        val type = StepType.entries.firstOrNull { it.name == o.str("type") }
            ?: throw ImportException("Unknown step type '${o.str("type")}'")
        val id = o.str("id").ifBlank { throw ImportException("A step has no id") }
        val d = Step(id = id, type = type)
        return Step(
            id = id, type = type, label = o.str("label"),
            durationSec = o.int("durationSec", d.durationSec),
            bellSound = BellSound.fromName(o.strOrNull("bellSound")),
            repetitions = o.int("repetitions", d.repetitions), intervalSec = o.int("intervalSec", d.intervalSec),
            volume = o.float("volume", d.volume), endBell = o.bool("endBell", false), endVibrate = o.bool("endVibrate", false),
            audioUri = o.str("audioUri"), audioName = o.str("audioName"), audioRepeat = o.int("audioRepeat", 1),
            waitForAudio = o.bool("waitForAudio", true), repeatCount = o.int("repeatCount", d.repeatCount),
            vibrationMs = o.int("vibrationMs", d.vibrationMs),
            children = if (type == StepType.REPEAT) o.list("children").map { stepFromMap(it, depth + 1) } else emptyList(),
            text = o.str("text"), speakWait = o.bool("speakWait", true), rate = o.float("rate", 1f),
            audioDurSec = o.int("audioDurSec", 0), shuffle = o.bool("shuffle", false),
            loops = o.int("loops", 1), gapSec = o.int("gapSec", 0),
            tracks = if (type == StepType.PLAYLIST) o.list("tracks").mapNotNull { t ->
                val tm = t as? Map<*, *> ?: return@mapNotNull null
                val to = JsonObj(tm)
                Track(id = to.str("id").ifBlank { "t" + System.nanoTime() }, name = to.str("name", "Track"), uri = to.str("uri"), durSec = to.int("durSec", 0))
            } else emptyList(),
        ).sanitized()
    }

    fun stepsToJson(steps: List<Step>): String = Json.write(steps.map { stepToMap(it) })

    fun stepsFromJson(json: String): List<Step> {
        val list = Json.parse(json) as? List<*> ?: throw ImportException("Steps are not a list")
        return list.map { stepFromMap(it) }
    }

    fun sequenceToMap(q: Sequence): Map<String, Any?> = linkedMapOf(
        "id" to q.id, "name" to q.name, "icon" to q.icon, "description" to q.description,
        "createdAt" to q.createdAt, "updatedAt" to q.updatedAt, "lastUsedAt" to q.lastUsedAt,
        "steps" to q.steps.map { stepToMap(it) },
        "schedule" to linkedMapOf(
            "enabled" to q.schedule.enabled, "hour" to q.schedule.hour, "minute" to q.schedule.minute, "daysMask" to q.schedule.daysMask,
        ),
    )

    fun sequenceFromMap(raw: Any?): Sequence {
        val m = raw as? Map<*, *> ?: throw ImportException("A sequence is not an object")
        val o = JsonObj(m)
        val id = o.str("id").ifBlank { throw ImportException("A sequence has no id") }
        val steps = o.list("steps").map { stepFromMap(it) }
        val ids = StepTree.all(steps).map { it.id }
        if (ids.size != ids.toSet().size) throw ImportException("Sequence '${o.str("name")}' contains duplicate step ids")
        return Sequence(
            id = id, name = o.str("name").trim().ifBlank { "Untitled sequence" }.take(80),
            icon = o.str("icon", "🧘").ifBlank { "🧘" }.take(8), description = o.str("description").take(300),
            steps = steps, createdAt = o.long("createdAt", 0L), updatedAt = o.long("updatedAt", 0L),
            lastUsedAt = o.longOrNull("lastUsedAt"),
            schedule = (m["schedule"] as? Map<*, *>)?.let { sm ->
                val so = JsonObj(sm)
                Schedule(so.bool("enabled", false), so.int("hour", 6), so.int("minute", 30), so.int("daysMask", 0b0011111)).sanitized()
            } ?: Schedule(),
        )
    }

    fun sequenceToJson(q: Sequence): String = Json.write(sequenceToMap(q))
    fun sequenceFromJson(json: String): Sequence = sequenceFromMap(Json.parse(json))

    /** Portable export file containing one or more sequences. Audio files are referenced, not embedded. */
    fun exportJson(sequences: List<Sequence>, exportedAtMs: Long): String = Json.write(
        linkedMapOf(
            "format" to FORMAT, "version" to FORMAT_VERSION, "exportedAt" to exportedAtMs,
            "sequences" to sequences.map { sequenceToMap(it) },
        )
    )

    /** Parses and validates an export file. Throws [ImportException] with a user-readable reason. */
    fun importJson(text: String): List<Sequence> {
        if (text.length > 5_000_000) throw ImportException("File is too large")
        val root = try { Json.parse(text) } catch (e: Json.ParseException) {
            throw ImportException("Not a valid JSON file (${e.message})")
        }
        val m = root as? Map<*, *> ?: throw ImportException("Not a KRAMA export file")
        val o = JsonObj(m)
        if (o.str("format") != FORMAT) throw ImportException("Not a KRAMA export file")
        if (o.int("version", 0) > FORMAT_VERSION) throw ImportException("This file was made by a newer version of KRAMA")
        val list = o.list("sequences")
        if (list.isEmpty()) throw ImportException("The file contains no sequences")
        return list.map { sequenceFromMap(it) }
    }

    fun stateToJson(s: ExecutionState): String = Json.write(
        linkedMapOf(
            "executionId" to s.executionId, "sequenceId" to s.sequenceId, "sequenceName" to s.sequenceName,
            "status" to s.status.name, "itemIndex" to s.itemIndex, "itemElapsedMs" to s.itemElapsedMs,
            "anchorMs" to s.anchorMs, "startedAtWallMs" to s.startedAtWallMs, "notice" to s.notice,
        )
    )

    fun stateFromJson(json: String): ExecutionState {
        val o = JsonObj(Json.parse(json) as? Map<*, *> ?: throw ImportException("Bad state"))
        return ExecutionState(
            executionId = o.str("executionId"), sequenceId = o.str("sequenceId"), sequenceName = o.str("sequenceName"),
            status = ExecStatus.entries.firstOrNull { it.name == o.str("status") } ?: ExecStatus.STOPPED,
            itemIndex = o.int("itemIndex", 0), itemElapsedMs = o.long("itemElapsedMs", 0L),
            anchorMs = o.long("anchorMs", 0L), startedAtWallMs = o.long("startedAtWallMs", 0L),
            notice = o.strOrNull("notice"),
        )
    }
}
