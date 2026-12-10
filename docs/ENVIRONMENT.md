# Окружение

Всё установлено **портативно, без прав администратора** и без Android Studio.
Ниже — что где лежит, как это воспроизвести и что делать, если сломалось.

## Машина

| Параметр | Значение |
|---|---|
| ОС | Windows 11 Pro, build 10.0.26200 |
| CPU | AMD Ryzen 5 8400F |
| RAM | 31.6 ГБ |
| Диск | C: ~487 ГБ свободно |
| GPU | NVIDIA RTX 3080 Ti |
| Виртуализация | Hyper-V включён, **WHPX** доступен (проверено `emulator -accel-check`) |

## Компоненты и пути

| Компонент | Версия | Путь |
|---|---|---|
| JDK | Temurin 17.0.18+8 | `%LOCALAPPDATA%\Android\jdk-17` |
| Android SDK | 35 / build-tools 35.0.0 | `%LOCALAPPDATA%\Android\Sdk` |
| platform-tools | adb 37.0.3 | `…\Sdk\platform-tools` |
| cmdline-tools | latest (sdkmanager, avdmanager) | `…\Sdk\cmdline-tools\latest` |
| emulator | последний стабильный | `…\Sdk\emulator` |
| system image | `android-35;google_apis;x86_64` | `…\Sdk\system-images` |
| Gradle | 8.9 | `%LOCALAPPDATA%\Android\gradle\gradle-8.9` |
| Gradle user home | — | `%LOCALAPPDATA%\Android\gradle-home` |
| Python для Chaquopy | 3.14 | `…\Programs\Python\Python314\python.exe` |
| AVD | Pixel_API35 (Pixel 6) | `%USERPROFILE%\.android\avd\Pixel_API35.avd` |
| Проект | `3.31-drug` | `Documents\AndroidProjects\HelloCompose` · https://github.com/otlejal/Drug |

## Переменные окружения

Прописаны в профиль пользователя (`[Environment]::SetEnvironmentVariable(..., 'User')`)
и в `scripts\env.ps1`:

```
JAVA_HOME        = %LOCALAPPDATA%\Android\jdk-17
ANDROID_HOME     = %LOCALAPPDATA%\Android\Sdk
ANDROID_SDK_ROOT = то же
GRADLE_USER_HOME = %LOCALAPPDATA%\Android\gradle-home
PATH            += jdk\bin; Sdk\platform-tools; Sdk\emulator; Sdk\cmdline-tools\latest\bin; gradle-8.9\bin
```

Новый терминал подхватывает PATH сам. В текущей сессии — `. .\scripts\env.ps1`.

## Как это было установлено (для воспроизведения)

```powershell
# 1. JDK 17 — скопирован из Unity (Temurin 17.0.18), прав администратора не требует
robocopy "C:\Program Files\Unity\Hub\Editor\6000.3.18f1\Editor\Data\PlaybackEngines\AndroidPlayer\OpenJDK" `
         "$env:LOCALAPPDATA\Android\jdk-17" /E

# 2. Лицензии SDK (иначе sdkmanager откажется ставить пакеты)
#    файлы в %LOCALAPPDATA%\Android\Sdk\licenses (android-sdk-license и др.)

# 3. Пакеты SDK
sdkmanager --sdk_root=$env:LOCALAPPDATA\Android\Sdk `
  "platform-tools" "platforms;android-35" "build-tools;35.0.0" `
  "emulator" "system-images;android-35;google_apis;x86_64"

# 4. Gradle 8.9 — portable zip
curl.exe -L -o gradle.zip https://services.gradle.org/distributions/gradle-8.9-bin.zip
Expand-Archive gradle.zip $env:LOCALAPPDATA\Android\gradle

