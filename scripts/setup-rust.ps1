$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
New-Item -ItemType Directory -Force (Join-Path $projectRoot '.tools') | Out-Null
$env:CARGO_HOME = Join-Path $projectRoot '.tools\cargo'
$env:RUSTUP_HOME = Join-Path $projectRoot '.tools\rustup'
$installer = Join-Path $projectRoot '.tools\rustup-init.exe'
if (!(Test-Path "$env:CARGO_HOME\bin\rustup.exe")) {
    Invoke-WebRequest 'https://win.rustup.rs/x86_64' -OutFile $installer
    & $installer -y --no-modify-path --profile minimal --default-toolchain 1.100.0 --default-host x86_64-pc-windows-msvc
    if ($LASTEXITCODE) { throw 'Rust installation failed' }
}
& "$env:CARGO_HOME\bin\rustup.exe" target add aarch64-linux-android x86_64-linux-android
if ($LASTEXITCODE) { throw 'Android Rust target installation failed' }
