# Registers/reuses the Android app and debug certificates, then imports SDK config.
# Does not create a database, enable billing, or deploy security rules.
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
$taskProject = 'sosapp-8a3ef'
function Invoke-FirebaseJson([string[]]$CliArgs) {
    # CI mode avoids Firebase CLI's Windows terminal teardown crash when capturing JSON.
    $taskPreviousCi = $env:CI
    try {
        $env:CI = 'true'
        $taskRaw = & npx.cmd -y firebase-tools@latest @CliArgs --project $taskProject --non-interactive --json
        $taskCliExit = $LASTEXITCODE
    } finally { $env:CI = $taskPreviousCi }
    if ($taskCliExit -ne 0) { throw "Firebase command failed: $($CliArgs[0]). Check CLI login and project access." }
    $taskResponse = ($taskRaw -join "`n") | ConvertFrom-Json
    if ($taskResponse.status -ne 'success') { throw "Firebase command failed: $($CliArgs[0])." }
    return $taskResponse.result
}
Push-Location $taskRoot
try {
    $taskApps = @(Invoke-FirebaseJson -CliArgs @('apps:list', 'ANDROID'))
    $taskMatches = @($taskApps | Where-Object { $_.packageName -eq 'th.ac.rmutt.sosapppro' })
    if ($taskMatches.Count -gt 1) { throw 'More than one matching Android app found; inspect the project before continuing.' }
    if ($taskMatches.Count -eq 0) {
        $taskApp = Invoke-FirebaseJson -CliArgs @('apps:create', 'ANDROID', 'SOSAppPro', '--package-name', 'th.ac.rmutt.sosapppro')
    } else { $taskApp = $taskMatches[0] }
    $taskAppId = $taskApp.appId
    if (!$taskAppId) { throw 'Firebase did not return an Android app ID.' }
    Write-Host "Using Android app $taskAppId in $taskProject"

    $taskKeytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/keytool.exe' } else { 'keytool' }
    $taskKeystore = Join-Path $env:USERPROFILE '.android/debug.keystore'
    if (!(Test-Path -LiteralPath $taskKeystore)) { throw 'Build emulatorDebug first to generate the Android debug keystore, then rerun this script.' }
    $taskCertificate = & $taskKeytool '-J-Duser.language=en' -list -v -keystore $taskKeystore -alias androiddebugkey -storepass android
    if ($LASTEXITCODE -ne 0) { throw 'Could not read the Android debug certificate.' }
    $taskHashes = @([regex]::Matches(($taskCertificate -join "`n"), 'SHA(?:1|256):\s*([A-Fa-f0-9:]+)') | ForEach-Object { $_.Groups[1].Value })
    if ($taskHashes.Count -ne 2) { throw 'Expected both SHA-1 and SHA-256 debug certificate fingerprints.' }
    $taskExisting = @(Invoke-FirebaseJson -CliArgs @('apps:android:sha:list', $taskAppId))
    $taskExistingHashes = @($taskExisting | ForEach-Object { $_.shaHash.Replace(':', '').ToUpperInvariant() })
    foreach ($taskHash in $taskHashes) {
        if ($taskExistingHashes -notcontains $taskHash.Replace(':', '').ToUpperInvariant()) {
            Invoke-FirebaseJson -CliArgs @('apps:android:sha:create', $taskAppId, $taskHash) | Out-Null
        }
    }
    $taskConfig = Invoke-FirebaseJson -CliArgs @('apps:sdkconfig', 'ANDROID', $taskAppId)
    if (!$taskConfig.fileContents) { throw 'Firebase returned no SDK configuration.' }
    $taskConfigPath = Join-Path $taskRoot 'app/google-services.json'
    [System.IO.File]::WriteAllText($taskConfigPath, $taskConfig.fileContents, (New-Object System.Text.UTF8Encoding($false)))
    & node (Join-Path $PSScriptRoot 'import-firebase-config.mjs') $taskConfigPath
    if ($LASTEXITCODE -ne 0) { throw 'Config downloaded, but Google Sign-In is not ready. Enable the Google provider and rerun this script.' }
    Write-Host 'Android config is ready. Check Firestore and deploy rules using docs/FIREBASE_SETUP_TH.md before testing cloud sync.'
} finally { Pop-Location }
