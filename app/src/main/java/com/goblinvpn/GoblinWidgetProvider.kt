package com.goblinvpn

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews

class GoblinWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.goblin_widget)
            val intent = Intent(context, GoblinWidgetToggleReceiver::class.java)
                .setAction(GoblinWidgetToggleReceiver.ACTION_TOGGLE)
            val pending = PendingIntent.getBroadcast(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.goblinWidgetRoot, pending)
            val icon = if (XrayEngine.isRunning) android.R.drawable.ic_media_pause
            else android.R.drawable.ic_media_play
            views.setImageViewResource(R.id.goblinWidgetIcon, icon)
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}

class GoblinWidgetToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE) return
        if (XrayEngine.isRunning) {
            context.startService(Intent(context, GoblinVpnService::class.java).setAction(GoblinVpnService.ACTION_STOP))
        } else {
            val profile = context.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
                .getString("selected_profile_uri", "")
                .orEmpty()
            if (profile.isNotBlank()) {
                val serviceIntent = Intent(context, GoblinVpnService::class.java)
                    .putExtra(GoblinVpnService.EXTRA_PROFILE, profile)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.goblinvpn.ACTION_WIDGET_TOGGLE"
    }
}
