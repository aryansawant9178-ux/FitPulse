package com.asawant.fitpulse

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

class FitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        StepRepo.init(this)
        Alerts.createChannels(this)
        Gamify.init(this)
        Challenges.doneState.value = Challenges.done(this)
    }
}

/** All user-customisable options, persisted and observable by Compose. */
object Settings {
    lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("settings", Context.MODE_PRIVATE) }

    private fun intPref(key: String, def: Int) = object : ReadWriteProperty<Any?, Int> {
        val st by lazy { mutableIntStateOf(sp.getInt(key, def)) }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = st.intValue
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            st.intValue = value; sp.edit().putInt(key, value).apply()
        }
    }
    private fun boolPref(key: String, def: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        val st by lazy { mutableStateOf(sp.getBoolean(key, def)) }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = st.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            st.value = value; sp.edit().putBoolean(key, value).apply()
        }
    }
    private fun floatPref(key: String, def: Float) = object : ReadWriteProperty<Any?, Float> {
        val st by lazy { mutableFloatStateOf(sp.getFloat(key, def)) }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = st.floatValue
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Float) {
            st.floatValue = value; sp.edit().putFloat(key, value).apply()
        }
    }
    private fun strPref(key: String, def: String) = object : ReadWriteProperty<Any?, String> {
        val st by lazy { mutableStateOf(sp.getString(key, def) ?: def) }
        override fun getValue(thisRef: Any?, property: KProperty<*>) = st.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
            st.value = value; sp.edit().putString(key, value).apply()
        }
    }

    // Look & feel
    var themeMode by intPref("themeMode", 0)          // 0 system, 1 light, 2 dark
    var dynamicColor by boolPref("dynamicColor", true)
    var seedIndex by intPref("seedIndex", 0)
    var amoled by boolPref("amoled", false)
    var animations by boolPref("animations", true)
    var hapticTouch by boolPref("hapticTouch", true)
    var userName by strPref("userName", "Aryan")
    var onboarded by boolPref("onboarded", false)

    // Steps & goals
    var dailyGoal by intPref("dailyGoal", 8000)
    var milestoneEvery by intPref("milestoneEvery", 1000)
    var countingEnabled by boolPref("countingEnabled", true)
    var sensitivity by intPref("sensitivity", 2)       // fallback accelerometer: 1 low .. 3 high

    // Alerts
    var vibrate by boolPref("vibrate", true)
    var vibeStrength by intPref("vibeStrength", 2)     // 1..3
    var torchBlink by boolPref("torchBlink", true)
    var blinkCount by intPref("blinkCount", 3)
    var screenFlash by boolPref("screenFlash", true)
    var notifyMilestone by boolPref("notifyMilestone", true)
    var notifyGoal by boolPref("notifyGoal", true)
    var inactivityAlert by boolPref("inactivityAlert", false)
    var inactivityMinutes by intPref("inactivityMinutes", 60)
    var waterReminder by boolPref("waterReminder", false)
    var waterIntervalMin by intPref("waterIntervalMin", 90)

    // Body
    var heightCm by floatPref("heightCm", 170f)
    var weightKg by floatPref("weightKg", 65f)
    var age by intPref("age", 19)
    var strideAuto by boolPref("strideAuto", true)
    var strideCm by floatPref("strideCm", 70f)
    var useKm by boolPref("useKm", true)
    var waterGoal by intPref("waterGoal", 8)

    // Extras
    var voiceCoach by boolPref("voiceCoach", true)
    var workoutMusic by boolPref("workoutMusic", false)
    var foodGoal by intPref("foodGoal", 2000)
    var shuffle by boolPref("shuffle", false)
    var repeatMode by intPref("repeatMode", 1)   // 0 off, 1 all, 2 one
    var eqPreset by intPref("eqPreset", -1)

    val stride: Float get() = if (strideAuto) heightCm * 0.415f else strideCm
}

data class Burst(val steps: Int, val goal: Boolean)

