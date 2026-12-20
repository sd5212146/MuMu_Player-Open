$ErrorActionPreference = 'Stop'
# Android release packager (works on RG Rotate and other Android devices).
# Builds the release APK with the project's Gradle wrapper and copies it to
# Dev\release\MuMuPlayer-Android v<version>.apk (same folder as the H700 / MIYOO zips).
# Paths derive from this script's own folder (Dev\tools): devRoot = Dev\, projRoot = repo root\.
$devRoot = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$root    = "$devRoot\release"
$src     = "$projRoot\android"
$gradle  = "$src\app\build.gradle"

$m = Select-String -Path $gradle -Pattern 'versionName\s+"([^"]+)"' | Select-Object -First 1
if (-not $m) { throw "versionName not found in $gradle" }
$version = $m.Matches[0].Groups[1].Value

# User rule: no digit 4 anywhere in the version string.
if ($version -match '4') {
    throw "version '$version' contains digit 4 - bump it"
}

Write-Host "=== Android release v$version ==="
Push-Location $src
try {
    & "$src\gradlew.bat" assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw "gradlew assembleRelease failed (exit $LASTEXITCODE)" }
} finally {
    Pop-Location
}

$apk = "$src\app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apk)) { throw "APK not found: $apk" }

$dst = Join-Path $root ("MuMuPlayer-Android v{0}.apk" -f $version)
Get-ChildItem $root -Filter 'MuMuPlayer-Android v*.apk' -File -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -ne $dst } |
    ForEach-Object { Remove-Item $_.FullName -Force; Write-Host "removed stale $_" }
Copy-Item $apk $dst -Force
$bytes = (Get-Item $dst).Length
Write-Host ("  apk: {0}  ({1:N2} MB)" -f (Split-Path $dst -Leaf), ($bytes / 1MB))
Write-Host ("  release\ contents: {0}" -f ((Get-ChildItem $root | Select-Object -ExpandProperty Name) -join ', '))
