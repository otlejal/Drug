# Дизайн и провайдеры

Ветка `redesign/opencode-mobile`. Визуальный язык взят у
[opencode-mobile](https://github.com/beppe2880/opencode-mobile) (MIT), реализация
своя на Jetpack Compose.

## Токены

`ui/theme/Theme.kt`:

| Токен | Тёмная | Светлая | Где |
|---|---|---|---|
| `bgDeep` | `#080808` | `#FAFAFA` | фон окна |
| `bgBase` | `#161616` | `#FFFFFF` | карточки, top bar, composer |
| `layer01…04` | `#242424…#5C5C5C` | `#FAFAFA…#DBDBDB` | вложенные поверхности |
| `textBase` / `textMuted` / `textFaint` | `#FAFAFA` / `#AEAEAE` / `#808080` | `#161616` / `#5C5C5C` / `#808080` | текст |
| `borderBase` | `#FFFFFF1A` | `#0000001A` | hairline 1dp |
| `bgAccent` | настраивается, по умолчанию `#3B5CF6` | то же | действия, активный выбор |
| `userBubbleBg` | акцент 18% поверх `bgBase` | акцент 12% поверх белого | реплика пользователя |

Правила: карточки без тени, радиус 10dp, граница 1dp; тень только у FAB.
Акцент меняется в «Оформление»; пресеты — `AccentPresets`, первый — синий.

## Типографика

- UI: **Inter** (`inter_regular/medium/semibold.ttf`), body 14sp, метаданные 12sp, подписи 11sp.
- Код, ID моделей, URL: **IBM Plex Mono** (`ibm_plex_mono_regular/medium.ttf`).
- Шрифты в `app/src/main/res/font`, лицензии — в [`NOTICE`](../NOTICE).

## Экраны

- **Чат:** реплика пользователя — акцентный баббл справа; ответ — на всю ширину с подписью «Друг»; инструменты сворачиваются; composer — карточка с границей; под заголовком ветки — чип «Провайдер · Модель».
- **Настройки:** главный экран — поиск и список категорий с иконкой и текущим значением; категория открывается отдельной страницей. Кнопки «Сохранить» нет.
- **Провайдеры:** список карточек, активный отмечен, добавление из пресетов, редактирование, удаление, загрузка моделей.
- **Меню:** единое, с иконками и поиском по веткам.
- **Запуски / Расписание / Заметки:** общий `OcScreenHeader` и токены темы.

## Провайдеры и модели

`data/AiProvider.kt`:

```kotlin
AiProvider(id, name, protocol, baseUrl, apiKey, models: List<AiModel>)
AiModel(id, name, inputPrice, outputPrice) // $ за 1M токенов
```

- `protocol`: `openai` (OpenAI-совместимый, `Authorization: Bearer`) или
  `anthropic` (`x-api-key`, `/v1/messages`).
- В настройках хранится JSON `ai_providers`; API-ключи шифруются Android Keystore
  (`enc:v1:…`, `data/SecretStore.kt`).
- Активная пара — `active_provider_id` + `active_model`; старые поля
  `base_url`/`api_key`/`model` остаются для миграции и синхронизируются.
- Ветка (`Branch.providerId/model`) и расписание (`AgentSchedule.providerId/model`)
  могут переопределять модель. Пустые значения — «как в настройках».
- Журнал запусков хранит провайдера, модель и тариф на момент запуска, поэтому
  историческая стоимость не меняется при редактировании цен.
- Модели можно добавить вручную или загрузить кнопкой «Загрузить модели»
  (`GET /models` для OpenAI, `GET /v1/models` для Anthropic).

## Проверка

- JVM: `testDebugUnitTest` — провайдеры, Anthropic-запросы и стриминг, стоимость.
- Instrumented: `connectedDebugAndroidTest` на эмуляторе `Pixel_API35`.
