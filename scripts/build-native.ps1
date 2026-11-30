$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$localCargo = Join-Path $projectRoot '.tools\cargo'
if (Test-Path "$localCargo\bin\cargo.exe") {
    $env:CARGO_HOME = $localCargo
    $env:RUSTUP_HOME = Join-Path $projectRoot '.tools\rustup'
    $cargo = "$localCargo\bin\cargo.exe"
} else { $cargo = (Get-Command cargo -ErrorAction Stop).Source }
$sdkRoot = $env:ANDROID_HOME
if (!$sdkRoot) { $sdkRoot = "$env:LOCALAPPDATA\Android\Sdk" }
$ndkRoot = (Get-ChildItem "$sdkRoot\ndk" -Directory | Sort-Object Name -Descending | Select-Object -First 1).FullName
$bin = Join-Path $ndkRoot 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$targets = @(@('aarch64-linux-android','arm64-v8a','aarch64-linux-android26'), @('x86_64-linux-android','x86_64','x86_64-linux-android26'))
Push-Location (Join-Path $projectRoot 'native')
try {
    foreach ($target in $targets) {
        & $cargo build --release --target $target[0] --locked
        if ($LASTEXITCODE) { throw 'Rust compilation failed' }
        $out = Join-Path $projectRoot "app\src\main\jniLibs\$($target[1])"
        New-Item -ItemType Directory -Force $out | Out-Null
        & "$bin\clang++.exe" "--target=$($target[2])" -shared -fPIC -O2 '-Wl,-z,max-page-size=16384' bridge.cpp "target\$($target[0])\release\libqianzong_core.a" -o "$out\libqianzong.so" -llog -ldl -lm -static-libstdc++
        if ($LASTEXITCODE) { throw 'JNI linking failed' }
    }
} finally { Pop-Location }
