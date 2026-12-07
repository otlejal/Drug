package com.example.hellocompose.triggers

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsRepository
import com.example.hellocompose.reminders.ReminderPermissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Правила Bluetooth-триггеров без Android-зависимостей — для тестов.
 *
 * «Bluetooth» — при подключении устройства (можно ограничить частью имени).
 * «В машине» — автомобильный док или Bluetooth-аудио автомобиля.
 */
object BluetoothTriggerRules {

    const val BLUETOOTH_COOLDOWN_MS = 30 * 60_000L
    const val CAR_COOLDOWN_MS = 60 * 60_000L

    /** Пустой фильтр — любое устройство; иначе часть названия без учёта регистра. */
    fun matchesName(configured: String, deviceName: String): Boolean {
        val filter = configured.trim()
        return filter.isEmpty() || deviceName.contains(filter, ignoreCase = true)
    }

    /** Триггеры выключены или сейчас тихие часы — уведомление не нужно. */
    fun allowed(settings: JarvisSettings, now: Long): Boolean =
        settings.triggersEnabled && !QuietHours.isQuiet(settings, now)

    fun bluetoothCandidate(
        settings: JarvisSettings,
        deviceName: String,
        now: Long
    ): TriggerCandidate? {
        if (!settings.triggerBluetooth || !allowed(settings, now)) return null
        val name = deviceName.trim().ifBlank { "Bluetooth-устройство" }
        if (!matchesName(settings.triggerBluetoothName, name)) return null
        return TriggerCandidate(
            key = "bluetooth:" + name.lowercase(),
            kind = "bluetooth",
            title = "Подключено: $name",
            body = "Bluetooth-устройство подключено к телефону.",
            at = now,
            openNotes = false,
            cooldownMs = BLUETOOTH_COOLDOWN_MS
        )
    }

    fun carCandidate(
        settings: JarvisSettings,
        deviceName: String?,
        now: Long
    ): TriggerCandidate? {
        if (!settings.triggerCar || !allowed(settings, now)) return null
        val name = deviceName?.trim()?.takeIf { it.isNotEmpty() }
        return TriggerCandidate(
            key = "car",
            kind = "car",
            title = "Вы в машине",
            body = if (name == null) "Телефон подключён к автомобильному доку."
            else "Подключено аудио машины: $name",
            at = now,
            openNotes = false,
            cooldownMs = CAR_COOLDOWN_MS
        )
    }

    fun isCarAudio(device: BluetoothDevice?): Boolean =
        runCatching {
            device?.bluetoothClass?.deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO
        }.getOrDefault(false)
}

/**
 * Ловит подключение Bluetooth и автомобильный док. Проверка тихая:
 * без разрешения на уведомления или в тихие часы ничего не показывает.
 */
class BluetoothTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action ?: return
        val device = deviceFrom(intent)
        val name = runCatching { device?.name }.getOrNull().orEmpty()
        val isCar = BluetoothTriggerRules.isCarAudio(device)
        val dockState = intent.getIntExtra(
            Intent.EXTRA_DOCK_STATE,
            Intent.EXTRA_DOCK_STATE_UNDOCKED
        )
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(app).current()
                dispatchBluetoothTrigger(
                    context = app,
                    settings = settings,
                    action = action,
                    deviceName = name,
                    isCarAudio = isCar,
                    dockState = dockState,
                    now = System.currentTimeMillis()
                )
            } catch (e: Exception) {
                Timber.w(e, "Bluetooth trigger failed")
            } finally {
                pending.finish()
            }
        }
    }

    private fun deviceFrom(intent: Intent): BluetoothDevice? {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        }
        @Suppress("DEPRECATION")
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
    }
}

/**
 * Общая логика Bluetooth-триггера: проверка правил, кулдауна, тихих часов,
 * уведомление и запись в журнал. Вынесена из receiver, чтобы её можно было
 * прогнать в instrumented-тесте.
 */
suspend fun dispatchBluetoothTrigger(
    context: Context,
    settings: JarvisSettings,
    action: String,
    deviceName: String,
    isCarAudio: Boolean,
    dockState: Int,
    now: Long
) {
    if (!settings.triggersEnabled) return
    if (!ReminderPermissions.notificationsGranted(context)) return
    if (QuietHours.isQuiet(settings, now)) return

    val candidate = when (action) {
        BluetoothDevice.ACTION_ACL_CONNECTED -> {
            if (isCarAudio) {
                BluetoothTriggerRules.carCandidate(settings, deviceName, now)
                    ?: BluetoothTriggerRules.bluetoothCandidate(settings, deviceName, now)
            } else {
                BluetoothTriggerRules.bluetoothCandidate(settings, deviceName, now)
            }
        }
        Intent.ACTION_DOCK_EVENT -> {
            if (dockState == Intent.EXTRA_DOCK_STATE_CAR) {
                BluetoothTriggerRules.carCandidate(settings, null, now)
            } else {
                null
            }
        }
        else -> null
    } ?: return

    TriggerLog.init(context)
    if (TriggerState.shouldFire(context, candidate.key, now, candidate.cooldownMs)) {
        TriggerState.markFired(context, candidate.key, now)
        TriggerNotifier.show(context, candidate)
        TriggerLog.record(context, candidate, now)
        Timber.i("Trigger fired: %s", candidate.key)
    }
}

/** Разрешение на чтение названий Bluetooth-устройств (Android 12+). */
object BluetoothPermission {

    fun granted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }
}
