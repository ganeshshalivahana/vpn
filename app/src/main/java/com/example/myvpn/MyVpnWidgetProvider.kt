package com.example.myvpn

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Home-screen widget: shows tunnel status/server and toggles on tap. */
class MyVpnWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.updateAll(context)
    }
}

class WidgetToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        VpnToggle.toggle(context)
    }
}

object WidgetUpdater {

    const val ACTION_TOGGLE = "com.example.myvpn.widget.TOGGLE"

    fun updateAll(context: Context) {
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx)
        val ids = manager.getAppWidgetIds(ComponentName(appCtx, MyVpnWidgetProvider::class.java))
        for (id in ids) {
            manager.updateAppWidget(id, buildViews(appCtx))
        }
    }

    private fun buildViews(context: Context): RemoteViews {
        val status = VpnManager.status.value
        val connected = status.state == VpnManager.State.CONNECTED
        val connecting = status.state == VpnManager.State.CONNECTING

        val views = RemoteViews(context.packageName, R.layout.widget_myvpn)
        views.setTextViewText(
            R.id.widget_status,
            when (status.state) {
                VpnManager.State.CONNECTED -> context.getString(R.string.widget_connected)
                VpnManager.State.CONNECTING -> context.getString(R.string.widget_connecting)
                VpnManager.State.ERROR -> context.getString(R.string.widget_error)
                else -> context.getString(R.string.widget_disconnected)
            }
        )
        views.setTextViewText(
            R.id.widget_server,
            status.serverName.ifBlank {
                AppSettings(context).load().lastServerName
                    .ifBlank { context.getString(R.string.widget_no_server) }
            }
        )
        views.setTextViewText(
            R.id.widget_button,
            when {
                connected -> context.getString(R.string.widget_disconnect)
                connecting -> context.getString(R.string.widget_connecting)
                else -> context.getString(R.string.widget_connect)
            }
        )
        views.setInt(R.id.widget_button, "setBackgroundResource",
            if (connected) R.drawable.widget_btn_off_bg else R.drawable.widget_btn_bg)

        val intent = Intent(context, WidgetToggleReceiver::class.java).setAction(ACTION_TOGGLE)
        val pi = PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pi)
        views.setOnClickPendingIntent(R.id.widget_button, pi)
        return views
    }
}
