$ErrorActionPreference = 'Stop'
# MIYOO Flip 355 release packager.
# Same convention as H700 make_release.ps1: release\ ends up holding exactly one
# zip, MiMuPlayer-MIYOO v<version>.zip, containing App/MuMuPlayer/... + Readme.txt.
# The user unzips on the SD card root so /mnt/sdcard/App/MuMuPlayer/ appears.
# Paths derive from this script's own folder (Dev\tools): devRoot = Dev\, projRoot = repo root\.
$devRoot = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$root    = "$devRoot\release"
$stage   = "$root\_stage_miyoo"
$rel     = "$stage\App"
$src     = "$projRoot\miyoo"
$docSrc  = "$PSScriptRoot\readme-miyoo.txt"
$version = (Select-String -Path "$src\core\config.py" -Pattern '^VERSION = "([^"]+)"').Matches[0].Groups[1].Value

# User rule: no digit 4 anywhere in the version string (superstition).
if ($version -match '4') {
    throw "VERSION '$version' contains digit 4 - bump it"
}

# 0) clean staging
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
New-Item -ItemType Directory -Force -Path $rel | Out-Null

# 1) app tree -> App/MuMuPlayer/
$app = "$rel\MuMuPlayer"
if (Test-Path $app) { Remove-Item $app -Recurse -Force }
New-Item -ItemType Directory -Force -Path $app | Out-Null
Copy-Item "$src\*" $app -Recurse -Force
Get-ChildItem $app -Recurse -Directory -Filter __pycache__ | Remove-Item -Recurse -Force
Get-ChildItem $app -Recurse -Filter *.pyc | Remove-Item -Force

# 2) force launch.sh to LF (vfat + sh do not tolerate CRLF)
$shPath = "$app\launch.sh"
if (-not (Test-Path $shPath)) { throw "missing launch.sh in $app" }
$shText = [System.IO.File]::ReadAllText($shPath).Replace("`r`n", "`n")
[System.IO.File]::WriteAllText($shPath, $shText, (New-Object System.Text.UTF8Encoding($false)))

# 3) config.json sanity: must reference existing icon.png & launch.sh
$cfgPath = "$app\config.json"
if (-not (Test-Path $cfgPath)) { throw "missing config.json in $app" }
if (-not (Test-Path "$app\icon.png")) { throw "missing icon.png in $app" }

# 4) Readme staged with current version (source stays in Dev\tools\readme-miyoo.txt)
$readmeSrc = $docSrc
$readmeOut = "$stage\Readme.txt"
if (Test-Path $readmeSrc) {
    $lines = @(Get-Content $readmeSrc -Encoding UTF8)
    if ($lines.Count -gt 0 -and $lines[0] -match 'v[0-9]+(\.[0-9]+)*[A-Za-z]?') {
        $lines[0] = $lines[0] -replace 'v[0-9]+(\.[0-9]+)*[A-Za-z]?', "v$version"
        [System.IO.File]::WriteAllText($readmeOut, ($lines -join "`r`n") + "`r`n",
            (New-Object System.Text.UTF8Encoding($false)))
        Write-Host "Readme staged with v$version"
    } else {
        Copy-Item $readmeSrc $readmeOut -Force
    }
} else {
    Write-Host "no Readme source at $readmeSrc, skipping"
}

# 4b) Updata.txt (changelog) staged at zip root, packaged alongside Readme
$upSrc = "$PSScriptRoot\Updata.txt"
if (Test-Path $upSrc) {
    Copy-Item $upSrc "$stage\Updata.txt" -Force
    Write-Host "Updata staged"
} else {
    Write-Host "no Updata source at $upSrc, skipping"
}

# 4c) LICENSE (GPL-3.0) staged at zip root: distributing the binary without the
#     licence text would not satisfy the licence, so this one is mandatory.
$licSrc = "$projRoot\LICENSE"
if (-not (Test-Path $licSrc)) { throw "missing LICENSE: $licSrc" }
Copy-Item $licSrc "$stage\LICENSE" -Force
Write-Host "LICENSE staged"

Write-Host "=== MIYOO release v$version ==="
Get-ChildItem $stage -Recurse -File | ForEach-Object {
    "  {0,9}  {1}" -f $_.Length, $_.FullName.Replace("$stage\", '')
}

# 5) zip the staged tree. Entries added one-by-one with forward slashes so
#    Linux/macOS unzippers produce App/MuMuPlayer/... instead of a single
#    file literally named "App\MuMuPlayer\main.py" (see NOTES 5.7).
$zipPath = Join-Path $root ("MuMuPlayer-MIYOO v{0}.zip" -f $version)
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
Get-ChildItem $root -Filter 'MuMuPlayer-MIYOO v*.zip' -File |
    Where-Object { $_.FullName -ne $zipPath } |
    ForEach-Object { Remove-Item $_.FullName -Force; Write-Host "removed stale $_" }
if (Test-Path $zipPath) { Remove-Item $zipPath -Force }
$zip = [System.IO.Compression.ZipFile]::Open($zipPath, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    $n = 0
    Get-ChildItem $stage -Recurse -File |
        ForEach-Object {
            $entry = $_.FullName.Substring($stage.Length + 1).Replace('\', '/')
            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $_.FullName, $entry) | Out-Null
            $n++
        }
} finally { $zip.Dispose() }
if ($n -lt 22) { throw "zip only got $n entries - staging looks incomplete" }
$bytes = (Get-Item $zipPath).Length
Write-Host ("  zip: {0}  ({1} entries, {2:N2} MB)" -f (Split-Path $zipPath -Leaf), $n, ($bytes / 1MB))

# 6) leave release\ clean: only zips remain
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
Write-Host ("  release\ contents: {0}" -f ((Get-ChildItem $root | Select-Object -ExpandProperty Name) -join ', '))
