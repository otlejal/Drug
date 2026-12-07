# AGENTS.md

Контракт для ИИ-агентов, работающих с этим проектом. Человеку — тоже полезно.
Детали окружения: [`docs/ENVIRONMENT.md`](docs/ENVIRONMENT.md) ·
Отладка: [`docs/DEBUGGING.md`](docs/DEBUGGING.md) ·
Тесты: [`docs/TESTING.md`](docs/TESTING.md) ·
Проект и архитектура: [`docs/JARVIS.md`](docs/JARVIS.md) ·
Агентность и план: [`docs/AGENT.md`](docs/AGENT.md) ·
ТЗ агента: [`docs/TZ.md`](docs/TZ.md) ·
Бэклог: [`docs/BACKLOG.md`](docs/BACKLOG.md)

## Что это

**Друг (Jarvis)** — нативное Android-приложение: **ИИ-агент с голосом** на Kotlin 2.0.21 +
Jetpack Compose (Material 3), пакет `com.example.hellocompose`. Модель вызывает локальные
и MCP-инструменты, ведёт заметки/задачи, работает как ассистент Android. Собирается и
запускается полностью из командной строки, без Android Studio.

Репозиторий: https://github.com/otlejal/Drug · последний APK — в `dist/`.

## TL;DR

```powershell
cd C:\Users\otlejal\Documents\AndroidProjects\HelloCompose

. .\scripts\env.ps1        # переменные окружения (если запускаешь Gradle вручную)
.\scripts\build.ps1        # собрать debug APK
.\scripts\install.ps1      # поставить APK на телефон/эмулятор (+ обход MIUI)
.\scripts\test.ps1         # JVM-тесты (114)
.\scripts\test.ps1 -All    # + UI-тесты на эмуляторе/устройстве
.\scripts\test.ps1 -All -Serial BUMZZ5FQ9PN7WWZP   # то же на подключённом телефоне
.\scripts\emulator.ps1     # поднять AVD Pixel_API35 и дождаться загрузки

.\run-app.ps1              # всё сразу: сборка → эмулятор → установка → запуск
adb logcat                 # логи (adb уже в PATH после . scripts\env.ps1)
```

## Стек (зафиксирован, менять только осознанно)

| Компонент | Версия |
|---|---|
| JDK | Temurin 17.0.18 (обязательно 17 — AGP 8.x не примет 8/11) |
| Gradle | 8.9 (wrapper в проекте — запускай `gradlew.bat`, не системный `gradle`) |
| AGP | 8.7.3 |
| Kotlin | 2.0.21 + `kotlin.plugin.compose` |
| Compose BOM | 2024.12.01 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 24 |
| Эмулятор | AVD `Pixel_API35`, `system-images;android-35;google_apis;x86_64` |

## Структура

Полная карта — в [`docs/JARVIS.md`](docs/JARVIS.md) → «Архитектура и ключевые файлы».

```
HelloCompose/
├── AGENTS.md, README.md
├── docs/                      ← проект, бэклог, окружение, отладка, тесты
├── dist/                      ← последний release APK + SHA256
├── scripts/                   ← env/build/test/emulator.ps1
├── run-app.ps1                ← сборка + запуск на эмуляторе
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/example/hellocompose/
│       │   ├── MainActivity.kt, App.kt
│       │   ├── service/   speech/   ai/   skills/   mcp/
│       │   ├── chat/      notes/    schedule/ reminders/
│       │   ├── proactive/ documents/ memory/  runs/     data/
│       │   ├── backup/    ui/        widget/   tile/     assistant/
│       │   └── model/     metrics/  mic/      ui/theme/Theme.kt
│       ├── test/…                          JVM-тесты (114 тестов)
│       └── androidTest/…                   Compose UI-тесты
└── build.gradle.kts, settings.gradle.kts, gradle.properties, local.properties
```

## Жёсткие правила

