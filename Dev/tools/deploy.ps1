param([string]$Logo = '')
$ErrorActionPreference = 'Stop'
# 部署到 SD 卡应用目录(供启动器菜单启动) —— 本设备上唯一能让 SDL 拿到屏幕的方式
# 路径由脚本自身位置(Dev\tools)推断:devRoot = Dev\,projRoot = 仓库根
$devRoot = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$src     = "$projRoot\h700"
$tools   = $PSScriptRoot
$scratch = "$devRoot\_tmp"
$tar     = "$scratch\build.tar.gz"
$logo    = $Logo
$pillow  = "$devRoot\deps\pillow.tar.gz"
if (-not (Test-Path $scratch)) { New-Item -ItemType Directory -Force -Path $scratch | Out-Null }
if (-not (Test-Path $src)) { throw "source dir not found: $src" }
if (Test-Path $tar) { Remove-Item $tar -Force }
tar czf $tar -C $src .
if ($LASTEXITCODE -ne 0) { throw 'tar failed' }
& powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" $tar "/tmp"
if ($logo -and (Test-Path $logo)) { & powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" $logo "/tmp" }
# Pillow 自举包只在设备上不存在时传一次(每次部署都传白等 1 秒)
$hasp = (& powershell -ExecutionPolicy Bypass -File "$tools\rc.ps1" "test -f /tmp/pillow.tar.gz && echo YES || echo NO" 30) -join ''
if ($hasp -notmatch 'YES' -and (Test-Path $pillow)) {
    & powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" $pillow "/tmp"
}
& powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" "$tools\deploy.sh" "/tmp"
& powershell -ExecutionPolicy Bypass -File "$tools\rc.ps1" "rm -rf /userdata/mu_music_test; mkdir -p /userdata/mu_music_test; tar xzf /tmp/build.tar.gz -C /userdata/mu_music_test; sed -i 's/\r$//' /tmp/deploy.sh; bash /tmp/deploy.sh" 180
