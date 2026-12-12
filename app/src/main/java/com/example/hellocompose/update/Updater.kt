package com.example.hellocompose.update

import android.content.Context
import com.example.hellocompose.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/** Состояние экрана «Обновления». */
data class UpdateUiState(
    val currentVersionName: String = "",
    val currentVersionCode: Int = 0,
    val autoCheck: Boolean = true,
    val autoDownload: Boolean = false,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val available: UpdateInfo? = null,
    val readyToInstall: Boolean = false,
    val status: String = "",
    val error: String = ""
)

/**
 * Проверка обновлений, загрузка APK и запуск системного установщика.
 *
 * APK лежит в `cacheDir/updates`, скачивается только с GitHub по HTTPS и
 * проверяется по SHA-256 из `dist/latest.json`. Полностью тихая установка
 * Android невозможна без root: система всегда показывает подтверждение.
 */
object Updater {

    private const val CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(UpdateUiState())
    val state = _state.asStateFlow()

    private var initialized = false
    private var checker: UpdateChecker = UpdateChecker()
    private val checkMutex = Mutex()
    private val downloadMutex = Mutex()

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val current = BuildConfig.VERSION_CODE
        val saved = UpdateInfo.parse(UpdatePrefs.lastInfoJson(context))
            ?.takeIf { it.isNewerThan(current) }
        cleanupCache(context, saved?.versionCode)
        val ready = saved?.let { info ->
            val file = apkFile(context, info)
            file.exists() && file.length() == info.sizeBytes
        } ?: false
        _state.value = UpdateUiState(
            currentVersionName = BuildConfig.VERSION_NAME,
            currentVersionCode = current,
            autoCheck = UpdatePrefs.autoCheck(context),
            autoDownload = UpdatePrefs.autoDownload(context),
            available = saved,
            readyToInstall = ready,
            progress = if (ready) 1f else 0f,
            status = when {
                ready -> "Скачано, можно установить"
                saved != null -> "Доступно обновление ${saved.versionName}"
                else -> ""
            }
        )
    }

    /** Для тестов: подменить загрузчик (MockWebServer). */
    internal fun installCheckerForTests(updateChecker: UpdateChecker) {
        checker = updateChecker
    }

    fun setAutoCheck(context: Context, value: Boolean) {
        init(context)
        UpdatePrefs.setAutoCheck(context, value)
        _state.update { it.copy(autoCheck = value) }
    }

    fun setAutoDownload(context: Context, value: Boolean) {
        init(context)
        UpdatePrefs.setAutoDownload(context, value)
        _state.update { it.copy(autoDownload = value) }
    }

    /** Проверка при старте приложения, не чаще раза в 12 часов. */
    fun autoCheckOnStart(context: Context) {
        init(context)
        val app = context.applicationContext
        if (!UpdatePrefs.autoCheck(app)) return
        val last = UpdatePrefs.lastCheckAt(app)
        if (System.currentTimeMillis() - last < CHECK_INTERVAL_MS) return
        scope.launch {
            runCatching { checkNow(app, manual = false) }
                .onFailure { if (it !is CancellationException) Timber.w(it, "Update check failed") }
        }
    }

    fun check(context: Context, manual: Boolean = true) {
        init(context)
        if (_state.value.checking) return
        val app = context.applicationContext
        scope.launch {
            runCatching { checkNow(app, manual) }
                .onFailure { if (it !is CancellationException) Timber.w(it, "Update check failed") }
        }
    }

    /** Блокирующая проверка для WorkManager и тестов. */
    suspend fun checkNow(context: Context, manual: Boolean): UpdateInfo? =
        checkMutex.withLock { checkNowLocked(context, manual) }

    private suspend fun checkNowLocked(context: Context, manual: Boolean): UpdateInfo? {
        init(context)
        val app = context.applicationContext
        _state.update {
            it.copy(checking = true, error = "", status = if (manual) "Проверяю…" else it.status)
        }
        try {
            val info = withContext(Dispatchers.IO) { checker.fetch() }

            if (info == null) {
                _state.update {
                    it.copy(
                        checking = false,
                        error = if (manual) {
                            "Не удалось проверить обновления. Проверьте интернет."
                        } else {
                            it.error
                        }
                    )
                }
                return null
            }
            UpdatePrefs.setLastCheckAt(app, System.currentTimeMillis())

            if (!info.isNewerThan(BuildConfig.VERSION_CODE)) {
                UpdatePrefs.setLastInfoJson(app, "")
                cleanupCache(app, null)
                runCatching { UpdateNotifier.cancel(app) }
                _state.update {
                    it.copy(
                        checking = false,
                        available = null,
                        readyToInstall = false,
                        progress = 0f,
                        status = "Установлена последняя версия"
                    )
                }
                return info
            }

            val file = apkFile(app, info)
            val ready = file.exists() && file.length() == info.sizeBytes
            UpdatePrefs.setLastInfoJson(app, info.toJson())
            _state.update {
                it.copy(
                    checking = false,
                    available = info,
                    readyToInstall = ready,
                    progress = if (ready) 1f else 0f,
                    status = if (ready) {
                        "Скачано, можно установить"
                    } else {
                        "Доступно обновление ${info.versionName}"
                    }
                )
            }

            if (!ready && !manual && UpdatePrefs.knownVersion(app) != info.versionCode) {
                UpdatePrefs.setKnownVersion(app, info.versionCode)
                runCatching { UpdateNotifier.show(app, info, downloaded = false) }
            }
            if (!ready && UpdatePrefs.autoDownload(app)) {
                downloadNow(app, info)
            }
            return info
        } catch (e: CancellationException) {
            _state.update { it.copy(checking = false) }
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Update check failed")
            _state.update {
                it.copy(
                    checking = false,
                    error = if (manual) "Ошибка проверки: ${e.message ?: "нет связи"}" else it.error
                )
            }
            return null
        }
    }

    fun download(context: Context) {
        init(context)
        val info = _state.value.available ?: return
        if (_state.value.downloading) return
        val app = context.applicationContext
        scope.launch {
            runCatching { downloadNow(app, info) }
                .onFailure { if (it !is CancellationException) Timber.w(it, "Update download failed") }
        }
    }

    private suspend fun downloadNow(context: Context, info: UpdateInfo) =
        downloadMutex.withLock { downloadLocked(context, info) }

    private suspend fun downloadLocked(context: Context, info: UpdateInfo) {
        val dest = apkFile(context, info)
        cleanupCache(context, info.versionCode)
        _state.update {
            it.copy(downloading = true, progress = 0f, error = "", status = "Скачиваю обновление…")
        }
        try {
            withContext(Dispatchers.IO) {
                checker.download(info, dest) { progress ->
                    _state.update {
                        it.copy(
                            progress = progress,
                            downloading = progress < 1f
                        )
                    }
                }
            }
            _state.update {
                it.copy(
                    downloading = false,
                    readyToInstall = true,
                    progress = 1f,
                    status = "Скачано, можно установить"
                )
            }
            runCatching { UpdateNotifier.show(context, info, downloaded = true) }
        } catch (e: CancellationException) {
            _state.update { it.copy(downloading = false) }
            throw e
        } catch (e: Exception) {
            dest.delete()
            _state.update {
                it.copy(
                    downloading = false,
                    progress = 0f,
                    readyToInstall = false,
                    error = "Не удалось скачать: ${e.message ?: "нет связи"}"
                )
            }
        }
    }

    /** Открывает системный установщик. Возвращает false, если нужно разрешение. */
    fun install(context: Context): Boolean {
        init(context)
        val info = _state.value.available ?: return false
        val file = apkFile(context, info)
        if (!file.exists() || file.length() != info.sizeBytes) {
            _state.update {
                it.copy(readyToInstall = false, error = "Файл обновления не найден. Скачайте заново.")
            }
            return false
        }
        if (!UpdateInstaller.canInstall(context)) {
            UpdateInstaller.openInstallPermission(context)
            _state.update {
                it.copy(status = "Разрешите установку из этого источника и вернитесь")
            }
            return false
        }
        return runCatching {
            UpdateInstaller.install(context, file)
            true
        }.getOrElse { e ->
            Timber.w(e, "Cannot open package installer")
            _state.update { it.copy(error = "Не удалось открыть установщик: ${e.message}") }
            false
        }
    }

    fun apkFile(context: Context, info: UpdateInfo): File =
        File(File(context.cacheDir, "updates"), "drug-${info.versionCode}.apk")

    /** Удаляет старые APK из кэша; [keepVersionCode] = null очищает всё. */
    private fun cleanupCache(context: Context, keepVersionCode: Int?) {
        val dir = File(context.cacheDir, "updates")
        val keep = keepVersionCode?.let { "drug-$it.apk" }
        val keepPart = keep?.let { "$it.part" }
        dir.listFiles()?.forEach { file ->
            if (file.name != keep && file.name != keepPart) {
                runCatching { file.delete() }
            }
        }
    }
}
