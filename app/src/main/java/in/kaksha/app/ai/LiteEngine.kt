package `in`.kaksha.app.ai

import `in`.kaksha.app.data.Flashcard
import `in`.kaksha.app.data.QuizQuestion
import `in`.kaksha.app.data.StudyPack
import `in`.kaksha.app.data.Topic
import kotlin.random.Random

/**
 * Tiny rule-based engine: the floor the app never drops below.
 * Runs instantly with no model file, no network and almost no battery. It extracts rather than
 * generates, so it keeps the page's own language and cannot translate; the UI says so.
 */
object LiteEngine {

    private val stop = setOf(
        // English
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "for", "is", "are", "was", "were", "be", "been",
        "it", "its", "this", "that", "these", "those", "with", "as", "by", "at", "from", "which", "who", "what",
        "can", "has", "have", "had", "not", "but", "also", "into", "their", "they", "them", "there", "then",
        "than", "such", "called", "known", "we", "our", "you", "your", "he", "she", "his", "her", "will", "may",
        "all", "each", "other", "more", "most", "some", "any", "one", "two", "so", "do", "does", "used", "use",
        "through", "using", "measured", "made", "make", "makes", "gives", "takes", "place", "mainly", "almost",
        "where", "when", "while", "very", "only", "same", "both", "about", "because", "provided", "across",
        // Hindi
        "है", "हैं", "का", "की", "के", "को", "में", "से", "और", "यह", "वह", "पर", "भी", "एक", "होता", "होती",
        "होते", "जो", "था", "थी", "थे", "लिए", "कि", "इस", "उस", "तथा", "या", "ने", "हो", "कर", "करते", "करता",
        "बनाते", "करके", "द्वारा", "स्वयं", "अपना", "मुख्य", "रूप", "कहते", "जिसके", "जिन्हें", "लगभग", "सभी", "निर्भर", "बना",
        // Telugu
        "ఒక", "మరియు", "ఈ", "ఆ", "లో", "కు", "నుండి", "అని", "ఉంది", "ఉన్న",
    )

    fun sentences(text: String): List<String> =
        text.replace("\n", " ")
            .split(Regex("(?<=[.?!।])\\s+"))
            .map { it.trim() }
            .filter { it.length in 25..320 }

    private fun words(s: String): List<String> =
        Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(s.lowercase()).map { it.value }
            .filter { it.length > 2 && it !in stop && !it.all(Char::isDigit) }.toList()

    private fun keywords(text: String, n: Int): List<String> =
        words(text).groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
            .take(n).map { it.key }

    fun study(input: String): StudyPack {
        // A short first line without a full stop is a heading: use it as the title, not as content.
        val firstLine = input.lineSequence().firstOrNull()?.trim().orEmpty()
        val heading = firstLine.takeIf { it.length in 3..60 && it.last() !in ".?!।" && input.lines().size > 1 }
        val text = if (heading != null) input.substringAfter('\n') else input
        val sents = sentences(text).ifEmpty { listOf(text.take(300)) }
        val freq = words(text).groupingBy { it }.eachCount()
        val scored = sents.mapIndexed { i, s ->
            val w = words(s)
            val score = if (w.isEmpty()) 0.0 else w.sumOf { freq[it] ?: 0 }.toDouble() / (w.size + 4) +
                (if (i == 0) 1.0 else 0.0) +
                (if (definition(s) != null) 1.5 else 0.0)
            Triple(i, s, score)
        }
        val keyPoints = scored.sortedByDescending { it.third }.take(5).sortedBy { it.first }.map { it.second }

        val kws = keywords(text, 12)
        val title = heading ?: kws.take(2).joinToString(" & ") { it.replaceFirstChar(Char::titlecase) }.ifBlank { "My notes" }

        val cards = mutableListOf<Flashcard>()
        for (s in sents) {
            definition(s)?.let { (term, _) -> cards += Flashcard(questionFor(term, s), s) }
            if (cards.size >= 6) break
        }
        for ((_, s, _) in scored.sortedByDescending { it.third }) {
            if (cards.size >= 6) break
            if (cards.any { it.back == s }) continue
            val kw = kws.firstOrNull { s.lowercase().contains(it) } ?: continue
            cards += Flashcard(cloze(s, kw), kw)
        }

        val rnd = Random(text.hashCode())
        val quiz = mutableListOf<QuizQuestion>()
        val used = mutableSetOf<String>()
        for ((_, s, _) in scored.sortedByDescending { it.third }) {
            if (quiz.size >= 5) break
            val kw = kws.firstOrNull { it !in used && s.lowercase().contains(it) } ?: continue
            val distractors = kws.filter { it != kw && !s.lowercase().contains(it) }.shuffled(rnd).take(3)
            if (distractors.size < 3) continue
            used += kw
            val options = (distractors + kw).shuffled(rnd)
            quiz += QuizQuestion(
                "Fill in the blank: ${cloze(s, kw)}", options, options.indexOf(kw), "From the page: \"$s\""
            )
        }
        return StudyPack(title, keyPoints, cards, quiz)
    }

    /** "X is/are Y" or Hindi "X ... है" style definition → term. */
    private fun definition(s: String): Pair<String, String>? {
        val en = Regex("^(.{3,40}?)\\s+(is|are|refers to|means)\\s+(.{8,})", RegexOption.IGNORE_CASE).find(s)
        if (en != null) {
            val term = en.groupValues[1].trim().removePrefix("The ").removePrefix("the ")
            val rest = en.groupValues[3]
            val next = rest.substringBefore(' ').lowercase()
            val termWords = term.split(' ')
            val bad = ',' in term || termWords.size > 4 ||
                termWords.first().lowercase() in setOf("in", "it", "this", "that", "there", "these", "they", "so", "if") ||
                next.endsWith("ed") || next in setOf("used", "made", "known", "found", "given", "also", "not", "very")
            if (!bad) return term to rest
        }
        val hi = Regex("^(.{3,40}?)\\s+(एक|वह)\\s+(.{8,})(है|हैं)[।.]?$").find(s)
        if (hi != null) return hi.groupValues[1].trim() to hi.groupValues[3]
        return null
    }

    private fun questionFor(term: String, s: String): String =
        if (s.any { it in 'ऀ'..'ॿ' }) "$term क्या है?" else "What is ${term.replaceFirstChar(Char::lowercase)}?"

    private fun cloze(s: String, kw: String): String =
        Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(kw) + "(?![\\p{L}\\p{M}])", RegexOption.IGNORE_CASE).replace(s, "_____")

    /** Offline doubt answering: retrieve the most relevant sentences from the student's own saved pages. */
    fun answer(question: String, topics: List<Topic>): String {
        val q = words(question).toSet()
        if (q.isEmpty()) return "Ask a fuller question and I'll look through your saved pages."
        val hits = topics.flatMap { t -> sentences(t.sourceText).map { t.title to it } }
            .map { (title, s) -> Triple(title, s, words(s).count { it in q }) }
            .filter { it.third > 0 }
            .sortedByDescending { it.third }
            .take(3)
        if (hits.isEmpty()) return "I couldn't find this in your saved pages. Snap the page that covers it, " +
            "or turn on the on-device model or cloud help in Settings for a full explanation."
        return "From your notes:\n" + hits.joinToString("\n") { "• ${it.second}  (${it.first})" }
    }
}
