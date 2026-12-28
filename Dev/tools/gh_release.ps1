# 把 Dev\release\ 里的发布包发到 GitHub Releases:**一个 tag / 一个 release,六个附件**
# (H700 zip + MIYOO zip + Android zip + GW zip + Switch zip + RGNANO zip),各端版本号不一致直接 throw。
# 用法: powershell -ExecutionPolicy Bypass -File Dev\tools\gh_release.ps1 [-DryRun] [-ReplaceAssets] [-Only gw,switch] [-Proxy socks5h://127.0.0.1:10808]
#  - -Only h700,miyoo,android,gw,switch,rgnano : 只处理指定产品(单端重传时不用陪着上传 27MB 的安卓包)
# 说明:
#  - 凭据用 git 的 Windows 凭据管理器里已存的那份(与 git push 同一份),脚本里不写 token;
#  - 本机访问 github 走 v2rayN 的 socks5,可用 -Proxy 覆盖;
#  - 已存在的 tag 不重复建,只在缺附件时补传(幂等,可反复跑);
#  - -ReplaceAssets: 同名附件已存在时先删旧再传新(包体内容改了就用这个);
#  - 更新日志自动取 Dev\tools\Updata.txt 里与 H700 版本号对应的那一节,
#    G&W 版单独取 Dev\tools\updata-gw.txt 的同名小节追加在正文里;
#  - GitHub 会把附件名里的空格换成点: MuMuPlayer-H700 v0.3.15.zip -> MuMuPlayer-H700.v0.3.15.zip
#  (本文件含中文字符串,必须保存为 UTF-8 with BOM —— PS 5.1 否则按 ANSI 读会解析错)
param(
    [string]$Proxy = 'socks5h://127.0.0.1:10808',
    [switch]$DryRun,
    [switch]$ReplaceAssets,
    [string]$Only = ''
)
$ErrorActionPreference = 'Stop'
# curl 输出是 UTF-8,PS 5.1 控制台默认按 ANSI(GBK) 解码:中文会变乱码,
# 而且 GBK 双字节会吞掉后面 JSON 转义的 `\`,导致 ConvertFrom-Json 直接报错。
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
$devRoot  = Split-Path -Parent $PSScriptRoot
$projRoot = Split-Path -Parent $devRoot
$relDir   = Join-Path $devRoot 'release'
$repo     = 'sd5212146/MuMu_Player-Open'

