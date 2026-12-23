# Тесты

Два уровня: быстрые JVM-тесты и instrumented/Compose-тесты на эмуляторе.

## Уровни

| Уровень | Где | Скорость | Что проверяет |
|---|---|---|---|
| **JVM (unit)** | `app/src/test/java/…` | секунды | логику без Android: промпты, цикл агента, парсинг, планировщики, HTML, документы |
| **Instrumented** | `app/src/androidTest/java/…` | ~1 мин | реальный Compose-UI и Vosk на эмуляторе |

Текущее состояние: **356 JVM-тестов, 0 падений** и **69 instrumented-тестов, 0 падений**
на эмуляторе `Pixel_API35`. На Xiaomi/HyperOS instrumented-тесты блокируются системой —
гонять на эмуляторе.

Движок `voice/` проверяется вручную на эмуляторе: установка из приложения,
скачивание модели Piper, синтез через `TextToSpeech`, удаление голоса.

## JVM-тесты

| Файл | Тестов | Что покрывает |
|---|---:|---|
| `wake/WakeWordMatcherTest` | 17 | кодовое слово: регистр, пунктуация, «ё», ослышки, латиница, многословные фразы, склейка коротких слов, пропуск слова, ложные срабатывания |
| `wake/WakeWordTrackerTest` | 10 | пауза между сегментами Vosk, окно 3 с, порядок слов, сброс, пустой final |
| `ai/AiClientTest` | 14 | OpenAI-совместимый ответ, SSE-стриминг, tool_calls, ошибки HTTP, отсутствие ключа, Anthropic `/v1/messages`, tool_use и SSE, ретраи 429/503 |
| `ai/AgentRunnerTest` | 8 | вызов инструмента, финальный отчёт при бюджете, отмена HTTP, память и правила в промпте, два `tool_calls` из одного ответа, белый список подзадачи, usage и время генерации |
| `ai/AgentBudgetTest` | 3 | 0 и отрицательные значения = без ограничения, ограничение диапазонов шагов/секунд/вызовов |
| `ai/AgentPromptTest` | 3 | профиль поведения, примеры, порядок слоёв промпта |
| `ai/AgentTraceTest` | 2 | накопление стрима и очистка после финала |
| `chat/HtmlArtifactsTest` | 10 | маркеры HTML и `expand`, старые метки, запрет небезопасных путей, CSP, санитайзер, тема |
| `data/AgentProfileTest` | 4 | значения по умолчанию, JSON, миграция, настройки |
| `data/ProviderTest` | 7 | JSON провайдеров, миграция legacy, выбор модели ветки, цены, пресеты |
| `documents/DocumentTextTest` | 4 | UTF-8, UTF-16, CP1251, очистка и обрезка текста |
| `mcp/McpClientTest` | 3 | discovery, вызов инструмента, ошибка сервера |
| `metrics/MetricsSamplerTest` | 7 | CPU/RAM/GPU-парсинг, проценты, мусор |
| `reminders/ReminderScheduleTest` | 6 | ежедневные, будни, свои дни, интервал, перенос после «Готово» |
| `runs/RunRecordTest` | 4 | стоимость по тарифу, тариф модели из запуска, отсутствие usage, подсчёт шагов |
| `runs/RunStatsTest` | 5 | доля успеха, ошибки/лимиты/остановки, топ падающих инструментов, группировка ошибок, пустой журнал |
| `schedule/ScheduleTimeTest` | 5 | следующий запуск, будни, свои дни, описание |
| `skills/FetchUrlSkillTest` | 3 | извлечение текста, блокировка локальных адресов, схемы |
| `skills/ScheduleSkillsTest` | 3 | разбор времени, повторов и дней |
| `skills/WebSearchSkillTest` | 2 | DuckDuckGo-редирект и сниппеты, фильтр приватных ссылок |
| `speech/SpeechModelsTest` | 5 | каталог моделей, уникальность id, HTTPS, fallback |
| `speech/SpeechTextTest` | 5 | очистка Markdown и кода для озвучки, таблицы, обрезка |
| `speech/BargeInTest` | 8 | стоп-слова (в фразе, пунктуация, кастомный список, fallback), грамматика Vosk с `[unk]`, гейт громкости: удержание и сброс |
| `speech/VoiceActivityDetectorTest` | 7 | тишина, старт речи, гистерезис, удержание, адаптация шумового пола, сброс |
| `speech/SpeechDictionaryTest` | 6 | форматы `=`, `=>`, `->`, `→`, комментарии, границы слов, многословные фразы, длинные правила первыми |
| `speech/SpeechChunksTest` | 6 | предложения, слияние коротких, длинное предложение без потери слов, лимит |
| `speech/RecognitionMetricsTest` | 8 | WER (замена, вставка, пустая ссылка), полнота по ключевым фразам, missing, расстояние Левенштейна |
| `speech/VoiceCatalogTest` | 6 | порядок движков (по умолчанию первым, затем алфавит), неизвестный движок, подписи голосов, пометка «сеть», пустой язык, настройка `ttsEngine` |
| `update/DownloadResumeTest` | 5 | докачка: старт с нуля, продолжение с `.part`, готовый файл, битый слишком длинный `.part`, проценты с учётом уже скачанного |
| `prompts/PromptPresetCodecTest` | 9 | JSON-круговорот, смайлик по умолчанию, пропуск пустых, fallback названия, битый JSON, встроенные пресеты, приоритет ветки/основного/глобального промпта |
| `chat/BranchTitlerTest` | 4 | чистка темы: кавычки, «Тема:», первая строка, лимит слов и символов |
| `chat/HistorySearchTest` | 12 | точное совпадение, синонимы, стемминг, фраза, лимит, релевантность, опечатка, словоформы, полная близость и отказ для несвязанного текста |
| `chat/MessageMetaTest` | 6 | время сегодня/вчера/раньше, полная строка с токенами и ток/с, без usage, без времени генерации, тысячи |
| `skills/DateTimeParsingTest` | 6 | epoch, ISO со смещением, дата/время, срок до конца дня |
| `proactive/ProactiveTimeTest` | 4 | следующее время сводки и границы дня |
| `proactive/ProactiveSummaryTest` | 7 | просроченные/сегодняшние задачи и напоминания, пустая сводка, предложения действий |
| `triggers/QuietHoursTest` | 5 | интервал через полночь, дневной интервал, одинаковые границы, выключение |
| `triggers/TriggerRulesTest` | 5 | просроченные задачи, сортировка, событие в окне 15 минут, смена ключа, места в радиусе |
| `triggers/GeoDistanceTest` | 3 | нулевое расстояние, градус широты, симметрия |
| `triggers/BluetoothTriggerRulesTest` | 7 | фильтр имени, включение правил, кулдауны, тихие часы, «в машине» |
| `memory/FactAutoCaptureTest` | 9 | разбор JSON и списка, секреты, дедуп, MockWebServer-запрос |
| `runs/PendingRunTest` | 4 | снимок запуска, шаги, null-ветка, битый JSON |
| `proactive/EveningSummaryTest` | 4 | остаток, просрочка, планы на завтра, пустой день, предложения |
| `memory/EntityRepositoryTest` | 7 | сущности, обновление, связи, удаление, промпт, JSON, tools |
| `ssh/SshServerTest` | 9 | валидация, адрес, шифрование секретов в JSON, битые записи |
| `ssh/SshFormatTest` | 6 | усечение вывода, формат результата, SHA-256 отпечатка |
| `ssh/SshClientIntegrationTest` | 5 | живой SSH-сервер: команда, код выхода, пароль, SFTP, пути |
| `skills/FetchUrlGuardTest` | 3 | SSRF: loopback, частные IPv4/IPv6, CGNAT, публичные адреса |
| `phone/PhoneFilesPathTest` | 3 | нормализация путей, запрет `..`, склейка путей |
| `backup/BackupCryptoTest` | 5 | шифрование/расшифровка, неверный пароль, повреждение, соль |
| `security/SecretRedactorTest` | 5 | ключи, пароли, JWT, приватные ключи, обычный текст |
| `ai/ToolPolicyTest` | 3 | MCP `ask`, явные режимы, загрузка сохранённых |
| `ai/ToolBatchTest` | 5 | параллельное выполнение, порядок, одиночный вызов и правила допустимости |
| `ui/theme/AccentColorsTest` | 3 | HEX `#RRGGBB`, отказ для неверных значений, валидность пресетов |
| `customtools/CustomToolTest` | 9 | разбор и лимиты рецепта, запрет локального URL, шаблоны, JSON, занятые имена |
| `skills/SubagentToolsTest` | 4 | белый список чтения, пересечение запрошенных инструментов, запрет вложенности |
| `skills/CommunicationRoutesTest` | 5 | номер/имя, нормализация, tel/sms URI, совпадение по номеру, конец события |
| `backup/BackupManagerTest` | 6 | разбор бэкапа, версия, обязательные секции, счётчики, пустой бэкап |
| `update/UpdateInfoTest` | 9 | разбор манифеста, HTTPS и хосты GitHub, SHA-256, лимит размера, сравнение версий, JSON туда-обратно |
| `update/UpdateCheckerTest` | 7 | MockWebServer: манифест, резервная raw-ссылка, 404, битый JSON, скачивание с проверкой SHA-256, удаление при расхождении, запрет чужого URL |
| **Итого** | **284** | |

