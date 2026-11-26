$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$srcFile = Join-Path $scriptDir "pokestats_reader.c"
$buildDir = Join-Path $scriptDir "build"
$outFile = Join-Path $buildDir "pokestats_reader"

$ndkRoot = $env:ANDROID_NDK_HOME
if (-not $ndkRoot) {
    $sdkRoot = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA "Android\Sdk" }
    $ndkBase = Join-Path $sdkRoot "ndk"
    if (Test-Path $ndkBase) {
        $latestNdk = Get-ChildItem -Directory $ndkBase | Sort-Object Name -Descending | Select-Object -First 1
        if ($latestNdk) {
            $ndkRoot = $latestNdk.FullName
        }
    }
}

if (-not $ndkRoot -or -not (Test-Path $ndkRoot)) {
    throw "Android NDK not found. Set ANDROID_NDK_HOME or install NDK under $env:LOCALAPPDATA\Android\Sdk\ndk."
}

$clang = Join-Path $ndkRoot "toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android34-clang.cmd"
if (-not (Test-Path $clang)) {
    throw "ARM64 NDK clang not found at: $clang"
}

if (-not (Test-Path $buildDir)) {
    New-Item -ItemType Directory -Force -Path $buildDir | Out-Null
}

Write-Host "Compiling pokestats_reader (aarch64 API 34) using $clang..."
& $clang -O2 -Wall -Wextra -Werror -fPIE -pie -o $outFile $srcFile
if ($LASTEXITCODE -ne 0) {
    throw "Compilation failed with exit code $LASTEXITCODE"
}

$info = Get-Item $outFile
Write-Host "Build succeeded: $($info.FullName) ($($info.Length) bytes)"

$jniDir = Join-Path (Split-Path -Parent $scriptDir) "app\src\main\jniLibs\arm64-v8a"
if (-not (Test-Path $jniDir)) {
    New-Item -ItemType Directory -Force -Path $jniDir | Out-Null
}
$jniOut = Join-Path $jniDir "libpokestats_reader.so"
Copy-Item -Force $outFile $jniOut
Write-Host "Copied native helper to $jniOut"