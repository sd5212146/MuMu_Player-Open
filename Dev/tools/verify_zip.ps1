$ErrorActionPreference = 'Stop'
# Verify the release artifact itself (release\ holds only the zip now, so there is
# no staging tree to diff against): extract and compare against the real sources.
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression

# Paths derive from this script's own folder (Dev\tools): devRoot = Dev\, projRoot = repo root\.
$devRoot = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$root    = "$devRoot\release"
$src     = "$projRoot\h700"
# Readme source lives next to this script (release\ holds only the zip)
$docSrc  = "$PSScriptRoot\readme-h700.txt"
$sdl2    = "$devRoot\deps\sdl2.zip"
$pillow  = "$devRoot\deps\pillow.tar.gz"
$version = (Select-String -Path "$src\core\config.py" -Pattern '^VERSION = "([^"]+)"').Matches[0].Groups[1].Value
$zipPath = Join-Path $root ("MuMuPlayer-H700 v{0}.zip" -f $version)
if (-not (Test-Path $zipPath)) { throw "no such zip: $zipPath" }

# expected entries: everything under mu_music + the two bootstrap deps + launcher + icon + doc
# (pycache from the local tree never goes into the zip, so it must not be expected either)
$srcFiles = @(Get-ChildItem $src -Recurse -File | Where-Object {
    $_.FullName -notmatch '\\__pycache__\\' -and $_.Extension -ne '.pyc'
})
$want = @($srcFiles | ForEach-Object {
    'Roms/APPS/mu_music/' + $_.FullName.Substring($src.Length + 1).Replace('\', '/')
})
$want += 'Roms/APPS/mu_music/sdl2.zip', 'Roms/APPS/mu_music/pillow.tar.gz'
$want += 'Roms/APPS/MuMuPlayer.sh', 'Roms/APPS/Imgs/MuMuPlayer.png', 'Readme.txt', 'Updata.txt', 'LICENSE'

$fail = 0
function Chk([bool]$ok, [string]$msg) {
    if ($ok) { Write-Host "  OK    $msg" }
    else { $script:fail++; Write-Host "  FAIL  $msg" }
}

Write-Host "=== verify $(Split-Path $zipPath -Leaf) (v$version) ==="
# 产品并存后(音乐 H700 / 音乐 MIYOO / 音乐 Android / 音乐 GW),“只留一个包”只能按
# 产品比:同产品多余才报,别的产品的包允许并存。
# (Android 从 v1.0.12 起也是 zip:apk + Readme.txt + Updata.txt + LICENSE)
$allow = @('MuMuPlayer-MIYOO v*.zip', 'MuMuPlayer-Android v*.zip', 'MuMuPlayer-GW v*.zip', 'MuMuPlayer-Switch v*.zip', 'MuMuPlayer-RGNANO v*.zip')
$self  = Split-Path $zipPath -Leaf
$extra = @(Get-ChildItem $root | Where-Object {
    $n = $_.Name
    if ($n -eq $self) { return $false }
    foreach ($pat in $allow) { if ($n -like $pat) { return $false } }
    return $true
})
Chk ($extra.Count -eq 0) ("release\ 同产品只应有一个包(其它产品的包可并存),多余: $($extra.Name -join ', ')")

$a = [System.IO.Compression.ZipFile]::OpenRead($zipPath)
try {
    $names = @($a.Entries | ForEach-Object { $_.FullName })
    Chk ($names.Count -eq $want.Count) ("entries = $($names.Count) (expected $($want.Count))")
    Chk (@($names | Where-Object { $_ -like '*\*' }).Count -eq 0) 'no backslash separators in entry names'
    Chk (@($names | Where-Object { $_ -like '*__pycache__*' -or $_ -like '*.pyc' }).Count -eq 0) 'no __pycache__ / *.pyc'
    $missing = @($want | Where-Object { $names -notcontains $_ })
    Chk ($missing.Count -eq 0) "all expected entries present (missing: $($missing -join ', '))"
    $surprise = @($names | Where-Object { $want -notcontains $_ })
    Chk ($surprise.Count -eq 0) "no unexpected entries ($($surprise -join ', '))"
} finally { $a.Dispose() }

# extract with the .NET/zip semantics and compare byte-for-byte against sources
$dst = Join-Path $env:TEMP ('muzip_' + [guid]::NewGuid().ToString('N').Substring(0, 8))
try {
    Expand-Archive -Path $zipPath -DestinationPath $dst -Force
    $diff = @()
    foreach ($f in $srcFiles) {
        $relName = 'Roms/APPS/mu_music/' + $f.FullName.Substring($src.Length + 1).Replace('\', '/')
        $out = Join-Path $dst ($relName.Replace('/', '\'))
        if (-not (Test-Path $out) -or
            (Get-FileHash $out -Algorithm SHA1).Hash -ne (Get-FileHash $f.FullName -Algorithm SHA1).Hash) {
            $diff += $relName
        }
    }
    Chk ($diff.Count -eq 0) "packaged sources identical to $src ($($diff.Count) diff)"
    foreach ($p in @(@('Roms/APPS/mu_music/sdl2.zip', $sdl2),
                     @('Roms/APPS/mu_music/pillow.tar.gz', $pillow))) {
        $out = Join-Path $dst $p[0].Replace('/', '\')
        $ok = (Test-Path $out) -and (Test-Path $p[1]) -and
              ((Get-FileHash $out -Algorithm SHA1).Hash -eq (Get-FileHash $p[1] -Algorithm SHA1).Hash)
        Chk $ok "dep bootstrap package $(Split-Path $p[0] -Leaf)"
    }
    # launcher script: LF only, and it must point at the sibling mu_music folder
    $shRaw = [System.IO.File]::ReadAllText((Join-Path $dst 'Roms\APPS\MuMuPlayer.sh'))
    Chk ($shRaw -notmatch "`r") 'MuMuPlayer.sh uses LF line endings'
    Chk ($shRaw -match 'progdir.*mu_music') 'MuMuPlayer.sh resolves mu_music next to itself'
    # version + doc consistency inside the artifact
    $cfg = Get-Content (Join-Path $dst 'Roms\APPS\mu_music\core\config.py') -Encoding UTF8
    Chk (($cfg | Select-String -Pattern ('^VERSION = "' + [regex]::Escape($version) + '"')).Count -eq 1) "config.py VERSION = $version"
    $rd  = @(Get-Content (Join-Path $dst 'Readme.txt') -Encoding UTF8)
    Chk ($rd[0] -match ("v" + [regex]::Escape($version))) "Readme first line carries v$version"
    $rdSrc = @(Get-Content $docSrc -Encoding UTF8)
    # body must be the doc source with only the header line allowed to differ
    Chk (@($rd | Select-Object -Skip 1).Count -eq @($rdSrc | Select-Object -Skip 1).Count) 'Readme body length matches the doc source'
    # GPL: 分发二进制必须随包带上许可证全文,且与仓库根那份一致
    $licOut = Join-Path $dst 'LICENSE'
    $licSrc = Join-Path $projRoot 'LICENSE'
    $licOk = (Test-Path $licOut) -and (Test-Path $licSrc) -and
             ((Get-FileHash $licOut -Algorithm SHA1).Hash -eq (Get-FileHash $licSrc -Algorithm SHA1).Hash)
    Chk $licOk 'LICENSE identical to repo LICENSE'
} finally {
    Remove-Item $dst -Recurse -Force
}

if ($fail) { Write-Host "=== $fail CHECK(S) FAILED ==="; exit 1 }
Write-Host '=== all checks passed ==='
