$ErrorActionPreference = "Stop"
$proj = $PSScriptRoot
$tc = "C:\Users\haman\.gemini\antigravity\scratch\.toolchain"

$jdk = Get-ChildItem "$tc\jdk" -Directory | Select-Object -First 1 -ExpandProperty FullName
$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = "$tc\android-sdk"
$env:ANDROID_SDK_ROOT = "$tc\android-sdk"
$gradle = Get-ChildItem "$tc\gradle" -Directory | Select-Object -First 1 -ExpandProperty FullName
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$gradle\bin;$env:Path"

Set-Location $proj
gradle assembleDebug --no-daemon
if ($LASTEXITCODE -ne 0) { throw "Build failed" }

$apk = "$proj\app\build\outputs\apk\debug\app-debug.apk"
Write-Host "APK built successfully: $apk" -ForegroundColor Green
