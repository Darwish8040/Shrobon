param(
    [string]$NdkPath = $env:ANDROID_NDK_HOME
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $PSScriptRoot
$BridgeRoot = Join-Path $ProjectRoot "native\deepfilter-bridge"
$OutputRoot = Join-Path $ProjectRoot "app\src\main\jniLibs"

if ([string]::IsNullOrWhiteSpace($NdkPath)) {
    if ([string]::IsNullOrWhiteSpace($env:ANDROID_HOME)) {
        throw "Pass -NdkPath or set ANDROID_NDK_HOME/ANDROID_HOME."
    }
    $NdkPath = Join-Path $env:ANDROID_HOME "ndk\26.1.10909125"
}
if (-not (Test-Path -LiteralPath $NdkPath -PathType Container)) {
    throw "Android NDK not found at $NdkPath"
}

$env:ANDROID_NDK_HOME = (Resolve-Path -LiteralPath $NdkPath).Path
rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android
if ($LASTEXITCODE -ne 0) { throw "Could not install Android Rust targets." }
Push-Location $BridgeRoot
try {
    cargo ndk `
        --target armeabi-v7a `
        --target arm64-v8a `
        --target x86 `
        --target x86_64 `
        --platform 24 `
        --output-dir $OutputRoot `
        build --release --locked
    if ($LASTEXITCODE -ne 0) { throw "DeepFilter Android build failed (exit $LASTEXITCODE)." }
} finally {
    Pop-Location
}
