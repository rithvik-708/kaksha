package `in`.kaksha.app

import `in`.kaksha.app.ai.DeviceState
import `in`.kaksha.app.ai.LiteEngine
import `in`.kaksha.app.ai.Route
import `in`.kaksha.app.ai.RoutePolicy
import `in`.kaksha.app.ai.Task
import `in`.kaksha.app.data.Card
import `in`.kaksha.app.data.Srs
import `in`.kaksha.app.data.StudyPack
import `in`.kaksha.app.ui.Samples
import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    private val cool = DeviceState(80, false, 31f, 0, 0.3f, 4000, false, true, emptyList())

    @Test fun easyWorkStaysOnDevice() {
        val d = RoutePolicy.decide(Task.EXPLAIN, cool, llmReady = true, cloudReady = true)
        assertEquals(Route.DEVICE_LLM, d.route)
    }

    @Test fun noModelMeansLite() {
        assertEquals(Route.DEVICE_LITE, RoutePolicy.decide(Task.EXPLAIN, cool, false, true).route)
    }

    @Test fun hardDoubtGoesToCloud() {
        val q = "Why does a thicker wire have less resistance, and how would doubling the length change the current if V = 6 V?"
        assertTrue(RoutePolicy.complexity(q) >= 0.5)
        assertEquals(Route.CLOUD, RoutePolicy.decide(Task.DOUBT, cool, true, true, q).route)
        assertEquals(Route.DEVICE_LLM, RoutePolicy.decide(Task.DOUBT, cool, true, true, "What is chlorophyll?").route)
    }

    @Test fun hardDoubtOfflineStaysLocal() {
        val q = "Why does a thicker wire have less resistance, and how would doubling the length change the current if V = 6 V?"
        assertEquals(Route.DEVICE_LLM, RoutePolicy.decide(Task.DOUBT, cool.copy(online = false), true, true, q).route)
    }

    @Test fun hotPhoneShedsLoad() {
        val hot = cool.copy(thermalStatus = 3, batteryTempC = 44f)
        assertEquals(Route.CLOUD, RoutePolicy.decide(Task.EXPLAIN, hot, true, true).route)
        assertEquals(Route.DEVICE_LITE, RoutePolicy.decide(Task.EXPLAIN, hot, true, false).route)
    }

    @Test fun lowBatteryShedsLoadUnlessCharging() {
        val low = cool.copy(batteryPct = 12)
        assertEquals(Route.CLOUD, RoutePolicy.decide(Task.QUIZ, low, true, true).route)
        assertEquals(Route.DEVICE_LLM, RoutePolicy.decide(Task.QUIZ, low.copy(charging = true), true, true).route)
    }

    @Test fun ocrAlwaysOnDevice() {
        assertEquals(Route.DEVICE_OCR, RoutePolicy.decide(Task.READ, cool.copy(thermalStatus = 4), true, true).route)
    }

    @Test fun liteEngineBuildsAPackForEverySample() {
        for (s in Samples.all) {
            val p = LiteEngine.study(s.text)
            println("== ${s.name}: ${p.title}")
            p.keyPoints.forEach { println("  • $it") }
            p.flashcards.forEach { println("  Q: ${it.front}  A: ${it.back}") }
            p.quiz.forEach { println("  ? ${it.question} ${it.options} -> ${it.options[it.answerIndex]}") }
            assertTrue(s.name, p.keyPoints.size >= 3)
            assertTrue(s.name, p.flashcards.size >= 3)
            assertTrue(s.name, p.quiz.size >= 3)
            p.quiz.forEach { assertEquals(4, it.options.size); assertEquals(4, it.options.toSet().size) }
        }
    }

    @Test fun packJsonRoundTripAndLenientParse() {
        val p = LiteEngine.study(Samples.all[0].text)
        assertEquals(p, StudyPack.parse(p.toJson()))
        val noisy = "Sure! Here it is:\n```json\n{\"title\":\"T\",\"key_points\":[\"a\"],\"flashcards\":[],\"quiz\":[{\"question\":\"q\",\"options\":[\"x\",\"y\"],\"answer\":5}]}\n```"
        val parsed = StudyPack.parse(noisy)!!
        assertEquals("T", parsed.title)
        assertTrue("out-of-range answer dropped", parsed.quiz.isEmpty())
    }

    @Test fun sm2Ladder() {
        var c = Card(1, 1, "t", "f", "b", 2.5, 0, 0, 0)
        val intervals = mutableListOf<Int>()
        repeat(4) {
            val n = Srs.review(c, 4, 0)
            intervals += n.intervalDays
            c = c.copy(ease = n.ease, intervalDays = n.intervalDays, reps = n.reps)
        }
        assertEquals(listOf(1, 3, 8, 20), intervals)
        val lapse = Srs.review(c, 0, 0)
        assertEquals(0, lapse.reps); assertEquals(10 * 60 * 1000L, lapse.dueAt)
    }
}