function Get-Version([string]$cfgPath) {
    (Select-String -Path $cfgPath -Pattern '^VERSION = "([^"]+)"').Matches[0].Groups[1].Value
}
$vH = Get-Version (Join-Path $projRoot 'h700\core\config.py')
$vM = Get-Version (Join-Path $projRoot 'miyoo\core\config.py')
$ga = Select-String -Path (Join-Path $projRoot 'android\app\build.gradle') -Pattern 'versionName\s+"([^"]+)"' | Select-Object -First 1
if (-not $ga) { throw 'android\app\build.gradle 里找不到 versionName' }
$vA = $ga.Matches[0].Groups[1].Value
# G&W 版的版本源头 = GW\Makefile 的 CORE_VERSION 默认值
$gg = Select-String -Path (Join-Path $projRoot 'GW\Makefile') -Pattern '^CORE_VERSION \?= ([0-9.]+)' | Select-Object -First 1
if (-not $gg) { throw 'GW\Makefile 里找不到 CORE_VERSION' }
$vG = $gg.Matches[0].Groups[1].Value
# Switch 版的版本源头 = Switch\source\settings.h 的 MUMU_VERSION
$gs = Select-String -Path (Join-Path $projRoot 'Switch\source\settings.h') -Pattern '#define MUMU_VERSION "([^"]+)"' | Select-Object -First 1
if (-not $gs) { throw 'Switch\source\settings.h 里找不到 MUMU_VERSION' }
$vS = $gs.Matches[0].Groups[1].Value
# RG Nano 版的版本源头 = RG_NANO\Makefile.funkey 的 MU_VERSION
$gr = Select-String -Path (Join-Path $projRoot 'RG_NANO\Makefile.funkey') -Pattern '^MU_VERSION \?= ([0-9.]+[a-z]?)' | Select-Object -First 1
if (-not $gr) { throw 'RG_NANO\Makefile.funkey 里找不到 MU_VERSION' }
$vR = $gr.Matches[0].Groups[1].Value
# 单端热修(如 MIYOO 1.0.12a / RG Nano 1.0.12b / 安卓 1.0.12c):某端末尾多一个字母后缀,其余端与 H700 同基号。
# 这时热修端单独建一个 tag v<自己版本>、只挂自己包;H700 / 未热修的端留在原基号的 release 里。
# 热修端同号时共用同一个热修 tag;不同号各自单独一个 release。
$hotfixMiyoo = $false
$hotfixAndroid = $false
if (-not ($vH -eq $vM -and $vM -eq $vA)) {
    $sufRe = '^' + [regex]::Escape($vH) + '[A-Za-z]$'
    $mOk = ($vM -eq $vH) -or ($vM -match $sufRe)
    $aOk = ($vA -eq $vH) -or ($vA -match $sufRe)
    if ($mOk -and $aOk) {
        if ($vM -ne $vH) { $hotfixMiyoo = $true }
        if ($vA -ne $vH) { $hotfixAndroid = $true }
    } else {
        throw "三端版本号不一致: H700=$vH MIYOO=$vM Android=$vA"
    }
}
# G&W 版跟基号走(热修时也一样):它进的是基号那个 release
if ($vG -ne $vH) { throw "GW 版本号与基号不一致: GW=$vG H700=$vH(改 GW\Makefile 的 CORE_VERSION 后重新出包)" }
# Switch 版也跟基号走
if ($vS -ne $vH) { throw "Switch 版本号与基号不一致: Switch=$vS H700=$vH(改 Switch\source\settings.h 的 MUMU_VERSION 后重新出包)" }
# RG Nano 版通常也跟基号走;唯一例外是 RG Nano 单端热修(H700/MIYOO/安卓/GW/Switch 同基号,
# 只有 RG_NANO 末尾多一个字母后缀):单独建 tag v<RG_NANO版本>、只挂 RG Nano 包。
$hotfixRgnano = $false
if ($vR -ne $vH) {
    if (($vM -eq $vH -or $hotfixMiyoo) -and ($vA -eq $vH -or $hotfixAndroid) -and $vG -eq $vH -and $vS -eq $vH -and
        $vR -match ('^' + [regex]::Escape($vH) + '[A-Za-z]$')) {
        $hotfixRgnano = $true
    } else {
        throw "RG Nano 版本号与基号不一致: RG_NANO=$vR H700=$vH(改 RG_NANO\Makefile.funkey 的 MU_VERSION 后重新出包)"
    }
}
$baseVer = $vH

# 取更新日志小节:标题行之后,到下一个 "^v<数字>" 行之前
function Get-Section([string]$path, [string]$tag) {
    if (-not (Test-Path $path)) { return '' }
    $ls = @(Get-Content $path -Encoding UTF8)
    $s = -1; $e = $ls.Count
    for ($i = 0; $i -lt $ls.Count; $i++) {
        if ($s -lt 0) {
            if ($ls[$i] -match ('^v' + [regex]::Escape($tag) + '(\s|/|\(|$)')) { $s = $i }
        } elseif ($ls[$i] -match '^v\d') { $e = $i; break }
    }
    if ($s -lt 0) { return '' }
    (@($ls[($s + 1)..($e - 1)] | Where-Object { $_.Trim() -ne '' }) -join "`n").Trim()
}