Вспомогательный файл `ai/FakeRepository.kt` — фейковый источник настроек для
`AgentRunnerTest`.

## Instrumented-тесты

| Файл | Что проверяет |
|---|---|
| `ChatUiTest` | ветка с HTML-карточкой, «Развернуть», авторазворот по `show_html(expand=true)` и черновик сообщения; метаданные ответа `142 ток · 8,4 с · 17 ток/с` и скриншот для сверки с макетом |
| `SchedulesScreenTest` | расписание в списке, время/повтор, диалог создания |
| `RunsScreenTest` | запись запуска, раскрытие ответа, диалог очистки журнала |
| `JarvisDrawerTest` | пункты меню, ветки, фильтр поиска, «Новая ветка» |
| `JarvisScreenTest` | заголовок, состояние прослушивания, метрики, переключатель, список моделей, ошибка, последний ответ, предупреждение о плохой фразе; «Проверить ИИ» только на странице «ИИ»; триггеры и тихие часы; настройки безопасности, FLAG_SECURE, проактивность и вечерний дайджест, поведение, шифрованный бэкап, тема виджета, сущности памяти, свой HEX-акцент, «Мои инструменты» и Python с тумблерами прав и полями лимитов; скриншот настроек по макету |
| `PythonSandboxTest` | `print(2+2)`, ошибка Python, блокировка `socket`/`os.system`, разрешение сети и процессов по флагам, повторная блокировка, настраиваемые лимиты кода и вывода, остановка бесконечного цикла по таймауту |
| `CustomToolStoreTest` | сохранение рецепта, шаг `add_note`, отказ для занятых имён, удаление |
| `OnboardingScreenTest` | на первом экране есть провайдеры и кнопка «Загрузить модели» |
| `TriggersScreenTest` | отдельная страница: правила, GPS, Bluetooth и «В машине», места |
| `BluetoothTriggerTest` | уведомление «Вы в машине» и запись в журнал; тихие часы подавляют |
| `SshScreenTest` | страница SSH, диалог добавления, переключение на ключ |
| `SshStoreTest` | секреты в `ssh_servers.json` зашифрованы, отпечаток ключа сохраняется |
| `SshRuntimeTest` | JSch и BouncyCastle Ed25519/X25519 загружаются на Android; отказ без краха |
| `SshSkillLiveTest` | живой `ssh_exec` против внешнего сервера (включается флагами) |
| `FilesScreenTest` | экран «Файлы»: песочница, размеры, доступ к папке телефона |
| `UpdatesScreenTest` | экран «Обновления»: текущая версия, кнопка проверки, скачивание, установка и карточка разрешения |
| `SandboxTest` | повторная запись создаёт `имя (2).txt`, старый файл не теряется |
| `PhoneFilesLiveTest` | запись/чтение/удаление в выданном доступе через PhoneFiles и skills |
| `ModelResumeTest` | докачка модели: `.part` + `Range: bytes=N-` |
| `NotesEditTest` | долгий тап по задаче и заметке открывает редактирование текста |
| `SettingsAutoSaveTest` | смена кодового слова сохраняется сама, без кнопки «Сохранить» |
| `WakeWordPipelineTest` | Vosk + трекер на реальной модели: «джарвис», «ух ты ж» слитно и с паузами (`ух` → `ты ж`) |
| `SanityTest` | instrumentation вообще запускается (без Activity) |
| `VoskWakeWordTest` | офлайн-распознавание «джарвис» на реальной модели без грамматики |
| `RecognitionMetricsTest` | WER и полнота по ключевым сущностям на реальных WAV: «джарвис», «ух ты ж» |

