param(
    [string]$Serial = ""
)

$ErrorActionPreference = "Stop"

$scriptsDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$projRoot = Split-Path -Parent $scriptsDir

Write-Host "==> 1. Compiling native pokestats_reader (ARM64)..."
& powershell -ExecutionPolicy Bypass -File (Join-Path $projRoot "native\build.ps1")
if ($LASTEXITCODE -ne 0) { throw "Native build failed" }

Write-Host "==> 2. Running unit tests & building APK..."
Push-Location $projRoot
try {
    & gradle testDebugUnitTest assembleDebug --no-daemon
    if ($LASTEXITCODE -ne 0) { throw "Gradle build/test failed" }
} finally {
    Pop-Location
}

$adbArgs = @()
if ($Serial) { $adbArgs += @("-s", $Serial) }

$apkPath = Join-Path $projRoot "app\build\outputs\apk\debug\app-debug.apk"
$binPath = Join-Path $projRoot "native\build\pokestats_reader"
$shPath  = Join-Path $scriptsDir "pokestatsgen3.sh"

Write-Host "==> 3. Installing APK on RGDS..."
& adb @adbArgs install -r -d $apkPath
if ($LASTEXITCODE -ne 0) { throw "ADB install failed" }
& adb @adbArgs shell "cmd package set-stopped-state com.rgds.pokestatsgen3 false" | Out-Null

Write-Host "==> 4. Granting MagiskSU root policy & checking busybox..."
$uidLine = (& adb @adbArgs shell "dumpsys package com.rgds.pokestatsgen3 | grep -E 'userId=|appId='" | Select-Object -First 1)
if ($uidLine -match "(?:userId|appId)=(\d+)") {
    $appUid = $Matches[1]
    & adb @adbArgs shell "magisk --sqlite 'INSERT OR REPLACE INTO policies (uid, policy, until, logging, notification) VALUES ($appUid, 2, 0, 1, 0);'"
    Write-Host "Granted silent MagiskSU root to uid=$appUid"
}
& adb @adbArgs shell 'mkdir -p /data/adb/service.d; if [ ! -x /data/adb/magisk/busybox ]; then BB=$(ls /data/app/*/com.topjohnwu.magisk*/lib/arm64/libbusybox.so 2>/dev/null | head -n 1); if [ -n "$BB" ]; then mkdir -p /data/adb/magisk && cp "$BB" /data/adb/magisk/busybox && chmod 755 /data/adb/magisk/busybox && echo Installed /data/adb/magisk/busybox; fi; fi'

Write-Host "==> 5. Deploying binaries/scripts & restarting PokeStatsHudDaemon..."
& adb @adbArgs shell 'if [ -f /data/local/tmp/pokestatsgen3.pid ]; then kill -9 $(cat /data/local/tmp/pokestatsgen3.pid) 2>/dev/null || true; fi; for p in $(pidof pokestatsgen3_hud 2>/dev/null) $(pidof pokestats_reader 2>/dev/null); do kill -9 "$p" 2>/dev/null || true; done; rm -f /data/local/tmp/pokestatsgen3.log /data/local/tmp/pokestatsgen3.pid /data/local/tmp/pokestatsgen3_show /data/local/tmp/pokestatsgen3_dismissed' | Out-Null
& adb @adbArgs push $binPath /data/local/tmp/pokestats_reader
if ($LASTEXITCODE -ne 0) { throw "Push pokestats_reader failed" }
& adb @adbArgs push $shPath /data/adb/service.d/pokestatsgen3.sh
if ($LASTEXITCODE -ne 0) { throw "Push pokestatsgen3.sh failed" }

& adb @adbArgs shell "chmod 755 /data/local/tmp/pokestats_reader /data/adb/service.d/pokestatsgen3.sh && setsid /data/adb/service.d/pokestatsgen3.sh --restart </dev/null >/dev/null 2>&1"
if ($LASTEXITCODE -ne 0) { throw "Failed to start pokestatsgen3.sh" }

Start-Sleep -Seconds 4
Write-Host "==> 6. Verifying running processes & log..."
& adb @adbArgs shell "ps -A | grep -E 'pokestats|retroarch' ; echo '---LOG---' ; cat /data/local/tmp/pokestatsgen3.log 2>/dev/null | tail -n 15"
