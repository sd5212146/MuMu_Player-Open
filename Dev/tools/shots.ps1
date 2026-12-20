param(
  [string]$List = "lib,songs,player,settings",
  [string]$RemoteDir = "/userdata/mu_music_test"
)
# 打包 -> 上传 -> 解包 -> 逐个离屏渲染 -> 拉回 PNG(截图输出在 Dev\_tmp\shot)
$ErrorActionPreference = 'Stop'
$devRoot = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$src     = "$projRoot\h700"
$tools   = $PSScriptRoot
$scratch = "$devRoot\_tmp"
$tar     = "$scratch\build.tar.gz"
$shot    = "$scratch\shot"
$Names = $List -split ',' | Where-Object { $_.Trim() -ne '' }
if (-not (Test-Path $scratch)) { New-Item -ItemType Directory -Force -Path $scratch | Out-Null }
if (-not (Test-Path $src)) { throw "source dir not found: $src" }
if (Test-Path $tar) { Remove-Item $tar -Force }
tar czf $tar -C $src .
if ($LASTEXITCODE -ne 0) { throw 'tar failed' }
& powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" $tar "/tmp"
& powershell -ExecutionPolicy Bypass -File "$tools\put.ps1" "$tools\check_app.sh" "/tmp"
& powershell -ExecutionPolicy Bypass -File "$tools\rc.ps1" "mkdir -p $RemoteDir; tar xzf /tmp/build.tar.gz -C $RemoteDir; find $RemoteDir -maxdepth 1 -name '*.pyc' -delete; sed -i 's/\r$//' /tmp/check_app.sh; bash /tmp/check_app.sh $RemoteDir" 180
foreach ($n in $Names) {
  Write-Host "===== SHOT: $n ====="
  $cmd = "cd $RemoteDir; rm -f /tmp/mu_frame.png; PYSDL2_DLL_PATH=/usr/lib MU_OFFSCREEN=1 python3 main.py $n 2>&1 | tail -25"
  & powershell -ExecutionPolicy Bypass -File "$tools\rc.ps1" $cmd 180
  & powershell -ExecutionPolicy Bypass -File "$tools\get.ps1" "/tmp/mu_frame.png" "$shot\$n"
  $local = "$shot\$n\mu_frame.png"
  if (Test-Path $local) {
    Move-Item -Force $local "$shot\$n\$n.png"
    Write-Host ("SAVED {0}  {1} bytes" -f "$shot\$n\$n.png", (Get-Item "$shot\$n\$n.png").Length)
  } else {
    Write-Host "NO FRAME for $n"
  }
}