## Запуск

```powershell
. .\scripts\env.ps1
.\scripts\test.ps1            # только JVM
.\scripts\test.ps1 -All       # JVM + UI на эмуляторе Pixel_API35
```

Или напрямую:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
```

Один тест:

```powershell
.\gradlew.bat testDebugUnitTest --tests "com.example.hellocompose.ai.AgentRunnerTest"
```

Живой SSH-тест (нужен доступный сервер; на эмуляторе хост — `10.0.2.2`):

```powershell
.\gradlew.bat connectedDebugAndroidTest `
  "-Pandroid.testInstrumentationRunnerArguments.class=com.example.hellocompose.SshSkillLiveTest" `
  "-Pandroid.testInstrumentationRunnerArguments.sshHost=10.0.2.2" `
  "-Pandroid.testInstrumentationRunnerArguments.sshPort=2222" `
  "-Pandroid.testInstrumentationRunnerArguments.sshUser=test" `
  "-Pandroid.testInstrumentationRunnerArguments.sshPassword=test"
```

Без флагов `SshSkillLiveTest` ничего не делает, поэтому обычный прогон не зависит
от внешнего сервера.

Живые тесты файлов телефона: выдайте доступ в приложении (Настройки → Безопасность)
и запустите на установленном приложении:

```powershell
# эмулятор: включить «Все файлы» без ручного экрана
adb shell appops set com.example.hellocompose MANAGE_EXTERNAL_STORAGE allow
adb shell am instrument -w `
  -e class com.example.hellocompose.PhoneFilesLiveTest `
  com.example.hellocompose.test/androidx.test.runner.AndroidJUnitRunner
```

