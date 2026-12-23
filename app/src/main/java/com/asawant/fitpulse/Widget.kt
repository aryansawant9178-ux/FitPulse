package com.asawant.fitpulse

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews

/** Home Screen widget showing today's steps and progress. */
class StepWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { update(c) }

    companion object {
        private var last = -1
        fun update(c: Context, force: Boolean = true) {
            val s = StepRepo.today.value
            if (!force && kotlin.math.abs(s - last) < 50) return
            last = s
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, StepWidget::class.java))
            if (ids.isEmpty()) return
            val goal = Settings.dailyGoal
            val v = RemoteViews(c.packageName, R.layout.widget_steps)
            v.setTextViewText(R.id.w_steps, "%,d".format(s))
            v.setTextViewText(R.id.w_sub, "of %,d • %.1f km • %s".format(goal, s * Settings.stride / 100000f, Gamify.avatar()))
            v.setProgressBar(R.id.w_bar, goal, s.coerceAtMost(goal), false)
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 7,
                Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            runCatching { m.updateAppWidget(ids, v) }
        }
    }
}

/** Quick Settings tile: shows steps, tap to pause/resume counting. */
class StepTile : TileService() {
    override fun onStartListening() { refresh() }
    override fun onClick() {
        Settings.countingEnabled = !Settings.countingEnabled
        if (Settings.countingEnabled) StepService.start(this) else StepService.stop(this)
        refresh()
    }
    private fun refresh() {
        val t = qsTile ?: return
        t.state = if (Settings.countingEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "%,d steps".format(StepRepo.today.value)
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (Settings.countingEnabled) "Counting" else "Paused"
        t.icon = Icon.createWithResource(this, R.drawable.ic_stat_steps)
        t.updateTile()
    }
}
