param(
    [string]$Serial = "81b6611a7ca5d195"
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
    & gradle testDebugUnitTest assembleDebug --no-daemon --offline
    if ($LASTEXITCODE -ne 0) { throw "Gradle build/test failed" }
} finally {
    Pop-Location
}

$adbArgs = @()
if ($Serial) { $adbArgs += @("-s", $Serial) }

$apkPath = Join-Path $projRoot "app\build\outputs\apk\debug\app-debug.apk"
$binPath = Join-Path $projRoot "native\build\pokestats_reader"
$shPath  = Join-Path $scriptsDir "pokestatsds.sh"

Write-Host "==> 3. Installing APK on RGDS..."
& adb @adbArgs install -r $apkPath
if ($LASTEXITCODE -ne 0) { throw "ADB install failed" }
& adb @adbArgs shell "cmd package set-stopped-state com.rgds.pokestatsds false" | Out-Null

Write-Host "==> 4. Granting MagiskSU root policy to PokeStatsDS UID..."
$uidLine = (& adb @adbArgs shell "dumpsys package com.rgds.pokestatsds | grep -E 'userId=|appId='" | Select-Object -First 1)
if ($uidLine -match "(?:userId|appId)=(\d+)") {
    $appUid = $Matches[1]
    & adb @adbArgs shell "magisk --sqlite 'INSERT OR REPLACE INTO policies (uid, policy, until, logging, notification) VALUES ($appUid, 2, 0, 1, 0);'"
    Write-Host "Granted silent MagiskSU root to uid=$appUid"
}

Write-Host "==> 4b. Ensuring Magisk busybox exists for service.d boot execution..."
& adb @adbArgs shell 'if [ ! -x /data/adb/magisk/busybox ]; then BB=$(ls /data/app/*/com.topjohnwu.magisk*/lib/arm64/libbusybox.so 2>/dev/null | head -n 1); if [ -n $BB ]; then mkdir -p /data/adb/magisk && cp $BB /data/adb/magisk/busybox && chmod 755 /data/adb/magisk/busybox && echo Installed /data/adb/magisk/busybox; fi; fi'

Write-Host "==> 5. Deploying binaries/scripts & restarting PokeStatsHudDaemon..."
& adb @adbArgs shell 'if [ -f /data/local/tmp/pokestatsds.pid ]; then kill -9 $(cat /data/local/tmp/pokestatsds.pid) 2>/dev/null; fi; for p in $(pidof pokestatsds_hud) $(pidof pokestats_reader); do kill -9 $p 2>/dev/null; done; rm -f /data/local/tmp/pokestatsds.log /data/local/tmp/pokestatsds.pid' | Out-Null
& adb @adbArgs push $binPath /data/local/tmp/pokestats_reader
if ($LASTEXITCODE -ne 0) { throw "Push pokestats_reader failed" }
& adb @adbArgs push $shPath /data/adb/service.d/pokestatsds.sh
if ($LASTEXITCODE -ne 0) { throw "Push pokestatsds.sh failed" }

& adb @adbArgs shell "chmod 755 /data/local/tmp/pokestats_reader /data/adb/service.d/pokestatsds.sh && setsid /data/adb/service.d/pokestatsds.sh --restart </dev/null >/dev/null 2>&1"
if ($LASTEXITCODE -ne 0) { throw "Failed to start pokestatsds.sh" }

Start-Sleep -Seconds 4
Write-Host "==> 6. Verifying running processes & log..."
& adb @adbArgs shell "ps -A | grep -E 'pokestats|retroarch' ; echo '---LOG---' ; cat /data/local/tmp/pokestatsds.log 2>/dev/null | tail -n 15"