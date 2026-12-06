# Build + launch HelloCompose on the Android emulator (or a connected device).
$ErrorActionPreference = 'Continue'

$jdk    = "$env:LOCALAPPDATA\Android\jdk-17"
$sdk    = "$env:LOCALAPPDATA\Android\Sdk"
$gradle = "$env:LOCALAPPDATA\Android\gradle\gradle-8.9"
$tools  = "$sdk\cmdline-tools\latest\bin"
$adb    = "$sdk\platform-tools\adb.exe"

$env:JAVA_HOME       = $jdk
$env:ANDROID_HOME    = $sdk
$env:ANDROID_SDK_ROOT= $sdk
$env:GRADLE_USER_HOME= "$env:LOCALAPPDATA\Android\gradle-home"
$env:PATH            = "$jdk\bin;$sdk\platform-tools;$sdk\emulator;$tools;$gradle\bin;$env:PATH"

$project = $PSScriptRoot
Set-Location $project

$avdName = 'Pixel_API35'
$appId   = 'com.example.hellocompose'

Write-Host '=== 1/4 build ===' -ForegroundColor Cyan
& ".\gradlew.bat" assembleDebug --console=plain
$apk = "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $apk)) { Write-Host 'BUILD FAILED' -ForegroundColor Red; return }

Write-Host '=== 2/4 emulator ===' -ForegroundColor Cyan
$avds = & "$tools\avdmanager.bat" list avd 2>&1 | Out-String
if ($avds -notmatch [regex]::Escape($avdName)) {
    Write-Host "creating AVD $avdName ..."
    'no' | & "$tools\avdmanager.bat" create avd -n $avdName -k 'system-images;android-35;google_apis;x86_64' -d pixel_6 --force
}

$connected = & $adb devices | Select-String 'emulator-\d+\s+device'
if (-not $connected) {
    Write-Host 'starting emulator ...'
    Start-Process -FilePath "$sdk\emulator\emulator.exe" -ArgumentList @('-avd', $avdName, '-gpu', 'auto')
}

Write-Host 'waiting for boot ...'
& $adb wait-for-device
$deadline = (Get-Date).AddMinutes(6)
do {
    Start-Sleep -Seconds 3
    $boot = (& $adb shell getprop sys.boot_completed 2>$null | Out-String).Trim()
} while ($boot -ne '1' -and (Get-Date) -lt $deadline)

if ($boot -ne '1') { Write-Host 'emulator did not boot in time' -ForegroundColor Red; return }
Write-Host 'device is ready' -ForegroundColor Green

Write-Host '=== 3/4 install apk ===' -ForegroundColor Cyan
& $adb install -r $apk

Write-Host '=== 4/4 launch ===' -ForegroundColor Cyan
& $adb shell am start -n "$appId/.MainActivity"
Write-Host 'Done. Look at the emulator window.' -ForegroundColor Green
