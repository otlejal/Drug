param(
    [switch]$All,       # also run instrumented tests on emulator/device
    [switch]$NoReport,
    [string]$Serial     # target a specific device, e.g. BUMZZ5FQ9PN7WWZP
)

. "$PSScriptRoot\env.ps1"
Assert-Toolchain

if ($Serial) {
    $env:ANDROID_SERIAL = $Serial
    Write-Host "Targeting device: $Serial" -ForegroundColor Yellow
}

$root = Split-Path $PSScriptRoot -Parent
Set-Location $root

Write-Host '=== JVM unit tests ===' -ForegroundColor Cyan
& ".\gradlew.bat" testDebugUnitTest --console=plain
$unitFailed = ($LASTEXITCODE -ne 0)

$connectedFailed = $false
if ($All) {
    if (-not (& $env:ADB devices | Select-String '\sdevice$')) {
        Write-Host 'No device/emulator. Starting AVD...' -ForegroundColor Yellow
        & "$PSScriptRoot\emulator.ps1"
    }
    Write-Host '=== Instrumented tests (device) ===' -ForegroundColor Cyan
    & ".\gradlew.bat" connectedDebugAndroidTest --console=plain
    $connectedFailed = ($LASTEXITCODE -ne 0)
}

if (-not $NoReport) {
    Write-Host '=== Results ===' -ForegroundColor Cyan
    $unitXml = Get-ChildItem 'app\build\test-results\testDebugUnitTest\*.xml' -ErrorAction SilentlyContinue
    foreach ($f in $unitXml) {
        [xml]$d = Get-Content $f.FullName
        "unit  {0}: tests={1} failures={2} errors={3}" -f $d.testsuite.name, $d.testsuite.tests, $d.testsuite.failures, $d.testsuite.errors
    }
    $instXml = Get-ChildItem 'app\build\outputs\androidTest-results' -Recurse -Filter '*.xml' -ErrorAction SilentlyContinue
    foreach ($f in $instXml) {
        [xml]$d = Get-Content $f.FullName
        "instr tests={0} failures={1} errors={2}" -f $d.testsuite.tests, $d.testsuite.failures, $d.testsuite.errors
    }
}

if ($unitFailed -or $connectedFailed) {
    Write-Host 'TESTS FAILED' -ForegroundColor Red
    exit 1
}
Write-Host 'ALL GREEN' -ForegroundColor Green
