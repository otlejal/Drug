# Отладка

Проект уже напичкан инструментами самодиагностики — начинай с них, а не с догадок.

## Что уже встроено

| Инструмент | Где | Что даёт |
|---|---|---|
| **Timber** | `App.kt`, `MainActivity.kt` | структурированные логи, тег = класс |
| **StrictMode** (`penaltyLog`) | `App.kt`, только debug | ловит диск/сеть в main-потоке, утечки, незакрытые ресурсы |
| **LeakCanary** | `debugImplementation` | сам находит утечки Activity/View/ViewModel |
| **Compose UI-тесты** | `app/src/androidTest` | воспроизводимая проверка UI на эмуляторе |
| **JUnit** | `app/src/test` | быстрая проверка логики без устройства |

Правило: **сначала лог/тест, потом правка.** Не «попробую поменять и посмотреть».

## Быстрый цикл

```powershell
. .\scripts\env.ps1
.\scripts\emulator.ps1                 # если не запущен
.\scripts\build.ps1
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.example.hellocompose/.MainActivity
adb logcat -c                          # очистить, чтобы не читать старое
```

## Логи

```powershell
# только своё приложение (по pid)
$pid = (adb shell pidof com.example.hellocompose).Trim()
adb logcat --pid=$pid

# только Timber
adb logcat -v time -s Timber:*

# только StrictMode-нарушения
adb logcat -v time -s StrictMode:*
adb logcat -d | Select-String 'StrictMode policy violation'

# только LeakCanary
adb logcat -d -s LeakCanary:*

# падения (всегда проверяй в конце работы)
adb logcat -b crash -d
```

Признаки проблем в логах:

| Строка | Значение |
|---|---|
| `StrictMode policy violation; ~duration=…` | блокирующий I/O в main-потоке — вынести в корутину |
| `LeakCanary … retained` | утечка; смотри трассу в отчёте |
| `FATAL EXCEPTION` | краш; стек — в `logcat -b crash` |
| `ANR in com.example.hellocompose` | зависание UI-потока |

## Краши и ANR

```powershell
adb logcat -b crash -d                      # краши
adb shell dumpsys activity lastanr          # последний ANR + стек
adb shell dumpsys activity anr              # то же, другое представление
adb root; adb pull /data/anr/ .\anr\        # полные trace-файлы (google_apis позволяет adb root)
adb pull /data/tombstones/ .\tombstones\    # нативные падения (после adb root)
$pid = (adb shell pidof com.example.hellocompose).Trim()
adb shell kill -3 $pid                      # thread dump Java в logcat
adb shell am stacktrace $pid                # стек всех потоков
```

ANR почти всегда = сеть/диск/`Thread.sleep` в main. Проверяй StrictMode-лог первым делом.

## Действия в UI (мои «руки»)

```powershell
adb shell input tap 540 1200               # тап по координатам (px)
adb shell input swipe 540 1600 540 400 300 # свайп
adb shell input text "hello"               # ввод текста (без пробелов; пробел = %s)
adb shell input keyevent 4                 # BACK
adb shell input keyevent 3                 # HOME
adb shell input keyevent 187                # переключить приложение
```

Координаты — из скриншота или из дампа UI.

## Скриншоты и дамп UI

```powershell
adb shell screencap -p /sdcard/shot.png
adb pull /sdcard/shot.png .\shot.png       # так надёжнее, чем exec-out в PowerShell

adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml .\ui.xml
# в XML: android:text="…" и bounds="[x1,y1][x2,y2]" → центр = ((x1+x2)/2, (y1+y2)/2)
```

`uiautomator` видит и Compose-дерево (semantics). Если элемента нет — добавь
`Modifier.semantics { contentDescription = "…" }` или `testTag`.

## Память и производительность

```powershell
adb shell dumpsys meminfo com.example.hellocompose
adb shell dumpsys gfxinfo com.example.hellocompose framestats   # кадры, jank
adb shell dumpsys gfxinfo com.example.hellocompose reset

# Perfetto-трейс 10 секунд
adb shell perfetto -o /data/misc/perfetto-traces/trace -t 10s `
  sched freq idle am wm gfx view binder_driver
