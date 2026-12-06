package com.example.hellocompose.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Управление фонариком через Camera2.
 *
 * Android требует разрешение CAMERA даже для того, чтобы просто включить
 * вспышку. Состояние отслеживается через [CameraManager.TorchCallback], поэтому
 * «переключить» работает даже если фонарик выключила система или шторка.
 */
object TorchController {

    @Volatile
    private var torchOn = false

    @Volatile
    private var registered = false

    private var appContext: Context? = null

    @Volatile
    private var flashCameraId: String? = null

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            val known = flashCameraId
            if (known == null || known == cameraId) torchOn = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (flashCameraId == cameraId) torchOn = false
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        registerIfPossible()
    }

    /** Вызывать после выдачи разрешения CAMERA. */
    fun refresh(context: Context) {
        appContext = context.applicationContext
        registerIfPossible()
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun isEnabled(): Boolean = torchOn

    fun isAvailable(context: Context): Boolean =
        runCatching { findCamera(context) != null }.getOrDefault(false)

    fun set(context: Context, on: Boolean): String {
        if (!hasPermission(context)) {
            return "Нужен доступ к камере. Открой: Настройки → Агент → «Разрешить фонарик»."
        }
        registerIfPossible()
        val cameraId = findCamera(context)
            ?: return "На этом устройстве нет фонарика."
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return "Камера недоступна."
        return runCatching {
            manager.setTorchMode(cameraId, on)
            torchOn = on
            if (on) "Фонарик включён" else "Фонарик выключен"
        }.getOrElse {
            "Не удалось переключить фонарик: ${it.message ?: "камера занята"}"
        }
    }

    fun toggle(context: Context): String = set(context, !torchOn)

    private fun registerIfPossible() {
        if (registered) return
        val context = appContext ?: return
        if (!hasPermission(context)) return
        val manager = context.getSystemService(CameraManager::class.java) ?: return
        runCatching { flashCameraId = findCamera(context) }
        runCatching {
            manager.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
            registered = true
        }
    }

    private fun findCamera(context: Context): String? {
        val manager = context.getSystemService(CameraManager::class.java) ?: return null
        val withFlash = manager.cameraIdList.filter { id ->
            runCatching {
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }.getOrDefault(false)
        }
        if (withFlash.isEmpty()) return null
        val id = withFlash.firstOrNull { cameraId ->
            runCatching {
                manager.getCameraCharacteristics(cameraId)
                    .get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            }.getOrDefault(false)
        } ?: withFlash.first()
        flashCameraId = id
        return id
    }
}
