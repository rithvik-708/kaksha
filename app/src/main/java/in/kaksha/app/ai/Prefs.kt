package `in`.kaksha.app.ai

import android.content.Context
import `in`.kaksha.app.data.Lang

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("kaksha", Context.MODE_PRIVATE)

    var lang: Lang
        get() = Lang.of(sp.getString("lang", "en"))
        set(v) = sp.edit().putString("lang", v.code).apply()

    /** Cloud is opt-in: off until the user adds a key and turns it on. */
    var cloudEnabled: Boolean
        get() = sp.getBoolean("cloud", false)
        set(v) = sp.edit().putBoolean("cloud", v).apply()

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(v) = sp.edit().putString("api_key", v.trim()).apply()

    var cloudModel: String
        get() = sp.getString("cloud_model", "claude-opus-5-5") ?: "claude-opus-5-5"
        set(v) = sp.edit().putString("cloud_model", v.trim()).apply()

    // Demo switches so judges can watch the router react without heating the phone.
    var simulateHot: Boolean
        get() = sp.getBoolean("sim_hot", false)
        set(v) = sp.edit().putBoolean("sim_hot", v).apply()

    var simulateLowBattery: Boolean
        get() = sp.getBoolean("sim_low_batt", false)
        set(v) = sp.edit().putBoolean("sim_low_batt", v).apply()

    var simulateOffline: Boolean
        get() = sp.getBoolean("sim_offline", false)
        set(v) = sp.edit().putBoolean("sim_offline", v).apply()

    var routerLogJson: String
        get() = sp.getString("router_log", "[]") ?: "[]"
        set(v) = sp.edit().putString("router_log", v).apply()
}
