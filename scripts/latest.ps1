<#
.SYNOPSIS
    Пишет dist/latest.json — манифест автообновления для приложения.

.DESCRIPTION
    Берёт APK из dist/ (по умолчанию самый свежий), считает SHA-256 и размер,
    читает versionCode/versionName из app/build.gradle.kts и кладёт рядом
    latest.json. Приложение скачивает этот файл с GitHub и сравнивает версии.

.EXAMPLE
    .\scripts\latest.ps1
    .\scripts\latest.ps1 -Notes "Автообновление, экран «Обновления»"
#>
param(
    [string]$Apk = "",
    [string]$Notes = "",
    [string]$Branch = "main"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not $Apk) {
    $Apk = Get-ChildItem "dist/Drug-*.apk" |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $Apk -or -not (Test-Path $Apk)) {
    throw "APK не найден. Соберите release: .\gradlew.bat assembleRelease"
}

$gradle = Get-Content "app/build.gradle.kts" -Raw -Encoding UTF8
$codeMatch = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)')
$nameMatch = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"')
if (-not $codeMatch.Success -or -not $nameMatch.Success) {
    throw "В app/build.gradle.kts не найдены versionCode/versionName"
}
$versionCode = [int]$codeMatch.Groups[1].Value
$versionName = $nameMatch.Groups[1].Value

$fileName = Split-Path -Leaf $Apk
if ($fileName -notlike "*$versionName*.apk") {
    Write-Warning "Имя файла $fileName не содержит версию $versionName"
}

$file = Get-Item $Apk
$hash = (Get-FileHash $Apk -Algorithm SHA256).Hash.ToLower()
$url = "https://github.com/otlejal/Drug/raw/$Branch/dist/$fileName"

$payload = [ordered]@{
    versionCode = $versionCode
    versionName = $versionName
    apkUrl      = $url
    sha256      = $hash
    sizeBytes   = $file.Length
    publishedAt = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
    notes       = $Notes
}

$json = $payload | ConvertTo-Json
$target = Join-Path $root "dist/latest.json"
[IO.File]::WriteAllText($target, $json, (New-Object System.Text.UTF8Encoding($false)))

Write-Host "dist/latest.json: $versionName ($versionCode), $([math]::Round($file.Length / 1MB, 1)) МБ" -ForegroundColor Green
Write-Host "url: $url"
Write-Host "sha256: $hash"
