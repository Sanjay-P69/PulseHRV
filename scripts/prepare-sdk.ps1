# Copies the licensed Samsung Health Sensor SDK AAR into wear/libs/ so the watch app builds.
# The AAR is proprietary: it is ignored by Git and must never be committed.
# Pattern borrowed from Devasy/HealthBridge scripts/prepare-sdk.ps1.
#
# Usage (from the repo root):
#   ./scripts/prepare-sdk.ps1 -SdkPath C:/Downloads/samsung-health-sensor-api-1.4.1.aar
#
# Once a known-good AAR is confirmed, put its SHA-256 in $Expected so a wrong or
# tampered file is rejected (the script prints the hash of whatever you pass).
param(
    [Parameter(Mandatory = $true)][string]$SdkPath,
    [string]$Expected = ''
)
$ErrorActionPreference = 'Stop'
$source = (Resolve-Path -LiteralPath $SdkPath).Path
if (-not $source.EndsWith('.aar')) { throw "Expected an .aar file, got: $source" }
$hash = (Get-FileHash -LiteralPath $source -Algorithm SHA256).Hash
Write-Output "SHA-256: $hash"
if ($Expected -and $hash -ne $Expected) {
    throw 'Unexpected Samsung SDK binary: hash does not match the verified version.'
}
$destination = Join-Path $PSScriptRoot '../wear/libs'
New-Item -ItemType Directory -Force -Path $destination | Out-Null
Copy-Item -LiteralPath $source -Destination (Join-Path $destination (Split-Path $source -Leaf)) -Force
Write-Output "Samsung Health Sensor SDK copied to wear/libs/. It is excluded from Git."
