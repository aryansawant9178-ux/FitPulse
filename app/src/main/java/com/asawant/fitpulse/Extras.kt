package com.asawant.fitpulse

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** Simple JSON-array logs stored in SharedPreferences (sleep, food, weight, reminders, friends). */
object Logs {
    private fun sp(c: Context) = c.getSharedPreferences("logs", Context.MODE_PRIVATE)
    val version = mutableStateOf(0)   // bump to make Compose re-read

    fun list(c: Context, key: String): List<JSONObject> {
        val arr = runCatching { JSONArray(sp(c).getString(key, "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }
    fun save(c: Context, key: String, items: List<JSONObject>) {
        val arr = JSONArray(); items.takeLast(500).forEach { arr.put(it) }
        sp(c).edit().putString(key, arr.toString()).apply(); version.value++
    }
    fun add(c: Context, key: String, o: JSONObject) = save(c, key, list(c, key) + o)
    fun removeAt(c: Context, key: String, i: Int) = save(c, key, list(c, key).filterIndexed { idx, _ -> idx != i })

    const val SLEEP = "sleep"       // {date, bed:"23:00", wake:"06:30", hours, quality}
    const val FOOD = "food"         // {date, name, kcal, meal}
    const val WEIGHT = "weight"     // {date, kg}
    const val REMIND = "reminders"  // {title, time:"08:00", on:true, kind}
    const val FRIENDS = "friends"   // {name, week, best, level, date}
    const val BADGES = "badges"     // {id, date}
    const val PLAYLIST = "playlist" // {uri}

    fun today() = LocalDate.now().toString()
}

data class Badge(val id: String, val emoji: String, val title: String, val desc: String)

object Gamify {
    val badges = listOf(
        Badge("first1k", "👟", "First Steps", "Walk 1,000 steps in a day"),
        Badge("5k", "🚶", "Getting Going", "Walk 5,000 steps in a day"),
        Badge("10k", "🏃", "10K Club", "Walk 10,000 steps in a day"),
        Badge("20k", "🦸", "Super Walker", "Walk 20,000 steps in a day"),
        Badge("goal", "🎯", "Goal Getter", "Reach your daily goal"),
        Badge("streak3", "🔥", "On Fire", "Hit your goal 3 days in a row"),
        Badge("streak7", "💎", "Unstoppable", "Hit your goal 7 days in a row"),
        Badge("water", "💧", "Hydrated", "Reach your water goal"),
        Badge("workout", "💪", "Trainer", "Finish a guided workout"),
        Badge("gps", "🗺️", "Explorer", "Record a GPS walk"),
        Badge("sleep", "😴", "Well Rested", "Log 8+ hours of sleep"),
        Badge("challenge", "⚡", "Challenger", "Complete a daily challenge"),
        Badge("jump", "🦘", "Jumper", "Do 30 jumps in the Jump game"),
        Badge("level5", "🐓", "Level 5", "Reach avatar level 5"),
        Badge("level10", "🐉", "Level 10", "Reach avatar level 10"),
    )
    val avatars = listOf("🥚", "🐣", "🐥", "🐤", "🐔", "🐓", "🦃", "🦚", "🦅", "🦄", "🐉")

    private fun sp(c: Context) = c.getSharedPreferences("gamify", Context.MODE_PRIVATE)
    val xp = mutableStateOf(0)
    val newBadge = mutableStateOf<Badge?>(null)

    fun init(c: Context) { xp.value = sp(c).getInt("xp", 0) }
    fun addXp(c: Context, n: Int) { xp.value += n; sp(c).edit().putInt("xp", xp.value).apply(); checkLevel(c) }
    fun level(x: Int = xp.value) = (kotlin.math.sqrt(x / 50.0)).toInt() + 1
    fun xpFor(level: Int) = (level - 1) * (level - 1) * 50
    fun avatar(l: Int = level()) = avatars[(l - 1).coerceIn(0, avatars.lastIndex)]

    fun has(c: Context, id: String) = Logs.list(c, Logs.BADGES).any { it.optString("id") == id }
    fun award(c: Context, id: String) {
        if (has(c, id)) return
        val b = badges.firstOrNull { it.id == id } ?: return
        Logs.add(c, Logs.BADGES, JSONObject().put("id", id).put("date", Logs.today()))
        newBadge.value = b
        addXp(c, 100)
        Alerts.notify(c, 4000 + id.hashCode() % 500, Alerts.CH_ACH, "${b.emoji} Badge unlocked: ${b.title}", b.desc + " (+100 XP)")
    }
    private fun checkLevel(c: Context) {
        val l = level(); if (l >= 5) award(c, "level5"); if (l >= 10) award(c, "level10")
    }

    /** Called whenever steps change. */
    fun onSteps(c: Context, steps: Int, added: Int) {
        val prev = steps - added
        if (prev / 100 < steps / 100) addXp(c, steps / 100 - prev / 100)
        if (steps >= 1000) award(c, "first1k")
        if (steps >= 5000) award(c, "5k")
        if (steps >= 10000) award(c, "10k")
        if (steps >= 20000) award(c, "20k")
        if (steps >= Settings.dailyGoal) {
            award(c, "goal")
            val streak = 1 + StepRepo.lastDays(30).reversed().drop(1).takeWhile { it.second >= Settings.dailyGoal }.size
            if (streak >= 3) award(c, "streak3"); if (streak >= 7) award(c, "streak7")
        }
        Challenges.check(c)
    }
}

data class Challenge(val id: Int, val emoji: String, val text: String, val target: Int, val kind: String)

object Challenges {
    val all = listOf(
        Challenge(0, "🌅", "Walk 2,000 steps before 11 am", 2000, "steps_morning"),
        Challenge(1, "🚶", "Walk 6,000 steps today", 6000, "steps"),
        Challenge(2, "🏃", "Walk 9,000 steps today", 9000, "steps"),
        Challenge(3, "💧", "Drink all your water glasses", 0, "water"),
        Challenge(4, "💪", "Finish one guided workout", 0, "workout"),
        Challenge(5, "🗺️", "Record a GPS walk of 1 km", 1000, "gps"),
        Challenge(6, "🦘", "Do 20 jumps in the Jump game", 20, "jump"),
        Challenge(7, "🧘", "Do 5 breathing cycles", 5, "breathe"),
        Challenge(8, "🍎", "Log all your meals", 3, "food"),
    )
    private fun sp(c: Context) = c.getSharedPreferences("challenge", Context.MODE_PRIVATE)
    fun today(): Challenge = all[(LocalDate.now().toEpochDay() % all.size).toInt()]
    fun done(c: Context) = sp(c).getString("done", "") == Logs.today()
    val doneState = mutableStateOf(false)
    fun markProgress(c: Context, kind: String, value: Int) {
        val ch = today()
        if (ch.kind == kind && value >= ch.target) complete(c)
    }
    fun complete(c: Context) {
        if (done(c)) return
        sp(c).edit().putString("done", Logs.today()).apply(); doneState.value = true
        Gamify.addXp(c, 150); Gamify.award(c, "challenge")
        Alerts.notify(c, 4900, Alerts.CH_ACH, "⚡ Daily challenge complete!", "${today().text} — +150 XP")
    }
    fun check(c: Context) {
        val ch = today(); val s = StepRepo.today.value
        when (ch.kind) {
            "steps" -> if (s >= ch.target) complete(c)
            "steps_morning" -> if (s >= ch.target && LocalTime.now().hour < 11) complete(c)
            "water" -> if (StepRepo.water.value >= Settings.waterGoal) complete(c)
            "food" -> if (Logs.list(c, Logs.FOOD).count { it.optString("date") == Logs.today() } >= 3) complete(c)
        }
    }
}

/** Spoken coaching during walks and on milestones. */
object Coach {
    private var tts: TextToSpeech? = null
    private var ready = false
    fun say(c: Context, text: String) {
        if (!Settings.voiceCoach) return
        val t = tts
        if (t == null) {
            tts = TextToSpeech(c.applicationContext) { st ->
                ready = st == TextToSpeech.SUCCESS
                if (ready) { tts?.language = Locale("en", "IN"); tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "fp") }
            }
        } else if (ready) t.speak(text, TextToSpeech.QUEUE_ADD, null, "fp")
    }
}

object Qr {
    fun bitmap(text: String, size: Int = 720, fg: Int = Color.BLACK): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) for (y in 0 until size) bmp.setPixel(x, y, if (m[x, y]) fg else Color.WHITE)
        return bmp
    }
}

object Share {
    fun shareFile(c: Context, f: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), title)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Draws a pretty step summary card and shares it as a PNG. */
    fun stepCard(c: Context, accent: Int) {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), accent, Color.parseColor("#101418"), Shader.TileMode.CLAMP) }
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val steps = StepRepo.today.value; val goal = Settings.dailyGoal
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 56f; strokeCap = Paint.Cap.ROUND }
        val rect = RectF(240f, 260f, 840f, 860f)
        ring.color = Color.argb(60, 255, 255, 255); cv.drawArc(rect, 135f, 270f, false, ring)
        ring.color = Color.WHITE; cv.drawArc(rect, 135f, 270f * (steps / goal.toFloat()).coerceAtMost(1f), false, ring)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
        tp.textSize = 64f; cv.drawText("FitPulse", w / 2f, 150f, tp)
        tp.textSize = 150f; cv.drawText("%,d".format(steps), w / 2f, 600f, tp)
        tp.textSize = 48f; tp.color = Color.argb(200, 255, 255, 255); cv.drawText("steps today • goal %,d".format(goal), w / 2f, 680f, tp)
        tp.textSize = 56f; tp.color = Color.WHITE
        val km = steps * Settings.stride / 100000f
        cv.drawText("📏 %.2f km    🔥 %d kcal".format(km, (steps * Settings.weightKg * 0.00057f).toInt()), w / 2f, 1000f, tp)
        cv.drawText("${Gamify.avatar()}  Level ${Gamify.level()}  •  ${Settings.userName}", w / 2f, 1100f, tp)
        tp.textSize = 40f; tp.color = Color.argb(170, 255, 255, 255)
        cv.drawText(LocalDate.now().toString(), w / 2f, 1250f, tp)
        val f = File(c.cacheDir, "share/fitpulse_steps.png").apply { parentFile?.mkdirs() }
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shareFile(c, f, "image/png", "Share your steps")
    }

    fun exportCsv(c: Context) {
        val sb = StringBuilder("type,date,value,extra\n")
        StepRepo.lastDays(400).filter { it.second > 0 }.forEach { sb.append("steps,${it.first},${it.second},\n") }
        Logs.list(c, Logs.WEIGHT).forEach { sb.append("weight,${it.optString("date")},${it.optDouble("kg")},kg\n") }
        Logs.list(c, Logs.SLEEP).forEach { sb.append("sleep,${it.optString("date")},${it.optDouble("hours")},${it.optString("bed")}-${it.optString("wake")}\n") }
        Logs.list(c, Logs.FOOD).forEach { sb.append("food,${it.optString("date")},${it.optInt("kcal")},\"${it.optString("name").replace("\"", "'")}\"\n") }
        StepRepo.sessions().forEach { s -> sb.append("gps,${java.time.Instant.ofEpochMilli(s[0].toLongOrNull() ?: 0)},${s.getOrNull(1)},${s.getOrNull(2)}s\n") }
        val f = File(c.cacheDir, "share/fitpulse_data.csv").apply { parentFile?.mkdirs() }
        f.writeText(sb.toString())
        shareFile(c, f, "text/csv", "Export FitPulse data")
    }
}
