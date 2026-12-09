package com.example.hellocompose.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ButtonDefaults
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.service.JarvisPhase
import com.example.hellocompose.service.JarvisService
import com.example.hellocompose.service.JarvisState

/**
 * Home-screen widget.
 *
 * Starting a microphone foreground service is only allowed while the app is visible
 * (Android 14 "while-in-use" rule), so the "Слушать" button uses the same invisible
 * trampoline as the quick-settings tile instead of starting the service in the background.
 */
class JarvisWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val theme = runCatching {
            SettingsRepository(context).current().widgetTheme
        }.getOrDefault("dark")
        provideContent {
            WidgetContent(context, theme)
        }
    }
}

@OptIn(ExperimentalGlanceApi::class)
@Composable
private fun WidgetContent(context: Context, theme: String) {
    val colors = WidgetTheme.palette(theme)
    val status = JarvisState.status.value
    val running = status.running || com.example.hellocompose.service.ListeningRegistry.isRunning(context)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(colors.background))
            .cornerRadius(24.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Text(
            text = "ДРУГ",
            style = TextStyle(
                color = ColorProvider(colors.text),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = statusText(running, status.phase.name),
            style = TextStyle(color = ColorProvider(colors.muted), fontSize = 12.sp)
        )
        Spacer(GlanceModifier.height(8.dp))
        if (running) {
            androidx.glance.Button(
                text = "Остановить",
                onClick = actionRunCallback<StopListeningAction>(),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = ColorProvider(colors.accent),
                    contentColor = ColorProvider(colors.background)
                )
            )
        } else {
            androidx.glance.Button(
                text = "Слушать",
                onClick = actionStartActivity<com.example.hellocompose.tile.StartListeningActivity>(),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = ColorProvider(colors.accent),
                    contentColor = ColorProvider(colors.background)
                )
            )
        }
    }
}

private fun statusText(running: Boolean, phase: String): String = when {
    !running -> "Выключен"
    phase == JarvisPhase.LOADING.name -> "Загружаюсь…"
    phase == JarvisPhase.CAPTURING.name -> "Слушаю команду…"
    phase == JarvisPhase.THINKING.name -> "Думаю…"
    phase == JarvisPhase.SPEAKING.name -> "Отвечаю…"
    phase == JarvisPhase.ERROR.name -> "Ошибка"
    else -> "Слушаю"
}

class StopListeningAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        JarvisService.stop(context)
        kotlinx.coroutines.delay(300)
        WidgetUpdater.updateNow(context)
    }
}

class JarvisWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = JarvisWidget()
}
