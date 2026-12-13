# Run once on the PC that built the supplied APK, after installing GitHub CLI
# and signing in with gh auth login. No key material is printed or saved to ZIPs.
param([Parameter(Mandatory=$true)][string]$Repository)
$ErrorActionPreference = 'Stop'
if ($Repository -notmatch '^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$') { throw 'Use owner/repository.' }
$keyPath = Join-Path $env:USERPROFILE '.android\debug.keystore'
if (!(Test-Path -LiteralPath $keyPath)) { throw 'Existing local signing key not found. Do not generate a replacement for an installed app.' }
$ghCommand = Get-Command gh -CommandType Application -ErrorAction SilentlyContinue
$ghPath = if ($ghCommand) { $ghCommand.Source } else { Join-Path $env:ProgramFiles 'GitHub CLI\gh.exe' }
if (!(Test-Path -LiteralPath $ghPath)) {
    throw 'GitHub CLI is missing. Install it with: winget install --id GitHub.cli --exact --source winget; then run this script again.'
}
& $ghPath auth status
if ($LASTEXITCODE -ne 0) {
    Write-Host 'GitHub sign-in is required. Follow the browser/device-code instructions.'
    & $ghPath auth login --hostname github.com --git-protocol https --web
    if ($LASTEXITCODE -ne 0) { throw 'GitHub sign-in was not completed. Run this script again after signing in.' }
}
$encodedKey = [Convert]::ToBase64String([IO.File]::ReadAllBytes($keyPath))
try {
    $encodedKey | & $ghPath secret set OZGY_DEBUG_KEYSTORE_BASE64 --repo $Repository
    if ($LASTEXITCODE -ne 0) { throw 'GitHub secret setup failed.' }
} finally { $encodedKey = $null }
Write-Host 'Persistent signing secret configured. Keep using this key for future APK updates.'
