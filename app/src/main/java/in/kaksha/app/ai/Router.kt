package `in`.kaksha.app.ai

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class Task(val label: String) { READ("Read page"), EXPLAIN("Explain + flashcards"), QUIZ("Quiz"), DOUBT("Doubt") }

enum class Route(val label: String) {
    DEVICE_OCR("On-device OCR"),
    DEVICE_LLM("On-device model"),
    DEVICE_LITE("On-device lite"),
    CLOUD("Cloud"),
}

data class DeviceState(
    val batteryPct: Int,
    val charging: Boolean,
    val batteryTempC: Float,
    val thermalStatus: Int,          // PowerManager.THERMAL_STATUS_*; -1 if unknown
    val thermalHeadroom: Float,      // 1.0 = throttling imminent; NaN if unknown
    val availMemMb: Long,
    val lowMemory: Boolean,
    val online: Boolean,
    val simulated: List<String>,
) {
    val hot: Boolean get() = thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE ||
        batteryTempC >= 42f || (!thermalHeadroom.isNaN() && thermalHeadroom >= 0.9f)
    val warm: Boolean get() = thermalStatus == PowerManager.THERMAL_STATUS_MODERATE || batteryTempC >= 38f
    val lowBattery: Boolean get() = batteryPct in 0..20 && !charging

    fun thermalLabel(): String = when (thermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "cool"
        PowerManager.THERMAL_STATUS_LIGHT -> "light"
        PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "severe"
        PowerManager.THERMAL_STATUS_CRITICAL -> "critical"
        PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> "emergency"
        else -> "n/a"
    }
}

data class Decision(val route: Route, val reason: String, val complexity: Double)

data class LogEntry(
    val ts: Long,
    val task: Task,
    val route: Route,
    val reason: String,
    val latencyMs: Long,
    val energyMah: Double?,
    val batteryPct: Int,
    val tempC: Float,
    val ok: Boolean,
    val note: String = "",
) {
    fun toJson() = JSONObject().put("ts", ts).put("task", task.name).put("route", route.name).put("reason", reason)
        .put("lat", latencyMs).put("mah", energyMah ?: -1.0).put("bat", batteryPct).put("temp", tempC.toDouble())
        .put("ok", ok).put("note", note)

    companion object {
        fun from(o: JSONObject) = LogEntry(
            o.getLong("ts"), Task.valueOf(o.getString("task")), Route.valueOf(o.getString("route")),
            o.getString("reason"), o.getLong("lat"), o.getDouble("mah").takeIf { it >= 0 },
            o.getInt("bat"), o.getDouble("temp").toFloat(), o.getBoolean("ok"), o.optString("note")
        )
    }
}

/**
 * The thermal- and battery-aware hybrid router.
 *
 * Inputs: the task, how hard the request looks, and the phone's live state (thermal status and
 * headroom, battery level/temperature/charging, free memory, connectivity), plus what is available
 * (on-device model imported? cloud opted in?). Output: where to run it, and a human-readable reason.
 */
class Router(private val context: Context, private val prefs: Prefs) {

    val log = mutableStateListOf<LogEntry>().apply {
        runCatching {
            val a = JSONArray(prefs.routerLogJson)
            for (i in 0 until a.length()) add(LogEntry.from(a.getJSONObject(i)))
        }
    }

