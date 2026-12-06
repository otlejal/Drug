param(
    [string]$Serial,
    [switch]$TestApk,
    [switch]$Release
)

. "$PSScriptRoot\env.ps1"
Assert-Toolchain

if ($Serial) { $env:ANDROID_SERIAL = $Serial }

$serial = $env:ANDROID_SERIAL
if (-not $serial) {
    $serial = (& $env:ADB devices | Select-String '\sdevice$' | ForEach-Object { ($_ -split '\s+')[0] } | Select-Object -First 1)
}
if (-not $serial) { throw 'No connected device. Start emulator or connect phone.' }
Write-Host "Device: $serial" -ForegroundColor Yellow

# MIUI/HyperOS blocks adb installs until this is off (see docs/DEBUGGING.md)
& $env:ADB -s $serial shell settings put --user 0 secure adb_install_need_confirm 0 2>$null | Out-Null

$root = Split-Path $PSScriptRoot -Parent
$apk = if ($TestApk) {
    Join-Path $root 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk'
} elseif ($Release) {
    Join-Path $root 'app\build\outputs\apk\release\app-release-unsigned.apk'
} else {
    Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
}

if (-not (Test-Path $apk)) {
    throw "APK not found: $apk. Build it first: .\scripts\build.ps1"
}

Write-Host "Installing $apk"
# --user 0 and -t are required on HyperOS, otherwise INSTALL_FAILED_USER_RESTRICTED
& $env:ADB -s $serial install -r -t --user 0 --no-streaming $apk

if ($LASTEXITCODE -ne 0) { throw 'Install failed' }
Write-Host 'Installed.' -ForegroundColor Green

if (-not $TestApk) {
    & $env:ADB -s $serial shell am start -n 'com.example.hellocompose/.MainActivity' | Out-Null
    Write-Host 'Launched com.example.hellocompose/.MainActivity' -ForegroundColor Green
}
