# Тесты

Два уровня, оба обязательны перед «готово».

## Уровни

| Уровень | Где | Скорость | Что проверяет |
|---|---|---|---|
| **JVM (unit)** | `app/src/test/java/…` | секунды | логика: ViewModel, маппинг, валидация |
| **Instrumented** | `app/src/androidTest/java/…` | ~1 мин | реальный UI на эмуляторе, интеграция с Android |

Сейчас покрыто: `CounterViewModel` (3 теста) и `GreetingScreen` (3 UI-теста).

## Запуск

```powershell
. .\scripts\env.ps1
.\scripts\test.ps1            # только JVM (быстро, без устройства)
.\scripts\test.ps1 -All       # JVM + UI на эмуляторе (сам поднимет AVD)
```

Или напрямую:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
```

Отчёты:
- JVM: `app\build\reports\tests\testDebugUnitTest\index.html`
- UI: `app\build\reports\androidTest\connected\debug\index.html`
- сырые XML: `app\build\test-results\…`, `app\build\outputs\androidTest-results\…`

## Как писать

### Unit-тест (логика)

```kotlin
class FeatureViewModelTest {
    @Test fun doesTheThing() {
        val vm = FeatureViewModel()
        vm.doIt()
        assertEquals(expected, vm.state.value)
    }
}
```

Требования:
- тестируй **чистый Kotlin**, без `Context` и Android-фреймворка;
- состояние — `StateFlow`, читай `.value`;
- никаких `Thread.sleep`; для корутин — `kotlinx-coroutines-test` (`runTest`).

### UI-тест (Compose)

```kotlin
@RunWith(AndroidJUnit4::class)
class ScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsContent() {
        rule.setContent { MaterialTheme { MyScreen(fakeState) } }
        rule.onNodeWithText("Текст").assertIsDisplayed()
        rule.onNodeWithText("Кнопка").performClick()
        rule.onNodeWithText("Результат").assertIsDisplayed()
    }
}
```

Правила:
- передавай в composable **явное состояние/ViewModel**, не полагайся на DI из Activity;
- ищи элементы по тексту или `testTag` (`Modifier.testTag("submit")`),
  тогда `onNodeWithTag("submit")`;
- избегай `Thread.sleep` — Compose-тест сам синхронизируется с кадрами;
- один тест = один сценарий, без «заодно проверю ещё три».

## Что считать «плохим» тестом

- зависит от порядка запуска и общего состояния;
- ждёт реальную сеть;
- проверяет реализацию (внутренние методы), а не поведение;
- падает «иногда» — такой тест хуже отсутствующего.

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
   Для разработчиков → Оптимизация MIUI* = выкл., перезагрузка. После этого
   `connectedDebugAndroidTest` работает на телефоне.
2. **Разрешить автозапуск** приложения — *Настройки → Приложения → Hello Compose →
   Автозапуск* = вкл. Помогает не всегда.
3. **Оставить UI-тесты на эмуляторе** (по умолчанию так и есть):
   `.\scripts\test.ps1 -All` без `-Serial` гоняет их на `Pixel_API35`.
   На телефоне проверяй вручную: `.\scripts\install.ps1 -Serial <serial>`,
   затем `adb shell input tap`, скриншот, `logcat` (см. `docs/DEBUGGING.md`).

Проверка, что instrumentation в принципе жива (без активности):
`SanityTest` должен пройти за миллисекунды.

## Перед коммитом

```powershell
.\scripts\test.ps1 -All
# ожидаемо: ALL GREEN, unit tests=N failures=0, instr tests=N failures=0
```
