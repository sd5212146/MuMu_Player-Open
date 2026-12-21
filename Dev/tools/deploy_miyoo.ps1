# 把 miyoo\ 推到 MIYOO 设备 /mnt/sdcard/App/MuMuPlayer/
# 用法: .\deploy_miyoo.ps1 [-Device 序列号]
param(
    [string]$Device = "7ba545be793bd641",
    [string]$Src = "",
    [string]$Dst = "/mnt/sdcard/App/MuMuPlayer"
)
$ErrorActionPreference = "Stop"
# -Src 缺省时按脚本自身位置推断(Dev\tools -> 仓库根\miyoo)
if (-not $Src) {
    $projRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
    $Src = Join-Path $projRoot 'miyoo'
}
if (-not (Test-Path "$Src\core\config.py")) { throw "source not found: $Src" }
$version = (Select-String -Path "$Src\core\config.py" -Pattern '^VERSION = "([^"]+)"').Matches[0].Groups[1].Value
Write-Host "=== deploy MIYOO v$version -> ${Dst} ==="
# adb 把“N files pushed / 速度”这类摘要写到 **stderr**,PowerShell 在 Stop 模式下
# 会把第一个 push 就当成异常终止脚本(表现为 ExitCode=1 但只推了 core)。
# 真失败靠下面的 $LASTEXITCODE 与末尾版本号比对判,所以这里改成 Continue。
$ErrorActionPreference = "Continue"

# 逐 top-level 项推。坑 1:`adb push <本地目录> <远端目录>/` 推的是**内容**而不是
# 目录本身(会把 core/*.py 平铺到 App 根),所以目标要写成 $Dst/<名字>。
# 坑 2(2026-12-20 踩到):$Dst/<名字> 已存在时再 `adb push <目录> $Dst/<名字>`
# 会把整个目录再嵌一层成 core/core(旧文件不被覆盖,版本号校验报 0.3.9M)。
# 所以目录一律先 mkdir 再推 `<目录>\.`(只推内容,不推目录自身)。
Get-ChildItem $Src | Where-Object { $_.Name -notin @("__pycache__") } | ForEach-Object {
    if ($_.PSIsContainer) {
        $target = "$Dst/$($_.Name)"
        adb -s $Device shell "mkdir -p $target" | Out-Null
        adb -s $Device push "$($_.FullName)\." "$target/" | Out-Null
    } else {
        $target = "$Dst/"
        adb -s $Device push $_.FullName $target | Out-Null
    }
    if ($LASTEXITCODE -ne 0) { throw "push failed: $($_.Name)" }
    Write-Host "  pushed $($_.Name) -> $target"
}
# 清掉可能推上去的 pycache / pyc,以及早期误平铺到 App 根的模块文件
$flat = @('__init__.py','config.py','library.py','player.py','tags.py','batch.py',
          'logger.py','eq.py','deps.py','installer.py','i18n.py','lyrics.py',
          'cover.py','app.py','graphic.py','theme.py','input.py')
$rm = ($flat | ForEach-Object { "$Dst/$_" }) -join ' '
adb -s $Device shell "rm -f $rm; find $Dst -name __pycache__ -type d -exec rm -rf {} + 2>/dev/null; find $Dst -name '*.pyc' -delete 2>/dev/null; tr -d '\r' < $Dst/launch.sh > /tmp/l.sh; mv /tmp/l.sh $Dst/launch.sh; chmod +x $Dst/launch.sh; ls $Dst"
# 版本号必须与本地一致(防止推了一半 / 目录不对)
$dev = (adb -s $Device shell "grep '^VERSION' $Dst/core/config.py") -join ''
Write-Host "  设备 config.py:$dev"
if (-not $dev.Contains($version)) { throw "设备上版本号不是 $version" }
