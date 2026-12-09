package com.example.hellocompose.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.hellocompose.MainActivity
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.notes.NotesRepository

private val TaskIdKey = ActionParameters.Key<String>("task_id")

/**
 * Extras must travel inside the target Intent. The third argument of
 * actionStartActivity(ComponentName, ...) is ActivityOptions, not a Bundle,
 * so passing extras there silently drops them.
 */
private fun notesIntent(context: Context, newTask: Boolean = false): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_OPEN_NOTES, true)
        if (newTask) putExtra(MainActivity.EXTRA_NEW_TASK, true)
    }

/**
 * MIUI-style tasks widget: dark rounded card with checkboxes.
 * Tapping a row toggles the task; tapping the "+" opens the app.
 */
class TasksWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        NotesRepository.init(context)
        val theme = runCatching {
            SettingsRepository(context).current().widgetTheme
        }.getOrDefault("dark")
        provideContent { WidgetContent(context, theme) }
    }
}

@OptIn(ExperimentalGlanceApi::class)
@Composable
private fun WidgetContent(context: Context, theme: String) {
    val colors = WidgetTheme.palette(theme)
    val tasks = NotesRepository.tasks.value
    val active = tasks.filterNot { it.done }
    val shown = active.take(4)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(colors.background))
            .cornerRadius(24.dp)
            .padding(16.dp)
            .clickable(actionStartActivity(notesIntent(context))),
        verticalAlignment = Alignment.Vertical.Top
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                tasksLabel(active.size),
                style = TextStyle(
                    color = ColorProvider(colors.accent),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                ),
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .size(36.dp)
                    .clickable(actionStartActivity(notesIntent(context, newTask = true))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "+",
                    style = TextStyle(color = ColorProvider(colors.text), fontSize = 26.sp)
                )
            }
        }

        if (shown.isEmpty()) {
            Text(
                "Нет задач",
                style = TextStyle(color = ColorProvider(colors.muted), fontSize = 15.sp)
            )
        } else {
            shown.forEach { task ->
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clickable(
                            actionRunCallback<ToggleTaskAction>(
                                actionParametersOf(TaskIdKey to task.id)
                            )
                        ),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(24.dp)
                            .background(ColorProvider(colors.checkbox))
                            .cornerRadius(8.dp)
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .background(ColorProvider(colors.background))
                                .cornerRadius(6.dp)
                        ) {}
                    }
                    Text(
                        task.text,
                        style = TextStyle(color = ColorProvider(colors.text), fontSize = 18.sp),
                        maxLines = 1,
                        modifier = GlanceModifier.padding(start = 12.dp)
                    )
                }
            }
            val remaining = active.size - shown.size
            if (remaining > 0) {
                Text(
                    "ещё $remaining",
                    style = TextStyle(color = ColorProvider(colors.muted), fontSize = 14.sp),
                    modifier = GlanceModifier.padding(top = 6.dp)
                )
            }
        }
    }
}

class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val id = parameters[TaskIdKey] ?: return
        NotesRepository.init(context)
        NotesRepository.toggleTask(id)
        WidgetUpdater.updateNow(context)
    }
}

class TasksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasksWidget()
}

/** «1 задача», «3 задачи», «5 задач». */
private fun tasksLabel(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "$count задача"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "$count задачи"
    else -> "$count задач"
}
