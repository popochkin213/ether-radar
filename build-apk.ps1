$ErrorActionPreference = "Stop"

# AGP на Windows не любит кириллицу в пути, поэтому собираем в ASCII-каталоге.
$src = $PSScriptRoot
$stage = "C:\Android\ether-build"
$env:ANDROID_HOME = "C:\Android\Sdk"
$env:ANDROID_SDK_ROOT = "C:\Android\Sdk"
$gradle = "C:\Android\gradle-8.9\bin\gradle.bat"

if (-not (Test-Path $gradle)) {
    Write-Error "Gradle 8.9 не найден: $gradle"
}

Write-Host "[*] staging -> $stage"
robocopy $src $stage /E /XD build .gradle .idea /XF local.properties EtherRadar-v1.0.apk | Out-Null
"sdk.dir=C\:\\Android\\Sdk" | Set-Content -Path (Join-Path $stage "local.properties")

Push-Location $stage
try {
    & $gradle :app:assembleDebug :wear:assembleDebug --no-daemon
    if ($LASTEXITCODE -ne 0) {
        throw "Сборка упала с кодом $LASTEXITCODE"
    }
} finally {
    Pop-Location
}

$built = Join-Path $stage "app\build\outputs\apk\debug\app-debug.apk"
$target = Join-Path $src "EtherRadar-v1.0.apk"
Copy-Item $built $target -Force

$wearBuilt = Join-Path $stage "wear\build\outputs\apk\debug\wear-debug.apk"
$wearTarget = Join-Path $src "EtherWear-v1.0.apk"
if (Test-Path $wearBuilt) {
    Copy-Item $wearBuilt $wearTarget -Force
}

Write-Host ""
Write-Host "[+] APK: $target" -ForegroundColor Green
if (Test-Path $wearTarget) {
    Write-Host "[+] Wear APK: $wearTarget" -ForegroundColor Green
}
Write-Host "    adb install -r `"$target`""
