# «Друг» (Jarvis): проект и текущее состояние

Нативное Android-приложение: **ИИ-агент с голосом** — офлайн-кодовое слово,
вызов инструментов, заметки/задачи, виджет и настраиваемое оформление.

> Это не чат-бот: модель получает цель, вызывает локальные и MCP-инструменты,
> видит результат и продолжает до ответа. Текущий уровень — «ассистент с
> инструментами» (L1–L2). Чего не хватает до полноценного агента (план, память,
> отмена, триггеры, аудит) — в отдельном документе [`AGENT.md`](AGENT.md).

- **Название на устройстве:** Друг
- **Пакет:** `com.example.hellocompose`
- **versionName / versionCode:** `2.0-jarvis` / `2`
- Внутренние имена классов и файлов остались историческими (`Jarvis*`) — это нормально,
  к переименованию не обязательно.

---

## 1. Стек и сборка

| Компонент | Версия |
|---|---|
| JDK | 17 |
| Gradle | 8.9 (wrapper) |
| AGP | 8.7.3 |
| Kotlin | 2.0.21 + `kotlin.plugin.compose` |
| Compose BOM | 2024.12.01, Material 3 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 24 |
| Хранилище настроек | DataStore Preferences |
| Сеть | OkHttp 4.12 |
| Офлайн-распознавание | Vosk Android 0.3.47 |
| Виджет | Glance AppWidget 1.1.1 |
| Логи | Timber |

Сборка и установка (Windows, без Android Studio):

```powershell
cd C:\Users\otlejal\Documents\AndroidProjects\HelloCompose
.\gradlew.bat assembleDebug
adb install -r -t --user 0 --no-streaming app\build\outputs\apk\debug\app-debug.apk
```

Телефон: Xiaomi `BUMZZ5FQ9PN7WWZP` (HyperOS 2.0 / Android 15). Для MIUI используется
`--no-streaming` и `--user 0`.

---

## 2. Что умеет приложение

### 2.1 Голосовой цикл

```
AudioRecord 16 кГц mono
  → Vosk small-ru-0.22, грамматика [кодовое слово, [unk]]
  → RMS-гейт + кулдаун (ложные срабатывания)
  → запись команды до паузы (0.7–15 с)
  → Vosk ru-0.42 (или выбранная модель)
  → ИИ (DeepSeek / OpenAI-совместимый API)
  → TTS ru-RU + текст в чате/уведомлении
```

- Кодовое слово настраивается в параметрах (по умолчанию «джарвис»; на тестовом
  устройстве было выставлено «робот»).
- Модель кодового слова всегда компактная; для запроса можно выбрать полную.
- Порог громкости и выбор микрофона (телефон / гарнитура / USB / Bluetooth) — в настройках.
- Полная модель может оставаться в RAM: сразу выгружать / 5 мин / 15 мин / всегда.

### 2.2 Диалоги

- Ветки диалога, новые сверху; поиск по заголовку и сообщениям.
- Голосовой запрос создаёт новую ветку, если ни одна не открыта; иначе дописывается в активную.
- Вложения: фото (JPEG ≤1280 px, base64 → vision-модель), авто-заголовок по первому сообщению.
- Долгое нажатие на сообщение: копировать, изменить (и переспросить), «Заново» для ответа,
  удалить.
- Пересылка файлов/картинок из чата через FileProvider.
- Переименование и шаринг ветки.
- Левое меню одинаковое на всех экранах: «Друг» + «Настройки», «＋ Новая ветка»,
  «Заметки и задачи», поиск, список веток.

### 2.3 Заметки и задачи

- Экран «Задачи» и «Заметки» — две страницы, переключение **свайпом**; сверху точки-индикаторы.
- Слева бургер; открывает то же меню, что и в диалогах.
- Свайп вправо:
  - на «Задачах» — открывает меню;
  - на «Заметках» — возвращает на «Задачи» (меню не открывается).
- Справа у каждой задачи и заметки — корзина (удаление сразу).
- Тап по задаче — выполнена/не выполнена; завершённые в отдельной секции.
- FAB «＋» — диалог новой задачи/заметки для текущей страницы.
- Данные — локально, без root и без системных MIUI Notes.

### 2.4 Виджет «Задачи» и плитка

**Виджет** (MIUI-стиль, тёмный):
- скруглённая карточка, крупный текст, круглые чекбоксы;
- «＋» открывает приложение сразу с диалогом «Новая задача»;
- тап по виджету — страница «Задачи»;
- тап по строке — отметить выполненной;
- автообновление при любом изменении задач и после обновления приложения
  (`MY_PACKAGE_REPLACED`).

**Плитка в шторке:**
- включение запускает невидимую `StartListeningActivity` (трамплин), чтобы Android 14+
  разрешил microphone-FGS; приложение при этом не открывается;
- выключение останавливает сервис и сразу перекрашивает плитку;
- состояние хранится в процессе (`ListeningRegistry`), чтобы после убийства процесса
  плитка не висела «включённой».

