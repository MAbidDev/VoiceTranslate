<#
.SYNOPSIS
    Cross-compiles dkaraush/tinyasr (TelegramMessenger/TinyASR) as static Android libraries
    (libtinyasr.a) for arm64-v8a and armeabi-v7a and copies them into app/src/main/jniLibs/.

.REQUIREMENTS
    - Rust + Cargo (https://rustup.rs)
    - cargo-ndk (`cargo install cargo-ndk`)
    - Android NDK (set ANDROID_NDK_HOME or install via Android Studio SDK Manager)
#>

$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $PSScriptRoot
$BuildDir = Join-Path $RootDir "third_party\tinyasr"
$JniLibsDir = Join-Path $RootDir "app\src\main\jniLibs"

if (-not (Get-Command cargo -ErrorAction SilentlyContinue)) {
    throw "Rust/Cargo not found. Install from https://rustup.rs"
}
if (-not (Get-Command cargo-ndk -ErrorAction SilentlyContinue)) {
    Write-Host "Installing cargo-ndk..."
    cargo install cargo-ndk
}

Write-Host "Adding Android Rust targets..."
rustup target add aarch64-linux-android armv7-linux-androideabi

if (-not (Test-Path $BuildDir)) {
    Write-Host "Cloning https://github.com/dkaraush/tinyasr.git..."
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $BuildDir) | Out-Null
    git clone --depth 1 https://github.com/dkaraush/tinyasr.git $BuildDir
} else {
    Write-Host "Updating existing tinyasr clone..."
    git -C $BuildDir pull --ff-only
}

Push-Location $BuildDir
try {
    Write-Host "Building libtinyasr.a for arm64-v8a and armeabi-v7a..."
    cargo ndk -t arm64-v8a -t armeabi-v7a --platform 26 build --release --features c-api

    $Arm64Out = Join-Path $JniLibsDir "arm64-v8a"
    $ArmV7Out = Join-Path $JniLibsDir "armeabi-v7a"
    New-Item -ItemType Directory -Force -Path $Arm64Out, $ArmV7Out | Out-Null

    Copy-Item "target\aarch64-linux-android\release\libtinyasr.a" (Join-Path $Arm64Out "libtinyasr.a") -Force
    Copy-Item "target\armv7-linux-androideabi\release\libtinyasr.a" (Join-Path $ArmV7Out "libtinyasr.a") -Force
    Copy-Item "include\tinyasr.h" (Join-Path $RootDir "app\src\main\cpp\include\tinyasr.h") -Force

    Write-Host "Done! libtinyasr.a placed in app/src/main/jniLibs/arm64-v8a and armeabi-v7a."
} finally {
    Pop-Location
}
