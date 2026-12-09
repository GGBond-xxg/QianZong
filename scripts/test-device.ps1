param([string]$DeviceId)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$sdkRoot = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$adb = Join-Path $sdkRoot 'platform-tools\adb.exe'
Push-Location $projectRoot
try {
    & .\gradlew.bat :app:exportDebugApk :app:exportAndroidTestApk --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Test build failed.' }
    if (-not $DeviceId) { $DeviceId = (& $adb get-serialno).Trim() }
    if (-not $DeviceId -or $DeviceId -eq 'unknown') { throw 'Connect one device or supply -DeviceId.' }
    # Push installation works around HyperOS rejecting streamed test APK installs.
    # Update in place: never uninstall the app or clear the user's ledger.
    $version = [regex]::Match((Get-Content 'app/build.gradle.kts' -Raw), 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
    if (-not $version) { throw 'Cannot determine APK version.' }
    foreach ($apk in @("qianzong-$version-debug.apk", "qianzong-$version-androidTest.apk")) {
        & $adb -s $DeviceId install --no-streaming -r -t (Join-Path $projectRoot "dist\$apk")
        if ($LASTEXITCODE -ne 0) { throw "Install failed: $apk" }
    }
    $result = & $adb -s $DeviceId shell am instrument -w com.qianzong.app.test/androidx.test.runner.AndroidJUnitRunner 2>&1
    $result | Tee-Object -FilePath (Join-Path $projectRoot 'device-tests.log')
    if (($result -join "`n") -notmatch 'OK \(\d+ tests?\)') { throw 'Device tests did not pass; see device-tests.log.' }
} finally {
    if ($DeviceId) { & (Join-Path $PSScriptRoot 'cleanup-device-tests.ps1') -DeviceId $DeviceId -RemoveTestPackage }
    Pop-Location
}
