param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
# AndroidTV release packager.
# Builds the release APK with the AndroidTV project's Gradle wrapper, then packages
# it as Dev\release\MuMuPlayer-AndroidTV v<version>.zip containing:
#   MuMuPlayer-AndroidTV v<version>.apk + Readme.txt + Updata.txt + LICENSE
# Same shape as make_release_android.ps1; the difference is the source dir
# (AndroidTV instead of android) and the -tv suffix in versionName.
$devRoot = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$root    = "$devRoot\release"
$src     = "$projRoot\AndroidTV"
$gradle  = "$src\app\build.gradle"
$docSrc  = "$PSScriptRoot\readme-androidtv.txt"
$upSrc   = "$PSScriptRoot\Updata.txt"
$license = "$projRoot\LICENSE"

$m = Select-String -Path $gradle -Pattern 'versionName\s+"([^"]+)"' | Select-Object -First 1
if (-not $m) { throw "versionName not found in $gradle" }
$version = $m.Matches[0].Groups[1].Value

if ($version -match '4') { throw "version '$version' contains digit 4 - bump it" }

Write-Host "=== AndroidTV release v$version ==="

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

# ---- stage zip contents ----
$stage = Join-Path $env:TEMP 'mu_androidtv_stage'
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
New-Item -ItemType Directory -Force -Path $stage | Out-Null
Copy-Item $apk "$stage\MuMuPlayer-AndroidTV v$version.apk" -Force
Write-Host ("  apk staged: {0:N2} MB" -f ((Get-Item $apk).Length / 1MB))

$readmeOut = "$stage\Readme.txt"
if (Test-Path $docSrc) {
    $lines = @(Get-Content $docSrc -Encoding UTF8)
    if ($lines.Count -gt 0 -and $lines[0] -match 'v[0-9]+(\.[0-9]+)*[A-Za-z]?(-tv)?') {
        $lines[0] = $lines[0] -replace 'v[0-9]+(\.[0-9]+)*[A-Za-z]?(-tv)?', "v$version"
        [System.IO.File]::WriteAllText($readmeOut, ($lines -join "`r`n") + "`r`n",
            (New-Object System.Text.UTF8Encoding($false)))
        Write-Host "Readme staged with v$version"
    } else {
        Copy-Item $docSrc $readmeOut -Force
    }
} else { throw "missing Readme source: $docSrc" }

if (Test-Path $upSrc) {
    Copy-Item $upSrc "$stage\Updata.txt" -Force
    Write-Host "Updata staged"
} else { throw "missing Updata source: $upSrc" }
if (-not (Test-Path $license)) { throw "missing LICENSE: $license" }
Copy-Item $license "$stage\LICENSE" -Force

$zip = Join-Path $root ("MuMuPlayer-AndroidTV v{0}.zip" -f $version)
if (-not (Test-Path $root)) { New-Item -ItemType Directory -Force -Path $root | Out-Null }
if (Test-Path $zip) { Remove-Item $zip -Force }
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::CreateFromDirectory($stage, $zip)
Remove-Item $stage -Recurse -Force

Get-ChildItem $root -Filter 'MuMuPlayer-AndroidTV v*' -File |
    Where-Object { $_.FullName -ne $zip } |
    ForEach-Object { Remove-Item $_.FullName -Force; Write-Host "  removed stale $($_.Name)" }

$za = [System.IO.Compression.ZipFile]::OpenRead($zip)
$names = @($za.Entries | ForEach-Object { $_.FullName })
$za.Dispose()
Write-Host ("  zip: {0}  ({1} entries, {2:N2} MB)" -f (Split-Path $zip -Leaf), $names.Count, ((Get-Item $zip).Length / 1MB))
Write-Host ("  entries: " + ($names -join ', '))
Write-Host ("  release\ contents: {0}" -f ((Get-ChildItem $root | Select-Object -ExpandProperty Name) -join ', '))