/** Holds today's steps, history and water, shared by the service and the UI. */
object StepRepo {
    private lateinit var sp: SharedPreferences
    val today = MutableStateFlow(0)
    val history = MutableStateFlow<Map<String, Int>>(emptyMap())
    val water = MutableStateFlow(0)
    val events = MutableSharedFlow<Burst>(extraBufferCapacity = 4)
    val sensorName = MutableStateFlow("—")
    val lastStepAt = MutableStateFlow(System.currentTimeMillis())

    fun init(c: Context) {
        sp = c.getSharedPreferences("steps", Context.MODE_PRIVATE)
        history.value = decode(sp.getString("history", "") ?: "")
        rollIfNewDay()
        today.value = sp.getInt("today", 0)
        water.value = if (sp.getString("waterDate", "") == todayKey()) sp.getInt("water", 0) else 0
    }

    fun todayKey(): String = LocalDate.now().toString()

    private fun decode(s: String): Map<String, Int> = s.split(";").mapNotNull {
        val p = it.split(":"); if (p.size == 2) p[0] to (p[1].toIntOrNull() ?: 0) else null
    }.toMap()
    private fun encode(m: Map<String, Int>) =
        m.entries.sortedBy { it.key }.takeLast(400).joinToString(";") { "${it.key}:${it.value}" }

    /** If the stored day is not today, archive it and reset. */
    fun rollIfNewDay() {
        val stored = sp.getString("date", null)
        val now = todayKey()
        if (stored == null) { sp.edit().putString("date", now).apply(); return }
        if (stored != now) {
            val h = history.value.toMutableMap(); h[stored] = sp.getInt("today", 0)
            history.value = h
            sp.edit().putString("history", encode(h)).putString("date", now).putInt("today", 0)
                .putInt("lastMilestone", 0).putBoolean("goalDone", false).apply()
            today.value = 0
        }
    }

    var lastSensor: Float
        get() = sp.getFloat("lastSensor", -1f)
        set(v) { sp.edit().putFloat("lastSensor", v).apply() }

    /** Adds steps; returns a Burst if a milestone or goal was crossed. */
    fun add(n: Int): Burst? {
        if (n <= 0) return null
        rollIfNewDay()
        val v = today.value + n
        today.value = v
        lastStepAt.value = System.currentTimeMillis()
        val e = sp.edit().putInt("today", v)
        var burst: Burst? = null
        val every = Settings.milestoneEvery.coerceAtLeast(50)
        val m = v / every
        if (m > sp.getInt("lastMilestone", 0)) { e.putInt("lastMilestone", m); burst = Burst(m * every, false) }
        if (v >= Settings.dailyGoal && !sp.getBoolean("goalDone", false)) {
            e.putBoolean("goalDone", true); burst = Burst(v, true)
        }
        e.apply()
        burst?.let { events.tryEmit(it) }
        return burst
    }

    fun resetToday() {
        today.value = 0
        sp.edit().putInt("today", 0).putInt("lastMilestone", 0).putBoolean("goalDone", false).apply()
    }

    fun setWater(n: Int) {
        water.value = n.coerceIn(0, 40)
        sp.edit().putInt("water", water.value).putString("waterDate", todayKey()).apply()
    }

    /** Last [days] days including today, oldest first. */
    fun lastDays(days: Int): List<Pair<LocalDate, Int>> {
        val now = LocalDate.now()
        return (days - 1 downTo 0).map { i ->
            val d = now.minusDays(i.toLong())
            d to if (i == 0) today.value else (history.value[d.toString()] ?: 0)
        }
    }

    // Saved GPS sessions: "epoch|meters|seconds|maxKmh"
    fun sessions(): List<List<String>> =
        (sp.getString("sessions", "") ?: "").split(";").filter { it.isNotBlank() }.map { it.split("|") }
    fun saveSession(meters: Float, seconds: Long, maxKmh: Float) {
        val cur = (sp.getString("sessions", "") ?: "").split(";").filter { it.isNotBlank() }.takeLast(49)
        val s = "${System.currentTimeMillis()}|${meters.toInt()}|$seconds|${"%.1f".format(maxKmh)}"
        sp.edit().putString("sessions", (cur + s).joinToString(";")).apply()
    }
}

fun Context.notificationManager() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

fun createChannel(nm: NotificationManager, id: String, name: String, imp: Int) {
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(id, name, imp))
}
