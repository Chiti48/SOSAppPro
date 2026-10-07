param([string]$Node = 'node')
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
# Java's Windows launcher cannot reliably read rules under a non-ASCII absolute path.
$taskStage = Join-Path $env:LOCALAPPDATA 'SOSAppPro/firebase-emulator'
New-Item -ItemType Directory -Path $taskStage -Force | Out-Null
foreach ($taskFile in @('firebase.json', 'firestore.rules', 'firestore.indexes.json', 'storage.rules', '.firebaserc')) {
    Copy-Item -LiteralPath (Join-Path $taskRoot $taskFile) -Destination (Join-Path $taskStage $taskFile) -Force
}
Push-Location $taskStage
try {
    & $Node (Join-Path $taskRoot 'node_modules/firebase-tools/lib/bin/firebase.js') emulators:start --project demo-sosapppro --only auth,firestore,storage
} finally { Pop-Location }
