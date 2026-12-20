$ErrorActionPreference = 'Stop'
# User rule (2026-12-18): release\ must end up holding EXACTLY ONE artifact -
# MuMuPlayer v<version>.zip. Everything else is built in a throwaway staging
# folder and deleted again, because the end user just unzips and copies Roms\
# to the SD card root (one step, see Readme section 1).
# Paths derive from this script's own folder (Dev\tools), so moving the tree needs
# no edits here: devRoot = Dev\, projRoot = repo root\.
$devRoot   = Split-Path -Parent $PSScriptRoot
$projRoot  = Split-Path -Parent $devRoot
$root      = "$devRoot\release"
$stage     = "$root\_stage"
$rel       = "$stage\Roms\APPS"
$docSrc    = "$PSScriptRoot\readme-h700.txt"
$old       = "$root\MuMuPlayer"
$src       = "$projRoot\h700"
$sdl2      = "$devRoot\deps\sdl2.zip"
$pillow    = "$devRoot\deps\pillow.tar.gz"
$version = (Select-String -Path "$src\core\config.py" -Pattern '^VERSION = "([^"]+)"').Matches[0].Groups[1].Value

# User rule: no digit 4 anywhere in the version string (superstition).
if ($version -match '4') {
    throw "VERSION '$version' contains digit 4 - bump it (e.g. 0.1.4 -> 0.1.5)"
}

# 0) 干净的 staging 目录(每次全量重建,不留上一次的残留)
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
New-Item -ItemType Directory -Force -Path $rel | Out-Null

# 1) 程序本体
$app = "$rel\mu_music"
if (Test-Path $app) { Remove-Item $app -Recurse -Force }
New-Item -ItemType Directory -Force -Path $app, "$rel\Imgs" | Out-Null
Copy-Item "$src\*" $app -Recurse -Force
Get-ChildItem $app -Recurse -Directory -Filter __pycache__ | Remove-Item -Recurse -Force
Get-ChildItem $app -Recurse -Filter *.pyc | Remove-Item -Force

# 2) 依赖自举包(缺 PySDL2 / Pillow 时程序自己解压安装,无需联网)
if (Test-Path $sdl2) { Copy-Item $sdl2 "$app\sdl2.zip" -Force }
if (Test-Path $pillow) { Copy-Item $pillow "$app\pillow.tar.gz" -Force }

# 3) 启动器(与设备端 deploy.sh 保持一致)
$sh = @'
#!/bin/bash
progdir="$(cd "$(dirname "$0")" || exit; pwd)"/mu_music
export PYSDL2_DLL_PATH="/usr/lib"
python3 ${progdir}/main.py > /tmp/mu_music.log 2>&1
'@
[System.IO.File]::WriteAllText("$rel\MuMuPlayer.sh", $sh.Replace("`r`n", "`n"),
    (New-Object System.Text.UTF8Encoding($false)))

# 4) 图标
Copy-Item "$src\logo.png" "$rel\Imgs\MuMuPlayer.png" -Force

# 5) Readme: source of truth lives in Dev\tools\readme-h700.txt (release\ holds
#    only the zip). Sync the header version from config.VERSION into the staged copy.
#    String literals kept ASCII-only: Windows PowerShell 5.1 reads .ps1 as ANSI
#    when there is no BOM, so non-ASCII in literals can break parsing.
$readmeSrc = $docSrc
$readmeOut = "$stage\Readme.txt"
if (-not (Test-Path $readmeSrc)) {
    throw "missing Readme source: $readmeSrc"
}
$lines = @(Get-Content $readmeSrc -Encoding UTF8)
if ($lines.Count -gt 0 -and $lines[0] -match 'v[0-9]+(\.[0-9]+)*') {
    $lines[0] = $lines[0] -replace 'v[0-9]+(\.[0-9]+)*', "v$version"
    [System.IO.File]::WriteAllText($readmeOut, ($lines -join "`r`n") + "`r`n",
        (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "Readme staged with v$version (source untouched)"
} else {
    Write-Host "Readme header has no version token; copied as is"
    Copy-Item $readmeSrc $readmeOut -Force
}

# 5b) Updata.txt (changelog) staged at zip root, packaged alongside Readme
$upSrc = "$PSScriptRoot\Updata.txt"
if (Test-Path $upSrc) {
    Copy-Item $upSrc "$stage\Updata.txt" -Force
    Write-Host "Updata staged"
} else {
    Write-Host "no Updata source at $upSrc, skipping"
}

# 5c) LICENSE (GPL-3.0) staged at zip root: distributing the binary without the
#     licence text would not satisfy the licence, so this one is mandatory.
$licSrc = "$projRoot\LICENSE"
if (-not (Test-Path $licSrc)) { throw "missing LICENSE: $licSrc" }
Copy-Item $licSrc "$stage\LICENSE" -Force
Write-Host "LICENSE staged"

Write-Host "=== release v$version ==="
Get-ChildItem $stage -Recurse -File | ForEach-Object {
    "  {0,9}  {1}" -f $_.Length, $_.FullName.Replace("$stage\", '')
}
# 6) Zip the staged tree (user rule, every build from now on):
#      release\MuMuPlayer v<version>.zip   containing  Roms/... + Readme.txt
#    Entries are added one by one with forward slashes ON PURPOSE:
#    PowerShell 5.1 Compress-Archive / ZipFile.CreateFromDirectory write "\"
#    separators (see NOTES 5.7), which non-Windows tools extract as a single
#    file literally named "Roms\APPS\mu_music\main.py".
$zipPath = Join-Path $root ("MuMuPlayer-H700 v{0}.zip" -f $version)
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression   # ZipArchiveMode enum lives here
Get-ChildItem $root -Filter 'MuMuPlayer-H700 v*.zip' -File |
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
if ($n -lt 20) { throw "zip only got $n entries - staging looks incomplete" }
$bytes = (Get-Item $zipPath).Length
Write-Host ("  zip: {0}  ({1} entries, {2:N2} MB)" -f (Split-Path $zipPath -Leaf), $n, ($bytes / 1MB))

# 7) Leave release\ with the single zip: drop the staging tree and every leftover
#    from the older layouts (all of them are regenerated by this script).
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
foreach ($junk in ($old, "$root\Roms")) {
    if (Test-Path $junk) {
        Remove-Item $junk -Recurse -Force
        Write-Host "removed obsolete $junk (release\ now holds only the zip)"
    }
}
Write-Host ("  release\ contents: {0}" -f ((Get-ChildItem $root | Select-Object -ExpandProperty Name) -join ', '))
