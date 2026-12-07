package com.example.hellocompose

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.triggers.TriggerLog
import com.example.hellocompose.triggers.TriggerState
import com.example.hellocompose.triggers.dispatchBluetoothTrigger
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

@RunWith(AndroidJUnit4::class)
class BluetoothTriggerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(
                    context.packageName,
                    Manifest.permission.POST_NOTIFICATIONS
                )
        }
        TriggerLog.init(context)
        TriggerLog.clear(context)
        TriggerState.clear(context)
    }

    @After
    fun tearDown() {
        TriggerLog.clear(context)
        TriggerState.clear(context)
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancelAll()
        }
    }

    @Test
    fun carConnectionShowsNotificationAndLogs() = runBlocking {
        val settings = JarvisSettings(
            triggersEnabled = true,
            triggerCar = true,
            quietHoursEnabled = false
        )
        dispatchBluetoothTrigger(
            context = context,
            settings = settings,
            action = BluetoothDevice.ACTION_ACL_CONNECTED,
            deviceName = "Car Audio",
            isCarAudio = true,
            dockState = -1,
            now = System.currentTimeMillis()
        )

        assertTrue(
            "В журнале нет срабатывания «Вы в машине»",
            TriggerLog.fires.value.any { it.title == "Вы в машине" }
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        val shown = manager.activeNotifications.any { status ->
            status.notification.extras
                .getCharSequence("android.title")
                ?.toString()
                ?.contains("Вы в машине") == true
        }
        assertTrue("Уведомление «Вы в машине» не показано", shown)
    }

    @Test
    fun quietHoursSuppressCarTrigger() = runBlocking {
        val settings = JarvisSettings(
            triggersEnabled = true,
            triggerCar = true,
            quietHoursEnabled = true,
            quietStartMinute = 23 * 60,
            quietEndMinute = 8 * 60
        )
        val night = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 2)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        dispatchBluetoothTrigger(
            context = context,
            settings = settings,
            action = BluetoothDevice.ACTION_ACL_CONNECTED,
            deviceName = "Car Audio",
            isCarAudio = true,
            dockState = -1,
            now = night
        )

        assertTrue(
            "В тихие часы триггер не должен срабатывать",
            TriggerLog.fires.value.none { it.title == "Вы в машине" }
        )
    }
}