$upTxt    = Join-Path $PSScriptRoot 'Updata.txt'
$changes  = Get-Section $upTxt $baseVer
if (-not $changes) { throw "Updata.txt 里找不到 v$baseVer 的小节" }
$changesM = Get-Section $upTxt $vM
if (-not $changesM) { $changesM = $changes }
$changesA = Get-Section $upTxt $vA
if (-not $changesA) { $changesA = $changes }
# G&W 版的更新日志在单独的文件里(它不进 H700 那份 Updata.txt)
$changesG = Get-Section (Join-Path $PSScriptRoot 'updata-gw.txt') $vG
$changesS = Get-Section (Join-Path $PSScriptRoot 'updata-switch.txt') $vS
# RG Nano 版的更新日志也在单独的文件里(RG Nano 热修时:基号 release 用基号小节,热修 release 用 v$vR 小节)
$changesR = Get-Section (Join-Path $PSScriptRoot 'updata-rgnano.txt') $vR
$changesRbase = Get-Section (Join-Path $PSScriptRoot 'updata-rgnano.txt') $vH
if (-not $changesRbase) { $changesRbase = $changesR }

# 每个产品按自己的版本号归到对应 release:
#   基号 release(v$baseVer):H700 / Android / GW(非热修时再加 MIYOO)
#   热修 release(v$vM):只有 MIYOO
# 同一个 tag 的多条 item 会重复 PATCH 同一份 name/body(幂等):
# 第一条负责建 release,后面的走“已存在”分支只补附件。
$instH = '解压 `MuMuPlayer-H700 v'  + $baseVer + '.zip` 到 TF 卡根目录(得到 `Roms/APPS/...`),回到启动器菜单进入 "MuMuPlayer"。'
$instA = '解压 `MuMuPlayer-Android v' + $vA + '.zip`,把里面的 apk 传到设备上安装(Android 9.0+;RG Rotate 等掌机做过适配,普通手机/平板也能装)。'
$instG = '解压 `MuMuPlayer-GW v'   + $vG + '.zip` 到 SD 卡根目录(得到 `homebrews/MuMuPlayer.bin`),开机后在自制程序(Homebrews)里选 "MuMuPlayer";歌曲放 `music\`,同名 `.lrc` 当歌词。与机器原有的 MusicPlayer 互不影响。'
$instM = '解压 `MuMuPlayer-MIYOO v' + $vM + '.zip` 到 SD 卡根目录(得到 `App/MuMuPlayer/`),启动器(RApp/dmenu)里出现 "MuMuPlayer"。'
$instS = '把 `MuMuPlayer-Switch v' + $vS + '.zip` 里的 `switch` 文件夹整个复制到 Switch 的 SD 卡根目录(得到 `switch\MuMuPlayer.nro`),进 hbmenu 启动 "MuMuPlayer";歌曲放 SD 卡的 `music\` 文件夹(部分 Switch 的 exFAT 读不了中文/日文文件名,请改拼音/英文名)。'
$instR = '把 `MuMuPlayer-RGNANO v' + $vR + '.zip` 解压到 TF 卡根目录(得到 `Applications/MuMuPlayer.opk`),开机在应用列表(gmenu2x)里进入 "MuMuPlayer";音乐放卡上 `Music\` 目录,封面/歌词自动读内嵌与同名 .lrc。'