    fun sample(): DeviceState {
        val bi = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = bi?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temp = (bi?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val pm = context.getSystemService(PowerManager::class.java)
        val thermal = if (Build.VERSION.SDK_INT >= 29) pm.currentThermalStatus else -1
        val headroom = if (Build.VERSION.SDK_INT >= 30) runCatching { pm.getThermalHeadroom(10) }.getOrDefault(Float.NaN) else Float.NaN
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

        val sim = mutableListOf<String>()
        var s = DeviceState(
            batteryPct = if (level >= 0) level * 100 / scale else -1,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            batteryTempC = temp,
            thermalStatus = thermal,
            thermalHeadroom = headroom,
            availMemMb = mi.availMem / (1024 * 1024),
            lowMemory = mi.lowMemory,
            online = online,
            simulated = sim,
        )
        if (prefs.simulateHot) { s = s.copy(thermalStatus = PowerManager.THERMAL_STATUS_SEVERE, batteryTempC = 44f); sim += "hot" }
        if (prefs.simulateLowBattery) { s = s.copy(batteryPct = 12, charging = false); sim += "low battery" }
        if (prefs.simulateOffline) { s = s.copy(online = false); sim += "offline" }
        return s
    }

    fun decide(task: Task, s: DeviceState, llmReady: Boolean, cloudReady: Boolean, input: String = "") =
        RoutePolicy.decide(task, s, llmReady, cloudReady, input)

    // ---- energy accounting ----

    inner class Meter {
        private val bm = context.getSystemService(BatteryManager::class.java)
        private val t0 = System.nanoTime()
        private val c0 = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        private val i0 = currentMa()

        private fun currentMa(): Double? {
            val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            if (raw == Int.MIN_VALUE || raw == 0) return null
            // Most phones report µA; some vendors report mA.
            return if (abs(raw) > 20_000) abs(raw) / 1000.0 else abs(raw).toDouble()
        }

        fun stop(): Pair<Long, Double?> {
            val ms = (System.nanoTime() - t0) / 1_000_000
            val c1 = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            val byCounter = if (c0 > 0 && c1 > 0 && c0 > c1) (c0 - c1) / 1000.0 else null
            val i1 = currentMa()
            val avg = listOfNotNull(i0, i1).takeIf { it.isNotEmpty() }?.average()
            val byCurrent = avg?.let { it * ms / 3_600_000.0 }
            return ms to (byCounter ?: byCurrent)
        }
    }

    fun record(e: LogEntry) {
        log.add(0, e)
        while (log.size > 100) log.removeAt(log.lastIndex)
        prefs.routerLogJson = JSONArray(log.map { it.toJson() }).toString()
    }

    fun clear() {
        log.clear(); prefs.routerLogJson = "[]"
    }
}

/** Pure routing policy: no Android state, so it is unit-tested on the JVM. */
object RoutePolicy {
    /** 0..1 estimate of how much reasoning a doubt needs. */
    fun complexity(text: String): Double {
        val t = text.lowercase()
        var score = 0.0
        val words = t.split(Regex("\\s+")).count { it.isNotBlank() }
        score += (words / 40.0).coerceAtMost(0.35)
        val multiStep = listOf(
            "why", "how does", "how do", "prove", "derive", "compare", "difference between", "step by step",
            "solve", "calculate", "explain why", "what happens if", "relationship", "justify",
            "क्यों", "कैसे", "सिद्ध", "अंतर", "ఎందుకు", "ఎలా", "నిరూపించు", "తేడా",
        )
        score += multiStep.count { it in t } * 0.2
        if (Regex("[0-9].*[+\\-*/^=×÷]|[+\\-*/^=×÷].*[0-9]").containsMatchIn(t)) score += 0.3
        if (t.count { it == '?' } > 1) score += 0.15
        return score.coerceIn(0.0, 1.0)
    }

    fun decide(task: Task, s: DeviceState, llmReady: Boolean, cloudReady: Boolean, input: String = ""): Decision {
        val cx = if (task == Task.DOUBT) complexity(input) else 0.0
        val cloudOk = cloudReady && s.online
        val cloudWhy = when {
            !cloudReady -> "cloud off"
            !s.online -> "offline"
            else -> ""
        }
        fun local(extra: String): Decision =
            if (llmReady && !s.lowMemory && s.availMemMb > 900) Decision(Route.DEVICE_LLM, extra, cx)
            else Decision(
                Route.DEVICE_LITE,
                listOf(extra, if (!llmReady) "no on-device model" else "low free memory (${s.availMemMb} MB)")
                    .filter { it.isNotBlank() }.joinToString("; "), cx
            )

        if (task == Task.READ) return Decision(Route.DEVICE_OCR, "OCR always runs on-device; photo never leaves the phone", 0.0)

        // 1. Device under stress: shed the heavy model.
        if (s.hot || s.lowBattery) {
            val why = buildList {
                if (s.hot) add("phone hot (${s.thermalLabel()}, ${"%.0f".format(s.batteryTempC)}°C)")
                if (s.lowBattery) add("battery ${s.batteryPct}% and not charging")
            }.joinToString(" + ")
            return if (cloudOk) Decision(Route.CLOUD, "$why → offloaded to cloud (text only)", cx)
            else Decision(Route.DEVICE_LITE, "$why → light on-device engine ($cloudWhy)", cx)
        }
        // 2. Hard multi-step doubt: escalate.
        if (task == Task.DOUBT && cx >= 0.5) {
            return if (cloudOk) Decision(Route.CLOUD, "hard doubt (complexity ${"%.2f".format(cx)}) → cloud, question text only", cx)
            else local("hard doubt (${"%.2f".format(cx)}) but $cloudWhy → stays on-device")
        }
        // 3. Quiz is the heaviest generation: on a warm phone without the model loaded, prefer cloud.
        if (task == Task.QUIZ && s.warm && cloudOk) {
            return Decision(Route.CLOUD, "phone warm (${s.thermalLabel()}) → quiz generated in cloud", cx)
        }
        // 4. Default: on-device.
        return local(
            when (task) {
                Task.DOUBT -> "easy doubt (complexity ${"%.2f".format(cx)}) → on-device"
                else -> "routine work → on-device, cool and charged enough"
            }
        )
    }
}
