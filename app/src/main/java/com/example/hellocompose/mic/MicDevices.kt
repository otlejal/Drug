package com.example.hellocompose.mic

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * Enumerates microphone inputs so the user can pick the one to record from
 * (phone mic, wired headset, Bluetooth, USB...).
 */
object MicDevices {

    data class Option(val key: String, val label: String)

    fun keyOf(device: AudioDeviceInfo): String = "${device.type}:${device.productName}"

    fun labelOf(device: AudioDeviceInfo): String {
        val kind = when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Микрофон телефона"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Гарнитура"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB-микрофон"
            AudioDeviceInfo.TYPE_USB_DEVICE -> "USB-устройство"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE"
            else -> "Аудиовход (${device.type})"
        }
        val name = device.productName?.toString()?.takeIf { it.isNotBlank() }
        return if (name != null) "$kind · $name" else kind
    }

    fun list(context: Context): List<Option> {
        val manager = context.getSystemService(AudioManager::class.java) ?: return emptyList()
        return runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_INPUTS)
                .filter { it.type in SUPPORTED_TYPES }
                .map { Option(keyOf(it), labelOf(it)) }
                .distinctBy { it.key }
        }.getOrDefault(emptyList())
    }

    private val SUPPORTED_TYPES = setOf(
        AudioDeviceInfo.TYPE_BUILTIN_MIC,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET
    )
}
