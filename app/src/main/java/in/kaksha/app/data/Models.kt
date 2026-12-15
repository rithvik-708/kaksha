package `in`.kaksha.app.data

import org.json.JSONArray
import org.json.JSONObject

enum class Lang(val code: String, val label: String, val englishName: String) {
    EN("en", "English", "English"),
    HI("hi", "हिन्दी", "Hindi"),
    TE("te", "తెలుగు", "Telugu");

    companion object {
        fun of(code: String?) = entries.firstOrNull { it.code == code } ?: EN
    }
}

data class Flashcard(val front: String, val back: String)

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val answerIndex: Int,
    val why: String = "",
)

/** What the tutor produces from one page. */
data class StudyPack(
    val title: String,
    val keyPoints: List<String>,
    val flashcards: List<Flashcard>,
    val quiz: List<QuizQuestion>,
) {
    fun toJson(): String = JSONObject().apply {
        put("title", title)
        put("key_points", JSONArray(keyPoints))
        put("flashcards", JSONArray(flashcards.map { JSONObject().put("front", it.front).put("back", it.back) }))
        put("quiz", JSONArray(quiz.map {
            JSONObject().put("question", it.question).put("options", JSONArray(it.options))
                .put("answer", it.answerIndex).put("why", it.why)
        }))
    }.toString()

    companion object {
        /** Lenient parser: accepts model output with prose/code fences around the JSON. */
        fun parse(raw: String): StudyPack? = runCatching {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            val o = JSONObject(raw.substring(start, end + 1))
            val kp = o.optJSONArray("key_points") ?: JSONArray()
            val fc = o.optJSONArray("flashcards") ?: JSONArray()
            val qz = o.optJSONArray("quiz") ?: JSONArray()
            StudyPack(
                title = o.optString("title").ifBlank { "Untitled topic" },
                keyPoints = (0 until kp.length()).map { kp.get(it).toString() }.filter { it.isNotBlank() },
                flashcards = (0 until fc.length()).mapNotNull { i ->
                    val c = fc.optJSONObject(i) ?: return@mapNotNull null
                    val f = c.optString("front"); val b = c.optString("back")
                    if (f.isBlank() || b.isBlank()) null else Flashcard(f, b)
                },
                quiz = (0 until qz.length()).mapNotNull { i ->
                    val q = qz.optJSONObject(i) ?: return@mapNotNull null
                    val opts = q.optJSONArray("options") ?: return@mapNotNull null
                    val options = (0 until opts.length()).map { opts.get(it).toString() }
                    val ans = q.optInt("answer", -1)
                    if (options.size < 2 || ans !in options.indices) null
                    else QuizQuestion(q.optString("question"), options, ans, q.optString("why"))
                },
            )
        }.getOrNull()
    }
}

data class Topic(
    val id: Long,
    val title: String,
    val sourceText: String,
    val lang: Lang,
    val pack: StudyPack,
    val createdAt: Long,
    val engine: String,
    val bestScore: Int?,
)

data class Card(
    val id: Long,
    val topicId: Long,
    val topicTitle: String,
    val front: String,
    val back: String,
    val ease: Double,
    val intervalDays: Int,
    val reps: Int,
    val dueAt: Long,
)
