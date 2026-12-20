param([string]$Local = '')
$ErrorActionPreference = 'Stop'
# 推送测试音乐到设备 /mnt/mmc/Music,保持 Creation / Light Music 目录结构
# 说明:Windows 自带 bsdtar 在部分韩文/日文文件名上会崩溃并截断归档,
#       因此改用 .NET ZipFile 打包 + 设备端 python zipfile 解压。
# 音乐源目录:-Local 传入 > 环境变量 MU_MUSIC_SRC > Dev\_tmp\MP3
$devRoot = Split-Path -Parent $PSScriptRoot
$scratch = "$devRoot\_tmp"
$tools   = $PSScriptRoot
if (-not $Local) { $Local = $env:MU_MUSIC_SRC }
if (-not $Local) { $Local = "$scratch\MP3" }
$zip     = "$scratch\mp3.zip"
if (-not (Test-Path $scratch)) { New-Item -ItemType Directory -Force -Path $scratch | Out-Null }
if (-not (Test-Path $Local)) { throw "music source dir not found: $Local (use -Local or set MU_MUSIC_SRC)" }

if (Test-Path $zip) { Remove-Item $zip -Force }
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::CreateFromDirectory($local, $zip, 'Optimal', $false)
Write-Host ("PACKED {0:N1} MB" -f ((Get-Item $zip).Length / 1MB))
$entries = [System.IO.Compression.ZipFile]::OpenRead($zip)
Write-Host ("条目数: {0}" -f $entries.Entries.Count)
$entries.Dispose()

# 传到卡上再解压(/tmp 是 tmpfs,放不下几百 MB)
& powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" $zip "/mnt/mmc/Music"
& powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" "$tools\unpack_music.sh" "/tmp"
& powershell -ExecutionPolicy Bypass -File "$tools\rc.ps1" "sed -i 's/\r$//' /tmp/unpack_music.sh; bash /tmp/unpack_music.sh" 900
