# Друг (Jarvis)

Нативное Android-приложение: **ИИ-агент с голосом** — офлайн-кодовое слово,
вызов инструментов и MCP, заметки, задачи, напоминания и таймеры, виджет,
плитка в шторке и настраиваемое оформление.

- **Пакет:** `com.example.hellocompose`
- **Версия:** `2.0-jarvis` (`versionCode 2`)
- **Стек:** Kotlin 2.0.21 + Jetpack Compose (Material 3), Vosk, OkHttp, DataStore, Glance, Timber
- **SDK:** minSdk 24 / targetSdk 35 / compileSdk 35, JDK 17, Gradle 8.9

## Быстрый старт

```powershell
cd C:\Users\otlejal\Documents\AndroidProjects\HelloCompose
.\run-app.ps1                 # сборка → эмулятор → установка → запуск
```

Или по шагам:

```powershell
. .\scripts\env.ps1
.\scripts\build.ps1           # собрать debug APK
.\scripts\test.ps1 -All       # JVM + UI-тесты
.\scripts\emulator.ps1        # поднять AVD Pixel_API35
```

Release-сборка (подписана локальным debug-ключом, ставится поверх debug):

```powershell
.\gradlew.bat assembleRelease
# app\build\outputs\apk\release\app-release.apk
```

Установка на подключённый телефон Xiaomi (HyperOS):

```powershell
adb install -r -t --user 0 --no-streaming app\build\outputs\apk\debug\app-debug.apk
```

## Документация

| Файл | Для кого | О чём |
|---|---|---|
| [docs/JARVIS.md](docs/JARVIS.md) | все | что умеет приложение, архитектура, данные, ограничения |
| [docs/AGENT.md](docs/AGENT.md) | все | «Друг» как ИИ-агент: что есть, чего не хватает, план развития |
| [docs/TZ.md](docs/TZ.md) | все | формальное ТЗ агента, требования AG-01…AG-19, критерии приёмки |
| [docs/REMINDERS.md](docs/REMINDERS.md) | все | напоминания, привычки и таймеры: требования, модель, ограничения Android |
| [docs/BACKLOG.md](docs/BACKLOG.md) | все | что сделано, что отложено, предлагаемое ТЗ на будущее |
| [docs/ENVIRONMENT.md](docs/ENVIRONMENT.md) | все | тулчейн, пути, воспроизведение, troubleshooting |
| [docs/DEBUGGING.md](docs/DEBUGGING.md) | все | logcat, краши, ANR, Perfetto, LeakCanary |
| [docs/TESTING.md](docs/TESTING.md) | все | unit- и UI-тесты, как писать |
| [AGENTS.md](AGENTS.md) | ИИ-агенты | правила, стек, Definition of Done |

## Структура

```
app/src/main/java/com/example/hellocompose/
├── MainActivity.kt, App.kt        вход, тема, навигация
├── service/                       foreground-сервис, состояние, медиа-кнопки
├── speech/                        Vosk-модели, TTS
├── ai/                            DeepSeek/OpenAI API, tool policy, approvals
├── skills/                        локальные инструменты ИИ
├── mcp/                           MCP Streamable HTTP
├── chat/                          ветки, сообщения, изображения
├── notes/                         заметки и задачи
├── ui/                            экраны, общее меню, тема
├── widget/                        виджеты (задачи, микрофон)
├── tile/                          плитка быстрых настроек
├── assistant/                     роль системного ассистента
├── model/                         установка моделей
├── metrics/                       CPU/RAM/GPU
└── mic/                           выбор микрофона
app/src/test/                      JVM-тесты (JUnit)
app/src/androidTest/               Compose UI-тесты
scripts/                           env / build / test / emulator
```