### 2.5 Ассистент и кнопка наушников

- `JarvisVoiceInteractionService` + `JarvisSessionService` — приложение можно выбрать
  системным ассистентом.
- `VoiceCommandActivity` — невидимая точка входа для `ASSIST` / `VOICE_COMMAND`.
- Кнопка наушников (play/pause, headsethook): режим настраивается —
  вкл/выкл прослушивание, одна команда, игнорировать.
- MediaSession + `JarvisMediaButtonReceiver`.
- «Прекратить говорить» в приложении и кнопка наушников останавливают TTS.

### 2.6 Настройки и оформление

Настройки — один экран с **сворачиваемыми категориями**:

| Категория | Содержимое |
|---|---|
| Оформление | тёмная/светлая тема, акцентные цвета отдельно для каждой темы (9 пресетов) |
| Состояние | режим, последний вопрос/ответ, ошибки, CPU/RAM/GPU-метрики |
| Прослушивание | вкл/выкл, фон/оверлей, ассистент, порог громкости, микрофон, кнопка наушников |
| Модель | выбор и скачивание модели, хранение в RAM |
| Голос | озвучка, выбор TTS-голоса, стоп-фраза |
| ИИ | API key, Base URL, модель, кодовое слово, «характер и стиль», авто-открытие экрана |
| Память | факты, которые агент помнит между диалогами; удаление и очистка |
| Навыки и MCP | список навыков, URL MCP-серверов |

Тема:
- тёмная: графит `#0D0D10`, карточки `#1B1B1F`;
- светлая: `#F6F6F9`, белые карточки;
- акцент по умолчанию оранжевый `#FFA000`, можно выбрать другой для тёмной и светлой темы;
- `onPrimary` подбирается по яркости акцента (чёрный/белый текст);
- выбор сохраняется в DataStore и переживает перезапуск.

### 2.7 Инструменты ИИ и MCP

Цикл выполнения — `ai/AgentRunner.kt`: до 8 шагов, 90 секунд и 12 вызовов
инструментов. При исчерпании бюджета агент не падает с ошибкой, а отчитывается,
что успел. Пока идёт работа, внизу диалога переливается «Работает» и есть кнопка
«Стоп» (отменяет HTTP-запрос). После выполнения под ответом остаётся компактная
строка «Использовано N шагов»: по клику раскрываются инструменты, аргументы,
результат и длительность. Шаги хранятся вместе с сообщением и переживают
перезапуск приложения.
Память (`facts.json`) и сводка длинной ветки добавляются в системный промпт.
Подробности и статус — [`AGENT.md`](AGENT.md) и [`TZ.md`](TZ.md).

Локальные инструменты (`SkillRegistry`), сгруппированы по категориям:

| Категория | Инструменты |
|---|---|
| Заметки | `add_note`, `list_notes` |
| Память | `remember_fact`, `list_facts`, `forget_fact` |
| Задачи | `add_task`, `list_tasks`, `complete_task` |
| Файлы | `write_file`, `list_files`, `read_file` |
| Устройство | `device_info` |

- В чате кнопка 🛠 открывает «Инструменты ИИ».
- Категорию можно включить/выключить целиком (все инструменты `allow` / `off`).
- Каждый инструмент отдельно: **Выкл / Спросить / Да**.
- `Спросить` показывает диалог подтверждения в приложении; в голосовом фоне без UI
  выполнение запрещается.
- Политика хранится как JSON в настройках.
- MCP: лёгкий Streamable HTTP клиент (JSON-RPC: initialize → tools/list → tools/call),
  инструменты получают имена `mcp__сервер__имя` и смешиваются с локальными.
- Самописные инструменты ИИ **пока не реализованы** — отложено по договорённости.

### 2.8 Файлы

- Песочница: `filesDir/sandbox` (без root).
- `write_file`, `list_files`, `read_file`; ответ с файлом показывает `📎 имя` и кнопку
  «Переслать».

### 2.9 Иконка и имя

- Имя: **Друг** (`strings.xml → app_name`).
- Иконка: фото кота целиком на белом фоне (adaptive icon; foreground — кот,
  background — белый).
- Класс иконки: `mipmap-anydpi-v26/ic_launcher.xml` + PNG по плотностям.
- MIUI сам применяет форму иконки и может кэшировать её — это ограничение лаунчера.

---

## 3. Архитектура и ключевые файлы

