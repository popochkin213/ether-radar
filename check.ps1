$ErrorActionPreference = "Stop"

# Прогон тестов и lint в ASCII-каталоге (AGP не любит кириллицу в пути).
$src = $PSScriptRoot
$stage = "C:\Android\ether-build"
$env:ANDROID_HOME = "C:\Android\Sdk"
$env:ANDROID_SDK_ROOT = "C:\Android\Sdk"
$gradle = "C:\Android\gradle-8.9\bin\gradle.bat"

Write-Host "[*] staging -> $stage"
robocopy $src $stage /E /XD build .gradle .idea /XF local.properties EtherRadar-v1.0.apk | Out-Null
"sdk.dir=C\:\\Android\\Sdk" | Set-Content -Path (Join-Path $stage "local.properties")

Push-Location $stage
try {
    & $gradle :app:lintDebug :app:testDebugUnitTest --no-daemon
    if ($LASTEXITCODE -ne 0) {
        throw "Проверка упала с кодом $LASTEXITCODE"
    }
} finally {
    Pop-Location
}

Write-Host ""
Write-Host "[+] lint + tests OK" -ForegroundColor Green
Write-Host "    HTML-отчёт тестов: $stage\app\build\reports\tests\testDebugUnitTest\index.html"
Write-Host "    HTML-отчёт lint:   $stage\app\build\reports\lint-results-debug.html"