$miyooSection = if ($hotfixMiyoo) { "" } else { "### MIYOO Flip 355`n$instM`n`n" }
# 热修时基号 release 里仍挂着 MIYOO 的旧包,正文里点一句免得认错版本
$miyooNote = if ($hotfixMiyoo) { "> MIYOO 请去 **v$vM**(热修版,修了耳机 0% 音量时的电流声);本页那个 MIYOO 包是旧版。`n`n" } else { "" }
# 安卓热修时:基号 release 里仍挂着安卓的旧包,正文里点一句;标题去掉 Android
$androidSection = if ($hotfixAndroid) { "" } else { "### Android`n$instA`n`n" }
$androidNote = if ($hotfixAndroid) { "> 安卓请去 **v$vA**(热修版,手柄按键方案对齐 H700 系列);本页那个安卓包是旧版。`n`n" } else { "" }
# RG Nano 热修时:基号 release 里仍挂着 RG Nano 的旧包,正文里点一句;标题去掉 RG Nano
$rgSection = if ($hotfixRgnano) { "" } else { "### RG Nano(ANBERNIC RG Nano,全志 V3s)`n$instR`n`n" }
$rgNote = if ($hotfixRgnano) { "> RG Nano 请去 **v$vR**(热修版,修了 USB-C 耳机不出声/切不到耳机);本页那个 RG Nano 包是旧版。`n`n" } else { "" }
$nameParts = @('H700')
if (-not $hotfixMiyoo) { $nameParts += 'MIYOO' }
if (-not $hotfixAndroid) { $nameParts += 'Android' }
$nameParts += @('Game & Watch', 'Switch')
if (-not $hotfixRgnano) { $nameParts += 'RG Nano' }
$relNameBase = "MuMuPlayer v$baseVer ($($nameParts -join ' / '))"
$bodyBase = $miyooNote + $androidNote + $rgNote + "## 安装`n" +
            "### H700(ANBERNIC RG34XX-SP)`n$instH`n`n" +
            $miyooSection +
            $androidSection +
            "### Game & Watch(Retro-Go SD)`n$instG`n`n" +
            "### Nintendo Switch(libnx)`n$instS`n`n" +
            $rgSection +
            "## 更新日志`n$changes`n" +
            $(if ($changesG) { "`n## 更新日志 · Game & Watch 版`n$changesG`n" } else { "" }) +
            $(if ($changesS) { "`n## 更新日志 · Switch 版`n$changesS`n" } else { "" }) +
            $(if ($changesRbase) { "`n## 更新日志 · RG Nano 版`n$changesRbase`n" } else { "" }) +
            "`n每个包内都带 Readme.txt 与 Updata.txt;完整历史见仓库 Dev/tools/Updata.txt 与 GW/CHANGELOG.md。本项目以 GPL-3.0 发布,包内含 LICENSE。"

$items = @(
    @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase
       zip = Join-Path $relDir "MuMuPlayer-H700 v$baseVer.zip" }
    @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase
       zip = Join-Path $relDir "MuMuPlayer-GW v$vG.zip" }
    @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase
       zip = Join-Path $relDir "MuMuPlayer-Switch v$vS.zip" }
)
# 热修 release:按热修版本号分组(MIYOO 与 RG Nano 同号时共用同一个 tag,如都在 1.0.12a;
# 不同号时各自单独一个 release,如 MIYOO 1.0.12a 与 RG Nano 1.0.12b)。
$hotfixGroups = @{}
if ($hotfixMiyoo) {
    $k = "v$vM"
    if (-not $hotfixGroups.ContainsKey($k)) { $hotfixGroups[$k] = @() }
    $hotfixGroups[$k] += 'MIYOO'
}
if ($hotfixAndroid) {
    $k = "v$vA"
    if (-not $hotfixGroups.ContainsKey($k)) { $hotfixGroups[$k] = @() }
    $hotfixGroups[$k] += 'Android'
}
if ($hotfixRgnano) {
    $k = "v$vR"
    if (-not $hotfixGroups.ContainsKey($k)) { $hotfixGroups[$k] = @() }
    $hotfixGroups[$k] += 'RG Nano'
}
foreach ($verKey in ($hotfixGroups.Keys | Sort-Object)) {
    $who = @($hotfixGroups[$verKey])
    $whoStr = $who -join ' / '
    $others = @('H700', 'MIYOO', 'Android', 'Game & Watch', 'Switch', 'RG Nano') | Where-Object { $who -notcontains $_ }
    $bodyH = "## 安装`n"
    $chgH = @()
    if ($who -contains 'MIYOO') { $bodyH += "### MIYOO Flip 355`n$instM`n`n"; $chgH += $changesM }
    if ($who -contains 'Android') {
        $bodyH += "### Android`n$instA`n`n"
        if ($chgH -notcontains $changesA) { $chgH += $changesA }
    }
    if ($who -contains 'RG Nano') { $bodyH += "### RG Nano(ANBERNIC RG Nano,全志 V3s)`n$instR`n`n"; $chgH += $changesR }
    $bodyH += "## 更新日志`n" + ($chgH -join "`n`n") + "`n`n" +
              "本次只更新 $whoStr(热修版);其余产品在各自对应版本的 release 里。`n" +
              "包内带 Readme.txt 与 Updata.txt;完整历史见仓库 Dev/tools/Updata.txt。本项目以 GPL-3.0 发布,包内含 LICENSE。"
    $nameH = "MuMuPlayer $whoStr $verKey (hotfix)"
    if ($who -contains 'MIYOO') {
        $items += @{ tag = $verKey; name = $nameH; body = $bodyH
                     zip = Join-Path $relDir "MuMuPlayer-MIYOO v$vM.zip" }
    }
    if ($who -contains 'Android') {
        $items += @{ tag = $verKey; name = $nameH; body = $bodyH
                     zip = Join-Path $relDir "MuMuPlayer-Android v$vA.zip" }
    }
    if ($who -contains 'RG Nano') {
        $items += @{ tag = $verKey; name = $nameH; body = $bodyH
                     zip = Join-Path $relDir "MuMuPlayer-RGNANO v$vR.zip" }
    }
}
if (-not $hotfixMiyoo) {
    $items += @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase
                 zip = Join-Path $relDir "MuMuPlayer-MIYOO v$baseVer.zip" }
} else {
    # 基号 release 里若本地还留着 MIYOO 的基号包,一并保持
    $mBase = Join-Path $relDir "MuMuPlayer-MIYOO v$baseVer.zip"
    if (Test-Path $mBase) {
        $items += @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase; zip = $mBase }
    }
}
if (-not $hotfixAndroid) {
    $items += @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase
                 zip = Join-Path $relDir "MuMuPlayer-Android v$vA.zip" }
} else {
    # 基号 release 里若本地还留着安卓的基号包,一并保持
    $aBase = Join-Path $relDir "MuMuPlayer-Android v$baseVer.zip"
    if (Test-Path $aBase) {
        $items += @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase; zip = $aBase }
    }
}
if (-not $hotfixRgnano) {
    $items += @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase
                 zip = Join-Path $relDir "MuMuPlayer-RGNANO v$vR.zip" }
} else {
    # 基号 release 里若本地还留着 RG Nano 的基号包,一并保持
    $rBase = Join-Path $relDir "MuMuPlayer-RGNANO v$baseVer.zip"
    if (Test-Path $rBase) {
        $items += @{ tag = "v$baseVer"; name = $relNameBase; body = $bodyBase; zip = $rBase }
    }
}

