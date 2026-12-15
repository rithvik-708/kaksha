package `in`.kaksha.app.ai

import android.content.Context
import android.net.Uri
import `in`.kaksha.app.data.Db
import `in`.kaksha.app.data.Lang
import `in`.kaksha.app.data.StudyPack
import `in`.kaksha.app.data.Topic

/** Ties OCR, the three engines and the router together. One instance per app. */
class Tutor(private val context: Context) {
    val prefs = Prefs(context)
    val db = Db(context)
    val router = Router(context, prefs)
    val llm = LocalLlm(context)
    val cloud = CloudLlm(prefs)
    private val ocr = Ocr()

    class Outcome<T>(val value: T, val route: Route, val note: String)

    private fun langRule(lang: Lang) = when (lang) {
        Lang.EN -> "Write everything in simple English."
        Lang.HI -> "Write everything in simple Hindi (Devanagari script). Keep scientific terms in English in brackets where helpful."
        Lang.TE -> "Write everything in simple Telugu (Telugu script). Keep scientific terms in English in brackets where helpful."
    }

    private val tutorPersona =
        "You are Kaksha, a patient tutor for Indian school students (class 6 to 12). Use short sentences and everyday examples."

    private fun studyPrompt(text: String, lang: Lang) = """
$tutorPersona
Read the textbook page below and reply with ONLY a JSON object, no other text:
{"title": "<topic in 2-6 words>",
 "key_points": ["<4 or 5 key points, one simple sentence each>"],
 "flashcards": [{"front": "<question>", "back": "<short answer>"}]}
Make exactly 5 flashcards. ${langRule(lang)}
PAGE:
""${'"'}
$text
""${'"'}""".trim()

    private fun quizPrompt(text: String, lang: Lang) = """
$tutorPersona
Write a 5-question multiple-choice quiz on the page below. Reply with ONLY a JSON object, no other text:
{"quiz": [{"question": "<question>", "options": ["<a>", "<b>", "<c>", "<d>"], "answer": <index 0-3 of the correct option>, "why": "<one-line reason>"}]}
Each question has exactly 4 options and one correct answer. ${langRule(lang)}
PAGE:
""${'"'}
$text
""${'"'}""".trim()

    private fun doubtSystem(lang: Lang) =
        "$tutorPersona Answer the student's doubt in 3 to 8 short sentences. Go step by step when it needs reasoning or maths. " +
            "Plain text only: no markdown, no tables, because the answer is read aloud. ${langRule(lang)}"

    /** Long pages: a 1B model has a small context, so keep the most useful slice on-device. */
    private fun clip(text: String, max: Int) = if (text.length <= max) text else text.take(max)

    // ---------- Snap ----------

    suspend fun read(uri: Uri): Outcome<Ocr.Result> {
        val s = router.sample()
        val d = router.decide(Task.READ, s, false, false)
        val m = router.Meter()
        val r = runCatching { ocr.read(context, uri) }
        val (ms, mah) = m.stop()
        val res = r.getOrElse { Ocr.Result("", "?", 0) }
        val note = when {
            r.isFailure -> "OCR failed: ${r.exceptionOrNull()?.message}"
            res.text.length < 40 -> "very little text found: photo may be blurry, dark or cut off"
            else -> "${res.text.length} chars, ${res.lines} lines, ${res.script}"
        }
        router.record(LogEntry(System.currentTimeMillis(), Task.READ, d.route, d.reason, ms, mah, s.batteryPct, s.batteryTempC, res.text.length >= 40, note))
        return Outcome(res, d.route, note)
    }

    // ---------- Learn + Practise ----------

    suspend fun study(text: String, lang: Lang): Outcome<StudyPack> {
        val (explainPack, r1) = run(Task.EXPLAIN, text, lang) { route ->
            when (route) {
                Route.CLOUD -> StudyPack.parse(cloud.complete(tutorPersona, studyPrompt(clip(text, 12000), lang)))
                Route.DEVICE_LLM -> StudyPack.parse(llm.generate(studyPrompt(clip(text, 2500), lang)))
                else -> LiteEngine.study(text)
            }?.takeIf { it.keyPoints.isNotEmpty() }
        }
        val (quizPack, r2) = run(Task.QUIZ, text, lang) { route ->
            when (route) {
                Route.CLOUD -> StudyPack.parse(cloud.complete(tutorPersona, quizPrompt(clip(text, 12000), lang)))
                Route.DEVICE_LLM -> StudyPack.parse(llm.generate(quizPrompt(clip(text, 2500), lang)))
                else -> LiteEngine.study(text)
            }?.takeIf { it.quiz.isNotEmpty() }
        }
        val pack = explainPack.copy(quiz = quizPack.quiz)
        val note = "Explain: ${r1.label} · Quiz: ${r2.label}"
        return Outcome(pack, r1, note)
    }

