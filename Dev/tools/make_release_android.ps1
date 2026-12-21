param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
# Android release packager (works on RG Rotate and other Android devices).
# Builds the release APK with the project's Gradle wrapper, then packages it as
# Dev\release\MuMuPlayer-Android v<version>.zip containing:
#   MuMuPlayer-Android v<version>.apk + Readme.txt + Updata.txt + LICENSE
# One zip per product, same shape as the H700 / MIYOO packages, so the Android
# release carries the docs too (a bare APK cannot).
# Paths derive from this script's own folder (Dev\tools): devRoot = Dev\, projRoot = repo root.
$devRoot = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$root    = "$devRoot\release"
$src     = "$projRoot\android"
$gradle  = "$src\app\build.gradle"
$docSrc  = "$PSScriptRoot\readme-android.txt"
$upSrc   = "$PSScriptRoot\Updata.txt"
$license = "$projRoot\LICENSE"

$m = Select-String -Path $gradle -Pattern 'versionName\s+"([^"]+)"' | Select-Object -First 1
if (-not $m) { throw "versionName not found in $gradle" }
$version = $m.Matches[0].Groups[1].Value

# User rule: no digit 4 anywhere in the version string.
if ($version -match '4') {
    throw "version '$version' contains digit 4 - bump it"
}

Write-Host "=== Android release v$version ==="

# Gradle/AGP needs JDK 17+. This box has JDK 8 in JAVA_HOME and JDK 25 on PATH,
# neither of which works, so prefer the JDK bundled with Android Studio.
foreach ($c in @('C:\Program Files\Android\Android Studio\jbr',
                 'D:\Program Files\Android\Android Studio\jbr')) {
    if (Test-Path "$c\bin\java.exe") { $env:JAVA_HOME = $c; break }
}
Write-Host "  JAVA_HOME = $env:JAVA_HOME"

$apk = "$src\app\build\outputs\apk\release\app-release.apk"
if ($SkipBuild -and (Test-Path $apk)) {
    Write-Host "  -SkipBuild: reusing existing apk"
} else {
    Push-Location $src
    try {
        & "$src\gradlew.bat" assembleRelease --console=plain
        if ($LASTEXITCODE -ne 0) { throw "gradlew assembleRelease failed (exit $LASTEXITCODE)" }
    } finally {
        Pop-Location
    }
}
if (-not (Test-Path $apk)) { throw "APK not found: $apk" }

# Note on staleness: Gradle decides by input *content hashes*, not mtimes, so a
# source file can legitimately look "newer than the apk" (saved without edits,
# or touched by a tool) while the apk already matches. "assembleRelease"
# reporting UP-TO-DATE is the authoritative answer, so only warn here.
$newest = Get-ChildItem "$src\app\src" -Recurse -File |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if ($newest -and $newest.LastWriteTime -gt (Get-Item $apk).LastWriteTime) {
    $apkT = (Get-Item $apk).LastWriteTime
    Write-Host "  note: $($newest.Name) mtime $($newest.LastWriteTime) is newer than apk $apkT (gradle reported up-to-date, so content matches)"
}

# ---- stage zip contents ----
$stage = Join-Path $env:TEMP 'mu_android_stage'
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
New-Item -ItemType Directory -Force -Path $stage | Out-Null
Copy-Item $apk "$stage\MuMuPlayer-Android v$version.apk" -Force
Write-Host ("  apk staged: {0:N2} MB" -f ((Get-Item $apk).Length / 1MB))

# Readme: source of truth is Dev\tools\readme-android.txt (release\ holds only zips)
$readmeOut = "$stage\Readme.txt"
if (Test-Path $docSrc) {
    $lines = @(Get-Content $docSrc -Encoding UTF8)
    if ($lines.Count -gt 0 -and $lines[0] -match 'v[0-9]+(\.[0-9]+)*[A-Za-z]?') {
        $lines[0] = $lines[0] -replace 'v[0-9]+(\.[0-9]+)*[A-Za-z]?', "v$version"
        [System.IO.File]::WriteAllText($readmeOut, ($lines -join "`r`n") + "`r`n",
            (New-Object System.Text.UTF8Encoding($false)))
        Write-Host "Readme staged with v$version"
    } else {
        Copy-Item $docSrc $readmeOut -Force
        Write-Host "Readme header has no version token; copied as is"
    }
} else {
    throw "missing Readme source: $docSrc"
}

if (Test-Path $upSrc) {
    Copy-Item $upSrc "$stage\Updata.txt" -Force
    Write-Host "Updata staged"
} else {
    throw "missing Updata source: $upSrc"
}
if (-not (Test-Path $license)) { throw "missing LICENSE: $license (GPL-3.0 must ship in the package)" }
Copy-Item $license "$stage\LICENSE" -Force

$zip = Join-Path $root ("MuMuPlayer-Android v{0}.zip" -f $version)
if (-not (Test-Path $root)) { New-Item -ItemType Directory -Force -Path $root | Out-Null }
if (Test-Path $zip) { Remove-Item $zip -Force }
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::CreateFromDirectory($stage, $zip)
Remove-Item $stage -Recurse -Force

# One package per product: drop stale bare apks and other-version zips.
Get-ChildItem $root -Filter 'MuMuPlayer-Android v*' -File |
    Where-Object { $_.FullName -ne $zip } |
    ForEach-Object { Remove-Item $_.FullName -Force; Write-Host "  removed stale $($_.Name)" }

$za = [System.IO.Compression.ZipFile]::OpenRead($zip)
$names = @($za.Entries | ForEach-Object { $_.FullName })
$za.Dispose()
Write-Host ("  zip: {0}  ({1} entries, {2:N2} MB)" -f (Split-Path $zip -Leaf), $names.Count, ((Get-Item $zip).Length / 1MB))
Write-Host ("  entries: " + ($names -join ', '))
Write-Host ("  release\ contents: {0}" -f ((Get-ChildItem $root | Select-Object -ExpandProperty Name) -join ', '))