foreach ($it in $items) {
    if (-not (Test-Path $it.zip)) { throw "missing package: $($it.zip) (先跑 make_release*.ps1)" }
}

# -Only:只处理指定产品的包(仍会顺带 PATCH 对应 tag 的标题/说明)
if ($Only) {
    $pick = @($Only.ToLower() -split '[, ]+' | Where-Object { $_ })
    $items = @($items | Where-Object {
        $m = [regex]::Match($_.zip, 'MuMuPlayer-([A-Za-z0-9]+)\s')
        $m.Success -and ($pick -contains $m.Groups[1].Value.ToLower())
    })
    if (-not $items) { throw "-Only '$Only' 没匹配到任何包(可用 h700 / miyoo / android / gw / switch / rgnano)" }
    Write-Output ("-Only: " + (($items | ForEach-Object { Split-Path $_.zip -Leaf }) -join ', '))
}

if ($DryRun) {
    foreach ($it in $items) {
        Write-Output ("[dry-run] {0}  {1}  ({2:N0} bytes)" -f $it.tag, (Split-Path $it.zip -Leaf), (Get-Item $it.zip).Length)
        Write-Output ("  name: " + $it.name)
        Write-Output ("  body lines: " + ($it.body -split "`n").Count)
    }
    exit 0
}