```
app/src/main/java/com/example/hellocompose/
├── App.kt                      Application: репозитории, обновление виджета, Timber
├── MainActivity.kt             навигация, тема, акценты, статус-бар, debug-интенты
├── service/
│   ├── JarvisService.kt        FGS microphone, wake → command → AI → TTS, media session
│   ├── JarvisState.kt          состояние (StateFlow) + фазы
│   ├── ListeningRegistry.kt    «слушает» для плитки (в процессе)
│   └── JarvisControlReceiver.kt, JarvisMediaButtonReceiver.kt
├── speech/                     Vosk-модели, ModelRepository, Speaker/TTS, VoiceCatalog
├── ai/
│   ├── AiClient.kt             /chat/completions, vision, tool loop, MCP
│   ├── ToolPolicy.kt           off/ask/allow + revision для UI
│   └── ToolApproval.kt         подтверждение инструментов
├── skills/
│   ├── Skill.kt                интерфейс (name, description, parameters, category)
│   ├── SkillRegistry.kt        список, definitions, execute
│   ├── BuiltInSkills.kt        заметки, задачи, device_info
│   └── FileSkills.kt           песочница + write/list/read
├── mcp/McpClient.kt            Streamable HTTP MCP
├── chat/                       ChatRepository, Branch, ChatMessage, ChatImages
├── notes/NotesRepository.kt    tasks/notes, filesDir/notes.json
├── ui/
│   ├── ChatScreen.kt           чат, drawer, вложения, инструменты по категориям
│   ├── NotesScreen.kt          pager «Задачи/Заметки», бургер, корзины, свайпы
│   ├── JarvisScreen.kt         настройки, категории, тема, акценты
│   ├── JarvisNavDrawer.kt      общее меню (как в диалогах) + DrawerContent
│   └── theme/Theme.kt          тёмная/светлая схемы, пресеты акцентов
├── widget/                     TasksWidget (MIUI-стиль), JarvisWidget, refresh-receiver
├── tile/                       JarvisTileService + StartListeningActivity
├── assistant/                  VoiceInteractionService, SessionService, RecognitionService
├── model/                      ModelInstaller (zip/7z), ModelDownloadState
├── metrics/                    MetricsSampler (CPU/RAM/GPU)
└── mic/MicDevices.kt           выбор микрофона
```

---

## 4. Данные и настройки

| Что | Где |
|---|---|
| Настройки | DataStore `jarvis_settings` (`files/datastore/...`) |
| Ветки диалогов | `filesDir/conversations.json` |
| Заметки и задачи | `filesDir/notes.json` |
| Песочница ИИ | `filesDir/sandbox/` |
| Vosk-модели | `filesDir/models/<id>/` (`small-ru-0.22`, `ru-0.42`) |
| Политика инструментов | JSON в настройках (`toolModes`) |
| MCP-серверы | строка URL в настройках (`mcpServers`) |

Ключевые настройки: `apiKey`, `baseUrl`, `model`, `systemPrompt`, `wakeWord`,
`autoOpen`, `openUiOnVoiceCommand`, `speakEnabled`, `voiceName`,
`modelKeepAliveMinutes`, `wakeRmsThreshold`, `mediaButtonAction`,
`modelId`, `inputDeviceKey`, `mcpServers`, `toolModes`, `themeMode`,
`accentDark`, `accentLight`.

---

## 5. Ограничения

- **Android 14/15:** microphone-FGS нельзя стартовать из фона; плитка использует
  невидимую активность-трамплин, остальные поверхности (виджет, уведомление) открывают
  приложение.
- **HyperOS:** душит сервисы; нужны «Автозапуск», «Без ограничений», отключённая
  «Оптимизация MIUI».
- **Иконка:** MIUI всегда применяет свою форму/подложку и кэширует иконки; полностью
  убрать форму нельзя из приложения.
- **Bluetooth-микрофон:** Android не гарантирует `setPreferredDevice`.
- **Vosk:** работает на CPU; GPU не используется.
- **Полная модель:** ~1.2 ГБ RAM, скачивание по файлам (7z целиком может не хватить памяти).
- **Без root:** нет доступа к системным заметкам MIUI и SQLite системы.
- **Часы Redmi Watch 6 Active:** RTOS, сторонние приложения не поддерживаются; микрофон/
  динамик — только через HFP.
- **Самописные инструменты ИИ и Python-песочница** — не реализованы (см. бэклог).

---

## 6. Проверка и отладка

```powershell
# Логи
adb logcat | Select-String "JarvisService|Tool |FATAL"

# Голосовой тест без микрофона (debug)
adb shell am broadcast -p com.example.hellocompose `
  -a com.example.hellocompose.DEBUG_SPEAK --es text "робот который час"

# Настройки (debug)
adb shell am broadcast -p com.example.hellocompose `
  -a com.example.hellocompose.DEBUG_SETTINGS --es apiKey "sk-..."
```

Тесты:

```powershell
.\gradlew.bat testDebugUnitTest      # JVM
.\scripts\test.ps1 -All              # + instrumented на эмуляторе
```

Текущие JVM-тесты: `WakeWordMatcherTest`, `SpeechModelsTest`, `MetricsSamplerTest`,
`AiClientTest`. UI-тесты: `JarvisScreenTest`, `SanityTest`, `VoskWakeWordTest`
(на Xiaomi instrumented-тесты блокируются HyperOS — гонять на эмуляторе).

---

## 7. Что осталось

Формального ТЗ не было — требования собирались по ходу. Актуальный список
«что ещё сделать» и отложенные договорённости — в [`BACKLOG.md`](BACKLOG.md).
