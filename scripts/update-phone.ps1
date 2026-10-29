param([string]$Serial)

$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
$taskAdb = Join-Path $env:LOCALAPPDATA 'Android/Sdk/platform-tools/adb.exe'
$taskApk = Join-Path $env:LOCALAPPDATA 'SOSAppPro/build/app/outputs/apk/cloud/debug/app-cloud-debug.apk'
if (-not (Test-Path -LiteralPath $taskAdb)) { throw "Android SDK adb not found: $taskAdb" }
if (-not $env:JAVA_HOME) {
    $taskJbr = 'C:\Program Files\Android\Android Studio\jbr'
    if (Test-Path -LiteralPath $taskJbr) { $env:JAVA_HOME = $taskJbr }
}

$taskDeviceOutput = & $taskAdb devices
if ($LASTEXITCODE -ne 0) { throw 'Cannot list Android devices.' }
$taskDevices = @($taskDeviceOutput | ForEach-Object {
    if ($_ -match '^(\S+)\s+device\s*$') { $Matches[1] }
})
if ($Serial) {
    if ($Serial -notin $taskDevices) { throw "Device $Serial is not ready. Unlock it and accept USB debugging." }
} else {
    if ($taskDevices.Count -ne 1) {
        throw 'Connect exactly one authorized phone, or pass -Serial SERIAL from adb devices.'
    }
    $Serial = $taskDevices[0]
}
Write-Host "Building SOSAppPro (online + offline) for device $Serial..."
& (Join-Path $taskRoot 'gradlew.ps1') :app:assembleCloudDebug --console=plain
if ($LASTEXITCODE -ne 0) { throw 'Build failed. Nothing was installed.' }
if (-not (Test-Path -LiteralPath $taskApk)) { throw "APK not found: $taskApk" }

# Replace the existing app without uninstalling it or clearing its data.
& $taskAdb -s $Serial install -r $taskApk
if ($LASTEXITCODE -ne 0) { throw 'Install failed. Do not uninstall the existing app to work around a signing error.' }
& $taskAdb -s $Serial shell am start -W -n th.ac.rmutt.sosapppro/com.sosapppro.MainActivity
if ($LASTEXITCODE -ne 0) { throw 'Installed, but could not launch the app.' }
& $taskAdb -s $Serial shell dumpsys package th.ac.rmutt.sosapppro |
    Select-String 'versionCode=|versionName='
Write-Host "Updated SOSAppPro on $Serial. Existing app data was retained."