# ---- 认证:从凭据管理器取 token,写进 curl 配置文件(不出现在命令行) ----
$env:GIT_TERMINAL_PROMPT = '0'
$credOut = ("protocol=https`nhost=github.com`npath=$repo.git`n`n" | git credential fill 2>$null)
$tok = ($credOut | Select-String '^password=' | ForEach-Object { $_.Line.Substring(9) })
if (-not $tok) { throw 'git 凭据管理器里没有 github.com 的凭据(先 git push 一次让它记住)' }
$cfg = Join-Path $env:TEMP ('gh_curl_cfg_{0}.txt' -f $PID)
Set-Content -Path $cfg -Value @(
    "proxy = `"$Proxy`""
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
    foreach ($it in $items) {
        $relId = $null
        $exist = Invoke-Curl @("$api/releases/tags/$($it.tag)")
        try { $ej = $exist | ConvertFrom-Json } catch { $ej = $null }
        if ($ej -and $ej.id) {
            $relId = [long]$ej.id
            Write-Output ("release {0} 已存在(id={1}),同步标题/说明并检查附件…" -f $it.tag, $relId)
            # 说明文字可能随 Updata.txt 改过,重新 PATCH 一次保持同步
            $pl = @{ name = $it.name; body = $it.body } | ConvertTo-Json -Depth 5
            $pf = Join-Path $env:TEMP ("gh_rel_p_{0}_{1}.json" -f $it.tag, $PID)
            [IO.File]::WriteAllText($pf, $pl, (New-Object System.Text.UTF8Encoding($false)))
            $null = Invoke-Curl @('-X', 'PATCH', '-H', 'Content-Type: application/json', '--data-binary', "@$pf", "$api/releases/$relId")
            Remove-Item $pf -Force -ErrorAction SilentlyContinue
            # GitHub 把附件名的空格换成点,按那个名字比对是否已传过
            $want = (Split-Path $it.zip -Leaf) -replace ' ', '.'
            $have = @($ej.assets | ForEach-Object { $_.name })
            if ($have -contains $want) {
                if (-not $ReplaceAssets) {
                    Write-Output ("  asset 已存在: {0} —— 跳过(要换包加 -ReplaceAssets 或先在网页上删掉旧附件)" -f $want)
                    continue
                }
                $old = @($ej.assets | Where-Object { $_.name -eq $want })[0]
                $null = Invoke-Curl @('-X', 'DELETE', "$api/releases/assets/$($old.id)")
                Write-Output ("  已删除旧附件: {0},准备重传" -f $want)
            }
        } else {
            $payload = @{ tag_name = $it.tag; target_commitish = 'main'; name = $it.name
                          body = $it.body; draft = $false; prerelease = $false } | ConvertTo-Json -Depth 5
            $jf = Join-Path $env:TEMP ("gh_rel_{0}_{1}.json" -f $it.tag, $PID)
            [IO.File]::WriteAllText($jf, $payload, (New-Object System.Text.UTF8Encoding($false)))
            $resp = Invoke-Curl @('-X', 'POST', '-H', 'Content-Type: application/json', '--data-binary', "@$jf", "$api/releases")
            Remove-Item $jf -Force -ErrorAction SilentlyContinue
            try { $rj = $resp | ConvertFrom-Json } catch { $rj = $null }
            if (-not $rj -or -not $rj.id) {
                # POST 可能已经成功了只是响应没解下来(重复跑会撞 "already exists"),
                # 回查一次 tag 拿 id,别在这里断掉。
                $back = Invoke-Curl @("$api/releases/tags/$($it.tag)")
                try { $rj = $back | ConvertFrom-Json } catch { $rj = $null }
            }
            if (-not $rj -or -not $rj.id) { throw "create release failed: $resp" }
            $relId = [long]$rj.id
            Write-Output ("release {0} ready: id={1} html={2}" -f $it.tag, $relId, $rj.html_url)
        }

        $enc = [Uri]::EscapeDataString((Split-Path $it.zip -Leaf))
        $up = Invoke-Curl @('-X', 'POST', '-H', 'Content-Type: application/zip', '--data-binary', "@$($it.zip)",
                            "https://uploads.github.com/repos/$repo/releases/$relId/assets?name=$enc")
        try { $aj = $up | ConvertFrom-Json } catch { throw "bad upload response: $up" }
        if (-not $aj.id) { throw "asset upload failed: $up" }
        Write-Output ("  asset: {0}  size={1}  state={2}" -f $aj.name, $aj.size, $aj.state)
    }
    Write-Output 'DONE'
} finally {
    Remove-Item $cfg -Force -ErrorAction SilentlyContinue
}
