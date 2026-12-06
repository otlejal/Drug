# Shared environment for all scripts in this repo.
# Dot-source it:  . "$PSScriptRoot\env.ps1"

$AndroidRoot = Join-Path $env:LOCALAPPDATA 'Android'

$env:JAVA_HOME        = Join-Path $AndroidRoot 'jdk-17'
$env:ANDROID_HOME     = Join-Path $AndroidRoot 'Sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:GRADLE_USER_HOME = Join-Path $AndroidRoot 'gradle-home'

$gradleBin = Join-Path $AndroidRoot 'gradle\gradle-8.9\bin'
$paths = @(
    (Join-Path $env:JAVA_HOME 'bin'),
    (Join-Path $env:ANDROID_HOME 'platform-tools'),
    (Join-Path $env:ANDROID_HOME 'emulator'),
    (Join-Path $env:ANDROID_HOME 'cmdline-tools\latest\bin'),
    $gradleBin
)
$env:PATH = (($paths + @($env:PATH)) -join ';')

$env:ADB      = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
$env:EMULATOR = Join-Path $env:ANDROID_HOME 'emulator\emulator.exe'
$env:AVD_NAME = 'Pixel_API35'

function Assert-Toolchain {
    foreach ($p in @($env:JAVA_HOME, $env:ANDROID_HOME)) {
        if (-not (Test-Path $p)) {
            throw "Toolchain component missing: $p. See docs/ENVIRONMENT.md"
        }
    }
    if (-not (Test-Path (Join-Path $env:ANDROID_HOME 'platforms\android-35'))) {
        throw "Android platform 35 is missing. Run: sdkmanager `"platforms;android-35`""
    }
}
