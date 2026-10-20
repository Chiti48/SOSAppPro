param(
    [Parameter(Mandatory)][ValidatePattern('^[A-Za-z0-9.:_-]+$')][string]$Sender,
    [Parameter(Mandatory)][ValidatePattern('^[A-Za-z0-9.:_-]+$')][string]$Receiver,
    [ValidateRange(1, 10)][int]$Rounds = 2,
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
if ($Sender -eq $Receiver) { throw 'Two different physical devices are required.' }
$repoPath = Split-Path $PSScriptRoot -Parent
$adbPath = Join-Path $env:LOCALAPPDATA 'Android/Sdk/platform-tools/adb.exe'
$apkRoot = Join-Path $env:LOCALAPPDATA 'SOSAppPro/build/app/outputs/apk'
$appApk = Join-Path $apkRoot 'emulator/debug/app-emulator-debug.apk'
$testApk = Join-Path $apkRoot 'androidTest/emulator/debug/app-emulator-debug-androidTest.apk'
$runId = 'offline-' + [Guid]::NewGuid().ToString('N').Substring(0, 12)
$resultPath = Join-Path $repoPath "output/verification/offline-reliability/$runId"
New-Item -ItemType Directory -Path $resultPath -Force | Out-Null
if (!$SkipBuild) {
    & (Join-Path $repoPath 'gradlew.ps1') :app:assembleEmulatorDebug :app:assembleEmulatorDebugAndroidTest --offline --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
}
function Invoke-Device([string]$Serial, [string[]]$Arguments) {
    & $adbPath -s $Serial @Arguments
    if ($LASTEXITCODE -ne 0) { throw "adb failed for $Serial" }
}
foreach ($serial in @($Sender, $Receiver)) {
    Invoke-Device $serial @('get-state')
    Invoke-Device $serial @('install', '-r', $appApk)
    Invoke-Device $serial @('install', '-r', $testApk)
    $sdk = [int](& $adbPath -s $serial shell getprop ro.build.version.sdk)
    $permissions = @('ACCESS_COARSE_LOCATION', 'ACCESS_FINE_LOCATION')
    if ($sdk -ge 31) { $permissions += @('BLUETOOTH_SCAN', 'BLUETOOTH_CONNECT', 'BLUETOOTH_ADVERTISE') }
    if ($sdk -ge 33) { $permissions += @('NEARBY_WIFI_DEVICES', 'POST_NOTIFICATIONS') }
    foreach ($permission in $permissions) { Invoke-Device $serial @('shell', 'pm', 'grant', 'th.ac.rmutt.sosapppro.emulator', "android.permission.$permission") }
}
Write-Output 'Both phones must be unlocked, with no Internet connection and Wi-Fi/Bluetooth/location enabled. No production account is used.'
for ($round = 1; $round -le $Rounds; $round++) {
    $roles = @(@{ Serial = $Sender; Role = 'sender' }, @{ Serial = $Receiver; Role = 'receiver' })
    if ($round % 2 -eq 0) { $roles = @(@{ Serial = $Receiver; Role = 'sender' }, @{ Serial = $Sender; Role = 'receiver' }) }
    $jobs = @()
    foreach ($role in $roles) {
        Invoke-Device $role.Serial @('shell', 'am', 'force-stop', 'th.ac.rmutt.sosapppro.emulator')
        $log = Join-Path $resultPath "round-$round-$($role.Role).log"
        $arguments = @('-s', $role.Serial, 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
            'com.sosapppro.PhysicalOfflineRelayTest', '-e', 'offlineRole', $role.Role, '-e', 'offlineRun', "$runId-$round",
            'th.ac.rmutt.sosapppro.emulator.test/androidx.test.runner.AndroidJUnitRunner')
        $process = Start-Process -FilePath $adbPath -ArgumentList $arguments -PassThru -WindowStyle Hidden `
            -RedirectStandardOutput $log -RedirectStandardError "$log.stderr"
        $jobs += @{ Process = $process; Log = $log; Serial = $role.Serial }
    }
    $deadline = (Get-Date).AddMinutes(6)
    while ($jobs.Where({ !$_.Process.HasExited }).Count -gt 0 -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 1 }
    foreach ($job in $jobs) {
        if (!$job.Process.HasExited) {
            Invoke-Device $job.Serial @('shell', 'am', 'force-stop', 'th.ac.rmutt.sosapppro.emulator')
            Stop-Process -Id $job.Process.Id -ErrorAction SilentlyContinue
            throw "Round $round exceeded the deadline. Evidence: $resultPath"
        }
        & $adbPath -s $job.Serial logcat -d -s 'System.out:I' '*:S' | Select-String 'OFFLINE_EVIDENCE' | Set-Content "$($job.Log).timing"
        $result = Get-Content -LiteralPath $job.Log -Raw
        if ($result -notmatch 'OK \(1 test\)' -or $result -match 'FAILURES!!!|INSTRUMENTATION_FAILED') {
            throw "Round $round failed on $($job.Serial). Evidence: $resultPath"
        }
    }
    Write-Output "Round $round passed on both devices."
}
Write-Output "Evidence: $resultPath"