# 5. AVD
'no' | avdmanager create avd -n Pixel_API35 -k "system-images;android-35;google_apis;x86_64" -d pixel_6 --force
```

Альтернатива (если понадобится чистый JDK):
`choco install temurin17 -y` — требует админских прав.

## Проверка, что всё живо

```powershell
. .\scripts\env.ps1
java -version                          # openjdk 17.0.18
adb version                            # 1.0.41 / 37.0.3
emulator -accel-check                  # WHPX ... is installed and usable
sdkmanager --list_installed            # platform 35, build-tools 35, emulator, image
.\scripts\emulator.ps1                 # должен написать "Emulator ready."
```

## Troubleshooting

### «Организация не разрешает» / серые кнопки в Безопасности Windows
Причина — политика `HKLM\SOFTWARE\Policies\Microsoft\Windows Defender\DisableAntiVirus=1`,
а не MDM. Снимается скриптом (нужен UAC-подтверждение):

```powershell
..\fix-windows-security.ps1     # из папки AndroidProjects
```

После — перезагрузка. Проверка: `Get-MpComputerStatus | select AntivirusEnabled,
RealTimeProtectionEnabled` должно быть `True, True`.

### Эмулятор не стартует
1. `emulator -accel-check` → должно быть WHPX.
2. Если «AVD already running»: `adb devices`, при зависании — `adb kill-server`,
   затем `scripts\emulator.ps1 -Stop`.
3. Холодная перезагрузка: `scripts\emulator.ps1 -ColdBoot`.
4. Лог: `%USERPROFILE%\.android\avd\Pixel_API35.avd\*.log`.

### Chaquopy: Python или state lock

- `findDebugPythonCommand` ищет Python 3.14 (`py -3.14`, затем `python`).
  Версия major.minor должна совпадать с `chaquopy.defaultConfig.version`.
- При `org.gradle.parallel=true` AGP 8.7 + Chaquopy 17.2 падают с
  «Current thread does not hold the state lock». В проекте параллельная
  сборка выключена; не включайте её обратно без проверки.

### `aapt2`/NDK падают на пути
Путь проекта содержит кириллицу или пробелы. Перенеси в ASCII-путь.

### Gradle падает на `BuildConfig`
В AGP 8 генерация `BuildConfig` выключена по умолчанию. В `app/build.gradle.kts`:
`buildFeatures { buildConfig = true }`.

### `sdkmanager` требует лицензию
Файлы лицензий в `…\Sdk\licenses`. Если пакет новый — `sdkmanager --licenses`
и подтвердить `y` (в PowerShell пайп не работает; используй `cmd /c`).

### Скачивание из браузера блокируется
Не качай SDK вручную. Всё ставится через `sdkmanager`, браузер не нужен.

## Подключённые устройства

| Устройство | Serial | Параметры | Примечание |
|---|---|---|---|
| Эмулятор `Pixel_API35` | `emulator-5554` | API 35, x86_64 | создаётся `scripts\emulator.ps1` |
| Xiaomi `2412DPC0AG` | `BUMZZ5FQ9PN7WWZP` | Android 15, HyperOS 2.0, arm64-v8a, 1220×2712 @520dpi | нужен `adb_install_need_confirm=0`, см. `docs/DEBUGGING.md` |

При нескольких устройствах задавай цель явно: `adb -s <serial> …` или
`$env:ANDROID_SERIAL`.

## Автообновление

`dist/latest.json` создаётся `scripts\latest.ps1` после release:

```powershell
.\scripts\latest.ps1 -Notes "Что нового"
```

Скрипт читает `versionCode`/`versionName` из `app/build.gradle.kts`, считает
SHA-256 и размер APK. Приложение запрашивает
`https://api.github.com/repos/otlejal/Drug/contents/dist/latest.json?ref=main`
(с резервной raw-ссылкой, если API недоступен или исчерпан лимит),
сравнивает `versionCode` и качает APK только с GitHub по HTTPS.

## Чего сознательно нет

- **Android Studio** — не нужна для CLI-сборки. Если понадобится интерактивный
  отладчик: `winget install --id Google.AndroidStudio -e`, затем указать
  существующий SDK (`%LOCALAPPDATA%\Android\Sdk`) и JDK 17, **не** давать скачивать свой.
- **NDK** — только если появится нативный C/C++. Сейчас не подключён.
- **CI** — пока локально; при желании переносится на GitHub Actions.