С SAF-папкой тот же тест работает без `appops`: выберите папку в настройках и
запустите instrumentation вручную (обычный `connectedDebugAndroidTest`
переустанавливает приложение и стирает выданный доступ).

Отчёты:
- JVM: `app\build\reports\tests\testDebugUnitTest\index.html`
- UI: `app\build\reports\androidTest\connected\debug\index.html`
- сырые XML: `app\build\test-results\…`, `app\build\outputs\androidTest-results\…`

## Как писать

### Unit-тест

- тестируй чистый Kotlin без `Context` и Android-фреймворка;
- состояние читай через `StateFlow.value`;
- сеть — только `MockWebServer`, без реальных запросов;
- для корутин — `kotlinx-coroutines-test` (`runTest`);
- планировщики времени проверяй на фиксированном `now`, а не на текущих часах.

Пример:

```kotlin
@Test
fun dailyReturnsTomorrowIfTimeHasPassed() {
    val next = ReminderSchedule.nextAfter(now, reminder)
    assertEquals(expected, next)
}
```

### Compose-тест

```kotlin
@get:Rule val rule = createComposeRule()

@Test
fun showsContent() {
    rule.setContent { MaterialTheme { MyScreen(fakeState) } }
    rule.onNodeWithText("Текст").assertIsDisplayed()
    rule.onNodeWithTag("submit").performClick()
}
```

Правила:
- передавай в composable явное состояние, не полагайся на DI из Activity;
- ищи по тексту или `testTag`;
- не используй `Thread.sleep` — Compose сам синхронизируется с кадрами;
- один тест = один сценарий.

## Что считать плохим тестом

- зависит от порядка запуска и общего состояния;
- ждёт реальную сеть или реальный API-ключ;
- проверяет реализацию, а не поведение;
- падает «иногда» — такой тест хуже отсутствующего;
- для проверки TTS/микрофона требует живого человека без явной пометки.

## Instrumented-тесты на Xiaomi / HyperOS

Симптом: Gradle пишет `Starting N tests`, потом висит на `Tests 0/N completed`,
на телефоне — лончер. В `logcat`:

```
E ActivityTaskManager: Abort background activity starts from <uid>
I ActivityTaskManager: START ... cmp=com.example.hellocompose/.MainActivity ... result code=102
```

Причина: HyperOS запрещает приложению старт активности из фона, а instrumentation
перезапускает процесс без видимой активности. Это не баг тестов и не баг кода.

Варианты:

1. **Отключить «Оптимизацию MIUI»** — *Настройки → Дополнительные настройки →
   Для разработчиков → Оптимизация MIUI* = выкл., перезагрузка.
2. **Разрешить автозапуск** приложения.
3. **Оставить UI-тесты на эмуляторе** (по умолчанию так и есть):
   `.\scripts\test.ps1 -All` без `-Serial` гоняет их на `Pixel_API35`.
   На телефоне проверяй вручную через `adb shell input tap`, скриншоты и `logcat`
   (см. [`DEBUGGING.md`](DEBUGGING.md)).

Проверка, что instrumentation в принципе жива: `SanityTest` должен пройти за
миллисекунды.

## Ручная проверка новых инструментов

Новый инструмент или изменённый промпт проверяй **в новой ветке чата**, а не в
старой. В длинной ветке модель видит предыдущие ответы «уже проверял» и может
вообще не вызвать инструмент. Порядок:

1. Установить APK и перезапустить приложение.
2. Создать новую ветку («＋ Новая ветка»).
3. Сформулировать запрос явно: «вызови `search_contacts` с query=…».
4. Проверить трассу «Использовано N шагов» и `logcat -s AgentRunner`.
5. Только после этого делать вывод о работе инструмента.

Для инструментов, которым нужны разрешения, сначала выдать их в настройках
«Агент» и проверить, что системный диалог действительно появился.

## Перед коммитом

```powershell
.\scripts\test.ps1 -All
# ожидаемо: ALL GREEN, unit tests=332 failures=0
```

Если менялись только доки или ресурсы — достаточно `testDebugUnitTest`, но перед
релизом всё равно прогнать `assembleRelease` и установку на устройство.
