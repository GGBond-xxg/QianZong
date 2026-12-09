param([string]$DeviceId, [switch]$RemoveTestPackage)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$sdkRoot = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$adb = Join-Path $sdkRoot 'platform-tools\adb.exe'
if (-not $DeviceId) { $DeviceId = (& $adb get-serialno).Trim() }
if (-not $DeviceId -or $DeviceId -eq 'unknown') { throw 'Connect one device or supply -DeviceId.' }
$package = 'com.qianzong.app'
$externalRoot = "/sdcard/Android/data/$package/files"
$sources = (Get-ChildItem -LiteralPath (Join-Path $projectRoot 'app/src/androidTest') -Recurse -Filter '*.kt' |
    ForEach-Object { Get-Content -LiteralPath $_.FullName -Raw }) -join "`n"
# Whitelist only screenshot directory literals from instrumentation source, never app data roots.
$folders = [regex]::Matches($sources, 'getExternalFilesDir\(null\),\s*"([A-Za-z0-9][A-Za-z0-9._-]*)"') |
    ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
$existing = @(& $adb -s $DeviceId shell ls -1 $externalRoot)
$archiveRelative = 'build/device-test-artifacts/' + (Get-Date -Format 'yyyyMMdd-HHmmss')
$archive = Join-Path $projectRoot $archiveRelative
$removedFolders = 0
foreach ($folder in $folders) {
    if ($folder -notin $existing) { continue }
    $target = "$externalRoot/$folder"
    if (-not $target.StartsWith("$externalRoot/") -or $folder -notmatch '^[A-Za-z0-9][A-Za-z0-9._-]*$') { throw 'Unsafe screenshot path.' }
    New-Item -ItemType Directory -Force -Path $archive | Out-Null
    # adb on Windows can mishandle absolute Unicode paths; archive through a relative path.
    Push-Location -LiteralPath $projectRoot
    try { & $adb -s $DeviceId pull $target $archiveRelative; $pullExit = $LASTEXITCODE }
    finally { Pop-Location }
    if ($pullExit -ne 0) { throw "Could not archive $folder; leaving it on the device." }
    & $adb -s $DeviceId shell rm -rf -- $target
    if ($LASTEXITCODE -ne 0) { throw "Could not remove test screenshots: $folder" }
    $removedFolders++
}
# Test databases have a literal prefix plus System.nanoTime(); qianzong.db is always excluded.
$prefixes = [regex]::Matches($sources, '"([A-Za-z0-9_-]+)-\$\{System\.nanoTime\(\)\}\.db"') |
    ForEach-Object { [regex]::Escape($_.Groups[1].Value) } | Sort-Object -Unique
$databasePattern = '^(' + ($prefixes -join '|') + ')-[0-9]+\.db(?:-(?:journal|wal|shm))?$'
$databases = @(& $adb -s $DeviceId shell run-as $package ls -1 databases 2>$null)
$removedDatabases = 0
if ($LASTEXITCODE -eq 0) {
    foreach ($name in $databases) {
        if ($name -notlike 'qianzong.db*' -and $name -match $databasePattern) {
            & $adb -s $DeviceId shell run-as $package rm -f -- "databases/$name"
            if ($LASTEXITCODE -ne 0) { throw 'Could not remove a temporary test database.' }
            $removedDatabases++
        }
    }
    $cacheFiles = @(& $adb -s $DeviceId shell run-as $package ls -1 cache/updates 2>$null)
    foreach ($name in $cacheFiles) {
        if ($name -match '^loan-ui-[0-9]+\.png$') {
            & $adb -s $DeviceId shell run-as $package rm -f -- "cache/updates/$name"
            if ($LASTEXITCODE -ne 0) { throw 'Could not remove a test image.' }
        }
    }
}
if ($RemoveTestPackage) {
    $testPackage = @(& $adb -s $DeviceId shell pm path "$package.test")
    if ($testPackage -match '^package:') {
        & $adb -s $DeviceId uninstall "$package.test"
        if ($LASTEXITCODE -ne 0) { throw 'Could not uninstall the instrumentation package.' }
    }
}
Write-Output "Archived and removed $removedFolders screenshot directories; removed $removedDatabases temporary database files."
Write-Output 'The production ledger, receipts, update downloads, and runtime caches were preserved.'
