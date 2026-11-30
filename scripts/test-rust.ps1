$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$env:CARGO_HOME = Join-Path $projectRoot '.tools\cargo'
$env:RUSTUP_HOME = Join-Path $projectRoot '.tools\rustup'
& "$env:CARGO_HOME\bin\cargo.exe" test --locked --manifest-path (Join-Path $projectRoot 'native\Cargo.toml')
if ($LASTEXITCODE) { throw 'Rust tests failed' }
