# AGENTS.md

Контракт для ИИ-агентов, работающих с проектом «Друг» (Jarvis). Человеку тоже
полезно. Сначала прочитай этот файл, затем нужный документ из раздела
[«Документы»](#13-документы).

## 1. Что это

**Друг** — нативное Android-приложение: личный ИИ-агент с голосом.
Kotlin 2.0.21 + Jetpack Compose (Material 3), пакет `com.example.hellocompose`.
Модель вызывает локальные инструменты, MCP, пользовательские JSON-инструменты и
Python, ведёт заметки, задачи, напоминания, расписания, память и проактивные
сводки. Собирается и запускается полностью из командной строки, без Android
Studio.

- Репозиторий: https://github.com/otlejal/Drug
- Ветки: `main` и `redesign/mobile` (обе указывают на один коммит)
- APK: `dist/Drug-<version>.apk`, хэш — `dist/SHA256.txt`
- Язык интерфейса и документации — **русский**
- Дизайн не атрибутируется OpenCode: не добавляй «сделано в OpenCode» и т.п.

## 2. TL;DR

```powershell
cd C:\Users\otlejal\Documents\AndroidProjects\HelloCompose

. .\scripts\env.ps1        # JAVA_HOME, ANDROID_HOME, Gradle в PATH
.\scripts\build.ps1        # debug APK
.\scripts\test.ps1         # JVM-тесты
.\scripts\test.ps1 -All    # + instrumented на эмуляторе
.\scripts\install.ps1      # установить на подключённое устройство
.\scripts\latest.ps1       # dist/latest.json для автообновления
.\scripts\emulator.ps1     # поднять Pixel_API35 и дождаться загрузки
.\run-app.ps1              # сборка → эмулятор → установка → запуск
```

Если Gradle запускается вручную:

```powershell
$env:JAVA_HOME="$env:LOCALAPPDATA\Android\jdk-17"
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
$env:GRADLE_USER_HOME="$env:LOCALAPPDATA\Android\gradle-home"
$env:PATH="$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:LOCALAPPDATA\Android\gradle\gradle-8.9\bin;$env:PATH"
.\gradlew.bat testDebugUnitTest --console=plain
.\gradlew.bat connectedDebugAndroidTest --console=plain
```

## 3. Текущее состояние

| Что | Значение |
|---|---|
| Версия | `3.34-drug` (`versionCode 46`) |
| APK | `dist/Drug-3.34-drug.apk`, 78,2 МБ |
| SHA256 | `5FC6F49F6307323C3E685DF4483EE8A8E8445D627010C0341CF0E5942704533A` |
| Движок голоса | `dist/DrugVoice-1.0.apk`, 75,2 МБ, SHA256 `A540CBE873B47144996AE3A1E7920F7B9B076A70A0183ADE59506AC49305CF57` |
| Тесты | **351 JVM**, **68 instrumented** (4 Vosk пропускаются без модели) |
| Эмулятор | `Pixel_API35`, установлена 3.30 |
| Телефон | `BUMZZ5FQ9PN7WWZP` (Redmi, HyperOS), 3.27; 3.34 придёт автообновлением |
| Подпись | собственный keystore `CN=Drug`, обновления с 3.13 обычные |

Реализовано: мультипровайдерный ИИ, стриминг, расписания, событийные триггеры,
GPS/Bluetooth, утренняя и вечерняя сводки, память фактов и сущностей, поиск по
истории с локальными векторами, SSH, файлы телефона, шифрованный бэкап,
пользовательские инструменты `create_tool`, подагенты, встроенный Python,
параллельные вызовы, время и скорость ответа, автообновление с GitHub, полная
дизайн-система по макетам.

## 4. Стек

| Компонент | Версия |
|---|---|
| JDK | Temurin 17.0.18 (обязательно 17) |
| Gradle | 8.9 (только wrapper `gradlew.bat`) |
| AGP | 8.7.3 |
| Kotlin | 2.0.21 + `kotlin.plugin.compose` |
| Compose BOM | 2024.12.01 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 24 |
| Python | Chaquopy 17.2, runtime 3.14, build host Python 3.14 |
| ABI | только `arm64-v8a` и `x86_64` |
| Эмулятор | AVD `Pixel_API35` (x86_64) |

Chaquopy добавляет ~19 МБ и требует Python 3.14 на машине сборки (major.minor
должен совпадать с `chaquopy.defaultConfig.version`).

## 5. Структура

```
HelloCompose/
├── AGENTS.md, README.md
├── docs/                      ТЗ, архитектура, безопасность, тесты, окружение
├── mockups/                   HTML-макеты и реальные скриншоты
│   ├── app.html               26 экранов, тёмная/светлая темы
│   ├── fonts.css              Inter + IBM Plex Mono (data URI)
│   ├── chat-meta*.html/png    макет и скриншот метаданных сообщений
├── dist/                      последний APK + latest.json + SHA256
├── scripts/                   env/build/test/emulator/install/latest.ps1
├── app/
│   ├── build.gradle.kts       версия, Chaquopy, ABI, подпись
│   └── src/
│       ├── main/java/com/example/hellocompose/
│       │   ├── MainActivity.kt, App.kt
│       │   ├── ai/            AgentRunner, AiClient, prompt, tracing, subagents
│       │   ├── skills/        62 навыка, включая SubagentSkills/PythonSkill
│       │   ├── customtools/   JSON-рецепты create_tool
│       │   ├── python/        PythonSandbox (Chaquopy)
│       │   ├── security/      SecretRedactor, WebGuard
│       │   ├── chat/          ветки, поиск, HistoryVectors, MessageMeta
│       │   ├── ui/            экраны, components/OcComponents.kt, theme/
│       │   ├── memory/        факты, сущности, автоизвлечение
│       │   ├── proactive/     утренняя и вечерняя сводки
│       │   ├── triggers/      задачи, календарь, GPS, Bluetooth
│       │   ├── schedule/      расписания агента
│       │   ├── ssh/, phone/, documents/, backup/, runs/
│       │   ├── update/        проверка, загрузка APK и установщик
│       │   └── service/, speech/, mcp/, model/, widget/, tile/, metrics/
│       ├── main/python/drug_python.py   песочница Python
│       ├── test/                        JVM-тесты
│       └── androidTest/                 Compose UI-тесты
├── voice/                               отдельный движок «Друг · Голос» (sherpa-onnx)
```

## 6. Дизайн и макеты

- Эталон — [`mockups/app.html`](mockups/app.html), **26 экранов**: онбординг,
  чат, выполнение, меню, настройки, провайдеры, агент, инструменты,
  проактивность, триггеры, задачи, заметки, напоминания, расписания, запуски,
  файлы, SSH, безопасность, память, поведение, свои инструменты, Python,
  виджет, модели, состояние, обновления.
- Макет можно открыть в браузере; кнопка «Светлая тема» переключает всю галерею.
  Шрифты встроены, интернет не нужен.
- Копия для браузера в текущем workspace:
  `C:\Users\otlejal\Documents\Проект по умолчанию\mockups\app.html`.
- Реальный скриншот метаданных: `mockups/chat-meta-real.png`; он сверяется с
  макетом.
- Токены: фон `#161616` (тёмная) / `#FFFFFF` (светлая), карточки `#242424` /
  `#FAFAFA`, акцент по умолчанию `#3B5CF6`, Inter + IBM Plex Mono.
- Общие компоненты — `ui/components/OcComponents.kt`: `OcCard`, `OcListRow`,
  `OcTopBar`, `OcScreenHeader`, `OcSwitchRow`, `OcSegmented`, `OcFilterChip`,
  `OcChip`, `OcBadge`, `OcSectionHeader`.
- Правило: макет — источник внешнего вида, Compose — источник поведения.
  Меняешь внешний вид — обнови макет; меняешь поведение — обсуди и обнови оба.
- Активные сегменты и чипы всегда акцентные (`bgAccent`/`onAccent`), не серые.

## 7. Как работает агент

```
Chat / голос / расписание
  → AgentRunner.run()
      → AgentPrompt (персона + правила + память + сводка)
      → модель
      → tool_calls → ToolPolicy / подтверждение → Skill/MCP/custom/Python
      → шаг в AgentTrace
  → Result (текст, шаги, usage, время генерации, HTML, speech)
```

- Бюджет по умолчанию: 8 шагов / 90 с / 12 вызовов.
- Независимые вызовы одного ответа идут параллельно (`ToolBatch`), кроме
  `ask`, записи, `speak`/`show_html` и MCP.
- Подагенты: `run_subagent` и `run_parallel_branches`, только чтение, без
  вложенности; `trackPending=false` у подзадач.
- Пользовательские инструменты: JSON-шаги `http`, `read_file`, `write_file`,
  `add_note`, `add_task`; http только через `WebGuard` (публичные адреса).
- HTML: `show_html` создаёт карточку в чате; `expand=true` сразу открывает её
  на весь экран и сбрасывает флаг после первого показа.
- Python: `python_exec`, по умолчанию без сети и процессов; тумблеры и лимиты в
  настройках; это мягкая изоляция, не ОС-песочница.
- Политика: MCP по умолчанию `ask`; пользовательские инструменты `ask`;
  кнопки «Разрешить все / Спросить всё» меняют режимы всех локальных навыков.

## 8. Данные и бэкап

В `filesDir`: `notes.json`, `conversations.json`, `runs.json`, `facts.json`,
`entities.json`, `custom_tools.json`, `prompt_presets.json`, `schedules.json`, `places.json`,
`ssh_servers.json`, `trigger_log.json`, `html/`, `sandbox/`, `documents/`.
Скачанный APK обновления — во временном `cacheDir/updates/` (система может
очистить кэш, тогда файл скачается заново).
Секреты провайдеров и SSH — `enc:v1:` через Android Keystore.

В ручной бэкап входят заметки, задачи, диалоги и журнал. **Не входят:**
изображения, HTML, PDF, SSH, пользовательские инструменты, Python-файлы,
сущности памяти.

## 9. Жёсткие правила

1. **Путь проекта — только ASCII.** Кириллица/пробелы ломают `aapt2`/NDK.
   Рабочая копия: `Documents\AndroidProjects\HelloCompose`. Не создавай проект в
   `Documents\Проект по умолчанию` (это workspace, не репозиторий).
2. **`JAVA_HOME` = JDK 17.** Не 21 и не 8.
3. **Сборка только `gradlew.bat`**, не системный `gradle`.
4. **Логи — Timber**, не `Log.d`.
5. **Чистая логика — в Kotlin без Android** и покрывается JVM-тестами.
6. **Секреты не коммитить:** `local.properties`, `keystore.properties`,
   `*.jks`, `*.keystore` в `.gitignore`.
7. **Билд-артефакты не коммитить**, кроме последнего `dist/*.apk`.
8. **Язык UI — русский.** Новые строки не переводи на английский без просьбы.
9. **Не удаляй debug-тулинг:** `ui-tooling`, `ui-test-manifest`, LeakCanary.
10. **Не ставь Android Studio** без просьбы: всё есть в CLI.
11. **Дизайн — по макетам.** Не меняй визуал «на глаз» без обновления
    `mockups/app.html` и скриншота.
12. **Не атрибутируй дизайн OpenCode.**
13. **Параллельная сборка Gradle выключена** (`org.gradle.parallel=false`):
    Chaquopy 17.2 + AGP 8.7 падают со state lock.
14. **Python на машине сборки — 3.14.** Другая версия ломает Chaquopy.
15. **APK только 64-битный.** Не добавляй 32-битные ABI без пересборки Python.
16. **Перед «готово»** — тесты и проверка на эмуляторе/телефоне.
17. **После release обнови `dist/latest.json`** (`scripts/latest.ps1`):
    `versionCode`, SHA-256 и ссылка должны совпадать с APK, иначе обновление
    не установится или будет скачиваться заново.

## 10. Definition of Done

- `assembleDebug` и `assembleRelease` проходят.
- JVM-тесты: **351+, 0 падений**.
- Instrumented: **67+, 0 падений** (4 Vosk могут пропускаться).
- Приложение запускается на `Pixel_API35`, в `logcat -b crash` нет падений.
- Если менялся экран — есть скриншот из приложения или обновлён макет.
- Release подписан `CN=Drug`, `dist/SHA256.txt` обновлён.
- `dist/latest.json` описывает тот же APK: версия, SHA-256 и размер совпадают.
- Документы обновлены: `docs/TZ.md`, `docs/TESTING.md`, `README.md`,
  при необходимости `docs/SECURITY.md` и `docs/BACKLOG.md`.
- Коммит и пуш в `main` и `redesign/mobile`.

## 11. Известные ловушки

- **Подпись release ≠ debug.** Перед `connectedDebugAndroidTest` удали
  release-приложение с устройства, иначе `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
- **`FLAG_SECURE`** блокирует `adb screencap`: скриншот будет чёрным. Для
  скриншотов либо выключи «Защиту от скриншотов», либо используй Compose
  `captureToImage()` в instrumented-тесте.
- **Скриншот-тест требует включённого экрана.** После reboot эмулятора сделай
  `input keyevent KEYCODE_WAKEUP` и `wm dismiss-keyguard`, иначе
  `captureToImage()` падает по таймауту.
- **Эмулятор нестабилен после долгих прогонов** (`System has crashed`).
  Перезагрузи AVD и запусти тесты заново; это не ошибка кода.
- **Chaquopy + `org.gradle.parallel=true`** даёт
  «Current thread does not hold the state lock». Не включай параллель.
- **Python 3.14 на build host обязателен.** `findDebugPythonCommand` ищет
  `py -3.14` / `python`.
- **Xiaomi/HyperOS:** для установки может понадобиться
  `adb shell settings put secure adb_install_need_confirm 0` и
  `adb install --no-streaming`; instrumented-тесты на телефоне часто
  блокируются системой — гоняй на эмуляторе.
- **GitHub:** APK 78 МБ вызывает предупреждение о large files; raw-ссылка
  иногда отдаёт неполный файл сразу после пуша — проверь `curl -L` и размер.
- **Google Play не любит `REQUEST_INSTALL_PACKAGES` и `MANAGE_EXTERNAL_STORAGE`:**
  для Play-сборки автообновление и доступ ко всем файлам нужно отключить
  (или заменить на Play In-App Updates) и описать политику.
- **`dist/latest.json` через raw-ссылку кэшируется GitHub CDN** на несколько
  минут. Приложение сначала спрашивает GitHub API (`contents?ref=main`), а raw
  использует как резерв; если версия не появилась сразу — подожди или проверь
  `curl -L` с `?t=`.
- **Автообновление не может быть тихим.** Системный установщик всегда требует
  подтверждения; `REQUEST_INSTALL_PACKAGES` лишь разрешает открыть его.
- **Макеты большие:** `fonts.css` ~1.8 МБ (data URI), `chat-meta.html` ~1.8 МБ.
  Это нормально, не «оптимизируй» без просьбы.
- **Бэкап неполный:** SSH, custom tools, Python-файлы и сущности памяти
  переносятся вручную.
- **Телефон может отвалиться от adb.** Проверь кабель, «Отладку по USB» и
  разрешение; при необходимости `adb kill-server` / `start-server`.

## 12. Что дальше

Приоритеты владельца:

1. **Живой голосовой тест** через агента (TTS-эхо мешает автоматическому).
2. **Google Play:** отдельная сборка без `MANAGE_EXTERNAL_STORAGE` и
   `REQUEST_INSTALL_PACKAGES`; автообновление отключить (или Play In-App
   Updates), описать политику доступа к файлам.
3. **Xiaomi/HyperOS:** фоновый GPS требует «Всегда» + автозапуск и
   «Без ограничений».
4. Опционально: нейросетевые эмбеддинги, подагенты с записью, усиление
   Python-изоляции.
5. Точечные расхождения с макетами — править по номеру экрана.

Не начинай крупный рефакторинг без явной просьбы: проект уже прошёл большой
редизайн, и владелец проверяет экраны по макетам.

## 13. Документы

| Файл | О чём |
|---|---|
| [`docs/TZ.md`](docs/TZ.md) | формальное ТЗ, требования AG-01…AG-67, критерии приёмки |
| [`docs/JARVIS.md`](docs/JARVIS.md) | что умеет приложение, архитектура, данные, ограничения |
| [`docs/AGENT.md`](docs/AGENT.md) | агентность: что есть, чего не хватает, план |
| [`docs/BACKLOG.md`](docs/BACKLOG.md) | сделано, отложено, открытые вопросы |
| [`docs/TESTING.md`](docs/TESTING.md) | JVM и instrumented-тесты, как писать |
| [`docs/SECURITY.md`](docs/SECURITY.md) | данные, разрешения, инструменты, риски |
| [`docs/ENVIRONMENT.md`](docs/ENVIRONMENT.md) | тулчейн, пути, воспроизведение, troubleshooting |
| [`docs/DEBUGGING.md`](docs/DEBUGGING.md) | logcat, краши, ANR, Perfetto, LeakCanary |
| [`docs/DESIGN.md`](docs/DESIGN.md) | токены, компоненты, правила дизайна |
| [`mockups/README.md`](mockups/README.md) | как работать с HTML-макетами |
| [`docs/REMINDERS.md`](docs/REMINDERS.md) | напоминания и таймеры |