    /**
     * Runs one task where the router says, and falls back down the ladder
     * (cloud → on-device model → lite) if that engine fails or returns unusable output.
     */
    private suspend fun run(
        task: Task, input: String, lang: Lang, exec: suspend (Route) -> StudyPack?,
    ): Pair<StudyPack, Route> {
        val s = router.sample()
        val d = router.decide(task, s, llm.isInstalled, cloud.isConfigured, input)
        val ladder = buildList {
            add(d.route)
            if (d.route == Route.CLOUD && llm.isInstalled && !s.hot && !s.lowBattery) add(Route.DEVICE_LLM)
            add(Route.DEVICE_LITE)
        }.distinct()
        var reason = d.reason
        for (route in ladder) {
            val m = router.Meter()
            val result = runCatching {
                if (route == Route.DEVICE_LLM && !llm.ensureLoaded()) error("model failed to load: ${llm.lastError}")
                exec(route) ?: error("output was not valid JSON")
            }
            val (ms, mah) = m.stop()
            val ok = result.isSuccess
            router.record(
                LogEntry(System.currentTimeMillis(), task, route, reason, ms, mah, s.batteryPct, s.batteryTempC, ok,
                    if (ok) "lang ${lang.englishName}" + if (route == Route.DEVICE_LITE && lang != Lang.EN) " (lite engine keeps the page's language)" else ""
                    else "failed: ${result.exceptionOrNull()?.message?.take(120)}")
            )
            if (ok) return result.getOrThrow() to route
            reason = "fallback after ${route.label} failed"
        }
        return LiteEngine.study(input) to Route.DEVICE_LITE
    }

    // ---------- Ask ----------

    suspend fun ask(question: String, lang: Lang, topic: Topic?): Outcome<String> {
        val s = router.sample()
        val d = router.decide(Task.DOUBT, s, llm.isInstalled, cloud.isConfigured, question)
        val ladder = buildList {
            add(d.route)
            if (d.route == Route.CLOUD && llm.isInstalled && !s.hot && !s.lowBattery) add(Route.DEVICE_LLM)
            add(Route.DEVICE_LITE)
        }.distinct()
        var reason = d.reason
        for (route in ladder) {
            val m = router.Meter()
            val r = runCatching {
                when (route) {
                    // Cloud gets the question text only: no page photo, no notes, no history.
                    Route.CLOUD -> cloud.complete(doubtSystem(lang), question, 4000)
                    Route.DEVICE_LLM -> {
                        if (!llm.ensureLoaded()) error("model failed to load: ${llm.lastError}")
                        val ctx = topic?.let { "Context from the student's notes on \"${it.title}\":\n" + it.pack.keyPoints.joinToString("\n") + "\n\n" } ?: ""
                        llm.generate("${doubtSystem(lang)}\n\n${ctx}Doubt: $question").trim()
                    }
                    else -> LiteEngine.answer(question, topic?.let { listOf(it) } ?: db.topics())
                }.ifBlank { error("empty answer") }
            }
            val (ms, mah) = m.stop()
            router.record(
                LogEntry(System.currentTimeMillis(), Task.DOUBT, route, reason, ms, mah, s.batteryPct, s.batteryTempC, r.isSuccess,
                    r.exceptionOrNull()?.message?.take(120)?.let { "failed: $it" } ?: "complexity ${"%.2f".format(d.complexity)}")
            )
            if (r.isSuccess) return Outcome(r.getOrThrow(), route, d.reason)
            reason = "fallback after ${route.label} failed"
        }
        return Outcome("Sorry, I couldn't answer that right now.", Route.DEVICE_LITE, "")
    }
}
