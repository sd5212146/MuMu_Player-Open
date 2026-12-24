# MuMuPlayer-GW release packer (Game & Watch, Retro-Go SD homebrew)
# Usage:
#   .\make_release_gw.ps1                         # build + zip, version 1.0.12
#   .\make_release_gw.ps1 -Version 1.0.12         # explicit version (no digit 4 allowed)
#   .\make_release_gw.ps1 -Version 1.0.12 -Deploy -Card F   # also copy to the SD card
# Paths derive from this script's own folder (Dev\tools), like make_release.ps1:
#   devRoot = Dev\, projRoot = repo root\, GW source = GW\.
param(
    [string]$Version = "1.0.12",
    [switch]$Deploy,
    [string]$Card = "F"
)

$ErrorActionPreference = "Stop"
$Tools = $PSScriptRoot                  # Dev\tools
$Dev   = Split-Path $Tools -Parent      # Dev
$Proj  = Split-Path $Dev -Parent        # repo root
$Up    = Join-Path $Proj "GW"
$Name  = "MuMuPlayer-GW v$Version"
$Rel   = Join-Path $Dev "release"
$Tmp   = Join-Path $Dev "_tmp\gw_build"   # WSL build output (throwaway)
$Stage = Join-Path $Dev "_tmp\gw_stage"   # SD layout staging (throwaway)

if ($Version -match "4") { throw "version must not contain digit 4 (user rule): $Version" }

# 1. build inside WSL (script file avoids PowerShell -> bash quoting problems)
$Sh      = Join-Path $Tools "build_music.sh"
function To-WslPath([string]$p) { '/mnt/' + $p[0].ToString().ToLower() + $p.Substring(2).Replace('\', '/') }
$WslSh   = To-WslPath $Sh
$WslOut  = To-WslPath $Tmp
$BashCmd = "sed -i 's/\r`$//' '$WslSh'; rm -rf '$WslOut'; bash '$WslSh' 'v$Version' '$WslOut'"
Write-Host ">> building via WSL ..."
wsl -u root -e bash -c $BashCmd
if ($LASTEXITCODE -ne 0) { throw "build failed" }

# 2. stage SD layout + docs (throwaway dir under Dev\_tmp, removed at the end)
if (Test-Path $Stage) { Remove-Item $Stage -Recurse -Force }
New-Item -ItemType Directory -Force (Join-Path $Stage "homebrews") | Out-Null
Copy-Item (Join-Path $Tmp "MuMuPlayer.bin") (Join-Path $Stage "homebrews\MuMuPlayer.bin")
Copy-Item (Join-Path $Tools "readme-gw.txt") (Join-Path $Stage "Readme.txt")
Copy-Item (Join-Path $Tools "updata-gw.txt") (Join-Path $Stage "Updata.txt")
Copy-Item (Join-Path $Up "LICENSE")       (Join-Path $Stage "LICENSE")
Copy-Item (Join-Path $Up "THIRD_PARTY.md") (Join-Path $Stage "THIRD_PARTY.md")

# cover: the launcher prefers /covers/homebrew/<name>.img on the SD card, so
# ship a copy in the zip (swap it on the card later without rebuilding the bin)
$coverSrc = Join-Path $Up "build\homebrew\cover.jpg"
if (Test-Path $coverSrc) {
    New-Item -ItemType Directory -Force (Join-Path $Stage "covers\homebrew") | Out-Null
    Copy-Item $coverSrc (Join-Path $Stage "covers\homebrew\MuMuPlayer.img") -Force
}

$ZipPath = Join-Path $Rel "$Name.zip"
if (Test-Path $ZipPath) { Remove-Item $ZipPath -Force }
# zip the staged tree. Entries are added one-by-one with forward slashes (same
# as make_release.ps1 / make_release_miyoo.ps1): PowerShell 5.1 Compress-Archive
# writes "\" separators, which non-Windows tools extract as a single file
# literally named "homebrews\MuMuPlayer.bin".
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$zarc = [System.IO.Compression.ZipFile]::Open($ZipPath, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    $n = 0
    Get-ChildItem $Stage -Recurse -File |
        ForEach-Object {
            $entry = $_.FullName.Substring($Stage.Length + 1).Replace('\', '/')
            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zarc, $_.FullName, $entry) | Out-Null
            $n++
        }
} finally { $zarc.Dispose() }
if ($n -lt 6) { throw "zip only got $n entries - staging looks incomplete" }
Write-Host ("  zip: {0}  ({1} entries, {2:N2} MB)" -f (Split-Path $ZipPath -Leaf), $n, ((Get-Item $ZipPath).Length / 1MB))

# 3. debug bundle (elf + map, for addr2line) -> Dev\_tmp\gw_debug, NOT release\
$DbgDir = Join-Path $Dev "_tmp\gw_debug"
New-Item -ItemType Directory -Force $DbgDir | Out-Null
$DbgZip = Join-Path $DbgDir "$Name-debug.zip"
if (Test-Path $DbgZip) { Remove-Item $DbgZip -Force }
Compress-Archive -Path (Join-Path $Tmp "MuMuPlayer-debug.elf"), (Join-Path $Tmp "MuMuPlayer.map") -DestinationPath $DbgZip

# 4. optional deploy to the card
if ($Deploy) {
    $dst = "$Card`:\homebrews"
    if (-not (Test-Path $dst)) { throw "card not found at $Card`:\" }
    Copy-Item (Join-Path $Stage "homebrews\MuMuPlayer.bin") (Join-Path $dst "MuMuPlayer.bin") -Force
    $cimg = Join-Path $Stage "covers\homebrew\MuMuPlayer.img"
    if (Test-Path $cimg) {
        New-Item -ItemType Directory -Force "$Card`:\covers\homebrew" | Out-Null
        Copy-Item $cimg "$Card`:\covers\homebrew\MuMuPlayer.img" -Force
    }
    Write-Host ">> deployed to $dst\MuMuPlayer.bin"
}

# 5. drop staging; release\ keeps exactly one GW zip (other products' zips stay)
if (Test-Path $Stage) { Remove-Item $Stage -Recurse -Force }
if (Test-Path $Tmp)   { Remove-Item $Tmp   -Recurse -Force }
Get-ChildItem $Rel -Filter 'MuMuPlayer-GW v*.zip' -File |
    Where-Object { $_.FullName -ne $ZipPath } |
    ForEach-Object { Remove-Item $_.FullName -Force; Write-Host "removed stale $($_.Name)" }

Write-Host ""
Write-Host "== done =="
Get-ChildItem $Rel -File |
    Where-Object { $_.Name -like 'MuMuPlayer-GW*' } |
    ForEach-Object { "{0,9}  {1}" -f $_.Length, $_.Name }
Write-Host ("  release\ contents: {0}" -f ((Get-ChildItem $Rel | Select-Object -ExpandProperty Name) -join ', '))
Get-ChildItem $DbgDir -File |
    ForEach-Object { "{0,9}  debug/{1}" -f $_.Length, $_.Name }
