#!/bin/bash
# 在设备上解压 mp3.zip 到 /mnt/mmc/Music,保持 Creation / Light Music 结构
ZIP=${1:-/mnt/mmc/Music/mp3.zip}
DST=${2:-/mnt/mmc/Music}
echo "unzip $ZIP -> $DST"
rm -rf "$DST/Creation" "$DST/Light Music"
python3 - "$ZIP" "$DST" <<'PY'
import os, sys, zipfile
zip_path, dst = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(zip_path)
n = 0
for info in z.infolist():
    # .NET Framework 的 ZipFile 写入的是反斜杠分隔,必须归一化
    name = info.filename.replace("\\", "/")
    if name.endswith("/") or "__MACOSX" in name:
        continue
    parts = [p for p in name.split("/") if p not in ("", ".", "..")]
    if not parts:
        continue
    base = parts[-1]
    if base.startswith("."):
        continue
    target = os.path.join(dst, *parts)
    d = os.path.dirname(target)
    if d and not os.path.isdir(d):
        os.makedirs(d, exist_ok=True)
    with z.open(info) as src, open(target, "wb") as out:
        out.write(src.read())
    n += 1
print("extracted files:", n)
bad = [f for f in os.listdir(dst) if "\\" in f]
if bad:
    print("异常文件名(含反斜杠):", len(bad))
PY
rm -f "$ZIP"
echo "CRE=$(ls "$DST/Creation" 2>/dev/null | wc -l) LIGHT=$(ls "$DST/Light Music" 2>/dev/null | wc -l)"
df -h /mnt/mmc | tail -1
