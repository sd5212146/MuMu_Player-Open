MuMuPlayer-GW 音乐播放器 · 说明
================================

这是什么
  任天堂 Game & Watch(刷 Retro-Go SD 的机器)上的音乐播放器,
  基于作者 Sylver(github.com/sylverb)的 Music homebrew 改造,
  界面与使用习惯按 MuMuPlayer 的风格做。

装在哪里
  SD 卡根目录下的 homebrews\ 里,文件名 MuMuPlayer.bin。

怎么装(解压即 SD 卡根目录)
  1. TF 卡插电脑(或机器连着电脑读出卡)。
  2. 把压缩包里所有文件夹整个复制到 SD 卡根目录,允许覆盖。
     - homebrews\MuMuPlayer.bin  ← 程序本体
     - covers\homebrew\MuMuPlayer.img  ← 启动器里的封面图(可选,换图不用重编译)
  3. 卡插回机器 → 开机 → 自制程序(Homebrews)里会多出一个 "MuMuPlayer"。

和原来的 MusicPlayer 什么关系
  互不影响,是两个独立程序:
    MusicPlayer.bin    = 机器原来带的
    MuMuPlayer.bin     = 这个包新加的
  想退回原样:删掉 homebrews\MuMuPlayer.bin 即可,原程序和数据都不动。

歌曲放哪里
  SD 卡的 music 文件夹(支持子文件夹,可一层层点进去)。
  支持格式:.mp3 / .wav;同名的 .lrc 会当歌词显示(UTF-8 / GB2312 自动识别)。

按键(物理键名)
  音乐库:上下选择 左右翻页 A 进入 B 返回 PAUSE/SET 菜单 SELECT 切页
  播放页:上/下 音量(长按连续) 左/右 单击跳5秒、双击切歌、长按快进快退
          A 播放/暂停 B 返回音乐库 PAUSE/SET 菜单 TIME 播放模式
          START 收藏 SELECT 切页
  (机器上的 SELECT/START/TIME 与系统里的叫法不完全对应,程序里按实测结果映射,
   设置页里有一页完整的「按键说明」。)

设置
  播放页按 SELECT 或导航栏到「设置」:皮肤(8 套,默认粉白)、按键提示开关、
  循环/随机、断点续播、记住上次目录、小图模式、歌词显示与偏移、排序、关于。

存档与设置
  data\homebrew\ 下按程序名生成设置文件;收藏存在 music 目录里的隐藏文件。
  卸载程序不会自动删这些,需要的话自己删。

出问题怎么办
  - 菜单里看不到 MuMuPlayer:确认文件在 homebrews\ 根下(不要套子文件夹),
    文件名 MuMuPlayer.bin。
  - 提示 ABI/版本不匹配:说明机器固件比这个包旧,去刷对应版本的固件,
    或继续用原来的 MusicPlayer。
  - 死机/黑屏:长按电源关机再开,然后把 MuMuPlayer.bin 删掉即可恢复。

版本与许可
  上游:https://github.com/sylverb/music-retro-go-sd
  SDK:https://github.com/sylverb/retro-go-sd-templates (MIT)
  固件本体 GPLv2;详见包内 LICENSE 与上游 THIRD_PARTY.md。
