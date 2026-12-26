# MuMuPlayer RG Nano 版:Windows 侧一键构建(进 WSL 跑 Dev/tools/build_funkey.sh)
#
#   powershell -ExecutionPolicy Bypass -File Dev\tools\build_funkey.ps1
#   ... -Shot                 额外在 qemu 里渲染一帧,导出 RG_NANO\build\shot.png 到电脑上
#   ... -Card G               构建完把 opk 拷到卡的 Applications 目录
#   ... -Distro Ubuntu-24.04  指定 WSL 发行版(默认取第一个)
param(
    [switch]$Shot,
    [string]$Card = "",
    [string]$Distro = ""
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)

if (-not $Distro) {
    $distros = @(wsl.exe -l -q | ForEach-Object { ($_ -replace "`0", "").Trim() } | Where-Object { $_ })
    if ($distros.Count -eq 0) { throw "没有可用的 WSL 发行版" }
    $Distro = $distros[0]
}

$wslRoot = (wsl.exe -d $Distro -- wslpath -u ($root -replace '\\', '/')).Trim()
if (-not $wslRoot) { throw "WSL 里找不到 $root" }

$args2 = @()
if ($Shot) { $args2 += "--shot" }

Write-Host "== WSL: $Distro"
Write-Host "== repo: $wslRoot"

# 资源(logo -> RGB565 头 + 32x32 图标)在 Windows 侧用带 Pillow 的 Python 生成
& "C:\python-3.13.3\python.exe" "$root\Dev\tools\gen_rgn_assets.py"
if ($LASTEXITCODE -ne 0) { throw "资源生成失败" }

wsl.exe -d $Distro -- bash -c "sed -i 's/\r$//' '$wslRoot/Dev/tools/build_funkey.sh'; bash '$wslRoot/Dev/tools/build_funkey.sh' $($args2 -join ' ')"
if ($LASTEXITCODE -ne 0) { throw "构建失败 (exit $LASTEXITCODE)" }

if ($Shot) {
    $bmp = Join-Path $root "RG_NANO\build\shot.bmp"
    $png = Join-Path $root "RG_NANO\build\shot.png"
    if ((Test-Path $bmp) -and -not (Test-Path $png)) {
        & "C:\python-3.13.3\python.exe" -c "from PIL import Image;import sys;Image.open(sys.argv[1]).convert('RGB').save(sys.argv[2]);print('png ok')" $bmp $png
    }
    if (Test-Path $png) {
        Write-Host ""
        Write-Host "== 界面图(240x240): $png"
    } else {
        Write-Warning "没生成 shot.png(qemu 渲染失败?)"
    }
    $lg = Join-Path $root "RG_NANO\build\selftest.log"
    if (Test-Path $lg) { Write-Host "== 自检日志: $lg" }
}

if ($Card) {
    $opk = Join-Path $root "RG_NANO\dist\MuMuPlayer.opk"
    $dst = "$($Card.TrimEnd(':','\')):\Applications\MuMuPlayer.opk"
    if (-not (Test-Path $opk)) { throw "没有 $opk" }
    if (-not (Test-Path "$($Card.TrimEnd(':','\')):\")) { throw "盘符 $Card 不存在" }
    Copy-Item -LiteralPath $opk -Destination $dst -Force
    Write-Host ""
    Write-Host "== 已拷到 $dst(安全弹出后插回机器即可)"
}
