package com.asawant.fitpulse

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalTime
import kotlin.math.sqrt

object Alerts {
    const val CH_LIVE = "live"
    const val CH_ACH = "achievements"
    const val CH_REM = "reminders"
    const val CH_GPS = "gps"

    fun createChannels(c: Context) {
        val nm = c.notificationManager()
        createChannel(nm, CH_LIVE, "Live step counter", NotificationManager.IMPORTANCE_LOW)
        createChannel(nm, CH_ACH, "Milestones & goals", NotificationManager.IMPORTANCE_HIGH)
        createChannel(nm, CH_REM, "Reminders (water, move)", NotificationManager.IMPORTANCE_DEFAULT)
        createChannel(nm, CH_GPS, "GPS workout tracking", NotificationManager.IMPORTANCE_LOW)
    }

    fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun canNotify(c: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun notify(c: Context, id: Int, channel: String, title: String, text: String) {
        if (!canNotify(c)) return
        val n = NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_stat_steps)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(c)).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        c.notificationManager().notify(id, n)
    }

    fun vibrator(c: Context): Vibrator = if (Build.VERSION.SDK_INT >= 31)
        (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    else @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    fun vibrate(c: Context, pattern: LongArray, strength: Int = Settings.vibeStrength) {
        if (!Settings.vibrate) return
        val amp = when (strength) { 1 -> 80; 2 -> 170; else -> 255 }
        val amps = IntArray(pattern.size) { if (it % 2 == 0) 0 else amp }
        runCatching { vibrator(c).vibrate(VibrationEffect.createWaveform(pattern, amps, -1)) }
    }

    fun tick(c: Context) {
        if (!Settings.vibrate) return
        runCatching { vibrator(c).vibrate(VibrationEffect.createOneShot(25, 120)) }
    }

    /** Blinks the camera flashlight [times] times. */
    fun blinkTorch(c: Context, times: Int = Settings.blinkCount) {
        val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = runCatching {
            cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull() ?: return
        val h = Handler(Looper.getMainLooper())
        for (i in 0 until times * 2) {
            h.postDelayed({ runCatching { cm.setTorchMode(id, i % 2 == 0) } }, i * 220L)
        }
        h.postDelayed({ runCatching { cm.setTorchMode(id, false) } }, times * 2 * 220L + 50)
    }

    fun celebrate(c: Context, b: Burst) {
        if (b.goal) vibrate(c, longArrayOf(0, 200, 100, 200, 100, 500))
        else vibrate(c, longArrayOf(0, 120, 80, 120))
        if (Settings.torchBlink) blinkTorch(c, if (b.goal) Settings.blinkCount + 2 else Settings.blinkCount)
        Coach.say(c, if (b.goal) "Amazing! You reached your daily goal of ${b.steps} steps." else "Great job! ${b.steps} steps done.")
        if (b.goal && Settings.notifyGoal) notify(
            c, 2001, CH_ACH, "🏆 Daily goal smashed!",
            "You reached ${"%,d".format(b.steps)} steps today. Amazing work, ${Settings.userName}!"
        ) else if (!b.goal && Settings.notifyMilestone) notify(
            c, 2000, CH_ACH, "🎉 ${"%,d".format(b.steps)} steps!",
            "Milestone reached. ${"%,d".format((Settings.dailyGoal - b.steps).coerceAtLeast(0))} steps to your goal."
        )
    }
}

/** Foreground service that counts steps continuously in the background. */
class StepService : Service(), SensorEventListener {
    private lateinit var sm: SensorManager
    private val handler = Handler(Looper.getMainLooper())
    private var lastNotified = -1
    private var lastWater = SystemClock.elapsedRealtime()
    private var lastMoveAlert = 0L
    // accelerometer fallback
    private var accelAvg = 9.8f
    private var above = false
    private var lastPeak = 0L

    companion object {
        val running = MutableStateFlow(false)
        fun start(c: Context) {
            if (!Settings.countingEnabled) return
            if (Build.VERSION.SDK_INT >= 29 && ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return
            runCatching { ContextCompat.startForegroundService(c, Intent(c, StepService::class.java)) }
        }
        fun stop(c: Context) { c.stopService(Intent(c, StepService::class.java)) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val ok = runCatching {
            ServiceCompat.startForeground(
                this, 1, buildLive(StepRepo.today.value),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
            )
        }.isSuccess
        if (!ok) { stopSelf(); return }
        val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (counter != null) {
            sm.registerListener(this, counter, SensorManager.SENSOR_DELAY_NORMAL)
            StepRepo.sensorName.value = "Hardware step counter (${counter.name})"
        } else {
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
                StepRepo.sensorName.value = "Accelerometer step detection"
            }
        }
        running.value = true
        handler.post(ticker)
    }

    private val ticker = object : Runnable {
        override fun run() {
            StepRepo.rollIfNewDay()
            updateLive(true)
            StepWidget.update(this@StepService)
            runCatching { checkReminders() }
            Challenges.check(this@StepService)
            if (StepRepo.water.value >= Settings.waterGoal) Gamify.award(this@StepService, "water")
            val now = SystemClock.elapsedRealtime()
            val hour = LocalTime.now().hour
            if (Settings.waterReminder && now - lastWater > Settings.waterIntervalMin * 60_000L && hour in 8..22) {
                lastWater = now
                if (StepRepo.water.value < Settings.waterGoal)
                    Alerts.notify(this@StepService, 3000, Alerts.CH_REM, "💧 Time to drink water",
                        "You've had ${StepRepo.water.value} of ${Settings.waterGoal} glasses today.")
            }
            val idle = System.currentTimeMillis() - StepRepo.lastStepAt.value
            if (Settings.inactivityAlert && hour in 9..21 && idle > Settings.inactivityMinutes * 60_000L &&
                System.currentTimeMillis() - lastMoveAlert > Settings.inactivityMinutes * 60_000L) {
                lastMoveAlert = System.currentTimeMillis()
                Alerts.notify(this@StepService, 3001, Alerts.CH_REM, "🚶 Time to move!",
                    "You've been still for ${Settings.inactivityMinutes} minutes. A 5-minute walk boosts energy and focus.")
                Alerts.vibrate(this@StepService, longArrayOf(0, 300))
            }
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val v = e.values[0]
                val last = StepRepo.lastSensor
                val delta = when {
                    last < 0 -> 0f
                    v < last -> v           // device rebooted
                    else -> v - last
                }
                StepRepo.lastSensor = v
                if (delta > 0 && delta < 20000) onSteps(delta.toInt())
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val mag = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                accelAvg = accelAvg * 0.95f + mag * 0.05f
                val th = when (Settings.sensitivity) { 1 -> 3.2f; 2 -> 2.3f; else -> 1.6f }
                val t = System.currentTimeMillis()
                if (!above && mag - accelAvg > th && t - lastPeak > 280) { above = true; lastPeak = t; onSteps(1) }
                else if (above && mag - accelAvg < th * 0.3f) above = false
            }
        }
    }

    private fun onSteps(n: Int) {
        StepRepo.add(n)?.let { Alerts.celebrate(this, it) }
        Gamify.onSteps(this, StepRepo.today.value, n)
        StepWidget.update(this, false)
        updateLive(false)
    }

    private val firedReminders = HashSet<String>()
    private fun checkReminders() {
        val now = LocalTime.now(); val hm = "%02d:%02d".format(now.hour, now.minute)
        Logs.list(this, Logs.REMIND).forEachIndexed { i, r ->
            if (!r.optBoolean("on", true)) return@forEachIndexed
            val t = r.optString("time")
            val key = "${Logs.today()}-$i-$t"
            // fire if within the last 2 minutes and not yet fired today
            val parts = t.split(":"); if (parts.size != 2) return@forEachIndexed
            val target = LocalTime.of(parts[0].toIntOrNull() ?: 0, parts[1].toIntOrNull() ?: 0)
            val diff = java.time.Duration.between(target, now).toMinutes()
            if (diff in 0..2 && key !in firedReminders) {
                firedReminders += key
                val emoji = when (r.optString("kind")) { "medicine" -> "💊"; "workout" -> "💪"; "water" -> "💧"; "sleep" -> "😴"; else -> "⏰" }
                Alerts.notify(this, 5000 + i, Alerts.CH_REM, "$emoji ${r.optString("title")}", "Reminder for $hm")
                Alerts.vibrate(this, longArrayOf(0, 250, 120, 250))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun updateLive(force: Boolean) {
        val s = StepRepo.today.value
        if (!force && kotlin.math.abs(s - lastNotified) < 25) return
        lastNotified = s
        if (Alerts.canNotify(this)) runCatching { notificationManager().notify(1, buildLive(s)) }
    }

    private fun buildLive(s: Int): Notification {
        val goal = Settings.dailyGoal
        val km = s * Settings.stride / 100000f
        return NotificationCompat.Builder(this, Alerts.CH_LIVE)
            .setSmallIcon(R.drawable.ic_stat_steps)
            .setContentTitle("${"%,d".format(s)} steps")
            .setContentText("${(s * 100 / goal.coerceAtLeast(1)).coerceAtMost(999)}% of ${"%,d".format(goal)} • ${"%.2f".format(km)} km")
            .setProgress(goal, s.coerceAtMost(goal), false)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(Alerts.openApp(this))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        running.value = false
        handler.removeCallbacksAndMessages(null)
        if (::sm.isInitialized) sm.unregisterListener(this)
        super.onDestroy()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        StepService.start(context)
    }
}


data class GeoPt(val lat: Double, val lon: Double)

object Tracking {
    val running = MutableStateFlow(false)
    val paused = MutableStateFlow(false)
    val points = MutableStateFlow<List<GeoPt>>(emptyList())
    val distance = MutableStateFlow(0f)          // metres
    val speedKmh = MutableStateFlow(0f)
    val maxKmh = MutableStateFlow(0f)
    val elapsed = MutableStateFlow(0L)            // seconds
    val current = MutableStateFlow<Location?>(null)
    val stepsAtStart = MutableStateFlow(0)
}

/** Foreground GPS tracker for walks / runs / rides. */
class TrackingService : Service(), LocationListener {
    private lateinit var lm: LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var last: Location? = null

    companion object {
        fun start(c: Context) { ContextCompat.startForegroundService(c, Intent(c, TrackingService::class.java)) }
        fun stop(c: Context) { c.stopService(Intent(c, TrackingService::class.java)) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onCreate() {
        super.onCreate()
        val n = NotificationCompat.Builder(this, Alerts.CH_GPS)
            .setSmallIcon(R.drawable.ic_stat_steps).setContentTitle("Tracking your workout")
            .setContentText("GPS route, distance and speed are being recorded")
            .setOngoing(true).setContentIntent(Alerts.openApp(this)).build()
        val ok = runCatching {
            ServiceCompat.startForeground(this, 5, n,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        }.isSuccess
        if (!ok) { stopSelf(); return }
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        Tracking.points.value = emptyList(); Tracking.distance.value = 0f; Tracking.elapsed.value = 0
        Tracking.maxKmh.value = 0f; Tracking.speedKmh.value = 0f; Tracking.paused.value = false
        Tracking.stepsAtStart.value = StepRepo.today.value
        Tracking.running.value = true
        Coach.say(this, "Workout started. Let's go!")
        if (Settings.workoutMusic) com.asawant.fitpulse.ui.LocalPlayer.startWorkoutMusic(this)
        runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this, Looper.getMainLooper()) }
        runCatching { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 5f, this, Looper.getMainLooper()) }
        handler.post(clock)
    }

    private val clock = object : Runnable {
        override fun run() {
            if (!Tracking.paused.value) Tracking.elapsed.value += 1
            handler.postDelayed(this, 1000)
        }
    }

    override fun onLocationChanged(loc: Location) {
        Tracking.current.value = loc
        if (Tracking.paused.value) { last = null; return }
        if (loc.hasAccuracy() && loc.accuracy > 35) return
        val prev = last
        if (prev != null) {
            val d = prev.distanceTo(loc)
            if (d < 1.5f) return
            val before = Tracking.distance.value
            Tracking.distance.value += d
            if ((before / 1000).toInt() < (Tracking.distance.value / 1000).toInt()) {
                val km = (Tracking.distance.value / 1000).toInt()
                val pace = Tracking.elapsed.value / (Tracking.distance.value / 1000f)
                Coach.say(this, "$km kilometre${if (km > 1) "s" else ""} done. Pace ${(pace / 60).toInt()} minutes ${(pace % 60).toInt()} seconds per kilometre. Keep going!")
                Alerts.vibrate(this, longArrayOf(0, 150, 100, 150))
            }
        }
        val kmh = if (loc.hasSpeed()) loc.speed * 3.6f
            else if (prev != null) prev.distanceTo(loc) / ((loc.time - prev.time).coerceAtLeast(1) / 1000f) * 3.6f else 0f
        Tracking.speedKmh.value = kmh
        if (kmh < 60 && kmh > Tracking.maxKmh.value) Tracking.maxKmh.value = kmh
        Tracking.points.value = Tracking.points.value + GeoPt(loc.latitude, loc.longitude)
        last = loc
    }

    @Deprecated("old api") override fun onStatusChanged(p: String?, s: Int, b: android.os.Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::lm.isInitialized) runCatching { lm.removeUpdates(this) }
        if (Tracking.running.value && Tracking.elapsed.value > 10) {
            StepRepo.saveSession(Tracking.distance.value, Tracking.elapsed.value, Tracking.maxKmh.value)
            Gamify.award(this, "gps"); Gamify.addXp(this, (Tracking.distance.value / 100).toInt())
            Challenges.markProgress(this, "gps", Tracking.distance.value.toInt())
            Coach.say(this, "Workout finished. You covered ${"%.2f".format(Tracking.distance.value / 1000f)} kilometres. Well done!")
        }
        Tracking.running.value = false
        super.onDestroy()
    }
}
