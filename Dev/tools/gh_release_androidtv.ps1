$ErrorActionPreference = 'Stop'
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
# One-shot push of the AndroidTV zip to GitHub Releases.
# Follows gh_release.ps1 conventions but scoped to AndroidTV only (new 7th product).
$devRoot  = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$relDir   = Join-Path $devRoot 'release'
$repo     = 'sd5212146/MuMu_Player-Open'
$proxy    = 'socks5h://127.0.0.1:10808'

$gradle = Join-Path $projRoot 'AndroidTV\app\build.gradle'
$mv = Select-String -Path $gradle -Pattern 'versionName\s+"([^"]+)"' | Select-Object -First 1
if (-not $mv) { throw "versionName not found in $gradle" }
$ver = $mv.Matches[0].Groups[1].Value
$tag = "v$ver"
$zip = Join-Path $relDir "MuMuPlayer-AndroidTV v$ver.zip"
if (-not (Test-Path $zip)) { throw "zip not found: $zip (先跑 make_release_androidtv.ps1)" }

# Changelog section from Updata.txt
$upTxt = Join-Path $PSScriptRoot 'Updata.txt'
$ls = @(Get-Content $upTxt -Encoding UTF8)
$s = -1; $e = $ls.Count
for ($i = 0; $i -lt $ls.Count; $i++) {
    if ($s -lt 0) {
        if ($ls[$i] -match ('^v' + [regex]::Escape($ver) + '(\s|/|\(|$)')) { $s = $i }
    } elseif ($ls[$i] -match '^v\d') { $e = $i; break }
}
if ($s -lt 0) { throw "Updata.txt 里找不到 v$ver 的小节" }
$changes = (@($ls[($s + 1)..($e - 1)] | Where-Object { $_.Trim() -ne '' }) -join "`n").Trim()

$instTv = '把 `MuMuPlayer-AndroidTV v' + $ver + '.zip` 解压,将里面的 apk 通过 adb 或 U 盘安装到 Android TV 设备(Android 9.0+);应用会同时注册 LAUNCHER 与 LEANBACK_LAUNCHER,TV 桌面出现 "MuMu Player TV"。遥控器 MENU 短按三页循环(音乐库↔播放页↔设置页),BACK 切上一页,播放页 BACK×2 退出;音乐库 ↑↓ 选 · → 进入 · ← 返回 · OK 播放;播放页/全屏按键统一:↑ 切播放模式,↓ 收藏,←→ 快退快进(同向双击切歌),OK 播放/暂停,OK 长按进/退全屏。'
$name = "MuMuPlayer AndroidTV $tag"
$body = "## 安装`n### Android TV`n$instTv`n`n## 更新日志`n$changes`n`n本次只发布 Android TV 端;H700 / MIYOO / 安卓手机 / GW / Switch / RG Nano 在各自对应 release。`n包内带 Readme.txt 与 Updata.txt;完整历史见仓库 Dev/tools/Updata.txt。本项目以 GPL-3.0 发布,包内含 LICENSE。"

# Credentials via git credential fill (same token as push)
$env:GIT_TERMINAL_PROMPT = '0'
$credOut = ("protocol=https`nhost=github.com`npath=$repo.git`n`n" | git credential fill 2>$null)
$tok = ($credOut | Select-String '^password=' | ForEach-Object { $_.Line.Substring(9) })
if (-not $tok) { throw 'git 凭据管理器里没有 github.com 的凭据(先 git push 一次让它记住)' }
$cfg = Join-Path $env:TEMP ('gh_curl_cfg_{0}.txt' -f $PID)
Set-Content -Path $cfg -Value @(
    "proxy = `"$proxy`""
    "header = `"Authorization: Bearer $tok`""
    'header = "Accept: application/vnd.github+json"'
    'header = "X-GitHub-Api-Version: 2022-11-28"'
) -Encoding ASCII

function Invoke-Curl([string[]]$curlArgs) {
    $r = & curl.exe --config $cfg -sS --max-time 300 @curlArgs
    return ($r -join "`n")
}

try {
    $api = "https://api.github.com/repos/$repo"
    $relId = $null
    $exist = Invoke-Curl @("$api/releases/tags/$tag")
    try { $ej = $exist | ConvertFrom-Json } catch { $ej = $null }
    if ($ej -and $ej.id) {
        $relId = [long]$ej.id
        Write-Output ("release {0} 已存在(id={1}),同步标题/说明并检查附件..." -f $tag, $relId)
        $pl = @{ name = $name; body = $body } | ConvertTo-Json -Depth 5
        $pf = Join-Path $env:TEMP ("gh_rel_p_{0}_{1}.json" -f $tag, $PID)
        [IO.File]::WriteAllText($pf, $pl, (New-Object System.Text.UTF8Encoding($false)))
        $null = Invoke-Curl @('-X', 'PATCH', '-H', 'Content-Type: application/json', '--data-binary', "@$pf", "$api/releases/$relId")
        Remove-Item $pf -Force -ErrorAction SilentlyContinue
        $want = (Split-Path $zip -Leaf) -replace ' ', '.'
        $have = @($ej.assets | ForEach-Object { $_.name })
        if ($have -contains $want) {
            $old = @($ej.assets | Where-Object { $_.name -eq $want })[0]
            $null = Invoke-Curl @('-X', 'DELETE', "$api/releases/assets/$($old.id)")
            Write-Output ("  已删除旧附件: {0},准备重传" -f $want)
        }
    } else {
        $payload = @{ tag_name = $tag; target_commitish = 'main'; name = $name
                      body = $body; draft = $false; prerelease = $false } | ConvertTo-Json -Depth 5
        $jf = Join-Path $env:TEMP ("gh_rel_{0}_{1}.json" -f $tag, $PID)
        [IO.File]::WriteAllText($jf, $payload, (New-Object System.Text.UTF8Encoding($false)))
        $resp = Invoke-Curl @('-X', 'POST', '-H', 'Content-Type: application/json', '--data-binary', "@$jf", "$api/releases")
        Remove-Item $jf -Force -ErrorAction SilentlyContinue
        try { $rj = $resp | ConvertFrom-Json } catch { $rj = $null }
        if (-not $rj -or -not $rj.id) {
            $back = Invoke-Curl @("$api/releases/tags/$tag")
            try { $rj = $back | ConvertFrom-Json } catch { $rj = $null }
        }
        if (-not $rj -or -not $rj.id) { throw "create release failed: $resp" }
        $relId = [long]$rj.id
        Write-Output ("release {0} ready: id={1} html={2}" -f $tag, $relId, $rj.html_url)
    }

    $enc = [Uri]::EscapeDataString((Split-Path $zip -Leaf))
    Write-Output ("  uploading {0} ({1:N2} MB) ..." -f (Split-Path $zip -Leaf), ((Get-Item $zip).Length / 1MB))
    $up = Invoke-Curl @('-X', 'POST', '-H', 'Content-Type: application/zip', '--data-binary', "@$zip",
                        "https://uploads.github.com/repos/$repo/releases/$relId/assets?name=$enc")
    try { $aj = $up | ConvertFrom-Json } catch { throw "bad upload response: $up" }
    if (-not $aj.id) { throw "asset upload failed: $up" }
    Write-Output ("  asset: {0}  size={1}  state={2}" -f $aj.name, $aj.size, $aj.state)
    Write-Output 'DONE'
} finally {
    Remove-Item $cfg -Force -ErrorAction SilentlyContinue
}
