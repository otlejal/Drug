param([switch]$Release)

. "$PSScriptRoot\env.ps1"
Assert-Toolchain

$root = Split-Path $PSScriptRoot -Parent
Set-Location $root

$task = if ($Release) { 'assembleRelease' } else { 'assembleDebug' }
& ".\gradlew.bat" $task --console=plain
if ($LASTEXITCODE -ne 0) { throw "Build failed ($task)" }

$apk = if ($Release) {
    "app\build\outputs\apk\release\app-release-unsigned.apk"
} else {
    "app\build\outputs\apk\debug\app-debug.apk"
}
if (Test-Path $apk) {
    $f = Get-Item $apk
    Write-Host ("OK  {0}  ({1:N1} MB)" -f $f.FullName, ($f.Length / 1MB))
} else {
    Write-Warning "APK not found at $apk"
}