adb pull /data/misc/perfetto-traces/trace .\trace.perfetto
# открыть в ui.perfetto.dev (человеком) — или разбирать текстом/скриптом
```

## Управление приложением

```powershell
adb shell am force-stop com.example.hellocompose
adb shell pm clear com.example.hellocompose        # сбросить данные
adb uninstall com.example.hellocompose
adb shell run-as com.example.hellocompose ls files  # debug-сборка: доступ к внутренним файлам
```

## Эмулятор

```powershell
.\scripts\emulator.ps1                 # старт + ожидание boot_completed
.\scripts\emulator.ps1 -ColdBoot       # без снапшота
.\scripts\emulator.ps1 -Stop           # adb emu kill
adb devices                            # emulator-5554 device
emulator -accel-check                  # WHPX должен быть usable
adb emu avd snapshot save clean0       # быстрый снапшот (опционально)
```

## Таблица «симптом → первая команда»

| Симптом | Начать с |
|---|---|
| Приложение падает при старте | `adb logcat -b crash -d` |
| Кнопка «не работает» | UI-тест в `JarvisScreenTest`, затем `input tap` + скриншот |
| UI подвисает | `adb logcat -s StrictMode:*`, затем `dumpsys gfxinfo` |
| Растёт память | LeakCanary (`logcat -s LeakCanary`), `dumpsys meminfo` |
| Сборка падает | полный вывод `.\gradlew.bat assembleDebug --stacktrace` |
| Тест flaky | запусти одиночно: `.\gradlew.bat connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.hellocompose.JarvisScreenTest` |
| Ничего не понятно | скриншот + `uiautomator dump` + `logcat --pid` в одном прогоне |

## Физическое устройство (Xiaomi / HyperOS)

Подключён телефон **Xiaomi `2412DPC0AG`, HyperOS 2.0 (Android 15), arm64-v8a**,
serial `BUMZZ5FQ9PN7WWZP`.

### Установка APK: `INSTALL_FAILED_USER_RESTRICTED`

MIUI/HyperOS режет установку не из маркета. Лечится так (выполнено):

```powershell
adb -s <serial> shell settings put --user 0 secure adb_install_need_confirm 0
adb -s <serial> install -r -t --user 0 --no-streaming app\build\outputs\apk\debug\app-debug.apk
```

Обязательны **`--user 0`** и **`-t`**: без них HyperOS 2.0 отдаёт
`INSTALL_FAILED_USER_RESTRICTED: Install canceled by user` даже при выключенном
подтверждении. Готовый скрипт: `scripts\install.ps1 [-Serial <serial>]`.

MIUI может сбросить эту настройку после перезагрузки/обновления — тогда повтори.
Вручную на телефоне: *Настройки → Дополнительные настройки → Для разработчиков →
«Установка через USB»* = вкл.

### Несколько устройств (эмулятор + телефон)

Все команды adb требуют `-s <serial>`, Gradle — переменную `ANDROID_SERIAL`:

```powershell
adb devices -l                                   # узнать serial
.\scripts\test.ps1 -All -Serial BUMZZ5FQ9PN7WWZP # тесты на телефоне
$env:ANDROID_SERIAL='BUMZZ5FQ9PN7WWZP'; .\gradlew.bat connectedDebugAndroidTest
adb -s BUMZZ5FQ9PN7WWZP install -r app\build\outputs\apk\debug\app-debug.apk
```

### Особенности этого устройства

- `uiautomator dump` отдаёт Compose как один `android.view.View` с `clickable="true"`
  и **пустым `text`** — координаты кнопки бери из `bounds`, а не из текста.
- Экран 1220×2712, плотность 520 dpi — координаты тапов абсолютные, из скриншота.

## Известные ложные срабатывания

| Что видно в логе | Почему | Что делать |
|---|---|---|
| `StrictMode policy violation; DiskReadViolation` со стеком `com.mediatek.boostfwk` | вендорный код MediaTek читает диск в main-потоке при касании | игнорировать; фильтровать `\| Select-String -NotMatch 'mediatek'` |
| `hiddenapi: Accessing hidden field ... from Lleakcanary/ServiceWatcher` | LeakCanary использует reflection (разрешено) | игнорировать, это `I/`-уровень |
| `failed lock verification and will run slower` | debug-сборка без оптимизации dex | нормально для debug; не влияет на release |
| `Abort background activity starts` при `connectedAndroidTest` | HyperOS запрещает старт активности из фона | см. `docs/TESTING.md` → «Instrumented-тесты на Xiaomi» |

## Когда звать человека с Android Studio

Только если нужен **пошаговый отладчик** (гонки, сложные утечки) — я не могу
кликать GUI. Попроси: брейкпоинт → воспроизведение → стектрейс/heap dump → мне.
Всё остальное закрывается логами и тестами.
