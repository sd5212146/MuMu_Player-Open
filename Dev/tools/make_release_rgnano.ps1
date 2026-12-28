# MuMuPlayer-RGNANO release packer (ANBERNIC RG Nano, static musl opk)
# Usage:
#   .\make_release_rgnano.ps1               # build via WSL (FunKey SDK 2.3.0) + zip
#   .\make_release_rgnano.ps1 -SkipBuild    # zip the existing RG_NANO\dist\MuMuPlayer.opk
# Paths derive from this script's own folder (Dev\tools), like make_release_gw.ps1:
#   devRoot = Dev\, projRoot = repo root\, RG_NANO source = RG_NANO\.
# Output: Dev\release\MuMuPlayer-RGNANO v<ver>.zip
#   (TF card layout: Applications/MuMuPlayer.opk + Readme.txt + Updata.txt + LICENSE)
param(
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$Tools = $PSScriptRoot                  # Dev\tools
$Dev   = Split-Path $Tools -Parent      # Dev
$Proj  = Split-Path $Dev -Parent        # repo root
$Up    = Join-Path $Proj "RG_NANO"
$Rel   = Join-Path $Dev "release"
$Stage = Join-Path $Dev "_tmp\rgnano_stage"   # TF layout staging (throwaway)

# 1. version source = RG_NANO\Makefile.funkey (MU_VERSION ?= x.y.z)
$m = Select-String -Path (Join-Path $Up "Makefile.funkey") -Pattern '^MU_VERSION \?= ([0-9.]+[a-z]?)' | Select-Object -First 1
if (-not $m) { throw "RG_NANO\Makefile.funkey: MU_VERSION not found" }
$Version = $m.Matches[0].Groups[1].Value
if ($Version -match "4") { throw "version must not contain digit 4 (user rule): $Version" }
$Name = "MuMuPlayer-RGNANO v$Version"

# 2. build (WSL FunKey SDK 2.3.0: static musl binary -> squashfs opk)
if (-not $SkipBuild) {
    & (Join-Path $Tools "build_funkey.ps1")
    if ($LASTEXITCODE -ne 0) { throw "build failed" }
}
$Opk = Join-Path $Up "dist\MuMuPlayer.opk"
if (-not (Test-Path $Opk)) { throw "no opk produced: $Opk" }

# 3. stage TF layout + docs
if (Test-Path $Stage) { Remove-Item $Stage -Recurse -Force }
New-Item -ItemType Directory -Force (Join-Path $Stage "Applications") | Out-Null
Copy-Item $Opk (Join-Path $Stage "Applications\MuMuPlayer.opk")
Copy-Item (Join-Path $Tools "readme-rgnano.txt") (Join-Path $Stage "Readme.txt")
Copy-Item (Join-Path $Tools "updata-rgnano.txt") (Join-Path $Stage "Updata.txt")
Copy-Item (Join-Path $Proj "LICENSE") (Join-Path $Stage "LICENSE")

# 4. zip with forward-slash entries (PS 5.1 Compress-Archive writes backslashes)
$ZipPath = Join-Path $Rel "$Name.zip"
if (Test-Path $ZipPath) { Remove-Item $ZipPath -Force }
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
if ($n -lt 4) { throw "zip only got $n entries - staging looks incomplete" }
Write-Host ("  zip: {0}  ({1} entries, {2:N2} MB)" -f (Split-Path $ZipPath -Leaf), $n, ((Get-Item $ZipPath).Length / 1MB))

# 5. drop staging; release\ keeps exactly one RGNANO zip (other products stay)
if (Test-Path $Stage) { Remove-Item $Stage -Recurse -Force }
Get-ChildItem $Rel -Filter 'MuMuPlayer-RGNANO v*.zip' -File |
    Where-Object { $_.FullName -ne $ZipPath } |
    ForEach-Object { Remove-Item $_.FullName -Force; Write-Host "removed stale $($_.Name)" }

Write-Host ""
Write-Host "== done =="
Get-ChildItem $Rel -File |
    Where-Object { $_.Name -like 'MuMuPlayer-RGNANO*' } |
    ForEach-Object { "{0,9}  {1}" -f $_.Length, $_.Name }
Write-Host ("  release\ contents: {0}" -f ((Get-ChildItem $Rel | Select-Object -ExpandProperty Name) -join ', '))
