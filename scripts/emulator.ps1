param(
    [switch]$Stop,
    [switch]$ColdBoot,
    [int]$TimeoutSeconds = 360
)

. "$PSScriptRoot\env.ps1"
Assert-Toolchain

$avdmanager = Join-Path $env:ANDROID_HOME 'cmdline-tools\latest\bin\avdmanager.bat'

if ($Stop) {
    & $env:ADB emu kill 2>$null
    Write-Host 'Emulator stop requested.'
    return
}

# create AVD on first use
$avds = & $avdmanager list avd 2>&1 | Out-String
if ($avds -notmatch [regex]::Escape($env:AVD_NAME)) {
    Write-Host "Creating AVD $($env:AVD_NAME)..." -ForegroundColor Yellow
    'no' | & $avdmanager create avd -n $env:AVD_NAME -k 'system-images;android-35;google_apis;x86_64' -d pixel_6 --force
}

$connected = & $env:ADB devices | Select-String 'emulator-\d+\s+device'
if ($connected) {
    Write-Host 'Emulator already running.' -ForegroundColor Green
} else {
    $args = @('-avd', $env:AVD_NAME, '-gpu', 'auto', '-no-boot-anim')
    if ($ColdBoot) { $args += '-no-snapshot-load' }
    Write-Host 'Starting emulator (WHPX acceleration)...'
    Start-Process -FilePath $env:EMULATOR -ArgumentList $args
    & $env:ADB wait-for-device
}

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
do {
    Start-Sleep -Seconds 3
    $boot = (& $env:ADB shell getprop sys.boot_completed 2>$null | Out-String).Trim()
} while ($boot -ne '1' -and (Get-Date) -lt $deadline)

if ($boot -ne '1') { throw "Emulator did not boot within $TimeoutSeconds s" }
Write-Host 'Emulator ready.' -ForegroundColor Green
& $env:ADB devices
