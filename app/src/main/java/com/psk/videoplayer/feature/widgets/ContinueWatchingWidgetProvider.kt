package com.psk.videoplayer.feature.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.psk.videoplayer.MainActivity
import com.psk.videoplayer.R
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.database.dao.VideoDao
import com.psk.videoplayer.feature.player.PlayerActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ContinueWatchingWidgetProvider : AppWidgetProvider() {

    @Inject
    lateinit var videoDao: VideoDao

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val recent = videoDao.observeContinueWatching().first().firstOrNull()
                appWidgetIds.forEach { widgetId ->
                    val views = RemoteViews(context.packageName, R.layout.widget_continue_watching)
                    if (recent != null) {
                        views.setTextViewText(R.id.widget_title, recent.title)
                        val sub = "${Formatters.formatDuration(recent.lastPositionMs)} / ${Formatters.formatDuration(recent.durationMs)}"
                        views.setTextViewText(R.id.widget_subtitle, sub)
                        val playIntent = Intent(context, PlayerActivity::class.java).apply {
                            putExtra(PlayerActivity.EXTRA_MEDIA_ID, recent.mediaId)
                        }
                        val pi = PendingIntent.getActivity(
                            context,
                            widgetId,
                            playIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(R.id.widget_root, pi)
                    } else {
                        views.setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
                        views.setTextViewText(R.id.widget_subtitle, context.getString(R.string.widget_no_recent_video))
                        val openIntent = Intent(context, MainActivity::class.java)
                        val pi = PendingIntent.getActivity(
                            context,
                            widgetId,
                            openIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(R.id.widget_root, pi)
                    }
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
