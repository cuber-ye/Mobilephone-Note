package com.notesticky.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.RemoteViews
import com.notesticky.MainActivity
import com.notesticky.R
import com.notesticky.data.NoteDatabase
import com.notesticky.ui.theme.NoteColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NoteStickyWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            val dao = NoteDatabase.getInstance(context).noteDao()
            val note = dao.getPinned()

            withContext(Dispatchers.Main) {
                appWidgetIds.forEach { id ->
                    updateWidget(context, appWidgetManager, id, note)
                }
            }
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val am = AppWidgetManager.getInstance(context)
            val ids = am.getAppWidgetIds(
                ComponentName(context, NoteStickyWidget::class.java)
            )
            ids.forEach { id ->
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                scope.launch {
                    val note = NoteDatabase.getInstance(context).noteDao().getPinned()
                    withContext(Dispatchers.Main) {
                        updateWidget(context, am, id, note)
                    }
                }
            }
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int,
            note: com.notesticky.data.Note?
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_note)

            val bgColor = if (note != null) {
                NoteColors.getOrElse(note.colorIndex) { NoteColors[0] }.let { c ->
                    Color.argb((c.alpha * 255).toInt(), (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
                }
            } else {
                Color.parseColor("#FFFFF59D")
            }

            views.setInt(R.id.widget_root, "setBackgroundResource", 0)

            if (note != null) {
                val firstLine = note.content.lines().firstOrNull() ?: ""
                val hasTitle = firstLine.isNotBlank() && note.content.lines().size > 1

                views.setViewVisibility(R.id.widget_empty, android.view.View.GONE)
                if (hasTitle) {
                    views.setViewVisibility(R.id.widget_title, android.view.View.VISIBLE)
                    views.setTextViewText(R.id.widget_title, firstLine.take(40))
                    val body = note.content.lines().drop(1).joinToString("\n").take(200)
                    views.setTextViewText(R.id.widget_content, body)
                } else {
                    views.setViewVisibility(R.id.widget_title, android.view.View.GONE)
                    views.setTextViewText(R.id.widget_content, note.content.take(200))
                }
            } else {
                views.setViewVisibility(R.id.widget_title, android.view.View.GONE)
                views.setViewVisibility(R.id.widget_content, android.view.View.GONE)
                views.setViewVisibility(R.id.widget_empty, android.view.View.VISIBLE)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val pi = PendingIntent.getActivity(
                context, widgetId, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}