1. **Путь проекта — только ASCII.** Кириллица/пробелы в пути ломают `aapt2` и NDK.
   Рабочая копия живёт в `Documents\AndroidProjects\`. Не создавай проекты в
   `Documents\Проект по умолчанию`.
2. **`JAVA_HOME` = JDK 17.** Не подменять на 21/8, не полагаться на системный `java`.
3. **Сборка — только `gradlew.bat`**, чтобы версия Gradle совпадала у всех.
4. **Логирование — через Timber** (`Timber.d/w/e`), не `Log.d`. Тег = имя класса.
5. **Состояние экранов — во ViewModel** с `StateFlow`, где это применимо. Логику,
   которую можно оторвать от Android, выноси в чистый Kotlin и тестируй на JVM
   (см. `app/src/test`).
6. **Debug-тулинг не удалять:** `leakcanary-android`, `ui-tooling`, `ui-test-manifest`
   объявлены как `debugImplementation` — они не попадают в release.
7. **`BuildConfig` включён** (`buildFeatures.buildConfig = true`). Если добавишь
   свою константу — объявляй через `buildConfigField`.
8. **Перед словом «готово»** — `.\scripts\test.ps1 -All` и результат `ALL GREEN`
   (сейчас 114 JVM-тестов, 0 падений).
9. **Секреты и ключи — не в репозиторий.** `local.properties` уже в `.gitignore`.
10. **Не ставь Android Studio** без явной просьбы владельца: она тянет второй SDK
    и ломает общий тулчейн. Всё, что нужно, есть в CLI.
11. **Билд-артефакты не коммитить.** `build/`, `.gradle/`, `*.apk` игнорируются;
    единственное исключение — последний релиз в `dist/` (`!dist/*.apk`).
12. **Новые инструменты и промпты проверять в новой ветке чата.** Не переиспользуй
    старую ветку: история и предыдущие ответы модели могут сбить её с толку, и она
    ответит «уже проверял», не вызвав инструмент. Создай ветку, сформулируй запрос
    явно и смотри трассу/лог `Agent tool <name>`.

## Definition of Done

- `.\scripts\build.ps1` → OK, APK собран;
- `.\scripts\test.ps1 -All` → `ALL GREEN` (сейчас **114 JVM-тестов**, 0 падений);
- в logcat нет `StrictMode policy violation` на main-потоке;
- в logcat нет `FATAL EXCEPTION` / `SecurityException` при запуске сервиса;
- приложение запускается на `Pixel_API35` и не падает (проверь `logcat -b crash`).

## Известные особенности окружения

- Windows Defender был отключён политикой `DisableAntiVirus=1` («управляется
  организацией»). Политика снята скриптом `..\fix-windows-security.ps1`, Defender
  включён. Если сообщение вернётся — см. `docs/ENVIRONMENT.md` → Troubleshooting.
- Ускорение эмулятора — **WHPX** (Hyper-V включён). Без него эмулятор не стартует.
- Лицензии Android SDK уже приняты в `%LOCALAPPDATA%\Android\Sdk\licenses`,
  `sdkmanager` не будет спрашивать.
- `Invoke-WebRequest -Method Head` на этой машине падает — используй `curl.exe`.
- PowerShell 5.1 читает `.ps1` без BOM как ANSI: **не пиши кириллицу в скриптах**
  (ломаются строковые литералы). Тексты для сравнения — только ASCII.
- Подключён телефон Xiaomi `BUMZZ5FQ9PN7WWZP` (HyperOS 2.0 / Android 15). Для
  установки APK нужен `adb shell settings put secure adb_install_need_confirm 0`
  и `adb install --no-streaming`, иначе `INSTALL_FAILED_USER_RESTRICTED`.
  Детали — `docs/DEBUGGING.md` → «Физическое устройство».
- **Instrumented-тесты на телефоне Xiaomi не запускаются** без отключения
  «Оптимизации MIUI»: HyperOS блокирует старт активности из фона
  (`Abort background activity starts`, result code=102). По умолчанию гоняй UI-тесты
  на эмуляторе (`.\scripts\test.ps1 -All` без `-Serial`), а на телефоне проверяй
  руками через adb. Детали — `docs/TESTING.md` → «Instrumented-тесты на Xiaomi».
