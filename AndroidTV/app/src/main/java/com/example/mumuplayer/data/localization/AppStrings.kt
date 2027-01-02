package com.example.mumuplayer.data.localization

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/** 应用支持的语言 */
enum class Language(val code: String, val displayName: String) {
    ZH("zh", "中文"),
    ZH_TW("zh-TW", "繁體中文"),
    EN("en", "English"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
    FR("fr", "Français"),
    DE("de", "Deutsch"),
    RU("ru", "Русский"),
    IT("it", "Italiano");

    companion object {
        fun fromCode(code: String): Language = entries.find { it.code == code } ?: ZH
    }
}

/**
 * 所有可翻译的 UI 字符串。
 * 内部使用 Map 存储，避免单个构造函数参数过多导致 DEX VerifyError。
 */
@Immutable
data class AppStrings(
    private val map: Map<String, String>,
    private val listMap: Map<String, List<String>>
) {
    // ===== 通用 =====
    val back: String get() = map["back"]!!
    val save: String get() = map["save"]!!
    val saveAndApply: String get() = map["saveAndApply"]!!
    val confirm: String get() = map["confirm"]!!
    val cancel: String get() = map["cancel"]!!
    val manage: String get() = map["manage"]!!
    val select: String get() = map["select"]!!
    val set: String get() = map["set"]!!
    val view: String get() = map["view"]!!
    val start: String get() = map["start"]!!
    val clear: String get() = map["clear"]!!
    val configure: String get() = map["configure"]!!
    val inUse: String get() = map["inUse"]!!
    val unknown: String get() = map["unknown"]!!
    val loading: String get() = map["loading"]!!
    val noSongs: String get() = map["noSongs"]!!
    val songCount: String get() = map["songCount"]!!
    val enabledCount: String get() = map["enabledCount"]!!
    val scanAll: String get() = map["scanAll"]!!
    val unlimited: String get() = map["unlimited"]!!
    // ===== 设置页标题 =====
    val settings: String get() = map["settings"]!!
    val themeSettings: String get() = map["themeSettings"]!!
    val customThemeColor: String get() = map["customThemeColor"]!!
    val userGuide: String get() = map["userGuide"]!!
    val about: String get() = map["about"]!!
    val lyricsSource: String get() = map["lyricsSource"]!!
    val lyricsCoverManage: String get() = map["lyricsCoverManage"]!!
    val nasNetworkMusic: String get() = map["nasNetworkMusic"]!!
    val screenSizeRatio: String get() = map["screenSizeRatio"]!!
    val batchFetchCover: String get() = map["batchFetchCover"]!!
    val manualScan: String get() = map["manualScan"]!!
    val coverSource: String get() = map["coverSource"]!!
    val lyricsFontSize: String get() = map["lyricsFontSize"]!!
    val language: String get() = map["language"]!!
    val languageDesc: String get() = map["languageDesc"]!!
    // ===== 设置页分组标题 =====
    val scanSettings: String get() = map["scanSettings"]!!
    val uiSettings: String get() = map["uiSettings"]!!
    val functionSettings: String get() = map["functionSettings"]!!
    val lyricsAndCover: String get() = map["lyricsAndCover"]!!
    val aboutSection: String get() = map["aboutSection"]!!
    // ===== 扫描设置 =====
    val networkMusic: String get() = map["networkMusic"]!!
    val networkMusicDesc: String get() = map["networkMusicDesc"]!!
    val manualScanDesc: String get() = map["manualScanDesc"]!!
    val rescanSongs: String get() = map["rescanSongs"]!!
    val rescanDesc: String get() = map["rescanDesc"]!!
    val autoScanOnEnter: String get() = map["autoScanOnEnter"]!!
    val autoScanDescOn: String get() = map["autoScanDescOn"]!!
    val autoScanDescOff: String get() = map["autoScanDescOff"]!!
    val skipFewSongs: String get() = map["skipFewSongs"]!!
    val skipFewSongsDesc: String get() = map["skipFewSongsDesc"]!!
    val skipFewSongsDescFmt: String get() = map["skipFewSongsDescFmt"]!!
    val totalSongsFmt: String get() = map["totalSongsFmt"]!!
    val scanning: String get() = map["scanning"]!!
    // ===== 界面设置 =====
    val themeSetting: String get() = map["themeSetting"]!!
    val currentThemeFmt: String get() = map["currentThemeFmt"]!!
    val screenRatio: String get() = map["screenRatio"]!!
    val screenRatioDesc: String get() = map["screenRatioDesc"]!!
    val showLockButton: String get() = map["showLockButton"]!!
    val showLockButtonDesc: String get() = map["showLockButtonDesc"]!!
    val enablePortraitMode: String get() = map["enablePortraitMode"]!!
    val portraitModeDesc: String get() = map["portraitModeDesc"]!!
    val autoRotateOrientation: String get() = map["autoRotateOrientation"]!!
    val autoRotateDesc: String get() = map["autoRotateDesc"]!!
    val simplifiedDisplay: String get() = map["simplifiedDisplay"]!!
    val simplifiedDisplayDesc: String get() = map["simplifiedDisplayDesc"]!!
    val compactButtonBar: String get() = map["compactButtonBar"]!!
    val compactButtonBarDesc: String get() = map["compactButtonBarDesc"]!!
    val avoidNavBar: String get() = map["avoidNavBar"]!!
    val avoidNavBarDesc: String get() = map["avoidNavBarDesc"]!!
    // ===== 功能设置 =====
    val lockScreenControl: String get() = map["lockScreenControl"]!!
    val lockScreenControlDesc: String get() = map["lockScreenControlDesc"]!!
    val keepScreenOn: String get() = map["keepScreenOn"]!!
    val keepScreenOnDesc: String get() = map["keepScreenOnDesc"]!!
    val notificationWidget: String get() = map["notificationWidget"]!!
    val notificationWidgetDesc: String get() = map["notificationWidgetDesc"]!!
    val pauseOnVolumeZero: String get() = map["pauseOnVolumeZero"]!!
    val pauseOnVolumeZeroDesc: String get() = map["pauseOnVolumeZeroDesc"]!!
    val autoPlayOnStart: String get() = map["autoPlayOnStart"]!!
    val autoPlayOnStartDesc: String get() = map["autoPlayOnStartDesc"]!!
    val gamepadControl: String get() = map["gamepadControl"]!!
    val gamepadControlDesc: String get() = map["gamepadControlDesc"]!!
    val pressL2Again: String get() = map["pressL2Again"]!!
    val pressR2Again: String get() = map["pressR2Again"]!!
    val pressBAgainExit: String get() = map["pressBAgainExit"]!!
    val previousDoubleTap: String get() = map["previousDoubleTap"]!!
    val previousDoubleTapDesc: String get() = map["previousDoubleTapDesc"]!!
    val sleepTimer: String get() = map["sleepTimer"]!!
    val sleepTimerDesc: String get() = map["sleepTimerDesc"]!!
    val sleepTimerActive: String get() = map["sleepTimerActive"]!!
    val sleepTimerNotEnabled: String get() = map["sleepTimerNotEnabled"]!!
    val openSystemEqualizer: String get() = map["openSystemEqualizer"]!!
    val openSystemEqualizerDesc: String get() = map["openSystemEqualizerDesc"]!!
    val clearCache: String get() = map["clearCache"]!!
    val clearCacheDesc: String get() = map["clearCacheDesc"]!!
    val cacheCleared: String get() = map["cacheCleared"]!!
    val noSystemEqualizer: String get() = map["noSystemEqualizer"]!!
    // ===== 低性能模式 =====
    val lowPerformanceMode: String get() = map["lowPerformanceMode"]!!
    val lowPerformanceModeDesc: String get() = map["lowPerformanceModeDesc"]!!
    // ===== 歌词与封面 =====
    val lyricsSourceManage: String get() = map["lyricsSourceManage"]!!
    val coverSourceManage: String get() = map["coverSourceManage"]!!
    val coverSourceManageDesc: String get() = map["coverSourceManageDesc"]!!
    val lyricsCoverManageDesc: String get() = map["lyricsCoverManageDesc"]!!
    val batchFetchCoverDesc: String get() = map["batchFetchCoverDesc"]!!
    val lyricsFontSizeDesc: String get() = map["lyricsFontSizeDesc"]!!
    val skipAbnormalDuration: String get() = map["skipAbnormalDuration"]!!
    val skipAbnormalDurationDesc: String get() = map["skipAbnormalDurationDesc"]!!
    val scanVideoTitle: String get() = map["scanVideoTitle"]!!
    val scanVideoDesc: String get() = map["scanVideoDesc"]!!
    val versionHistory: String get() = map["versionHistory"]!!
    val audioSettings: String get() = map["audioSettings"]!!
    val dataAndAbout: String get() = map["dataAndAbout"]!!
    val exitApp: String get() = map["exitApp"]!!
    // ===== 关于 =====
    val userGuideDesc: String get() = map["userGuideDesc"]!!
    val aboutApp: String get() = map["aboutApp"]!!
    val aboutAppDesc: String get() = map["aboutAppDesc"]!!
    val author: String get() = map["author"]!!
    val lyricsSourceLabel: String get() = map["lyricsSourceLabel"]!!
    val coverSourceLabel: String get() = map["coverSourceLabel"]!!
    val specialThanks: String get() = map["specialThanks"]!!
    val thanksTesters: String get() = map["thanksTesters"]!!
    val thanksForUsing: String get() = map["thanksForUsing"]!!
    val andOthers: String get() = map["andOthers"]!!
    val lyricsSourceList: String get() = map["lyricsSourceList"]!!
    val coverSourceList: String get() = map["coverSourceList"]!!
    // ===== 主题页 =====
    val walkmanThemeDesc: String get() = map["walkmanThemeDesc"]!!
    val custom: String get() = map["custom"]!!
    val customColor: String get() = map["customColor"]!!
    val selectColorRoleDesc: String get() = map["selectColorRoleDesc"]!!
    val previewText: String get() = map["previewText"]!!
    // ===== 自定义主题颜色角色 =====
    val colorPrimary: String get() = map["colorPrimary"]!!
    val colorAccent: String get() = map["colorAccent"]!!
    val colorBackground: String get() = map["colorBackground"]!!
    val colorText: String get() = map["colorText"]!!
    val colorButton: String get() = map["colorButton"]!!
    val colorSecondary: String get() = map["colorSecondary"]!!
    // ===== 歌词获取源页 =====
    val lyricsSourceDesc: String get() = map["lyricsSourceDesc"]!!
    val lrclibTip: String get() = map["lrclibTip"]!!
    val selectLyricsSource: String get() = map["selectLyricsSource"]!!
    val refetchLyricsFor: String get() = map["refetchLyricsFor"]!!
    val lyricsDesc: String get() = map["lyricsDesc"]!!
    val international: String get() = map["international"]!!
    // ===== 封面获取源页 =====
    val coverSourceDesc: String get() = map["coverSourceDesc"]!!
    val coverSourceTip: String get() = map["coverSourceTip"]!!
    // ===== 歌词/封面管理页 =====
    val writeLyricsToFile: String get() = map["writeLyricsToFile"]!!
    val writeLyricsToFileDesc: String get() = map["writeLyricsToFileDesc"]!!
    val loadEmbeddedLyrics: String get() = map["loadEmbeddedLyrics"]!!
    val loadEmbeddedLyricsDesc: String get() = map["loadEmbeddedLyricsDesc"]!!
    val coverAutoSaveTip: String get() = map["coverAutoSaveTip"]!!
    // ===== 批量获取封面页 =====
    val batchCoverDesc: String get() = map["batchCoverDesc"]!!
    val batchScanIdle: String get() = map["batchScanIdle"]!!
    val batchScanning: String get() = map["batchScanning"]!!
    val batchFetching: String get() = map["batchFetching"]!!
    val batchScanAllSongs: String get() = map["batchScanAllSongs"]!!
    val batchCheckedFmt: String get() = map["batchCheckedFmt"]!!
    val batchFetchFmt: String get() = map["batchFetchFmt"]!!
    val batchDoneFmt: String get() = map["batchDoneFmt"]!!
    val batchAllHaveCover: String get() = map["batchAllHaveCover"]!!
    val batchNoNeedFetch: String get() = map["batchNoNeedFetch"]!!
    val batchResultFmt: String get() = map["batchResultFmt"]!!
    // ===== 屏幕比例页 =====
    val adaptive: String get() = map["adaptive"]!!
    val adaptiveDesc: String get() = map["adaptiveDesc"]!!
    // ===== 折叠屏外屏适配 =====
    val flipAdaptTitle: String get() = map["flipAdaptTitle"]!!
    val flipAdaptDesc: String get() = map["flipAdaptDesc"]!!
    val flipDetected: String get() = map["flipDetected"]!!
    val flipNotDetected: String get() = map["flipNotDetected"]!!
    // ===== 外屏小组件（Flex Window）=====
    val flipWidgetTitle: String get() = map["flipWidgetTitle"]!!
    val flipWidgetDesc: String get() = map["flipWidgetDesc"]!!
    val flipWidgetGuideTitle: String get() = map["flipWidgetGuideTitle"]!!
    val flipWidgetGuideBody: String get() = map["flipWidgetGuideBody"]!!
    val flipWidgetUnsupported: String get() = map["flipWidgetUnsupported"]!!
    val screenRatioLabel: String get() = map["screenRatioLabel"]!!
    val resolution: String get() = map["resolution"]!!
    val coverSizePercent: String get() = map["coverSizePercent"]!!
    val shortEdgePercentFmt: String get() = map["shortEdgePercentFmt"]!!
    val smaller: String get() = map["smaller"]!!
    // ===== NAS 页 =====
    val enableNas: String get() = map["enableNas"]!!
    val enableNasDesc: String get() = map["enableNasDesc"]!!
    val serverAddress: String get() = map["serverAddress"]!!
    val serverAddressHint: String get() = map["serverAddressHint"]!!
    val authOptional: String get() = map["authOptional"]!!
    val username: String get() = map["username"]!!
    val password: String get() = map["password"]!!
    val scanNasServer: String get() = map["scanNasServer"]!!
    val scanningNas: String get() = map["scanningNas"]!!
    val nasFoundFmt: String get() = map["nasFoundFmt"]!!
    val nasClickToScan: String get() = map["nasClickToScan"]!!
    val clearNasCache: String get() = map["clearNasCache"]!!
    val nasUsageGuide: String get() = map["nasUsageGuide"]!!
    // ===== 歌词字体大小页 =====
    val adjustLyricsFontDesc: String get() = map["adjustLyricsFontDesc"]!!
    val currentFont: String get() = map["currentFont"]!!
    val fontSmall: String get() = map["fontSmall"]!!
    val fontDefault: String get() = map["fontDefault"]!!
    val fontLarge: String get() = map["fontLarge"]!!
    val fontExtraLarge: String get() = map["fontExtraLarge"]!!
    val fontHuge: String get() = map["fontHuge"]!!
    val lyricsFontTip: String get() = map["lyricsFontTip"]!!
    // ===== 音乐库 =====
    val musicLibrary: String get() = map["musicLibrary"]!!
    val favorites: String get() = map["favorites"]!!
    val allSongs: String get() = map["allSongs"]!!
    val nasNetwork: String get() = map["nasNetwork"]!!
    val searchSongs: String get() = map["searchSongs"]!!
    val searchInFolderFmt: String get() = map["searchInFolderFmt"]!!
    val sortBySongName: String get() = map["sortBySongName"]!!
    val sortByArtist: String get() = map["sortByArtist"]!!
    val sortByFilename: String get() = map["sortByFilename"]!!
    val scanningMusic: String get() = map["scanningMusic"]!!
    val clearSearch: String get() = map["clearSearch"]!!
    // ===== 歌曲详情 =====
    val songProperties: String get() = map["songProperties"]!!
    val filename: String get() = map["filename"]!!
    val storageLocation: String get() = map["storageLocation"]!!
    val tagInfo: String get() = map["tagInfo"]!!
    val title: String get() = map["title"]!!
    val artist: String get() = map["artist"]!!
    val album: String get() = map["album"]!!
    val duration: String get() = map["duration"]!!
    val fileSize: String get() = map["fileSize"]!!
    val unknownArtist: String get() = map["unknownArtist"]!!
    val unknownAlbum: String get() = map["unknownAlbum"]!!
    // ===== 均衡器 =====
    val equalizer: String get() = map["equalizer"]!!
    val openSystemEq: String get() = map["openSystemEq"]!!
    val useDeviceEq: String get() = map["useDeviceEq"]!!
    val preset: String get() = map["preset"]!!
    val customAdjust: String get() = map["customAdjust"]!!
    val playMusicFirst: String get() = map["playMusicFirst"]!!
    // ===== 锁屏 =====
    val albumCover: String get() = map["albumCover"]!!
    val previousTrack: String get() = map["previousTrack"]!!
    val play: String get() = map["play"]!!
    val nextTrack: String get() = map["nextTrack"]!!
    // ===== 播放页 =====
    val advanceLabel: String get() = map["advanceLabel"]!!
    val delayLabel: String get() = map["delayLabel"]!!
    val reset: String get() = map["reset"]!!
    val saveBtn: String get() = map["saveBtn"]!!
    val companionFile: String get() = map["companionFile"]!!
    val noSongSelected: String get() = map["noSongSelected"]!!
    val lyricsOffset: String get() = map["lyricsOffset"]!!
    val refetchLyrics: String get() = map["refetchLyrics"]!!
    val lyricsSyncAdjust: String get() = map["lyricsSyncAdjust"]!!
    val advanceHint: String get() = map["advanceHint"]!!
    val delayHint: String get() = map["delayHint"]!!
    val effectiveOffsetFmt: String get() = map["effectiveOffsetFmt"]!!
        val currentOffset: String get() = map["currentOffset"]!!
    // ===== 歌词搜索选择 =====
    val searchByTag: String get() = map["searchByTag"]!!
    val searchByTagDesc: String get() = map["searchByTagDesc"]!!
    val searchByFilename: String get() = map["searchByFilename"]!!
    val searchByFilenameDesc: String get() = map["searchByFilenameDesc"]!!
    val lyricSearchResults: String get() = map["lyricSearchResults"]!!
    val noLyricResults: String get() = map["noLyricResults"]!!
    val confirmOverwrite: String get() = map["confirmOverwrite"]!!
    val confirmOverwriteDesc: String get() = map["confirmOverwriteDesc"]!!
    val searching: String get() = map["searching"]!!
    val nowPlaying: String get() = map["nowPlaying"]!!
    val noMatchFound: String get() = map["noMatchFound"]!!
    val nasScanHint: String get() = map["nasScanHint"]!!
    val folderNoSongs: String get() = map["folderNoSongs"]!!
    val hideFolder: String get() = map["hideFolder"]!!
    val hideFolderConfirmFmt: String get() = map["hideFolderConfirmFmt"]!!
    val folderHiddenFmt: String get() = map["folderHiddenFmt"]!!
    val songDeletedFmt: String get() = map["songDeletedFmt"]!!
    val noMusicFiles: String get() = map["noMusicFiles"]!!
    val noMusicFilesHint: String get() = map["noMusicFilesHint"]!!
    val folderHidden: String get() = map["folderHidden"]!!
    val deleteConfirmFmt: String get() = map["deleteConfirmFmt"]!!
    val noCustomScanDirs: String get() = map["noCustomScanDirs"]!!
    val noCustomScanDirsHint: String get() = map["noCustomScanDirsHint"]!!
    val executeScan: String get() = map["executeScan"]!!
    val scanResult: String get() = map["scanResult"]!!
    val scanCompleteNoSongs: String get() = map["scanCompleteNoSongs"]!!
    val scanResultFmt: String get() = map["scanResultFmt"]!!
    val noSongsFound: String get() = map["noSongsFound"]!!
    val removeDir: String get() = map["removeDir"]!!
    val scanFailedFmt: String get() = map["scanFailedFmt"]!!
    val startupBehavior: String get() = map["startupBehavior"]!!
    val autoScanCustomDirs: String get() = map["autoScanCustomDirs"]!!
    val autoScanCustomDirsDesc: String get() = map["autoScanCustomDirsDesc"]!!
    val autoScanCustomDirsOff: String get() = map["autoScanCustomDirsOff"]!!
    val manualScanTip: String get() = map["manualScanTip"]!!
    // ===== 通用补充 =====
    val sort: String get() = map["sort"]!!
    val refresh: String get() = map["refresh"]!!
    val close: String get() = map["close"]!!
    val delete: String get() = map["delete"]!!
    val confirmDelete: String get() = map["confirmDelete"]!!
    val current: String get() = map["current"]!!
    val playMusicFirstToast: String get() = map["playMusicFirstToast"]!!
    // ===== 权限页 =====
    val permissionRequired: String get() = map["permissionRequired"]!!
    val permissionDesc: String get() = map["permissionDesc"]!!
    val grantPermission: String get() = map["grantPermission"]!!
    // ===== 手动扫描页 =====
    val manualScanManage: String get() = map["manualScanManage"]!!
    val manualScanDesc2: String get() = map["manualScanDesc2"]!!
    val clearResults: String get() = map["clearResults"]!!
    val confirmClear: String get() = map["confirmClear"]!!
    val confirmClearAgain: String get() = map["confirmClearAgain"]!!
    val clearScanSettings: String get() = map["clearScanSettings"]!!
    val scanLocations: String get() = map["scanLocations"]!!
    val addScanDir: String get() = map["addScanDir"]!!
    val addScanDirDesc: String get() = map["addScanDirDesc"]!!
    val addedFmt: String get() = map["addedFmt"]!!
    val alreadyInList: String get() = map["alreadyInList"]!!
    val cannotParsePath: String get() = map["cannotParsePath"]!!
    val cleared: String get() = map["cleared"]!!
    // ===== 启动页 =====
    val loadingPageFmt: String get() = map["loadingPageFmt"]!!
    // ===== Splash / 歌词源 =====
    val sourceLyrics: String get() = map["sourceLyrics"]!!
    val sourceInternational: String get() = map["sourceInternational"]!!
    // ===== PlayMode =====
    val playModeNormal: String get() = map["playModeNormal"]!!
    val playModeRepeatFolder: String get() = map["playModeRepeatFolder"]!!
    val playModeRepeatOne: String get() = map["playModeRepeatOne"]!!
    val playModeShuffle: String get() = map["playModeShuffle"]!!
    // ===== PlayerTheme =====
    val themeClassicWhite: String get() = map["themeClassicWhite"]!!
    val themeRetroOrange: String get() = map["themeRetroOrange"]!!
    val themeCyberBlue: String get() = map["themeCyberBlue"]!!
    val themeForestGreen: String get() = map["themeForestGreen"]!!
    val themeChinaRed: String get() = map["themeChinaRed"]!!
    val themeWalkmanClassic: String get() = map["themeWalkmanClassic"]!!
    val themeWalkmanBlackGold: String get() = map["themeWalkmanBlackGold"]!!
    // ===== ScreenRatio =====
    val ratioDefault: String get() = map["ratioDefault"]!!
    // ===== 使用说明内容 =====
    val guideAppDesc: String get() = map["guideAppDesc"]!!
    val guideMusic: String get() = map["guideMusic"]!!
    val guideMusicLibrary: String get() = map["guideMusicLibrary"]!!
    val guideMusicLibraryItems: List<String> get() = listMap["guideMusicLibraryItems"]!!
    val guideSupportedFormats: String get() = map["guideSupportedFormats"]!!
    val guideSupportedFormatsItems: List<String> get() = listMap["guideSupportedFormatsItems"]!!
    val guidePlayAndLyrics: String get() = map["guidePlayAndLyrics"]!!
    val guidePlayback: String get() = map["guidePlayback"]!!
    val guidePlaybackItems: List<String> get() = listMap["guidePlaybackItems"]!!
    val guideLyricsDisplay: String get() = map["guideLyricsDisplay"]!!
    val guideLyricsDisplayItems: List<String> get() = listMap["guideLyricsDisplayItems"]!!
    val guideLyricsFetch: String get() = map["guideLyricsFetch"]!!
    val guideLyricsFetchItems: List<String> get() = listMap["guideLyricsFetchItems"]!!
    val guideAlbumCover: String get() = map["guideAlbumCover"]!!
    val guideAlbumCoverItems: List<String> get() = listMap["guideAlbumCoverItems"]!!
    val guidePlayControl: String get() = map["guidePlayControl"]!!
    val guidePlayMode: String get() = map["guidePlayMode"]!!
    val guidePlayModeItems: List<String> get() = listMap["guidePlayModeItems"]!!
    val guideSpeedPlay: String get() = map["guideSpeedPlay"]!!
    val guideSpeedPlayItems: List<String> get() = listMap["guideSpeedPlayItems"]!!
    val guideFavorites: String get() = map["guideFavorites"]!!
    val guideFavoritesItems: List<String> get() = listMap["guideFavoritesItems"]!!
    val guideLockAndNotification: String get() = map["guideLockAndNotification"]!!
    val guideLockControl: String get() = map["guideLockControl"]!!
    val guideLockControlItems: List<String> get() = listMap["guideLockControlItems"]!!
    val guideNotification: String get() = map["guideNotification"]!!
    val guideNotificationItems: List<String> get() = listMap["guideNotificationItems"]!!
    val guideFullScreenLock: String get() = map["guideFullScreenLock"]!!
    val guideFullScreenLockItems: List<String> get() = listMap["guideFullScreenLockItems"]!!
    val guideGamepad: String get() = map["guideGamepad"]!!
    val guideGamepadItems: List<String> get() = listMap["guideGamepadItems"]!!
    val guideStartup: String get() = map["guideStartup"]!!
    val guideStartupItems: List<String> get() = listMap["guideStartupItems"]!!
    val guideSettings: String get() = map["guideSettings"]!!
    val guideSettingsItems: List<String> get() = listMap["guideSettingsItems"]!!
    val guideTheme: String get() = map["guideTheme"]!!
    val guideThemeItems: List<String> get() = listMap["guideThemeItems"]!!
    val guideEqualizer: String get() = map["guideEqualizer"]!!
    val guideEqualizerItems: List<String> get() = listMap["guideEqualizerItems"]!!
    val guideNas: String get() = map["guideNas"]!!
    val guideNasItems: List<String> get() = listMap["guideNasItems"]!!
}

// ==================== 中文字符串 ====================
val zhStrings by lazy {
    AppStrings(
        map = buildMap {
            put("back", "返回"); put("save", "保存"); put("saveAndApply", "保存并应用")
            put("confirm", "确认"); put("cancel", "取消"); put("manage", "管理")
            put("select", "选择"); put("set", "设置"); put("view", "查看")
            put("start", "开始"); put("clear", "清理"); put("configure", "配置")
            put("inUse", "使用中"); put("unknown", "未知"); put("loading", "加载中")
            put("noSongs", "无歌曲"); put("songCount", "%d 首歌曲")
            put("enabledCount", "歌词来源: %d 个"); put("scanAll", "扫描所有目录（不限）")
            put("unlimited", "不限")
            put("settings", "设置"); put("themeSettings", "主题设置")
            put("customThemeColor", "自定义主题颜色"); put("userGuide", "使用说明")
                        put("themeClassicWhite", "经典白"); put("themeRetroOrange", "复古橙")
                        put("themeCyberBlue", "赛博蓝"); put("themeForestGreen", "森林绿")
                        put("themeChinaRed", "中国红"); put("themeWalkmanClassic", "Walkman 经典")
                        put("themeWalkmanBlackGold", "Walkman 黑金")
            put("about", "关于"); put("lyricsSource", "歌词获取源")
            put("lyricsCoverManage", "歌词/封面管理")
            put("nasNetworkMusic", "NAS 网络音乐")
            put("screenSizeRatio", "屏幕比例")
            put("batchFetchCover", "批量获取封面")
            put("manualScan", "手动扫描"); put("coverSource", "封面获取源")
            put("lyricsFontSize", "歌词字体大小")
                        put("language", "语言")
                        put("languageDesc", "中文 / 繁體中文 / English / 日本語 / 한국어 / Français / Deutsch / Русский / Italiano")
            put("scanSettings", "扫描设置"); put("uiSettings", "界面设置")
            put("functionSettings", "功能设置")
            put("lyricsAndCover", "歌词与封面"); put("aboutSection", "关于")
            put("networkMusic", "网络音乐"); put("networkMusicDesc", "连接 NAS / 局域网服务器")
            put("manualScanDesc", "清空结果、选择扫描位置")
            put("rescanSongs", "重新扫描歌曲")
            put("rescanDesc", "共 %d 首歌曲")
            put("autoScanOnEnter", "进入音乐库时自动扫描")
            put("autoScanDescOn", "打开音乐库时检查并扫描新歌曲")
            put("autoScanDescOff", "已关闭，需手动触发扫描")
            put("skipFewSongs", "跳过歌曲过少的目录")
            put("skipFewSongsDesc", "扫描所有目录（不限）")
            put("skipFewSongsDescFmt", "跳过歌曲数量少于 %d 首的目录")
            put("totalSongsFmt", "共 %d 首歌曲")
            put("scanning", "正在扫描...")
            put("themeSetting", "主题设置")
            put("currentThemeFmt", "当前: %s")
            put("screenRatio", "屏幕比例")
            put("screenRatioDesc", "自适应模式 / 显示当前屏幕比例")
            put("showLockButton", "显示防误触按钮")
            put("showLockButtonDesc", "全屏播放时显示锁定屏幕按钮")
            put("enablePortraitMode", "启用竖屏模式")
            put("portraitModeDesc", "竖屏设备使用纵向排布，关闭恢复横屏")
            put("autoRotateOrientation", "自动识别方向")
            put("autoRotateDesc", "自动切换横竖屏，启用后关闭上方竖屏模式")
            put("simplifiedDisplay", "简化显示")
            put("simplifiedDisplayDesc", "开启后隐藏播放页计数器和锁屏页时间电量显示")
            put("compactButtonBar", "竖屏精简控制栏")
            put("compactButtonBarDesc", "开启后隐藏倍速播放和全屏图标")
            put("avoidNavBar", "避让系统控制栏")
            put("avoidNavBarDesc", "底部导航栏上移避开返回/主页/菜单按键")
            put("keepScreenOn", "播放时保持常亮")
            put("keepScreenOnDesc", "播放中屏幕不自动熄灭，适合外屏等熄屏时间较短的场景")
            put("lockScreenControl", "锁屏控制")
            put("lockScreenControlDesc", "锁屏时显示播放控制")
            put("notificationWidget", "通知栏控件")
            put("notificationWidgetDesc", "显示播放控制面板")
            put("pauseOnVolumeZero", "音量归零暂停")
            put("pauseOnVolumeZeroDesc", "系统音量降到0时自动暂停播放")
            put("autoPlayOnStart", "启动后自动播放")
            put("autoPlayOnStartDesc", "启动应用后自动从头播放上次的歌曲")
            put("gamepadControl", "游戏手柄控制")
            put("gamepadControlDesc", "L1/R1 切页 · L2/R2 切歌 · START 暂停/播放 · SELECT 全屏 · X 收藏 · Y 模式 · MENU 歌词/模式")
            put("pressL2Again", "再按一次 L2 切上一曲")
            put("pressR2Again", "再按一次 R2 切下一曲")
            put("pressBAgainExit", "再按一次 B 退出程序")
            put("previousDoubleTap", "上一曲双击确认")
            put("previousDoubleTapDesc", "开启后单击只从头播放，双击才切上一曲；关闭后单击直接切歌")
            put("sleepTimer", "睡眠定时器")
            put("sleepTimerDesc", "定时停止播放并退出服务")
            put("sleepTimerActive", "已开启，剩余 %s")
            put("sleepTimerNotEnabled", "未启用")
            put("openSystemEqualizer", "打开系统均衡器")
            put("openSystemEqualizerDesc", "使用设备均衡器调节音效")
            put("clearCache", "清空缓存")
            put("clearCacheDesc", "清除歌词、封面和应用缓存")
            put("cacheCleared", "缓存已清空")
            put("noSystemEqualizer", "设备无系统音效面板")
            put("lowPerformanceMode", "低性能省电模式")
            put("lowPerformanceModeDesc", "加大前台切换间隔、降低刷新频率，适配低性能设备")
            put("lyricsSourceManage", "歌词来源")
            put("coverSourceManage", "封面来源")
            put("coverSourceManageDesc", "管理封面获取源的启用")
            put("lyricsCoverManageDesc", "写入方式、内嵌歌词等")
            put("batchFetchCoverDesc", "检查所有歌曲，为无封面歌曲逐个获取并写入")
            put("lyricsFontSizeDesc", "自定义歌词显示的大小")
            put("skipAbnormalDuration", "跳过异常时长歌曲")
            put("skipAbnormalDurationDesc", "<15s 或 >12min 不入库也不联网;开启会同时关闭扫描视频")
            put("scanVideoTitle", "扫描视频文件(听视频)")
            put("scanVideoDesc", "mp4/mkv 等也扫进来,只放声音且不联网找歌词封面;开启会同时关闭跳过异常时长")
            put("versionHistory", "版本变化说明")
            put("audioSettings", "音效设置")
            put("dataAndAbout", "数据与关于")
            put("exitApp", "退出程序")
            put("userGuideDesc", "查看软件功能及操作方法")
            put("aboutApp", "关于应用")
            put("aboutAppDesc", "版本信息、作者及版权")
            put("author", "作者")
            put("lyricsSourceLabel", "歌词来源")
            put("coverSourceLabel", "封面来源")
            put("specialThanks", "特别鸣谢")
            put("thanksTesters", "感谢协助测试的网友们：")
            put("thanksForUsing", "感谢使用")
            put("andOthers", "以及没提到姓名的网友们")
            put("lyricsSourceList", "LRCLIB / 咪咕音乐 / QQ / 网易云 / 酷我 / 酷狗")
            put("coverSourceList", "iTunes / Deezer / MusicBrainz / 网易云 / QQ / 酷狗")
            put("walkmanThemeDesc", "适用于 1:1 模式下的复古 Walkman 播放器")
            put("custom", "自定义"); put("customColor", "自定义颜色")
            put("selectColorRoleDesc", "选择各颜色角色对应的颜色，自定义专属主题配色。")
            put("previewText", "预览文本")
            put("colorPrimary", "主色"); put("colorAccent", "辅色")
            put("colorBackground", "背景色"); put("colorText", "文字色")
            put("colorButton", "按钮色"); put("colorSecondary", "次要色")
            put("lyricsSourceDesc", "勾选启用的歌词来源，搜索顺序固定如下。如果某个来源获取失败，会自动切换到下一个。")
            put("lrclibTip", "LRCLIB 是国际歌词服务，覆盖中英文歌曲的带时间轴歌词，作为兜底来源推荐开启。")
                        put("selectLyricsSource", "选择歌词来源")
                        put("refetchLyricsFor", "重新获取「%s」的歌词")
                        put("lyricsDesc", "歌词")
                        put("international", "国际")
            put("coverSourceDesc", "勾选启用的封面获取源，搜索顺序固定如下。如果某个来源获取失败，会自动切换到下一个。")
            put("coverSourceTip", "封面来源包括 iTunes、Deezer、MusicBrainz、网易云音乐、QQ音乐、酷狗音乐。\nDeezer 和 iTunes 对英文歌曲覆盖较好，网易云和 QQ 对中文歌曲覆盖较好。")
            put("writeLyricsToFile", "歌词写入文件")
            put("writeLyricsToFileDesc", "开启后将歌词写入歌曲所在目录（伴生 .lrc 文件）\n关闭后仅保存在应用缓存中")
            put("loadEmbeddedLyrics", "加载歌曲本身的歌词")
            put("loadEmbeddedLyricsDesc", "开启后尝试读取歌曲文件内嵌的歌词标签\n（如 ID3 USLT / FLAC 内嵌歌词）")
            put("coverAutoSaveTip", "封面获取后自动保存为侧边 .jpg 文件（如 song.mp3.jpg），无需额外设置。")
            put("batchCoverDesc", "扫描所有歌曲中的无封面曲目，然后逐个从网络获取封面并保存到歌曲同目录下（如 song.mp3.jpg）。")
            put("batchScanIdle", "开始扫描")
            put("batchScanning", "正在检查...")
            put("batchFetching", "正在获取封面...")
            put("batchScanAllSongs", "扫描所有歌曲，找出无封面曲目")
            put("batchCheckedFmt", "已检查 %d / %d")
            put("batchFetchFmt", "%d 成功 · %d 失败（%d / %d）")
            put("batchDoneFmt", "成功 %d，失败 %d（共 %d 首无封面）")
            put("batchAllHaveCover", "所有 %d 首歌曲都已有封面！")
            put("batchNoNeedFetch", "无需获取，所有歌曲都已有封面")
            put("batchResultFmt", "共 %d 首无封面，成功获取 %d 首")
            put("adaptive", "自适应")
            put("adaptiveDesc", "自适应开启时内容自动填满屏幕，关闭后封面大小可手动调节")
            put("flipAdaptTitle", "自动适配")
            put("flipAdaptDesc", "识别到折叠屏外屏（如 Z Flip5 748×720）时自动使用专属布局")
            put("flipDetected", "已识别：Galaxy Z Flip5 外屏")
            put("flipNotDetected", "未识别（在 Flip5 外屏运行时自动识别）")
            put("flipWidgetTitle", "外屏小组件")
            put("flipWidgetDesc", "在 Galaxy Z Flip5 外屏添加播放控制小组件")
            put("flipWidgetGuideTitle", "添加方法")
            put("flipWidgetGuideBody", "合盖后在外屏长按空白处 → 小组件 → 找到 MuMu Player 添加即可在外屏控制播放。")
            put("flipWidgetUnsupported", "该功能仅 Galaxy Z Flip5 外屏可用，当前设备未检测到外屏。")
            put("screenRatioLabel", "屏幕比例")
            put("resolution", "分辨率")
            put("coverSizePercent", "封面大小占比")
            put("shortEdgePercentFmt", "短边 × %d%%")
            put("smaller", "较小")
            put("enableNas", "启用 NAS 网络音乐")
            put("enableNasDesc", "开启后在音乐库「红心收藏」下方显示 NAS 文件夹\n通过 HTTP 协议扫描局域网内的音乐文件")
            put("serverAddress", "服务器地址")
            put("serverAddressHint", "例如: http://192.168.1.100/music")
            put("authOptional", "认证信息（可选）")
            put("username", "用户名"); put("password", "密码")
            put("scanNasServer", "扫描 NAS 服务器")
            put("scanningNas", "正在扫描 NAS...")
            put("nasFoundFmt", "已发现 %d 首歌曲")
            put("nasClickToScan", "点击从服务器扫描音乐文件")
            put("clearNasCache", "清空 NAS 缓存")
            put("nasUsageGuide", "使用说明：\n\n1. 将音乐文件放在 NAS 的 HTTP 服务目录中\n   （如 Apache/Nginx/简单的文件服务器）\n\n2. 在上方输入完整的 HTTP 地址\n   例如: http://192.168.1.100/music/\n\n3. 如果服务器需要认证，填写用户名和密码\n\n4. 点击「扫描 NAS 服务器」开始扫描\n\n5. 在音乐库的「NAS 网络」文件夹中访问\n\n支持的格式：MP3 / FLAC / WAV / AAC / OGG / M4A / WMA / APE\n\n文件名格式为「艺术家 - 标题.扩展名」时，会自动识别艺术家和标题")
            put("adjustLyricsFontDesc", "调整歌词在播放页面和全屏模式下的显示大小。")
            put("currentFont", "当前: %s")
            put("fontSmall", "小"); put("fontDefault", "默认")
            put("fontLarge", "大"); put("fontExtraLarge", "特大"); put("fontHuge", "超大")
            put("lyricsFontTip", "调整后的字体大小会立即生效，你可以返回播放页面查看效果。\n小：适合屏幕较小或歌词信息密集的场景\n默认：标准显示大小\n大/特大/超大：适合大屏幕或视力需要辅助的场景")
            put("musicLibrary", "音乐库")
                        put("favorites", "红心收藏")
                        put("allSongs", "全部歌曲")
                        put("nasNetwork", "NAS 网络")
            put("searchSongs", "搜索歌曲")
            put("searchInFolderFmt", "在%s中搜索")
            put("sortBySongName", "歌曲名"); put("sortByArtist", "歌手")
            put("sortByFilename", "文件名")
            put("scanningMusic", "正在扫描音乐...")
            put("clearSearch", "清除")
            put("songProperties", "歌曲属性")
            put("filename", "文件名"); put("storageLocation", "存储位置")
            put("tagInfo", "Tag 信息"); put("title", "标题")
            put("artist", "艺术家"); put("album", "专辑")
            put("duration", "时长"); put("fileSize", "大小")
            put("unknownArtist", "未知艺术家"); put("unknownAlbum", "未知专辑")
            put("equalizer", "均衡器")
            put("openSystemEq", "打开系统均衡器")
            put("useDeviceEq", "使用设备原生均衡器")
            put("preset", "预设"); put("customAdjust", "自定义调节")
            put("playMusicFirst", "请先播放音乐以激活均衡器")
            put("albumCover", "专辑封面")
            put("previousTrack", "上一首"); put("play", "播放"); put("nextTrack", "下一首")
            put("advanceLabel", "歌词提前"); put("delayLabel", "歌词延后")
            put("reset", "重置"); put("saveBtn", "保存")
            put("companionFile", "伴生文件")
            put("noSongSelected", "未选择歌曲")
            put("lyricsOffset", "歌词延迟")
            put("refetchLyrics", "重新获取歌词")
            put("lyricsSyncAdjust", "歌词同步调整")
            put("advanceHint", "歌词显示快于声音时使用")
            put("delayHint", "歌词显示慢于声音时使用")
            put("effectiveOffsetFmt", "有效偏移: %s")
            put("currentOffset", "当前偏移")
            // ===== 歌词搜索选择 =====
            put("searchByTag", "TAG 搜索")
            put("searchByTagDesc", "使用歌曲标题和艺术家搜索")
            put("searchByFilename", "文件名搜索")
            put("searchByFilenameDesc", "使用歌曲文件名搜索")
            put("lyricSearchResults", "搜索结果")
            put("noLyricResults", "未找到匹配的歌词")
            put("confirmOverwrite", "确认覆盖")
            put("confirmOverwriteDesc", "当前歌词将被替换为新选择的歌词，是否继续？")
            put("searching", "搜索中...")
            put("nowPlaying", "正在播放")
            put("noMatchFound", "未找到匹配的歌曲")
            put("nasScanHint", "请先扫描 NAS 文件\n\n在设置 > NAS 网络音乐中扫描")
            put("folderNoSongs", "该文件夹没有歌曲")
            put("hideFolder", "隐藏文件夹")
            put("hideFolderConfirmFmt", "确定隐藏「%s」吗？\n\n隐藏后该目录将不再显示，重新扫描歌曲后可恢复。")
            put("folderHiddenFmt", "已隐藏: %s")
            put("songDeletedFmt", "已删除: %s")
            put("noMusicFiles", "暂无音乐文件")
            put("noMusicFilesHint", "将MP3等音频文件放入手机存储中")
            put("folderHidden", "隐藏")
            put("deleteConfirmFmt", "确定要删除「%s」吗？\n此操作不可撤销，文件将被永久删除。")
            put("noCustomScanDirs", "暂无自定义扫描目录")
            put("noCustomScanDirsHint", "将扫描设备中所有音频文件")
            put("executeScan", "开始扫描")
            put("scanResult", "扫描结果")
            put("scanCompleteNoSongs", "扫描完成，未发现歌曲")
            put("scanResultFmt", "共扫描到 %d 首歌曲，%d 个目录")
            put("noSongsFound", "未扫描到歌曲")
            put("removeDir", "移除该目录")
            put("scanFailedFmt", "扫描失败: %s")
            put("startupBehavior", "启动行为")
            put("autoScanCustomDirs", "启动时自动扫描自定义目录")
            put("autoScanCustomDirsDesc", "每次启动程序自动更新自定义目录的音乐信息")
            put("autoScanCustomDirsOff", "已关闭，需手动触发扫描")
            put("manualScanTip", "说明：\n\n• 「一键清空」只清除缓存和扫描配置，不会自动触发扫描\n• 「扫描位置」默认为空（扫描全部设备音频文件），添加后只扫描指定目录\n• 「扫描限制」已在设置 > 音乐设置中全局配置\n• 清空后需要点击「开始扫描」才会重新扫描歌曲\n• 开启「启动时自动扫描自定义目录」后，每次启动程序将自动更新已选目录的音乐信息")
            put("sort", "排序"); put("refresh", "刷新")
            put("close", "关闭"); put("delete", "删除")
            put("confirmDelete", "确认删除")
            put("current", "当前")
            put("playMusicFirstToast", "请先播放音乐")
            put("permissionRequired", "需要音乐读取权限")
            put("permissionDesc", "需要访问您设备上的音乐文件才能构建音乐库。\n\n请点击下方按钮授予权限，或前往系统设置 → 应用 → %s → 权限中开启。")
            put("grantPermission", "授予权限")
            put("manualScanManage", "手动管理音乐扫描。选择需要扫描的目录，或清空缓存后手动触发扫描。")
            put("manualScanDesc2", "手动管理音乐扫描")
            put("clearResults", "清空结果")
            put("confirmClear", "确认清空？")
            put("confirmClearAgain", "再次点击确认，将清空所有扫描结果和缓存")
            put("clearScanSettings", "清空缓存和扫描设置，不自动扫描")
            put("scanLocations", "扫描位置")
            put("addScanDir", "添加扫描目录")
            put("addScanDirDesc", "选择本地存储中的音乐目录")
            put("addedFmt", "已添加: %s")
            put("alreadyInList", "该路径已在列表中")
            put("cannotParsePath", "无法解析该路径")
            put("cleared", "已清空")
            put("loadingPageFmt", "正在加载页面%s")
            put("sourceLyrics", "歌词"); put("sourceInternational", "国际")
            put("playModeNormal", "顺序播放"); put("playModeRepeatFolder", "文件夹循环")
            put("playModeRepeatOne", "单曲循环"); put("playModeShuffle", "随机播放")
            put("themeClassicWhite", "经典白"); put("themeRetroOrange", "复古橙")
            put("themeCyberBlue", "赛博蓝"); put("themeForestGreen", "森林绿")
            put("themeChinaRed", "中国红")
            put("themeWalkmanClassic", "Walkman 经典")
            put("themeWalkmanBlackGold", "Walkman 黑金")
            put("ratioDefault", "默认")
            put("guideAppDesc", "方屏安卓设备音乐播放器，支持本地音乐播放、歌词显示、专辑封面获取、锁屏控制等功能。")
            put("guideMusic", "音乐")
            put("guideMusicLibrary", "音乐库")
            put("guideSupportedFormats", "支持的文件类型")
            put("guidePlayAndLyrics", "播放与歌词")
            put("guidePlayback", "播放页面")
            put("guideLyricsDisplay", "歌词显示")
            put("guideLyricsFetch", "歌词获取")
            put("guideAlbumCover", "专辑封面")
            put("guidePlayControl", "播放控制")
            put("guidePlayMode", "播放模式")
            put("guideSpeedPlay", "倍速播放")
            put("guideFavorites", "红心收藏")
            put("guideLockAndNotification", "锁屏与通知")
            put("guideLockControl", "锁屏控制")
            put("guideNotification", "通知栏")
            put("guideFullScreenLock", "全屏屏幕锁")
            put("guideGamepad", "手柄操作")
            put("guideStartup", "启动")
            put("guideSettings", "设置")
            put("guideTheme", "主题设置")
            put("guideEqualizer", "均衡器")
            put("guideNas", "NAS 网络音乐")
        },
        listMap = mapOf(
            "guideMusicLibraryItems" to listOf(
                "歌曲按文件夹分组显示，点击文件夹进入查看内部歌曲",
                "顶栏搜索图标可按歌曲名/歌手搜索",
                "长按文件夹可将其隐藏，重新扫描可恢复",
                "自动记住最后打开的文件夹，回到音乐库时自动定位到当前播放歌曲",
                "红心收藏文件夹始终置顶",
                "文件夹中歌曲显示排序序号，当前播放的歌曲和文件夹有播放图标标记"
            ),
            "guideSupportedFormatsItems" to listOf(
                "MP3、FLAC、WAV、AAC、OGG、M4A、WMA、APE 等常见音频格式",
                "系统自动扫描设备中被 MediaStore 索引的音频文件"
            ),
            "guidePlaybackItems" to listOf(
                "点击歌曲自动进入播放页，底部进度条可拖拽拖动",
                "右上角按钮进入全屏模式，点击屏幕中央切换封面与歌词",
                "全屏模式下右侧有锁定按钮，防止误触"
            ),
            "guideLyricsDisplayItems" to listOf(
                "歌词页面右侧时钟图标按钮可打开偏移调节面板",
                "\"＋\"号表示歌词整体滞后播放（歌词显示慢于声音），每按一次延后 0.5 秒",
                "\"－\"号表示歌词整体提前播放（歌词显示快于声音），每按一次提前 0.5 秒",
                "数值例如 +2.0s 表示歌词滞后 2 秒（需加偏移使歌词提前显示）",
                "数值例如 -1.0s 表示歌词提前 1 秒（需减偏移使歌词延后显示）",
                "调节后点击「保存」将偏移量写入伴生 .lrc 文件，永久生效",
                "若在设置中开启了「歌词写入文件」，保存时也会更新音频元数据",
                "设置页「歌词字体大小」可单独调整歌词显示字号（5 档可选）",
                "设置页「歌词与封面管理」可开关歌词写入文件、加载内嵌歌词"
            ),
            "guideLyricsFetchItems" to listOf(
                "自动联网搜索歌词（LRCLIB → QQ → 网易云 → 酷我 → 酷狗 → 咪咕）",
                "获取后自动缓存，设置页可勾选启用的歌词来源，至少保留一个",
                "支持加载歌曲文件内嵌的歌词（ID3 USLT / FLAC 内嵌歌词）"
            ),
            "guideAlbumCoverItems" to listOf(
                "自动从 iTunes、Deezer、MusicBrainz、网易云、QQ、酷狗 获取封面",
                "获取到的封面自动写入歌曲元数据，同时保存为侧边 .jpg 文件",
                "设置页可批量扫描无封面歌曲，逐个从网络获取并写入封面",
                "设置页「封面来源管理」可勾选启用的封面获取源"
            ),
            "guidePlayModeItems" to listOf("顺序播放 → 文件夹循环 → 单曲循环 → 随机播放"),
            "guideSpeedPlayItems" to listOf(
                "正常/全屏播放页面左侧均有倍速按钮",
                "可选速度：0.5x / 0.75x / 1.0x / 1.25x / 1.5x / 1.75x / 2.0x",
                "退出应用后自动恢复为 1.0x"
            ),
            "guideFavoritesItems" to listOf(
                "每首歌曲右侧有红心按钮，点击后歌曲出现在音乐库红心收藏文件夹",
                "从红心收藏文件夹播放时，歌曲在该列表内循环"
            ),
            "guideLockControlItems" to listOf(
                "设置页开启「锁屏控件」后，屏幕亮起时自动弹出锁屏控制界面",
                "支持上一首/下一首/暂停播放/进度拖动",
                "锁屏页面底部显示当前播放歌词",
                "在设置页可单独关闭「显示防误触按钮」"
            ),
            "guideNotificationItems" to listOf(
                "播放时显示通知栏控制面板，包含进度条、歌曲信息及播放控制按钮",
                "暂停时通知栏保留，显示暂停状态，可继续通过通知栏控制",
                "通知栏右侧有红心收藏按钮，支持开关切换"
            ),
            "guideFullScreenLockItems" to listOf(
                "全屏播放页和全屏歌词页右侧中间有半透明锁定按钮",
                "点击后锁定屏幕触控，避免误触进度条、播放/暂停等控件",
                "再次点击锁定按钮即可解锁屏幕"
            ),
            "guideGamepadItems" to listOf(
                "L1/R1 = 切页（音乐库 / 播放 / 设置 循环）",
                "L2/R2 = 上一首 / 下一首（连按两次确认）",
                "START = 暂停/播放，L1 + R1 同按 = 暂停/播放",
                "SELECT = 全屏播放（再按一次退出）",
                "X = 红心收藏（音乐库内 = 切换排序）",
                "Y = 切换播放模式（音乐库内 = 搜索）",
                "MENU = 切换播放模式（全屏 = 歌词层），长按 MENU = 退出程序",
                "音乐库：↑↓ 选择，←→ 整页翻页，A 确认，B 返回（根目录连按两次退出）",
                "播放页：↑↓ 音量加/减，←→ 快退/快进 10 秒，A 暂停/播放，B 返回音乐库",
                "全屏：↑↓ 上一首/下一首，←→ 快退/快进 10 秒，A 暂停/播放，B 退出全屏",
                "锁屏时仍可使用手柄操作"
            ),
            "guideStartupItems" to listOf(
                "启动时显示加载页面，提示「正在加载页面」",
                "设置页开启「启动后自动播放」后，歌单不为空时自动播放第一首"
            ),
            "guideSettingsItems" to listOf(
                "音乐设置：重新扫描歌曲、手动扫描目录、NAS 网络音乐、自动扫描开关、跳过歌曲过少目录",
                "系统设置：锁屏控件、防误触按钮、通知栏控件、音量归零暂停、启动后自动播放、系统均衡器、主题切换（含自定义颜色）、屏幕比例（自适应模式/手动调节封面大小）、清空缓存",
                "歌词与封面：歌词来源管理、封面来源管理、歌词写入与内嵌歌词开关、歌词字体大小（5 档）、批量获取封面",
                "关于：使用说明、关于应用"
            ),
            "guideThemeItems" to listOf(
                "在 1:1 模式下可选多种复古 Walkman 播放器配色",
                "设置页切换即时生效",
                "支持自定义主题颜色（主色/辅色/背景色/文字色/按钮色/次要色）"
            ),
            "guideEqualizerItems" to listOf("在设置页点击「打开系统均衡器」进入设备原生音效调节面板"),
            "guideNasItems" to listOf(
                "在设置页开启后输入服务器地址即可扫描远程音乐文件",
                "扫描后的歌曲出现在音乐库的「NAS 网络」文件夹中"
            )
        )
    )
}

// ==================== English Strings ====================
val enStrings by lazy {
    AppStrings(
        map = buildMap {
            put("back", "Back"); put("save", "Save"); put("saveAndApply", "Save & Apply")
            put("confirm", "Confirm"); put("cancel", "Cancel"); put("manage", "Manage")
            put("select", "Select"); put("set", "Set"); put("view", "View")
            put("start", "Start"); put("clear", "Clear"); put("configure", "Configure")
            put("inUse", "In Use"); put("unknown", "Unknown"); put("loading", "Loading")
            put("noSongs", "No songs"); put("songCount", "%d songs")
            put("enabledCount", "Lyrics sources: %d enabled"); put("scanAll", "Scan all directories (no limit)")
            put("unlimited", "No limit")
            put("settings", "Settings"); put("themeSettings", "Theme Settings")
            put("customThemeColor", "Custom Theme Color"); put("userGuide", "User Guide")
                        put("themeClassicWhite", "Classic White"); put("themeRetroOrange", "Retro Orange")
                        put("themeCyberBlue", "Cyber Blue"); put("themeForestGreen", "Forest Green")
                        put("themeChinaRed", "China Red"); put("themeWalkmanClassic", "Walkman Classic")
                        put("themeWalkmanBlackGold", "Walkman Black Gold")
            put("about", "About"); put("lyricsSource", "Lyrics Source")
            put("lyricsCoverManage", "Lyrics/Cover Manage")
            put("nasNetworkMusic", "NAS Network Music")
            put("screenSizeRatio", "Screen Ratio")
            put("batchFetchCover", "Batch Fetch Cover")
            put("manualScan", "Manual Scan"); put("coverSource", "Cover Source")
            put("lyricsFontSize", "Lyrics Font Size")
                        put("language", "Language")
                        put("languageDesc", "中文 / 繁體中文 / English / 日本語 / 한국어 / Français / Deutsch / Русский / Italiano")
            put("scanSettings", "Scan Settings"); put("uiSettings", "UI Settings")
            put("functionSettings", "Function Settings")
            put("lyricsAndCover", "Lyrics & Cover"); put("aboutSection", "About")
            put("networkMusic", "Network Music"); put("networkMusicDesc", "Connect to NAS / LAN server")
            put("manualScanDesc", "Clear results, choose scan location")
            put("rescanSongs", "Rescan Songs")
            put("rescanDesc", "%d songs total")
            put("autoScanOnEnter", "Auto scan on library open")
            put("autoScanDescOn", "Check and scan new songs when opening library")
            put("autoScanDescOff", "Disabled, manual trigger required")
            put("skipFewSongs", "Skip directories with few songs")
            put("skipFewSongsDesc", "Scan all directories (no limit)")
            put("skipFewSongsDescFmt", "Skip directories with fewer than %d songs")
            put("totalSongsFmt", "%d songs total")
            put("scanning", "Scanning...")
            put("themeSetting", "Theme")
            put("currentThemeFmt", "Current: %s")
            put("screenRatio", "Screen Ratio")
            put("screenRatioDesc", "Adaptive mode / Current screen ratio")
            put("showLockButton", "Show lock button")
            put("showLockButtonDesc", "Show lock button during fullscreen playback")
            put("enablePortraitMode", "Portrait mode")
            put("portraitModeDesc", "Vertical layout for portrait devices")
            put("autoRotateOrientation", "Auto rotate")
            put("autoRotateDesc", "Auto switch orientation, disables portrait mode")
            put("simplifiedDisplay", "Simplified display")
            put("simplifiedDisplayDesc", "Hide counter and lock screen clock/battery info")
            put("compactButtonBar", "Compact control bar")
            put("compactButtonBarDesc", "Hide speed and fullscreen icons when enabled")
            put("avoidNavBar", "Avoid system navigation bar")
            put("avoidNavBarDesc", "Raise bottom bar to avoid back/home/menu buttons")
            put("keepScreenOn", "Keep screen on while playing")
            put("keepScreenOnDesc", "Prevent the screen from turning off during playback (e.g. cover screen)")
            put("lockScreenControl", "Lock screen")
            put("lockScreenControlDesc", "Show playback controls on lock screen")
            put("notificationWidget", "Notification widget")
            put("notificationWidgetDesc", "Show playback control panel")
            put("pauseOnVolumeZero", "Pause on volume zero")
            put("pauseOnVolumeZeroDesc", "Auto pause when system volume reaches 0")
            put("autoPlayOnStart", "Auto play on start")
            put("autoPlayOnStartDesc", "Auto play last song from the beginning on app start")
            put("gamepadControl", "Gamepad control")
            put("gamepadControlDesc", "L1/R1 page · L2/R2 track · START pause/play · SELECT fullscreen · X favorite · Y mode · MENU lyrics/mode")
            put("pressL2Again", "Press L2 again for previous track")
            put("pressR2Again", "Press R2 again for next track")
            put("pressBAgainExit", "Press B again to exit")
            put("previousDoubleTap", "Double-tap for previous")
            put("previousDoubleTapDesc", "When on, single tap restarts the song and double tap goes to the previous track; when off, a single tap goes to the previous track")
            put("sleepTimer", "Sleep Timer")
            put("sleepTimerDesc", "Stop playback and exit service after timer")
            put("sleepTimerActive", "Active, %s remaining")
            put("sleepTimerNotEnabled", "Not enabled")
            put("openSystemEqualizer", "Open system equalizer")
            put("openSystemEqualizerDesc", "Use device equalizer to adjust sound")
            put("clearCache", "Clear cache")
            put("clearCacheDesc", "Clear lyrics, cover and app cache")
            put("cacheCleared", "Cache cleared")
            put("noSystemEqualizer", "No system audio effects panel")
            put("lowPerformanceMode", "Low-performance mode")
            put("lowPerformanceModeDesc", "Increase toggle interval and reduce refresh rate for low-end devices")
            put("lyricsSourceManage", "Lyrics source")
            put("coverSourceManage", "Cover source")
            put("coverSourceManageDesc", "Manage enabled cover sources")
            put("lyricsCoverManageDesc", "Write mode, embedded lyrics, etc.")
            put("batchFetchCoverDesc", "Scan all songs for coverless tracks, fetch covers from network and save")
            put("lyricsFontSizeDesc", "Customize lyrics display size")
            put("skipAbnormalDuration", "Skip abnormal duration songs")
            put("skipAbnormalDurationDesc", "Under 15s / over 12min: kept out of library, no online fetch; on also clears video scan")
            put("scanVideoTitle", "Scan video files")
            put("scanVideoDesc", "Add mp4/mkv as songs (audio only, never online); on also clears skip-abnormal")
            put("versionHistory", "Version history")
            put("audioSettings", "Audio settings")
            put("dataAndAbout", "Data & About")
            put("exitApp", "Exit app")
            put("userGuideDesc", "View features and usage instructions")
            put("aboutApp", "About App")
            put("aboutAppDesc", "Version info, author and credits")
            put("author", "Author")
            put("lyricsSourceLabel", "Lyrics source")
            put("coverSourceLabel", "Cover source")
            put("specialThanks", "Special Thanks")
            put("thanksTesters", "Thanks to testers:")
            put("thanksForUsing", "Thanks for using")
            put("andOthers", "and other unmentioned contributors")
            put("lyricsSourceList", "LRCLIB / Migu / QQ / NetEase / Kuwo / Kugou")
            put("coverSourceList", "iTunes / Deezer / MusicBrainz / NetEase / QQ / Kugou")
            put("walkmanThemeDesc", "Retro Walkman theme for 1:1 mode")
            put("custom", "Custom"); put("customColor", "Custom Color")
            put("selectColorRoleDesc", "Select colors for each role to create your custom theme.")
            put("previewText", "Preview Text")
            put("colorPrimary", "Primary"); put("colorAccent", "Accent")
            put("colorBackground", "Background"); put("colorText", "Text")
            put("colorButton", "Button"); put("colorSecondary", "Secondary")
            put("lyricsSourceDesc", "Check to enable lyrics sources. Search order is fixed. If one source fails, it automatically switches to the next.")
            put("lrclibTip", "LRCLIB is an international lyrics service covering Chinese and English songs with timed lyrics. Recommended as fallback.")
                        put("selectLyricsSource", "Select Lyrics Source")
                        put("refetchLyricsFor", "Re-fetch lyrics for \"%s\"")
                        put("lyricsDesc", "Lyrics")
                        put("international", "International")
            put("coverSourceDesc", "Check to enable cover sources. Search order is fixed. If one source fails, it automatically switches to the next.")
            put("coverSourceTip", "Cover sources include iTunes, Deezer, MusicBrainz, NetEase, QQ Music, and Kugou.\nDeezer and iTunes cover English songs well; NetEase and QQ cover Chinese songs well.")
            put("writeLyricsToFile", "Write lyrics to file")
            put("writeLyricsToFileDesc", "Save lyrics as companion .lrc file in song directory\nOtherwise only cached in app")
            put("loadEmbeddedLyrics", "Load embedded lyrics")
            put("loadEmbeddedLyricsDesc", "Try to read lyrics embedded in song files\n(ID3 USLT / FLAC embedded lyrics)")
            put("coverAutoSaveTip", "Covers are automatically saved as side .jpg files (e.g. song.mp3.jpg). No extra setup needed.")
            put("batchCoverDesc", "Scan all songs for coverless tracks, fetch covers from network and save to song directory (e.g. song.mp3.jpg).")
            put("batchScanIdle", "Start Scan")
            put("batchScanning", "Checking...")
            put("batchFetching", "Fetching covers...")
            put("batchScanAllSongs", "Scan all songs for coverless tracks")
            put("batchCheckedFmt", "Checked %d / %d")
            put("batchFetchFmt", "%d success · %d failed (%d / %d)")
            put("batchDoneFmt", "%d success, %d failed (%d coverless total)")
            put("batchAllHaveCover", "All %d songs have covers!")
            put("batchNoNeedFetch", "No fetch needed, all songs have covers")
            put("batchResultFmt", "%d coverless, %d fetched successfully")
            put("adaptive", "Adaptive")
            put("adaptiveDesc", "Auto-fill screen content when enabled; manual cover size when disabled")
            put("flipAdaptTitle", "Auto Adapt")
            put("flipAdaptDesc", "Use a dedicated layout when a foldable cover screen (e.g. Z Flip5 748×720) is detected")
            put("flipDetected", "Detected: Galaxy Z Flip5 cover screen")
            put("flipNotDetected", "Not detected (auto-detected when running on Flip5 cover screen)")
            put("flipWidgetTitle", "Cover Screen Widget")
            put("flipWidgetDesc", "Add a playback control widget to the Galaxy Z Flip5 cover screen")
            put("flipWidgetGuideTitle", "How to add")
            put("flipWidgetGuideBody", "Fold the phone, long-press an empty area on the cover screen → Widgets → find MuMu Player to control playback.")
            put("flipWidgetUnsupported", "This feature is only available on the Galaxy Z Flip5 cover screen.")
            put("screenRatioLabel", "Screen Ratio")
            put("resolution", "Resolution")
            put("coverSizePercent", "Cover Size")
            put("shortEdgePercentFmt", "Short edge × %d%%")
            put("smaller", "Smaller")
            put("enableNas", "Enable NAS Network Music")
            put("enableNasDesc", "Show NAS folder below Favorites in library\nScan music files via HTTP protocol")
            put("serverAddress", "Server Address")
            put("serverAddressHint", "e.g. http://192.168.1.100/music")
            put("authOptional", "Authentication (optional)")
            put("username", "Username"); put("password", "Password")
            put("scanNasServer", "Scan NAS Server")
            put("scanningNas", "Scanning NAS...")
            put("nasFoundFmt", "%d songs found")
            put("nasClickToScan", "Tap to scan music files from server")
            put("clearNasCache", "Clear NAS Cache")
            put("nasUsageGuide", "Usage:\n\n1. Place music files in NAS HTTP directory\n   (Apache/Nginx/simple file server)\n\n2. Enter the full HTTP address above\n   e.g. http://192.168.1.100/music/\n\n3. Fill in username/password if auth required\n\n4. Tap \"Scan NAS Server\" to start\n\n5. Access in library's \"NAS Network\" folder\n\nSupported formats: MP3 / FLAC / WAV / AAC / OGG / M4A / WMA / APE\n\nFilename format \"Artist - Title.ext\" will auto-detect artist and title")
            put("adjustLyricsFontDesc", "Adjust lyrics display size in player and fullscreen mode.")
            put("currentFont", "Current: %s")
            put("fontSmall", "Small"); put("fontDefault", "Default")
            put("fontLarge", "Large"); put("fontExtraLarge", "Extra Large"); put("fontHuge", "Huge")
            put("lyricsFontTip", "Font size changes take effect immediately.\nSmall: for small screens or dense lyrics\nDefault: standard display\nLarge/Extra Large/Huge: for large screens or visual aid")
            put("musicLibrary", "Music Library")
                        put("favorites", "Favorites")
                        put("allSongs", "All Songs")
                        put("nasNetwork", "NAS Network")
            put("searchSongs", "Search songs")
            put("searchInFolderFmt", "Search in %s")
            put("sortBySongName", "Song name"); put("sortByArtist", "Artist")
            put("sortByFilename", "Filename")
            put("scanningMusic", "Scanning music...")
            put("clearSearch", "Clear")
            put("songProperties", "Song Properties")
            put("filename", "Filename"); put("storageLocation", "Storage")
            put("tagInfo", "Tag Info"); put("title", "Title")
            put("artist", "Artist"); put("album", "Album")
            put("duration", "Duration"); put("fileSize", "Size")
            put("unknownArtist", "Unknown Artist"); put("unknownAlbum", "Unknown Album")
            put("equalizer", "Equalizer")
            put("openSystemEq", "Open system equalizer")
            put("useDeviceEq", "Use device native equalizer")
            put("preset", "Preset"); put("customAdjust", "Custom")
            put("playMusicFirst", "Play music first to activate equalizer")
            put("albumCover", "Album Cover")
            put("previousTrack", "Previous"); put("play", "Play"); put("nextTrack", "Next")
            put("advanceLabel", "Lyrics advance"); put("delayLabel", "Lyrics delay")
            put("reset", "Reset"); put("saveBtn", "Save")
            put("companionFile", "Companion file")
            put("noSongSelected", "No song selected")
            put("lyricsOffset", "Lyrics offset")
            put("refetchLyrics", "Re-fetch lyrics")
            put("lyricsSyncAdjust", "Lyrics sync")
            put("advanceHint", "When lyrics appear before audio")
            put("delayHint", "When lyrics appear after audio")
            put("effectiveOffsetFmt", "Offset: %s")
            put("currentOffset", "Current offset")
            // ===== Lyric search selection =====
            put("searchByTag", "TAG Search")
            put("searchByTagDesc", "Search using song title and artist")
            put("searchByFilename", "Filename Search")
            put("searchByFilenameDesc", "Search using song filename")
            put("lyricSearchResults", "Search Results")
            put("noLyricResults", "No matching lyrics found")
            put("confirmOverwrite", "Confirm Overwrite")
            put("confirmOverwriteDesc", "Current lyrics will be replaced. Continue?")
            put("searching", "Searching...")
            put("nowPlaying", "Now playing")
            put("noMatchFound", "No matching songs")
            put("nasScanHint", "Scan NAS files first\n\nGo to Settings > NAS Network Music to scan")
            put("folderNoSongs", "No songs in this folder")
            put("hideFolder", "Hide Folder")
            put("hideFolderConfirmFmt", "Hide \"%s\"?\n\nHidden folder won't be shown. Rescan to restore.")
            put("folderHiddenFmt", "Hidden: %s")
            put("songDeletedFmt", "Deleted: %s")
            put("noMusicFiles", "No music files")
            put("noMusicFilesHint", "Place MP3 or other audio files in your phone storage")
            put("folderHidden", "Hide")
            put("deleteConfirmFmt", "Delete \"%s\"?\nThis cannot be undone. The file will be permanently deleted.")
            put("noCustomScanDirs", "No custom scan directories")
            put("noCustomScanDirsHint", "Will scan all audio files on device")
            put("executeScan", "Start Scan")
            put("scanResult", "Scan Results")
            put("scanCompleteNoSongs", "Scan complete, no songs found")
            put("scanResultFmt", "%d songs scanned in %d directories")
            put("noSongsFound", "No songs found")
            put("removeDir", "Remove directory")
            put("scanFailedFmt", "Scan failed: %s")
            put("startupBehavior", "Startup Behavior")
            put("autoScanCustomDirs", "Auto scan custom dirs on startup")
            put("autoScanCustomDirsDesc", "Auto update custom directory music info on each launch")
            put("autoScanCustomDirsOff", "Disabled, manual scan required")
            put("manualScanTip", "Info:\n\n• \"Clear All\" only clears cache and scan config\n• \"Scan Location\" defaults to empty (scan all device audio)\n• \"Scan Limit\" is configured globally in Settings\n• After clearing, tap \"Start Scan\" to rescan\n• Enable \"Auto scan custom dirs\" to auto-update on launch")
            put("sort", "Sort"); put("refresh", "Refresh")
            put("close", "Close"); put("delete", "Delete")
            put("confirmDelete", "Confirm delete")
            put("current", "Current")
            put("playMusicFirstToast", "Play music first")
            put("permissionRequired", "Music access required")
            put("permissionDesc", "Access to music files is required to build the library.\n\nTap the button below to grant permission, or go to Settings → Apps → %s → Permissions.")
            put("grantPermission", "Grant Permission")
            put("manualScanManage", "Manage music scanning. Choose directories to scan, or clear cache and rescan manually.")
            put("manualScanDesc2", "Manage music scanning")
            put("clearResults", "Clear Results")
            put("confirmClear", "Confirm clear?")
            put("confirmClearAgain", "Tap again to confirm. All scan results and cache will be cleared")
            put("clearScanSettings", "Clear cache and scan settings, no auto scan")
            put("scanLocations", "Scan Locations")
            put("addScanDir", "Add scan directory")
            put("addScanDirDesc", "Select music directory from local storage")
            put("addedFmt", "Added: %s")
            put("alreadyInList", "Already in list")
            put("cannotParsePath", "Cannot parse path")
            put("cleared", "Cleared")
            put("loadingPageFmt", "Loading page%s")
            put("sourceLyrics", "Lyrics"); put("sourceInternational", "Intl")
            put("playModeNormal", "Normal"); put("playModeRepeatFolder", "Repeat Folder")
            put("playModeRepeatOne", "Repeat One"); put("playModeShuffle", "Shuffle")
            put("themeClassicWhite", "Classic White"); put("themeRetroOrange", "Retro Orange")
            put("themeCyberBlue", "Cyber Blue"); put("themeForestGreen", "Forest Green")
            put("themeChinaRed", "China Red")
            put("themeWalkmanClassic", "Walkman Classic")
            put("themeWalkmanBlackGold", "Walkman Black Gold")
            put("ratioDefault", "Default")
            put("guideAppDesc", "Music player for square-screen Android devices. Supports local playback, lyrics display, album cover fetching, lock screen control, and more.")
            put("guideMusic", "Music")
            put("guideMusicLibrary", "Music Library")
            put("guideSupportedFormats", "Supported Formats")
            put("guidePlayAndLyrics", "Playback & Lyrics")
            put("guidePlayback", "Player")
            put("guideLyricsDisplay", "Lyrics Display")
            put("guideLyricsFetch", "Lyrics Fetching")
            put("guideAlbumCover", "Album Cover")
            put("guidePlayControl", "Playback Control")
            put("guidePlayMode", "Play Mode")
            put("guideSpeedPlay", "Speed Control")
            put("guideFavorites", "Favorites")
            put("guideLockAndNotification", "Lock Screen & Notification")
            put("guideLockControl", "Lock Screen Control")
            put("guideNotification", "Notification")
            put("guideFullScreenLock", "Fullscreen Lock")
            put("guideGamepad", "Gamepad")
            put("guideStartup", "Startup")
            put("guideSettings", "Settings")
            put("guideTheme", "Theme Settings")
            put("guideEqualizer", "Equalizer")
            put("guideNas", "NAS Network Music")
        },
        listMap = mapOf(
            "guideMusicLibraryItems" to listOf(
                "Songs grouped by folder, tap folder to view songs",
                "Search icon in top bar to search by song name/artist",
                "Long press folder to hide, rescan to restore",
                "Auto-remembers last opened folder, locates current playing song",
                "Favorites folder always at top",
                "Songs show sequence number, current playing song/folder has play icon"
            ),
            "guideSupportedFormatsItems" to listOf(
                "MP3, FLAC, WAV, AAC, OGG, M4A, WMA, APE and other common audio formats",
                "System auto-scans audio files indexed by MediaStore"
            ),
            "guidePlaybackItems" to listOf(
                "Tap song to enter player, bottom progress bar is draggable",
                "Top-right button for fullscreen, tap center to toggle cover/lyrics",
                "Fullscreen has lock button on right to prevent accidental touch"
            ),
            "guideLyricsDisplayItems" to listOf(
                "Clock icon on lyrics page opens offset adjustment panel",
                "\"+\" means lyrics lag behind audio, each tap delays 0.5s",
                "\"-\" means lyrics ahead of audio, each tap advances 0.5s",
                "+2.0s means lyrics lag 2s (add offset to show earlier)",
                "-1.0s means lyrics ahead 1s (reduce offset to delay)",
                "Tap Save to write offset to companion .lrc file, permanent",
                "With \"Write lyrics to file\" enabled, also updates audio metadata",
                "Settings > \"Lyrics Font Size\" adjusts lyrics display size (5 levels)",
                "Settings > \"Lyrics/Cover Manage\" toggles write-to-file and embedded lyrics"
            ),
            "guideLyricsFetchItems" to listOf(
                "Auto fetches lyrics online (LRCLIB > QQ > NetEase > Kuwo > Kugou > Migu)",
                "Results auto-cached; manage sources in settings, keep at least one",
                "Supports loading lyrics embedded in song files (ID3 USLT / FLAC)"
            ),
            "guideAlbumCoverItems" to listOf(
                "Auto fetches covers from iTunes, Deezer, MusicBrainz, NetEase, QQ, Kugou",
                "Fetched covers written to song metadata and saved as side .jpg files",
                "Settings > batch scan coverless songs and fetch covers one by one",
                "Settings > \"Cover Source\" to manage enabled cover sources"
            ),
            "guidePlayModeItems" to listOf("Normal > Repeat Folder > Repeat One > Shuffle"),
            "guideSpeedPlayItems" to listOf(
                "Speed button on left side of normal/fullscreen player",
                "Speeds: 0.5x / 0.75x / 1.0x / 1.25x / 1.5x / 1.75x / 2.0x",
                "Automatically resets to 1.0x when app exits"
            ),
            "guideFavoritesItems" to listOf(
                "Heart button next to each song adds to Favorites folder",
                "When playing from Favorites, songs loop within the list"
            ),
            "guideLockControlItems" to listOf(
                "Enable in settings to show lock screen controls when screen turns on",
                "Supports previous/next/pause/progress scrubbing",
                "Current lyrics shown at bottom of lock screen",
                "Can disable \"Show lock button\" separately in settings"
            ),
            "guideNotificationItems" to listOf(
                "Playback shows notification control panel with progress, song info and controls",
                "Paused state retained in notification, can continue controlling",
                "Heart button on notification for quick favorite toggle"
            ),
            "guideFullScreenLockItems" to listOf(
                "Semi-transparent lock button on right side of fullscreen player and lyrics",
                "Tap to lock screen touch, preventing accidental input",
                "Tap lock button again to unlock"
            ),
            "guideGamepadItems" to listOf(
                "L1/R1 = Switch page (library / player / settings)",
                "L2/R2 = Previous / Next track (press twice to confirm)",
                "START = Pause/Play, L1 + R1 together = Pause/Play",
                "SELECT = Fullscreen (press again to exit)",
                "X = Favorite (in library = switch sort order)",
                "Y = Play mode (in library = search)",
                "MENU = Play mode (fullscreen = lyrics layer), hold MENU = exit app",
                "Library: ↑↓ select, ←→ page up/down, A confirm, B back (press B twice at root to exit)",
                "Player: ↑↓ volume up/down, ←→ seek 10s, A pause/play, B back to library",
                "Fullscreen: ↑↓ previous/next track, ←→ seek 10s, A pause/play, B exit fullscreen",
                "Gamepad works on lock screen too"
            ),
            "guideStartupItems" to listOf(
                "Loading page shown on startup with \"Loading page\" text",
                "Enable \"Auto play on start\" to auto play first song when playlist is not empty"
            ),
            "guideSettingsItems" to listOf(
                "Music: rescan, manual scan, NAS network, auto scan, skip few-song directories",
                "System: lock screen, notification, volume zero pause, auto play, equalizer, theme, screen ratio, clear cache",
                "Lyrics & Cover: lyrics/cover source management, write/embedded lyrics toggle, font size, batch fetch cover",
                "About: user guide, about app"
            ),
            "guideThemeItems" to listOf(
                "Multiple retro Walkman themes available in 1:1 mode",
                "Theme changes apply instantly",
                "Custom theme colors (primary/accent/background/text/button/secondary)"
            ),
            "guideEqualizerItems" to listOf("Tap \"Open system equalizer\" in settings to access device audio effects"),
            "guideNasItems" to listOf(
                "Enable in settings and enter server address to scan remote music files",
                "Scanned songs appear in library's \"NAS Network\" folder"
            )
        )
    )
}

// ==================== Japanese Strings ====================
val jaStrings by lazy {
    AppStrings(
        map = buildMap {
            put("back", "戻る"); put("save", "保存"); put("saveAndApply", "保存して適用")
            put("confirm", "確認"); put("cancel", "キャンセル"); put("manage", "管理")
            put("select", "選択"); put("set", "設定"); put("view", "表示")
            put("start", "開始"); put("clear", "クリア"); put("configure", "設定")
            put("inUse", "使用中"); put("unknown", "不明"); put("loading", "読み込み中")
            put("noSongs", "曲なし"); put("songCount", "%d 曲")
            put("enabledCount", "歌詞ソース: %d 個"); put("scanAll", "すべてのディレクトリをスキャン（制限なし）")
            put("unlimited", "制限なし")
            put("settings", "設定"); put("themeSettings", "テーマ設定")
            put("customThemeColor", "カスタムテーマカラー"); put("userGuide", "使い方ガイド")
                        put("themeClassicWhite", "クラシックホワイト"); put("themeRetroOrange", "レトロオレンジ")
                        put("themeCyberBlue", "サイバーブルー"); put("themeForestGreen", "フォレストグリーン")
                        put("themeChinaRed", "チャイナレッド"); put("themeWalkmanClassic", "Walkman クラシック")
                        put("themeWalkmanBlackGold", "Walkman ブラックゴールド")
            put("about", "アプリについて"); put("lyricsSource", "歌詞ソース")
            put("lyricsCoverManage", "歌詞/カバー管理")
            put("nasNetworkMusic", "NAS ネットワーク音楽")
            put("screenSizeRatio", "画面比率")
            put("batchFetchCover", "一括カバーダウンロード")
            put("manualScan", "手動スキャン"); put("coverSource", "カバーソース")
            put("lyricsFontSize", "歌詞フォントサイズ")
                        put("language", "言語")
                        put("languageDesc", "中文 / 繁體中文 / English / 日本語 / 한국어 / Français / Deutsch / Русский / Italiano")
            put("scanSettings", "スキャン設定"); put("uiSettings", "UI設定")
            put("functionSettings", "機能設定")
            put("lyricsAndCover", "歌詞とカバー"); put("aboutSection", "アプリについて")
            put("networkMusic", "ネットワーク音楽"); put("networkMusicDesc", "NAS / LANサーバーに接続")
            put("manualScanDesc", "結果をクリア、スキャン場所を選択")
            put("rescanSongs", "曲を再スキャン")
            put("rescanDesc", "合計 %d 曲")
            put("autoScanOnEnter", "ライブラリ自動スキャン")
            put("autoScanDescOn", "ライブラリを開いた時に新しい曲をチェックしてスキャン")
            put("autoScanDescOff", "オフ - 手動でトリガーが必要")
            put("skipFewSongs", "曲の少ないディレクトリをスキップ")
            put("skipFewSongsDesc", "すべてのディレクトリをスキャン（制限なし）")
            put("skipFewSongsDescFmt", "%d 曲未満のディレクトリをスキップ")
            put("totalSongsFmt", "合計 %d 曲")
            put("scanning", "スキャン中...")
            put("themeSetting", "テーマ設定")
            put("currentThemeFmt", "現在: %s")
            put("screenRatio", "画面比率")
            put("screenRatioDesc", "アダプティブモード / 現在の画面比率")
            put("showLockButton", "ロックボタンを表示")
            put("showLockButtonDesc", "フルスクリーン再生時にロックボタンを表示")
            put("enablePortraitMode", "縦向きモード")
            put("portraitModeDesc", "縦型デバイス向けの縦並びレイアウト")
            put("autoRotateOrientation", "自動回転")
            put("autoRotateDesc", "画面向きを自動切替、有効時に縦向きモードを無効化")
            put("simplifiedDisplay", "シンプル表示")
            put("simplifiedDisplayDesc", "カウンターとロック画面の時刻・バッテリー情報を非表示")
            put("compactButtonBar", "コンパクト操作バー")
            put("compactButtonBarDesc", "有効にすると倍速とフルスクリーンアイコンを非表示")
            put("avoidNavBar", "システムナビバーを回避")
            put("avoidNavBarDesc", "戻る/ホーム/メニュー ボタンを避けるためにボトムバーを上に移動")
            put("keepScreenOn", "再生中は画面を点灯したままにする")
            put("keepScreenOnDesc", "再生中は画面が自動で消えないようにします（カバー画面など）")
            put("lockScreenControl", "ロック画面")
            put("lockScreenControlDesc", "ロック画面に再生コントロールを表示")
            put("notificationWidget", "通知ウィジェット")
            put("notificationWidgetDesc", "再生コントロールパネルを表示")
            put("pauseOnVolumeZero", "音量ゼロで一時停止")
            put("pauseOnVolumeZeroDesc", "システム音量が0になると自動で一時停止")
            put("autoPlayOnStart", "起動時に自動再生")
            put("autoPlayOnStartDesc", "アプリ起動時に前の曲を最初から自動再生")
            put("gamepadControl", "ゲームパッド操作")
            put("gamepadControlDesc", "L1/R1 ページ切替 · L2/R2 曲送り · START 再生/一時停止 · SELECT 全画面 · X お気に入り · Y モード · MENU 歌詞/モード")
            put("pressL2Again", "もう一度 L2 で前の曲へ")
            put("pressR2Again", "もう一度 R2 で次の曲へ")
            put("pressBAgainExit", "もう一度 B で終了")
            put("previousDoubleTap", "前の曲のダブルタップ確認")
            put("previousDoubleTapDesc", "オン：シングルタップで曲の先頭に戻り、ダブルタップで前の曲；オフ：シングルタップで前の曲")
            put("sleepTimer", "スリープタイマー")
            put("sleepTimerDesc", "タイマー後に再生を停止しサービスを終了")
            put("sleepTimerActive", "有効、残り %s")
            put("sleepTimerNotEnabled", "未有効")
            put("openSystemEqualizer", "システムイコライザーを開く")
            put("openSystemEqualizerDesc", "デバイスのイコライザーで音調整")
            put("clearCache", "キャッシュをクリア")
            put("clearCacheDesc", "歌詞、カバー、アプリキャッシュを削除")
            put("cacheCleared", "キャッシュをクリアしました")
            put("noSystemEqualizer", "システム音響パネルがありません")
            put("lyricsSourceManage", "歌詞ソース")
            put("coverSourceManage", "カバーソース")
            put("coverSourceManageDesc", "有効なカバーソースを管理")
            put("lyricsCoverManageDesc", "書き込み方法、埋め込み歌詞など")
            put("batchFetchCoverDesc", "カバーなしの曲をスキャンし、ネットワークからカバーを取得して保存")
            put("lyricsFontSizeDesc", "歌詞の表示サイズをカスタマイズ")
            put("skipAbnormalDuration", "異常な長さの曲をスキップ")
            put("skipAbnormalDurationDesc", "15秒未満または12分超の曲は歌詞とカバーを取得しません")
            put("scanVideoTitle", "動画ファイルをスキャン(動画視聴)")
            put("scanVideoDesc", "mp4/mkv も曲として取り込み、音声のみ再生・歌詞/カバーは取得しません。オンで異常長さスキップ解除")
            put("versionHistory", "バージョン変更点")
            put("audioSettings", "音效設定")
            put("dataAndAbout", "データとアプリ情報")
            put("exitApp", "アプリを終了")
            put("userGuideDesc", "機能と使い方を確認")
            put("aboutApp", "アプリについて")
            put("aboutAppDesc", "バージョン情報、作者、クレジット")
            put("author", "作者")
            put("lyricsSourceLabel", "歌詞ソース")
            put("coverSourceLabel", "カバーソース")
            put("specialThanks", "スペシャルサンクス")
            put("thanksTesters", "テストに協力していただいた方々：")
            put("thanksForUsing", "ご利用ありがとうございます")
            put("andOthers", "および他の皆様")
            put("lyricsSourceList", "LRCLIB / 咪咕音楽 / QQ / 網易雲 / 酷我 / 酷狗")
            put("coverSourceList", "iTunes / Deezer / MusicBrainz / 網易雲 / QQ / 酷狗")
            put("walkmanThemeDesc", "1:1モード向けレトロWalkmanテーマ")
            put("custom", "カスタム"); put("customColor", "カスタムカラー")
            put("selectColorRoleDesc", "各カラーroleの色を選択して、カスタムテーマを作成します。")
            put("previewText", "プレビューテキスト")
            put("colorPrimary", "プライマリ"); put("colorAccent", "アクセント")
            put("colorBackground", "背景"); put("colorText", "テキスト")
            put("colorButton", "ボタン"); put("colorSecondary", "セカンダリ")
            put("lyricsSourceDesc", "有効な歌詞ソースを選択してください。検索順は固定です。ソースが失敗した場合、自動的に次のソースに切り替わります。")
            put("lrclibTip", "LRCLIBは中英語の歌詞をカバーする国際歌詞サービスです。フォールバックとして有効にすることをお勧めします。")
                        put("selectLyricsSource", "歌詞ソースを選択")
                        put("refetchLyricsFor", "「%s」の歌詞を再取得")
                        put("lyricsDesc", "歌詞")
                        put("international", "国際")
            put("coverSourceDesc", "有効なカバーソースを選択してください。検索順は固定です。ソースが失敗した場合、自動的に次のソースに切り替わります。")
            put("coverSourceTip", "カバーソース：iTunes、Deezer、MusicBrainz、網易雲、QQ音楽、酷狗音楽\nDeezerとiTunesは英語曲に強く、網易雲とQQは中国語曲に強いです。")
            put("writeLyricsToFile", "歌詞をファイルに書き込み")
            put("writeLyricsToFileDesc", "有効にすると曲のディレクトリに.lrcファイルとして保存\n無効の場合はアプリキャッシュのみ")
            put("loadEmbeddedLyrics", "埋め込み歌詞を読み込み")
            put("loadEmbeddedLyricsDesc", "曲ファイルに埋め込まれた歌詞タグを読み込みます\n（ID3 USLT / FLAC 埋め込み歌詞）")
            put("coverAutoSaveTip", "カバーは自動的に横.jpgファイルとして保存されます（例：song.mp3.jpg）。追加設定は不要です。")
            put("batchCoverDesc", "全曲をスキャンしてカバーなしの曲を検出し、ネットワークからカバーを取得して曲のディレクトリに保存します（例：song.mp3.jpg）。")
            put("batchScanIdle", "スキャン開始")
            put("batchScanning", "確認中...")
            put("batchFetching", "カバー取得中...")
            put("batchScanAllSongs", "全曲をスキャンしてカバーなしの曲を検出")
            put("batchCheckedFmt", "確認済み %d / %d")
            put("batchFetchFmt", "%d 成功 · %d 失敗（%d / %d）")
            put("batchDoneFmt", "%d 成功、%d 失敗（計 %d 曲カバーなし）")
            put("batchAllHaveCover", "全 %d 曲にカバーがあります！")
            put("batchNoNeedFetch", "取得不要、全曲にカバーがあります")
            put("batchResultFmt", "%d 曲カバーなし、%d 曲取得成功")
            put("adaptive", "アダプティブ")
            put("adaptiveDesc", "有効時に画面を自動詰め、無効時にカバーサイズを手動調整")
            put("flipAdaptTitle", "自動アダプト")
            put("flipAdaptDesc", "折りたたみ式外画面（Z Flip5 748×720 など）を検出したら専用レイアウトを使用")
            put("flipDetected", "検出: Galaxy Z Flip5 外画面")
            put("flipNotDetected", "未検出（Flip5 外画面で実行時に自動検出）")
            put("flipWidgetTitle", "外画面ウィジェット")
            put("flipWidgetDesc", "Galaxy Z Flip5 外画面に再生コントロールウィジェットを追加")
            put("flipWidgetGuideTitle", "追加方法")
            put("flipWidgetGuideBody", "折りたたんだ状態で外画面の空白を長押し → ウィジェット → MuMu Player を見つけて追加")
            put("flipWidgetUnsupported", "この機能は Galaxy Z Flip5 の外画面でのみ利用できます。")
            put("screenRatioLabel", "画面比率")
            put("resolution", "解像度")
            put("coverSizePercent", "カバーサイズ")
            put("shortEdgePercentFmt", "短辺 × %d%%")
            put("smaller", "小さく")
            put("enableNas", "NAS ネットワーク音楽を有効化")
            put("enableNasDesc", "有効にするとライブラリのお気に入りの下にNASフォルダを表示")
            put("serverAddress", "サーバーアドレス")
            put("serverAddressHint", "例: http://192.168.1.100/music")
            put("authOptional", "認証情報（オプション）")
            put("username", "ユーザー名"); put("password", "パスワード")
            put("scanNasServer", "NASサーバーをスキャン")
            put("scanningNas", "NASスキャン中...")
            put("nasFoundFmt", "%d 曲を発見")
            put("nasClickToScan", "タップしてサーバーから音楽ファイルをスキャン")
            put("clearNasCache", "NASキャッシュをクリア")
            put("nasUsageGuide", "")
            put("adjustLyricsFontDesc", "プレーヤーとフルスクリーンモードでの歌詞表示サイズを調整します。")
            put("currentFont", "現在: %s")
            put("fontSmall", "小"); put("fontDefault", "標準")
            put("fontLarge", "大"); put("fontExtraLarge", "特大"); put("fontHuge", "最大")
            put("lyricsFontTip", "")
            put("musicLibrary", "ミュージックライブラリ")
                        put("favorites", "お気に入り")
                        put("allSongs", "すべての曲")
                        put("nasNetwork", "NAS ネットワーク")
            put("searchSongs", "曲を検索")
            put("searchInFolderFmt", "%sで検索")
            put("sortBySongName", "曲名"); put("sortByArtist", "アーティスト")
            put("sortByFilename", "ファイル名")
            put("scanningMusic", "音楽をスキャン中...")
            put("clearSearch", "クリア")
            put("songProperties", "曲のプロパティ")
            put("filename", "ファイル名"); put("storageLocation", "保存場所")
            put("tagInfo", "Tag情報"); put("title", "タイトル")
            put("artist", "アーティスト"); put("album", "アルバム")
            put("duration", "再生時間"); put("fileSize", "サイズ")
            put("unknownArtist", "不明なアーティスト"); put("unknownAlbum", "不明なアルバム")
            put("equalizer", "イコライザー")
            put("openSystemEq", "システムイコライザーを開く")
            put("useDeviceEq", "デバイスのネイティブイコライザーを使用")
            put("preset", "プリセット"); put("customAdjust", "カスタム")
            put("playMusicFirst", "イコライザーを有効にするには先に音楽を再生してください")
            put("albumCover", "アルバムカバー")
            put("previousTrack", "前へ"); put("play", "再生"); put("nextTrack", "次へ")
            put("advanceLabel", "歌詞を早める"); put("delayLabel", "歌詞を遅らせる")
            put("reset", "リセット"); put("saveBtn", "保存")
            put("companionFile", "コンパニオンファイル")
            put("noSongSelected", "曲が選択されていません")
            put("lyricsOffset", "歌詞オフセット")
            put("refetchLyrics", "歌詞を再取得")
            put("lyricsSyncAdjust", "歌詞同期調整")
            put("advanceHint", "歌詞が音声より前に表示される場合")
            put("delayHint", "歌詞が音声より後に表示される場合")
            put("effectiveOffsetFmt", "オフセット: %s")
            put("currentOffset", "現在のオフセット")
            // ===== 歌詞検索選択 =====
            put("searchByTag", "TAG検索")
            put("searchByTagDesc", "曲名とアーティストで検索")
            put("searchByFilename", "ファイル名検索")
            put("searchByFilenameDesc", "曲のファイル名で検索")
            put("lyricSearchResults", "検索結果")
            put("noLyricResults", "一致する歌詞が見つかりません")
            put("confirmOverwrite", "上書き確認")
            put("confirmOverwriteDesc", "現在の歌詞が新しい選択に置き換えられます。続行しますか？")
            put("searching", "検索中...")
            put("nowPlaying", "再生中")
            put("noMatchFound", "一致する曲が見つかりません")
            put("nasScanHint", "先にNASファイルをスキャンしてください\n\n設定 > NAS ネットワーク音楽でスキャン")
            put("folderNoSongs", "このフォルダには曲がありません")
            put("hideFolder", "フォルダを非表示")
            put("hideFolderConfirmFmt", "「%s」を非表示にしますか？\n\n非表示後は表示されません。再スキャンで復元できます。")
            put("folderHiddenFmt", "非表示: %s")
            put("songDeletedFmt", "削除しました: %s")
            put("noMusicFiles", "音楽ファイルがありません")
            put("noMusicFilesHint", "MP3などの音楽ファイルをフォンストレージに配置してください")
            put("folderHidden", "非表示")
            put("deleteConfirmFmt", "「%s」を削除しますか？\nこの操作は取り消せません。ファイルは完全に削除されます。")
            put("noCustomScanDirs", "カスタムスキャンディレクトリなし")
            put("noCustomScanDirsHint", "デバイスのすべてのオーディオファイルをスキャン")
            put("executeScan", "スキャン開始")
            put("scanResult", "スキャン結果")
            put("scanCompleteNoSongs", "スキャン完了、曲が見つかりません")
            put("scanResultFmt", "%d 曲を %d ディレクトリでスキャン")
            put("noSongsFound", "曲が見つかりません")
            put("removeDir", "ディレクトリを削除")
            put("scanFailedFmt", "スキャン失敗: %s")
            put("startupBehavior", "起動時の動作")
            put("autoScanCustomDirs", "起動時にカスタムディレクトリを自動スキャン")
            put("autoScanCustomDirsDesc", "起動時にカスタムディレクトリの音楽情報を自動更新")
            put("autoScanCustomDirsOff", "オフ - 手動トリガーが必要")
            put("manualScanTip", "説明：\n\n• 「すべてクリア」はキャッシュとスキャン設定のみクリア\n• 「スキャン場所」はデフォルトで空（デバイス全体をスキャン）\n• 「スキャン制限」は設定でグローバル設定\n• クリア後は「スキャン開始」をタップして再スキャン\n• 「起動時にカスタムディレクトリを自動スキャン」で起動時に自動更新")
            put("sort", "並び替え"); put("refresh", "更新")
            put("close", "閉じる"); put("delete", "削除")
            put("confirmDelete", "削除確認")
            put("current", "現在")
            put("playMusicFirstToast", "先に音楽を再生してください")
            put("permissionRequired", "音楽アクセス権限が必要です")
            put("permissionDesc", "ライブラリを構築するためにデバイスの音楽ファイルへのアクセスが必要です。\n\n下のボタンで権限を付与するか、設定 → アプリ → %s → 権限で有効にしてください。")
            put("grantPermission", "権限を付与")
            put("manualScanManage", "音楽スキャンを手動管理します。")
            put("manualScanDesc2", "音楽スキャンを手動管理")
            put("clearResults", "結果をクリア")
            put("confirmClear", "クリア確認？")
            put("confirmClearAgain", "もう一度タップで確認。")
            put("clearScanSettings", "キャッシュとスキャン設定をクリア")
            put("scanLocations", "スキャン場所")
            put("addScanDir", "スキャンディレクトリを追加")
            put("addScanDirDesc", "ローカルストレージから音楽ディレクトリを選択")
            put("addedFmt", "追加済み: %s")
            put("alreadyInList", "リストに既にあります")
            put("cannotParsePath", "パスを解析できません")
            put("cleared", "クリアしました")
            put("loadingPageFmt", "ページ読み込み中%s")
            put("sourceLyrics", "歌詞"); put("sourceInternational", "国際")
            put("playModeNormal", "通常再生"); put("playModeRepeatFolder", "フォルダリピート")
            put("playModeRepeatOne", "1曲リピート"); put("playModeShuffle", "シャッフル")
            put("themeClassicWhite", "クラシックホワイト"); put("themeRetroOrange", "レトロオレンジ")
            put("themeCyberBlue", "サイバーブルー"); put("themeForestGreen", "フォレストグリーン")
            put("themeChinaRed", "チャイナレッド")
            put("themeWalkmanClassic", "Walkman クラシック")
            put("themeWalkmanBlackGold", "Walkman ブラックゴールド")
            put("ratioDefault", "デフォルト")
            put("guideAppDesc", "スクエアスクリーンAndroid向け音楽プレーヤー。")
            put("guideMusic", "音楽")
            put("guideMusicLibrary", "ミュージックライブラリ")
            put("guideSupportedFormats", "対応フォーマット")
            put("guidePlayAndLyrics", "再生と歌詞")
            put("guidePlayback", "プレーヤー")
            put("guideLyricsDisplay", "歌詞表示")
            put("guideLyricsFetch", "歌詞取得")
            put("guideAlbumCover", "アルバムカバー")
            put("guidePlayControl", "再生コントロール")
            put("guidePlayMode", "再生モード")
            put("guideSpeedPlay", "スピード再生")
            put("guideFavorites", "お気に入り")
            put("guideLockAndNotification", "ロック画面と通知")
            put("guideLockControl", "ロック画面コントロール")
            put("guideNotification", "通知")
            put("guideFullScreenLock", "フルスクリーンロック")
            put("guideGamepad", "ゲームパッド")
            put("guideStartup", "起動")
            put("guideSettings", "設定")
            put("guideTheme", "テーマ設定")
            put("guideEqualizer", "イコライザー")
            put("guideNas", "NAS ネットワーク音楽")
        },
        listMap = mapOf(
            "guideMusicLibraryItems" to listOf(
                "フォルダごとに曲がグループ化され、フォルダをタップして曲を表示",
                "トップバーの検索アイコンで曲名/アーティストを検索",
                "長押しでフォルダを非表示にでき、再スキャンで復元可能",
                "最後に開いたフォルダを自動記憶し、再生中の曲に自動定位",
                "お気に入りフォルダは常に最上部に表示",
                "曲には連番が表示され、再生中の曲とフォルダには再生アイコンが表示"
            ),
            "guideSupportedFormatsItems" to listOf(
                "MP3、FLAC、WAV、AAC、OGG、M4A、WMA、APE など一般的なオーディオ形式",
                "システムがMediaStoreにインデックスされたオーディオファイルを自動スキャン"
            ),
            "guidePlaybackItems" to listOf(
                "曲をタップしてプレーヤーに入り、下部のプログレスバーをドラッグ可能",
                "右上のボタンでフルスクリーン、中央をタップしてカバー/歌詞を切り替え",
                "フルスクリーンでは右側にロックボタンがあり、誤タップを防止"
            ),
            "guideLyricsDisplayItems" to listOf(
                "歌詞ページの時計アイコンでオフセット調整パネルを開く",
                "「+」は歌詞が音声より遅れていることを意味し、タップごとに0.5秒遅延",
                "「-」は歌詞が音声より早いことを意味し、タップごとに0.5秒進める",
                "+2.0sは歌詞が2秒遅れている（オフセットを追加して早期表示）",
                "-1.0sは歌詞が1秒早い（オフセットを減らして遅延表示）",
                "保存をタップするとオフセットがコンパニオン.lrcファイルに書き込まれ、永続適用",
                "「歌詞をファイルに書き込み」が有効な場合、オーディオメタデータも更新",
                "設定「歌詞フォントサイズ」で歌詞表示サイズを調整可能（5段階）",
                "設定「歌詞/カバー管理」でファイル書き込みと埋め込み歌詞の切り替え"
            ),
            "guideLyricsFetchItems" to listOf(
                "自動でオンライン歌詞を取得（LRCLIB → QQ → 網易雲 → 酷我 → 酷狗 → 咪咕）",
                "取得後自動キャッシュ、設定でソースを管理、少なくとも1つ維持",
                "楽曲ファイルに埋め込まれた歌詞の読み込み対応（ID3 USLT / FLAC）"
            ),
            "guideAlbumCoverItems" to listOf(
                "iTunes、Deezer、MusicBrainz、網易雲、QQ、酷狗からカバーを自動取得",
                "取得したカバーは楽曲メタデータに書き込み、横.jpgファイルとしても保存",
                "設定でカバーなしの曲を一括スキャンし、ネットワークから順次取得",
                "設定「カバーソース」で有効なカバーソースを選択"
            ),
            "guidePlayModeItems" to listOf("通常再生 → フォルダリピート → 1曲リピート → シャッフル"),
            "guideSpeedPlayItems" to listOf(
                "通常/フルスクリーンプレーヤーの左側にスピードボタンあり",
                "選択可能スピード：0.5x / 0.75x / 1.0x / 1.25x / 1.5x / 1.75x / 2.0x",
                "アプリ終了時に1.0xに自動復元"
            ),
            "guideFavoritesItems" to listOf(
                "各曲の右側にあるハートボタンでお気に入りフォルダに追加",
                "お気に入りから再生した場合、リスト内でループ再生"
            ),
            "guideLockControlItems" to listOf(
                "設定で「ロック画面」を有効にすると、画面点灯時にロック画面コントロールが自動表示",
                "前へ/次へ/一時停止/プログレスバー操作をサポート",
                "ロック画面下部に現在の歌詞を表示",
                "設定で「ロックボタンを表示」を個別にオフ可能"
            ),
            "guideNotificationItems" to listOf(
                "再生中に通知バーにプログレス、曲情報、コントロールが表示",
                "一時停止時も通知が残り、通知バーから操作を継続可能",
                "通知にハートボタンがあり、クイックでお気に入り切替が可能"
            ),
            "guideFullScreenLockItems" to listOf(
                "フルスクリーンプレーヤーと歌詞の右側に半透明のロックボタンあり",
                "タップで画面タッチをロックし、誤タップを防止",
                "ロックボタンを再度タップでロック解除"
            ),
            "guideGamepadItems" to listOf(
                "L1/R1 = ページ切替（ライブラリ / 再生 / 設定）",
                "L2/R2 = 前の曲 / 次の曲（2回押しで確定）",
                "START = 再生/一時停止、L1 + R1 同時押し = 再生/一時停止",
                "SELECT = 全画面再生（もう一度押して終了）",
                "X = お気に入り（ライブラリ内 = 並び替え切替）",
                "Y = 再生モード切替（ライブラリ内 = 検索）",
                "MENU = 再生モード切替（全画面 = 歌詞レイヤー）、MENU 長押し = 終了",
                "ライブラリ：↑↓ 選択、←→ ページ送り、A 決定、B 戻る（ルートで2回押し = 終了）",
                "再生ページ：↑↓ 音量＋/－、←→ 10秒早送り/戻し、A 再生/一時停止、B ライブラリへ",
                "全画面：↑↓ 前の曲/次の曲、←→ 10秒早送り/戻し、A 再生/一時停止、B 全画面を終了",
                "ロック画面でもゲームパッド操作が可能"
            ),
            "guideStartupItems" to listOf(
                "起動時に「ページ読み込み中」のローディングページが表示",
                "設定「起動後に自動再生」を有効にすると、プレイリストが空でない場合に自動再生"
            ),
            "guideSettingsItems" to listOf(
                "音楽設定：曲の再スキャン、手動スキャン、NAS ネットワーク音楽、自動スキャン、曲数が少ないディレクトリをスキップ",
                "システム設定：ロック画面、通知バー、音量ゼロ時一時停止、起動時自動再生、イコライザー、テーマ、画面比率、キャッシュクリア",
                "歌詞とカバー：歌詞/カバーソース管理、書き込み/埋め込み歌詞切替、フォントサイズ、カバー一括取得",
                "アプリについて：使い方ガイド、アプリ情報"
            ),
            "guideThemeItems" to listOf(
                "1:1モードで複数のレトロWalkmanテーマを選択可能",
                "テーマ変更は即座に適用",
                "カスタムテーマカラー（プライマリ/アクセント/背景/テキスト/ボタン/セカンダリ）"
            ),
            "guideEqualizerItems" to listOf("設定で「システムイコライザーを開く」をタップしてデバイスの音響効果にアクセス"),
            "guideNasItems" to listOf(
                "設定で有効にし、サーバーアドレスを入力してリモート音楽ファイルをスキャン",
                "スキャンされた曲はライブラリの「NAS ネットワーク」フォルダに表示"
            )
        )
    )
}

// ==================== 繁體中文字串 ====================
val zhTwStrings by lazy {
    AppStrings(
        map = buildMap {
            put("back", "返回"); put("save", "儲存"); put("saveAndApply", "儲存並套用")
            put("confirm", "確認"); put("cancel", "取消"); put("manage", "管理")
            put("select", "選擇"); put("set", "設定"); put("view", "檢視")
            put("start", "開始"); put("clear", "清除"); put("configure", "設定")
            put("inUse", "使用中"); put("unknown", "未知"); put("loading", "載入中")
            put("noSongs", "無歌曲"); put("songCount", "%d 首歌曲")
            put("enabledCount", "歌詞來源: %d 個"); put("scanAll", "掃描所有目錄（不限）")
            put("unlimited", "不限")
            put("settings", "設定"); put("themeSettings", "佈景主題設定")
            put("customThemeColor", "自訂佈景主題顏色"); put("userGuide", "使用說明")
            put("themeClassicWhite", "經典白"); put("themeRetroOrange", "復古橙")
            put("themeCyberBlue", "賽博藍"); put("themeForestGreen", "森林綠")
            put("themeChinaRed", "中國紅"); put("themeWalkmanClassic", "Walkman 經典")
            put("themeWalkmanBlackGold", "Walkman 黑金")
            put("about", "關於"); put("lyricsSource", "歌詞取得來源")
            put("lyricsCoverManage", "歌詞/封面管理")
            put("nasNetworkMusic", "NAS 網路音樂")
            put("screenSizeRatio", "螢幕比例")
            put("batchFetchCover", "批次取得封面")
            put("manualScan", "手動掃描"); put("coverSource", "封面取得來源")
            put("lyricsFontSize", "歌詞字型大小")
            put("language", "語言")
            put("languageDesc", "中文 / 繁體中文 / English / 日本語 / 한국어 / Français / Deutsch / Русский / Italiano")
            put("scanSettings", "掃描設定"); put("uiSettings", "介面設定")
            put("functionSettings", "功能設定")
            put("lyricsAndCover", "歌詞與封面"); put("aboutSection", "關於")
            put("networkMusic", "網路音樂"); put("networkMusicDesc", "連線 NAS / 區域網路伺服器")
            put("manualScanDesc", "清除結果、選擇掃描位置")
            put("rescanSongs", "重新掃描歌曲")
            put("rescanDesc", "共 %d 首歌曲")
            put("autoScanOnEnter", "進入音樂庫時自動掃描")
            put("autoScanDescOn", "開啟音樂庫時檢查並掃描新歌曲")
            put("autoScanDescOff", "已關閉，需手動觸發掃描")
            put("skipFewSongs", "跳過歌曲過少的目錄")
            put("skipFewSongsDesc", "掃描所有目錄（不限）")
            put("skipFewSongsDescFmt", "跳過歌曲數量少於 %d 首的目錄")
            put("totalSongsFmt", "共 %d 首歌曲")
            put("scanning", "掃描中...")
            put("themeSetting", "佈景主題")
            put("currentThemeFmt", "目前: %s")
            put("screenRatio", "螢幕比例")
            put("screenRatioDesc", "自適應模式 / 顯示目前螢幕比例")
            put("showLockButton", "顯示防誤觸按鈕")
            put("showLockButtonDesc", "全螢幕播放時顯示鎖定螢幕按鈕")
            put("enablePortraitMode", "啟用直式模式")
            put("portraitModeDesc", "直式裝置使用縱向排列，關閉恢復橫式")
            put("autoRotateOrientation", "自動識別方向")
            put("autoRotateDesc", "自動切換橫直式，啟用後關閉上方直式模式")
            put("simplifiedDisplay", "簡化顯示")
            put("simplifiedDisplayDesc", "開啟後隱藏播放頁計數器和鎖屏頁時間電量顯示")
            put("compactButtonBar", "豎屏精簡控制欄")
            put("compactButtonBarDesc", "開啟後隱藏倍速播放和全螢幕圖示")
            put("avoidNavBar", "避讓系統控制列")
            put("avoidNavBarDesc", "底部導覽列上移避開返回/首頁/選單按鍵")
            put("keepScreenOn", "播放時保持常亮")
            put("keepScreenOnDesc", "播放中螢幕不自動熄滅，適合外螢幕等熄屏時間較短的場景")
            put("lockScreenControl", "鎖屏控制")
            put("lockScreenControlDesc", "鎖屏時顯示播放控制")
            put("notificationWidget", "通知欄控件")
            put("notificationWidgetDesc", "顯示播放控制面板")
            put("pauseOnVolumeZero", "音量歸零暫停")
            put("pauseOnVolumeZeroDesc", "系統音量降到0時自動暫停播放")
            put("autoPlayOnStart", "啟動後自動播放")
            put("autoPlayOnStartDesc", "啟動應用後自動從頭播放上次的歌曲")
            put("gamepadControl", "遊戲手把控制")
            put("gamepadControlDesc", "L1/R1 切頁 · L2/R2 切歌 · START 暫停/播放 · SELECT 全螢幕 · X 收藏 · Y 模式 · MENU 歌詞/模式")
            put("pressL2Again", "再按一次 L2 切上一曲")
            put("pressR2Again", "再按一次 R2 切下一曲")
            put("pressBAgainExit", "再按一次 B 退出程式")
            put("previousDoubleTap", "上一曲雙擊確認")
            put("previousDoubleTapDesc", "開啟後單擊只從頭播放，雙擊才切上一曲；關閉後單擊直接切歌")
            put("sleepTimer", "睡眠定時器")
            put("sleepTimerDesc", "定時停止播放並退出服務")
            put("sleepTimerActive", "已開啟，剩餘 %s")
            put("sleepTimerNotEnabled", "未啟用")
            put("openSystemEqualizer", "開啟系統等化器")
            put("openSystemEqualizerDesc", "使用裝置等化器調節音效")
            put("clearCache", "清除快取")
            put("clearCacheDesc", "清除歌詞、封面和應用快取")
            put("cacheCleared", "快取已清除")
            put("noSystemEqualizer", "裝置無系統音效面板")
            put("lyricsSourceManage", "歌詞來源")
            put("coverSourceManage", "封面來源")
            put("coverSourceManageDesc", "管理封面取得來源的啟用")
            put("lyricsCoverManageDesc", "寫入方式、內嵌歌詞等")
            put("batchFetchCoverDesc", "檢查所有歌曲，為無封面歌曲逐個取得並寫入")
            put("lyricsFontSizeDesc", "自訂歌詞顯示的大小")
            put("skipAbnormalDuration", "跳過異常時長歌曲")
            put("skipAbnormalDurationDesc", "<15s 或 >12min 的歌曲不取得歌詞和封面")
            put("scanVideoTitle", "掃描影片檔案(聽影片)")
            put("scanVideoDesc", "mp4/mkv 等也掃進來，只放聲音且不連網找歌詞封面；開啟會同時關閉跳過異常時長")
            put("versionHistory", "版本變化說明")
            put("audioSettings", "音效設定")
            put("dataAndAbout", "資料與關於")
            put("exitApp", "退出程式")
            put("userGuideDesc", "檢視軟體功能及操作方法")
            put("aboutApp", "關於應用")
            put("aboutAppDesc", "版本資訊、作者及版權")
            put("author", "作者")
            put("lyricsSourceLabel", "歌詞來源")
            put("coverSourceLabel", "封面來源")
            put("specialThanks", "特別鳴謝")
            put("thanksTesters", "感謝協助測試的網友們：")
            put("thanksForUsing", "感謝使用")
            put("andOthers", "以及沒提到姓名的網友們")
            put("lyricsSourceList", "LRCLIB / 咪咕音樂 / QQ / 網易雲 / 酷我 / 酷狗")
            put("coverSourceList", "iTunes / Deezer / MusicBrainz / 網易雲 / QQ / 酷狗")
            put("walkmanThemeDesc", "適用於 1:1 模式下的復古 Walkman 播放器")
            put("custom", "自訂"); put("customColor", "自訂顏色")
            put("selectColorRoleDesc", "選擇各顏色角色對應的顏色，自訂專屬佈景主題配色。")
            put("previewText", "預覽文字")
            put("colorPrimary", "主色"); put("colorAccent", "輔色")
            put("colorBackground", "背景色"); put("colorText", "文字色")
            put("colorButton", "按鈕色"); put("colorSecondary", "次要色")
            put("lyricsSourceDesc", "勾選啟用的歌詞來源，搜尋順序固定如下。如果某個來源取得失敗，會自動切換到下一個。")
            put("lrclibTip", "LRCLIB 是國際歌詞服務，涵蓋中英文歌曲的帶時間軸歌詞，作為兜底來源建議啟用。")
            put("selectLyricsSource", "選擇歌詞來源")
            put("refetchLyricsFor", "重新取得「%s」的歌詞")
            put("lyricsDesc", "歌詞")
            put("international", "國際")
            put("coverSourceDesc", "勾選啟用的封面取得來源，搜尋順序固定如下。如果某個來源取得失敗，會自動切換到下一個。")
            put("coverSourceTip", "封面來源包括 iTunes、Deezer、MusicBrainz、網易雲音樂、QQ音樂、酷狗音樂。\nDeezer 和 iTunes 對英文歌曲覆蓋較好，網易雲和 QQ 對中文歌曲覆蓋較好。")
            put("writeLyricsToFile", "歌詞寫入檔案")
            put("writeLyricsToFileDesc", "開啟後將歌詞寫入歌曲所在目錄（伴生 .lrc 檔案）\n關閉後僅保存在應用快取中")
            put("loadEmbeddedLyrics", "載入歌曲本身的歌詞")
            put("loadEmbeddedLyricsDesc", "開啟後嘗試讀取歌曲檔案內嵌的歌詞標籤\n（如 ID3 USLT / FLAC 內嵌歌詞）")
            put("coverAutoSaveTip", "封面取得後自動保存為側邊 .jpg 檔案（如 song.mp3.jpg），無需額外設定。")
            put("batchCoverDesc", "掃描所有歌曲中的無封面曲目，然後逐個從網路取得封面並保存到歌曲同目錄下（如 song.mp3.jpg）。")
            put("batchScanIdle", "開始掃描")
            put("batchScanning", "檢查中...")
            put("batchFetching", "取得封面中...")
            put("batchScanAllSongs", "掃描所有歌曲，找出無封面曲目")
            put("batchCheckedFmt", "已檢查 %d / %d")
            put("batchFetchFmt", "%d 成功 · %d 失敗（%d / %d）")
            put("batchDoneFmt", "成功 %d，失敗 %d（共 %d 首無封面）")
            put("batchAllHaveCover", "所有 %d 首歌曲都已有封面！")
            put("batchNoNeedFetch", "無需取得，所有歌曲都已有封面")
            put("batchResultFmt", "共 %d 首無封面，成功取得 %d 首")
            put("adaptive", "自適應")
            put("adaptiveDesc", "自適應開啟時內容自動填滿螢幕，關閉後封面大小可手動調節")
            put("flipAdaptTitle", "自動適配")
            put("flipAdaptDesc", "識別到折疊螢幕外屏（如 Z Flip5 748×720）時自動使用專屬版面")
            put("flipDetected", "已識別：Galaxy Z Flip5 外螢幕")
            put("flipNotDetected", "未識別（在 Flip5 外螢幕執行時自動識別）")
            put("flipWidgetTitle", "外螢幕小工具")
            put("flipWidgetDesc", "在 Galaxy Z Flip5 外螢幕新增播放控制小工具")
            put("flipWidgetGuideTitle", "新增方法")
            put("flipWidgetGuideBody", "合蓋後在外螢幕長按空白處 → 小工具 → 找到 MuMu Player 新增即可在外螢幕控制播放。")
            put("flipWidgetUnsupported", "此功能僅 Galaxy Z Flip5 外螢幕可用，目前裝置未檢測到外螢幕。")
            put("screenRatioLabel", "螢幕比例")
            put("resolution", "解析度")
            put("coverSizePercent", "封面大小佔比")
            put("shortEdgePercentFmt", "短邊 × %d%%")
            put("smaller", "較小")
            put("enableNas", "啟用 NAS 網路音樂")
            put("enableNasDesc", "開啟後在音樂庫「紅心收藏」下方顯示 NAS 資料夾\n透過 HTTP 協定掃描區域網路內的音樂檔案")
            put("serverAddress", "伺服器位址")
            put("serverAddressHint", "例如: http://192.168.1.100/music")
            put("authOptional", "認證資訊（選填）")
            put("username", "使用者名稱"); put("password", "密碼")
            put("scanNasServer", "掃描 NAS 伺服器")
            put("scanningNas", "掃描 NAS 中...")
            put("nasFoundFmt", "已發現 %d 首歌曲")
            put("nasClickToScan", "點擊從伺服器掃描音樂檔案")
            put("clearNasCache", "清除 NAS 快取")
            put("nasUsageGuide", "使用說明：\n\n1. 將音樂檔案放在 NAS 的 HTTP 服務目錄中\n   （如 Apache/Nginx/簡單的檔案伺服器）\n\n2. 在上方輸入完整的 HTTP 位址\n   例如: http://192.168.1.100/music/\n\n3. 如果伺服器需要認證，填寫使用者名稱和密碼\n\n4. 點擊「掃描 NAS 伺服器」開始掃描\n\n5. 在音樂庫的「NAS 網路」資料夾中存取")
            put("adjustLyricsFontDesc", "調整歌詞在播放頁面和全螢幕模式下的顯示大小。")
            put("currentFont", "目前: %s")
            put("fontSmall", "小"); put("fontDefault", "預設")
            put("fontLarge", "大"); put("fontExtraLarge", "特大"); put("fontHuge", "超大")
            put("lyricsFontTip", "調整後的字型大小會立即生效，你可以返回播放頁面查看效果。\n小：適合螢幕較小或歌詞資訊密集的場景\n預設：標準顯示大小\n大/特大/超大：適合大螢幕或視力需要輔助的場景")
            put("musicLibrary", "音樂庫")
            put("favorites", "紅心收藏")
            put("allSongs", "全部歌曲")
            put("nasNetwork", "NAS 網路")
            put("searchSongs", "搜尋歌曲")
            put("searchInFolderFmt", "在%s中搜尋")
            put("sortBySongName", "歌曲名"); put("sortByArtist", "歌手")
            put("sortByFilename", "檔案名")
            put("scanningMusic", "掃描音樂中...")
            put("clearSearch", "清除")
            put("songProperties", "歌曲屬性")
            put("filename", "檔案名"); put("storageLocation", "儲存位置")
            put("tagInfo", "Tag 資訊"); put("title", "標題")
            put("artist", "藝術家"); put("album", "專輯")
            put("duration", "時長"); put("fileSize", "大小")
            put("unknownArtist", "未知藝術家"); put("unknownAlbum", "未知專輯")
            put("equalizer", "等化器")
            put("openSystemEq", "開啟系統等化器")
            put("useDeviceEq", "使用裝置原生等化器")
            put("preset", "預設"); put("customAdjust", "自訂調節")
            put("playMusicFirst", "請先播放音樂以啟動等化器")
            put("albumCover", "專輯封面")
            put("previousTrack", "上一首"); put("play", "播放"); put("nextTrack", "下一首")
            put("advanceLabel", "歌詞提前"); put("delayLabel", "歌詞延後")
            put("reset", "重設"); put("saveBtn", "儲存")
            put("companionFile", "伴生檔案")
            put("noSongSelected", "未選擇歌曲")
            put("lyricsOffset", "歌詞延遲")
            put("refetchLyrics", "重新取得歌詞")
            put("lyricsSyncAdjust", "歌詞同步調整")
            put("advanceHint", "歌詞顯示快於聲音時使用")
            put("delayHint", "歌詞顯示慢於聲音時使用")
            put("effectiveOffsetFmt", "有效偏移: %s")
            put("currentOffset", "目前偏移")
            // ===== 歌詞搜尋選擇 =====
            put("searchByTag", "TAG 搜尋")
            put("searchByTagDesc", "使用歌曲標題和藝術家搜尋")
            put("searchByFilename", "檔案名搜尋")
            put("searchByFilenameDesc", "使用歌曲檔案名搜尋")
            put("lyricSearchResults", "搜尋結果")
            put("noLyricResults", "未找到相符的歌詞")
            put("confirmOverwrite", "確認覆蓋")
            put("confirmOverwriteDesc", "目前歌詞將被替換為新選擇的歌詞，是否繼續？")
            put("searching", "搜尋中...")
            put("nowPlaying", "正在播放")
            put("noMatchFound", "未找到相符的歌曲")
            put("nasScanHint", "請先掃描 NAS 檔案\n\n在設定 > NAS 網路音樂中掃描")
            put("folderNoSongs", "該資料夾沒有歌曲")
            put("hideFolder", "隱藏資料夾")
            put("hideFolderConfirmFmt", "確定隱藏「%s」嗎？\n\n隱藏後該目錄將不再顯示，重新掃描歌曲後可恢復。")
            put("folderHiddenFmt", "已隱藏: %s")
            put("songDeletedFmt", "已刪除: %s")
            put("noMusicFiles", "暫無音樂檔案")
            put("noMusicFilesHint", "將MP3等音訊檔案放入手機儲存中")
            put("folderHidden", "隱藏")
            put("deleteConfirmFmt", "確定要刪除「%s」嗎？\n此操作不可還原，檔案將被永久刪除。")
            put("noCustomScanDirs", "暫無自訂掃描目錄")
            put("noCustomScanDirsHint", "將掃描裝置中所有音訊檔案")
            put("executeScan", "開始掃描")
            put("scanResult", "掃描結果")
            put("scanCompleteNoSongs", "掃描完成，未發現歌曲")
            put("scanResultFmt", "共掃描到 %d 首歌曲，%d 個目錄")
            put("noSongsFound", "未掃描到歌曲")
            put("removeDir", "移除該目錄")
            put("scanFailedFmt", "掃描失敗: %s")
            put("startupBehavior", "啟動行為")
            put("autoScanCustomDirs", "啟動時自動掃描自訂目錄")
            put("autoScanCustomDirsDesc", "每次啟動程式自動更新自訂目錄的音樂資訊")
            put("autoScanCustomDirsOff", "已關閉，需手動觸發掃描")
            put("manualScanTip", "說明：\n\n• 「一鍵清除」只清除快取和掃描設定，不會自動觸發掃描\n• 「掃描位置」預設為空（掃描全部裝置音訊檔案），新增後只掃描指定目錄\n• 「掃描限制」已在設定 > 音樂設定中全域設定\n• 清除後需要點擊「開始掃描」才會重新掃描歌曲\n• 開啟「啟動時自動掃描自訂目錄」後，每次啟動程式將自動更新已選目錄的音樂資訊")
            put("sort", "排序"); put("refresh", "重新整理")
            put("close", "關閉"); put("delete", "刪除")
            put("confirmDelete", "確認刪除")
            put("current", "目前")
            put("playMusicFirstToast", "請先播放音樂")
            put("permissionRequired", "需要音樂讀取權限")
            put("permissionDesc", "需要存取您裝置上的音樂檔案才能建構音樂庫。\n\n請點擊下方按鈕授予權限，或前往系統設定 → 應用 → %s → 權限中開啟。")
            put("grantPermission", "授予權限")
            put("manualScanManage", "手動管理音樂掃描。選擇需要掃描的目錄，或清除快取後手動觸發掃描。")
            put("manualScanDesc2", "手動管理音樂掃描")
            put("clearResults", "清除結果")
            put("confirmClear", "確認清除？")
            put("confirmClearAgain", "再次點擊確認，將清除所有掃描結果和快取")
            put("clearScanSettings", "清除快取和掃描設定，不自動掃描")
            put("scanLocations", "掃描位置")
            put("addScanDir", "新增掃描目錄")
            put("addScanDirDesc", "選擇本機儲存中的音樂目錄")
            put("addedFmt", "已新增: %s")
            put("alreadyInList", "該路徑已在列表中")
            put("cannotParsePath", "無法解析該路徑")
            put("cleared", "已清除")
            put("loadingPageFmt", "載入頁面中%s")
            put("sourceLyrics", "歌詞"); put("sourceInternational", "國際")
            put("playModeNormal", "順序播放"); put("playModeRepeatFolder", "資料夾循環")
            put("playModeRepeatOne", "單曲循環"); put("playModeShuffle", "隨機播放")
            put("ratioDefault", "預設")
            put("guideAppDesc", "方螢幕安卓裝置音樂播放器，支援本地音樂播放、歌詞顯示、專輯封面取得、鎖屏控制等功能。")
            put("guideMusic", "音樂")
            put("guideMusicLibrary", "音樂庫")
            put("guideSupportedFormats", "支援的檔案類型")
            put("guidePlayAndLyrics", "播放與歌詞")
            put("guidePlayback", "播放頁面")
            put("guideLyricsDisplay", "歌詞顯示")
            put("guideLyricsFetch", "歌詞取得")
            put("guideAlbumCover", "專輯封面")
            put("guidePlayControl", "播放控制")
            put("guidePlayMode", "播放模式")
            put("guideSpeedPlay", "倍速播放")
            put("guideFavorites", "紅心收藏")
            put("guideLockAndNotification", "鎖屏與通知")
            put("guideLockControl", "鎖屏控制")
            put("guideNotification", "通知欄")
            put("guideFullScreenLock", "全螢幕鎖")
            put("guideGamepad", "手把操作")
            put("guideStartup", "啟動")
            put("guideSettings", "設定")
            put("guideTheme", "佈景主題設定")
            put("guideEqualizer", "等化器")
            put("guideNas", "NAS 網路音樂")
        },
        listMap = mapOf(
            "guideMusicLibraryItems" to listOf(
                "歌曲按資料夾分組顯示，點擊資料夾進入查看內部歌曲",
                "頂欄搜尋圖示可按歌曲名/歌手搜尋",
                "長按資料夾可將其隱藏，重新掃描可恢復",
                "自動記住最後開啟的資料夾，回到音樂庫時自動定位到目前播放歌曲",
                "紅心收藏資料夾始終置頂",
                "資料夾中歌曲顯示排序序號，目前播放的歌曲和資料夾有播放圖示標記"
            ),
            "guideSupportedFormatsItems" to listOf(
                "MP3、FLAC、WAV、AAC、OGG、M4A、WMA、APE 等常見音訊格式",
                "系統自動掃描裝置中被 MediaStore 索引的音訊檔案"
            ),
            "guidePlaybackItems" to listOf(
                "點擊歌曲自動進入播放頁，底部進度條可拖曳",
                "右上角按鈕進入全螢幕模式，點擊螢幕中央切換封面與歌詞",
                "全螢幕模式下右側有鎖定按鈕，防止誤觸"
            ),
            "guideLyricsDisplayItems" to listOf(
                "歌詞頁面右側時鐘圖示按鈕可開啟偏移調節面板",
                "\"＋\"號表示歌詞整體滯後播放，每按一次延後 0.5 秒",
                "\"－\"號表示歌詞整體提前播放，每按一次提前 0.5 秒",
                "+2.0s 表示歌詞滯後 2 秒",
                "-1.0s 表示歌詞提前 1 秒",
                "調節後點擊「儲存」將偏移量寫入伴生 .lrc 檔案，永久生效",
                "若在設定中開啟了「歌詞寫入檔案」，儲存時也會更新音訊元資料",
                "設定頁「歌詞字型大小」可單獨調整歌詞顯示字號（5 檔可選）",
                "設定頁「歌詞與封面管理」可開關歌詞寫入檔案、載入內嵌歌詞"
            ),
            "guideLyricsFetchItems" to listOf(
                "自動聯網搜尋歌詞（LRCLIB → QQ → 網易雲 → 酷我 → 酷狗 → 咪咕）",
                "取得後自動快取，設定頁可勾選啟用的歌詞來源，至少保留一個",
                "支援載入歌曲檔案內嵌的歌詞（ID3 USLT / FLAC 內嵌歌詞）"
            ),
            "guideAlbumCoverItems" to listOf(
                "自動從 iTunes、Deezer、MusicBrainz、網易雲、QQ、酷狗取得封面",
                "取得的封面自動寫入歌曲元資料，同時保存為側邊 .jpg 檔案",
                "設定頁可批次掃描無封面歌曲，逐個從網路取得並寫入封面",
                "設定頁「封面來源管理」可勾選啟用的封面取得來源"
            ),
            "guidePlayModeItems" to listOf("順序播放 → 資料夾循環 → 單曲循環 → 隨機播放"),
            "guideSpeedPlayItems" to listOf(
                "正常/全螢幕播放頁面左側均有倍速按鈕",
                "可選速度：0.5x / 0.75x / 1.0x / 1.25x / 1.5x / 1.75x / 2.0x",
                "離開應用後自動恢復為 1.0x"
            ),
            "guideFavoritesItems" to listOf(
                "每首歌曲右側有紅心按鈕，點擊後歌曲出現在音樂庫紅心收藏資料夾",
                "從紅心收藏資料夾播放時，歌曲在該列表內循環"
            ),
            "guideLockControlItems" to listOf(
                "設定頁開啟「鎖屏控件」後，螢幕亮起時自動彈出鎖屏控制介面",
                "支援上一首/下一首/暫停播放/進度拖曳",
                "鎖屏頁面底部顯示目前播放歌詞",
                "在設定頁可單獨關閉「顯示防誤觸按鈕」"
            ),
            "guideNotificationItems" to listOf(
                "播放時顯示通知欄控制面板，包含進度條、歌曲資訊及播放控制按鈕",
                "暫停時通知欄保留，顯示暫停狀態，可繼續透過通知欄控制",
                "通知欄右側有紅心收藏按鈕，支援開關切換"
            ),
            "guideFullScreenLockItems" to listOf(
                "全螢幕播放頁和全螢幕歌詞頁右側中間有半透明鎖定按鈕",
                "點擊後鎖定螢幕觸控，避免誤觸進度條、播放/暫停等控件",
                "再次點擊鎖定按鈕即可解鎖螢幕"
            ),
            "guideGamepadItems" to listOf(
                "L1/R1 = 切頁（音樂庫 / 播放 / 設定 循環）",
                "L2/R2 = 上一首 / 下一首（連按兩次確認）",
                "START = 暫停/播放，L1 + R1 同按 = 暫停/播放",
                "SELECT = 全螢幕播放（再按一次退出）",
                "X = 紅心收藏（音樂庫內 = 切換排序）",
                "Y = 切換播放模式（音樂庫內 = 搜尋）",
                "MENU = 切換播放模式（全螢幕 = 歌詞層），長按 MENU = 退出程式",
                "音樂庫：↑↓ 選擇，←→ 整頁翻頁，A 確認，B 返回（根目錄連按兩次退出）",
                "播放頁：↑↓ 音量加/減，←→ 快退/快進 10 秒，A 暫停/播放，B 返回音樂庫",
                "全螢幕：↑↓ 上一首/下一首，←→ 快退/快進 10 秒，A 暫停/播放，B 退出全螢幕",
                "鎖屏時仍可使用手把操作"
            ),
            "guideStartupItems" to listOf(
                "啟動時顯示載入頁面",
                "設定頁開啟「啟動後自動播放」後，歌單不為空時自動播放第一首"
            ),
            "guideSettingsItems" to listOf(
                "音樂設定：重新掃描歌曲、手動掃描目錄、NAS 網路音樂、自動掃描開關、跳過歌曲過少目錄",
                "系統設定：鎖屏控件、防誤觸按鈕、通知欄控件、音量歸零暫停、啟動後自動播放、系統等化器、佈景主題切換（含自訂顏色）、螢幕比例（自適應模式/手動調節封面大小）、清除快取",
                "歌詞與封面：歌詞來源管理、封面來源管理、歌詞寫入與內嵌歌詞開關、歌詞字型大小（5 檔）、批次取得封面",
                "關於：使用說明、關於應用"
            ),
            "guideThemeItems" to listOf(
                "在 1:1 模式下可選多種復古 Walkman 播放器配色",
                "設定頁切換即時生效",
                "支援自訂佈景主題顏色（主色/輔色/背景色/文字色/按鈕色/次要色）"
            ),
            "guideEqualizerItems" to listOf("在設定頁點擊「開啟系統等化器」進入裝置原生音效調節面板"),
            "guideNasItems" to listOf(
                "在設定頁開啟後輸入伺服器位址即可掃描遠端音樂檔案",
                "掃描後的歌曲出現在音樂庫的「NAS 網路」資料夾中"
            )
        )
    )
}

// ==================== Korean Strings ====================
val koStrings by lazy {
    AppStrings(
        map = buildMap {
            put("back", "뒤로"); put("save", "저장"); put("saveAndApply", "저장 후 적용")
            put("confirm", "확인"); put("cancel", "취소"); put("manage", "관리")
            put("select", "선택"); put("set", "설정"); put("view", "보기")
            put("start", "시작"); put("clear", "지우기"); put("configure", "구성")
            put("inUse", "사용 중"); put("unknown", "알 수 없음"); put("loading", "로딩 중")
            put("noSongs", "곡 없음"); put("songCount", "%d 곡")
            put("enabledCount", "가사 소스: %d 개"); put("scanAll", "모든 디렉토리 스캔 (제한 없음)")
            put("unlimited", "제한 없음")
            put("settings", "설정"); put("themeSettings", "테마 설정")
            put("customThemeColor", "커스텀 테마 색상"); put("userGuide", "사용 가이드")
            put("themeClassicWhite", "클래식 화이트"); put("themeRetroOrange", "레트로 오렌지")
            put("themeCyberBlue", "사이버 블루"); put("themeForestGreen", "포레스트 그린")
            put("themeChinaRed", "차이나 레드"); put("themeWalkmanClassic", "Walkman 클래식")
            put("themeWalkmanBlackGold", "Walkman 블랙골드")
            put("about", "정보"); put("lyricsSource", "가사 소스")
            put("lyricsCoverManage", "가사/커버 관리")
            put("nasNetworkMusic", "NAS 네트워크 음악")
            put("screenSizeRatio", "화면 비율")
            put("batchFetchCover", "일괄 커버 가져오기")
            put("manualScan", "수동 스캔"); put("coverSource", "커버 소스")
            put("lyricsFontSize", "가사 글꼴 크기")
            put("language", "언어")
            put("languageDesc", "中文 / 繁體中文 / English / 日本語 / 한국어 / Français / Deutsch / Русский / Italiano")
            put("scanSettings", "스캔 설정"); put("uiSettings", "UI 설정")
            put("functionSettings", "기능 설정")
            put("lyricsAndCover", "가사 및 커버"); put("aboutSection", "정보")
            put("networkMusic", "네트워크 음악"); put("networkMusicDesc", "NAS / LAN 서버 연결")
            put("manualScanDesc", "결과 지우기, 스캔 위치 선택")
            put("rescanSongs", "곡 다시 스캔")
            put("rescanDesc", "총 %d 곡")
            put("autoScanOnEnter", "라이브러리 진입 시 자동 스캔")
            put("autoScanDescOn", "라이브러리 열 때 새 곡 확인 및 스캔")
            put("autoScanDescOff", "비활성화됨, 수동 트리거 필요")
            put("skipFewSongs", "곡이 적은 디렉토리 건너뛰기")
            put("skipFewSongsDesc", "모든 디렉토리 스캔 (제한 없음)")
            put("skipFewSongsDescFmt", "%d 곡 미만인 디렉토리 건너뛰기")
            put("totalSongsFmt", "총 %d 곡")
            put("scanning", "스캔 중...")
            put("themeSetting", "테마")
            put("currentThemeFmt", "현재: %s")
            put("screenRatio", "화면 비율")
            put("screenRatioDesc", "적응형 모드 / 현재 화면 비율")
            put("showLockButton", "잠금 버튼 표시")
            put("showLockButtonDesc", "전체 화면 재생 시 화면 잠금 버튼 표시")
            put("enablePortraitMode", "세로 모드")
            put("portraitModeDesc", "세로 디렉토리용 세로 레이아웃, 비활성화 시 가로로 복귀")
            put("autoRotateOrientation", "자동 회전")
            put("autoRotateDesc", "자동으로 가로/세로 전환, 세로 모드 비활성화")
            put("simplifiedDisplay", "간소화 표시")
            put("simplifiedDisplayDesc", "카운터 및 잠금 화면 시각/배터리 정보 숨김")
            put("compactButtonBar", "컴팩트 컨트롤 바")
            put("compactButtonBarDesc", "활성화 시 배속 및 전체화면 아이콘 숨김")
            put("avoidNavBar", "시스템 내비게이션 바 피하기")
            put("avoidNavBarDesc", "뒤로/홈/메뉴 버튼을 피하기 위해 하단 바를 위로 이동")
            put("keepScreenOn", "재생 중 화면 켜짐 유지")
            put("keepScreenOnDesc", "재생 중 화면이 자동으로 꺼지지 않도록 합니다 (커버 화면 등)")
            put("lockScreenControl", "잠금 화면")
            put("lockScreenControlDesc", "잠금 화면에서 재생 컨트롤 표시")
            put("notificationWidget", "알림바")
            put("notificationWidgetDesc", "재생 컨트롤 패널 표시")
            put("pauseOnVolumeZero", "볼륨 0 일시정지")
            put("pauseOnVolumeZeroDesc", "시스템 볼륨이 0이 되면 자동 일시정지")
            put("autoPlayOnStart", "시작 후 자동 재생")
            put("autoPlayOnStartDesc", "앱 시작 후 이전 곡을 자동으로 처음부터 재생")
            put("gamepadControl", "게임패드 제어")
            put("gamepadControlDesc", "L1/R1 페이지 전환 · L2/R2 곡 전환 · START 일시정지/재생 · SELECT 전체 화면 · X 즐겨찾기 · Y 모드 · MENU 가사/모드")
            put("pressL2Again", "L2를 한 번 더 누르면 이전 곡")
            put("pressR2Again", "R2를 한 번 더 누르면 다음 곡")
            put("pressBAgainExit", "B를 한 번 더 누르면 종료")
            put("previousDoubleTap", "이전 곡 더블탭 확인")
            put("previousDoubleTapDesc", "켜면 한 번 탭 시 곡 처음부터 재생, 두 번 탭해야 이전 곡. 끄면 한 번 탭으로 이전 곡")
            put("sleepTimer", "수면 타이머")
            put("sleepTimerDesc", "타이머 후 재생 중지 및 서비스 종료")
            put("sleepTimerActive", "활성, %s 남음")
            put("sleepTimerNotEnabled", "비활성")
            put("openSystemEqualizer", "시스템 이퀄라이저 열기")
            put("openSystemEqualizerDesc", "디바이스 이퀄라이저로 음향 효과 조절")
            put("clearCache", "캐시 지우기")
            put("clearCacheDesc", "가사, 커버 및 앱 캐시 삭제")
            put("cacheCleared", "캐시가 지워졌습니다")
            put("noSystemEqualizer", "시스템 음향 패널 없음")
            put("lyricsSourceManage", "가사 소스")
            put("coverSourceManage", "커버 소스")
            put("coverSourceManageDesc", "커버 소스 활성화 관리")
            put("lyricsCoverManageDesc", "쓰기 방법, 내장 가사 등")
            put("batchFetchCoverDesc", "모든 곡을 확인하여 커버 없는 곡에 커버를 가져와 기록")
            put("lyricsFontSizeDesc", "가사 표시 크기 사용자 지정")
            put("skipAbnormalDuration", "비정상 길이 곡 건너뛰기")
            put("skipAbnormalDurationDesc", "<15초 또는 >12분 곡은 가사/커버 미가져오기")
            put("scanVideoTitle", "비디오 파일 스캔(듣기)")
            put("scanVideoDesc", "mp4/mkv 등도 곡으로 스캔, 소리만 재생, 가사/커버 온라인 안 함. 켜면 비정상 길이 건너뛰기 해제")
            put("versionHistory", "버전 변경 사항")
            put("audioSettings", "음향 설정")
            put("dataAndAbout", "데이터 및 정보")
            put("exitApp", "앱 종료")
            put("userGuideDesc", "소프트웨어 기능 및 사용 방법 보기")
            put("aboutApp", "앱 정보")
            put("aboutAppDesc", "버전 정보, 저작권")
            put("author", "개발자")
            put("lyricsSourceLabel", "가사 소스")
            put("coverSourceLabel", "커버 소스")
            put("specialThanks", "特別 감사")
            put("thanksTesters", "테스트에 도움을 주신 분들:")
            put("thanksForUsing", "사용해 주셔서 감사합니다")
            put("andOthers", "및 기타 언급되지 않은 분들")
            put("lyricsSourceList", "LRCLIB / Migu / QQ / NetEase / Kuwo / Kugou")
            put("coverSourceList", "iTunes / Deezer / MusicBrainz / NetEase / QQ / Kugou")
            put("walkmanThemeDesc", "1:1 모드용 레트로 Walkman 테마")
            put("custom", "커스텀"); put("customColor", "커스텀 컬러")
            put("selectColorRoleDesc", "각 색상 역할에 대한 색상을 선택하여 커스텀 테마를 만드세요.")
            put("previewText", "미리보기 텍스트")
            put("colorPrimary", "프라이머리"); put("colorAccent", "액센트")
            put("colorBackground", "배경"); put("colorText", "텍스트")
            put("colorButton", "버튼"); put("colorSecondary", "세컨더리")
            put("lyricsSourceDesc", "사용할 가사 소스를 선택하세요. 검색 순서는 고정입니다. 실패하면 다음 소스로 자동 전환됩니다.")
            put("lrclibTip", "LRCLIB는 중국어/영어 곡의 타임라인 가사를 포함하는 국제 가사 서비스입니다. 폴백으로 활성화하는 것을 권장합니다.")
            put("selectLyricsSource", "가사 소스 선택")
            put("refetchLyricsFor", "「%s」의 가사 다시 가져오기")
            put("lyricsDesc", "가사")
            put("international", "국제")
            put("coverSourceDesc", "사용할 커버 소스를 선택하세요. 검색 순서는 고정입니다. 실패하면 다음 소스로 자동 전환됩니다.")
            put("coverSourceTip", "커버 소스: iTunes, Deezer, MusicBrainz, NetEase, QQ, Kugou\nDeezer와 iTunes는 영어 곡에 강하고, NetEase와 QQ는 중국어 곡에 강합니다.")
            put("writeLyricsToFile", "가사 파일 쓰기")
            put("writeLyricsToFileDesc", "활성화 시 곡 디렉토리에 .lrc 파일로 저장\n비활성화 시 앱 캐시에만 저장")
            put("loadEmbeddedLyrics", "내장 가사 로드")
            put("loadEmbeddedLyricsDesc", "곡 파일의 내장 가사 태그를 로드\n(ID3 USLT / FLAC 내장 가사)")
            put("coverAutoSaveTip", "커버는 자동으로 옆 .jpg 파일로 저장됩니다 (예: song.mp3.jpg). 추가 설정 불필요.")
            put("batchCoverDesc", "모든 곡을 스캔하여 커버 없는 곡을 찾고, 네트워크에서 커버를 가져와 곡 디렉토리에 저장합니다.")
            put("batchScanIdle", "스캔 시작")
            put("batchScanning", "확인 중...")
            put("batchFetching", "커버 가져오는 중...")
            put("batchScanAllSongs", "모든 곡을 스캔하여 커버 없는 곡 찾기")
            put("batchCheckedFmt", "확인됨 %d / %d")
            put("batchFetchFmt", "%d 성공 · %d 실패 (%d / %d)")
            put("batchDoneFmt", "%d 성공, %d 실패 (총 %d 곡 커버 없음)")
            put("batchAllHaveCover", "총 %d 곡 모두 커버가 있습니다!")
            put("batchNoNeedFetch", "가져오기 불필요, 모든 곡에 커버 있음")
            put("batchResultFmt", "%d 곡 커버 없음, %d 곡 성공")
            put("adaptive", "적응형")
            put("adaptiveDesc", "활성화 시 화면을 자동 채움, 비활성화 시 커버 크기 수동 조절")
            put("flipAdaptTitle", "자동 적응")
            put("flipAdaptDesc", "접이식 외부 화면(Z Flip5 748×720 등) 감지 시 전용 레이아웃 사용")
            put("flipDetected", "감지됨: Galaxy Z Flip5 외부 화면")
            put("flipNotDetected", "미감지 (Flip5 외부 화면에서 실행 시 자동 감지)")
            put("flipWidgetTitle", "외부 화면 위젯")
            put("flipWidgetDesc", "Galaxy Z Flip5 외부 화면에 재생 제어 위젯 추가")
            put("flipWidgetGuideTitle", "추가 방법")
            put("flipWidgetGuideBody", "접은 상태에서 외부 화면 빈 곳 길게 누르기 → 위젯 → MuMu Player 찾아 추가")
            put("flipWidgetUnsupported", "이 기능은 Galaxy Z Flip5 외부 화면에서만 사용할 수 있습니다.")
            put("screenRatioLabel", "화면 비율")
            put("resolution", "해상도")
            put("coverSizePercent", "커버 크기")
            put("shortEdgePercentFmt", "짧은 변 × %d%%")
            put("smaller", "작게")
            put("enableNas", "NAS 네트워크 음악 활성화")
            put("enableNasDesc", "활성화 시 라이브러리의 즐겨찾기 아래에 NAS 폴더 표시\nHTTP 프로토콜로 LAN 음악 파일 스캔")
            put("serverAddress", "서버 주소")
            put("serverAddressHint", "예: http://192.168.1.100/music")
            put("authOptional", "인증 정보 (선택)")
            put("username", "사용자 이름"); put("password", "비밀번호")
            put("scanNasServer", "NAS 서버 스캔")
            put("scanningNas", "NAS 스캔 중...")
            put("nasFoundFmt", "%d 곡 발견")
            put("nasClickToScan", "서버에서 음악 파일 스캔")
            put("clearNasCache", "NAS 캐시 지우기")
            put("nasUsageGuide", "")
            put("adjustLyricsFontDesc", "플레이어와 전체 화면 모드에서 가사 표시 크기를 조절합니다.")
            put("currentFont", "현재: %s")
            put("fontSmall", "작게"); put("fontDefault", "기본")
            put("fontLarge", "크게"); put("fontExtraLarge", "매우 크게"); put("fontHuge", "가장 크게")
            put("lyricsFontTip", "")
            put("musicLibrary", "음악 라이브러리")
            put("favorites", "즐겨찾기")
            put("allSongs", "모든 곡")
            put("nasNetwork", "NAS 네트워크")
            put("searchSongs", "곡 검색")
            put("searchInFolderFmt", "%s에서 검색")
            put("sortBySongName", "곡명"); put("sortByArtist", "아티스트")
            put("sortByFilename", "파일명")
            put("scanningMusic", "음악 스캔 중...")
            put("clearSearch", "지우기")
            put("songProperties", "곡 속성")
            put("filename", "파일명"); put("storageLocation", "저장 위치")
            put("tagInfo", "태그 정보"); put("title", "제목")
            put("artist", "아티스트"); put("album", "앨범")
            put("duration", "재생 시간"); put("fileSize", "크기")
            put("unknownArtist", "알 수 없는 아티스트"); put("unknownAlbum", "알 수 없는 앨범")
            put("equalizer", "이퀄라이저")
            put("openSystemEq", "시스템 이퀄라이저 열기")
            put("useDeviceEq", "디바이스 이퀄라이저 사용")
            put("preset", "프리셋"); put("customAdjust", "커스텀")
            put("playMusicFirst", "이퀄라이저를 활성화하려면 먼저 음악을 재생하세요")
            put("albumCover", "앨범 커버")
            put("previousTrack", "이전"); put("play", "재생"); put("nextTrack", "다음")
            put("advanceLabel", "가사 앞"); put("delayLabel", "가사 뒤")
            put("reset", "초기화"); put("saveBtn", "저장")
            put("companionFile", "컴패니언 파일")
            put("noSongSelected", "곡이 선택되지 않음")
            put("lyricsOffset", "가사 오프셋")
            put("refetchLyrics", "가사 다시 가져오기")
            put("lyricsSyncAdjust", "가사 동기화")
            put("advanceHint", "가사가 소리보다 먼저 나타날 때")
            put("delayHint", "가사가 소리보다 늦게 나타날 때")
            put("effectiveOffsetFmt", "오프셋: %s")
            put("currentOffset", "현재 오프셋")
            // ===== 가사 검색 선택 =====
            put("searchByTag", "TAG 검색")
            put("searchByTagDesc", "곡명과 아티스트로 검색")
            put("searchByFilename", "파일명 검색")
            put("searchByFilenameDesc", "곡 파일명으로 검색")
            put("lyricSearchResults", "검색 결과")
            put("noLyricResults", "일치하는 가사를 찾을 수 없습니다")
            put("confirmOverwrite", "덮어쓰기 확인")
            put("confirmOverwriteDesc", "현재 가사가 새 선택으로 교체됩니다. 계속하시겠습니까?")
            put("searching", "검색 중...")
            put("nowPlaying", "재생 중")
            put("noMatchFound", "일치하는 곡 없음")
            put("nasScanHint", "먼저 NAS 파일을 스캔하세요\n\n설정 > NAS 네트워크 음악에서 스캔")
            put("folderNoSongs", "이 폴더에 곡이 없습니다")
            put("hideFolder", "폴더 숨기기")
            put("hideFolderConfirmFmt", "\u201c%s\u201d을(를) 숨기시겠습니까?\n\n숨기고 후에는 표시되지 않습니다. 다시 스캔하면 복원됩니다.")
            put("folderHiddenFmt", "숨김: %s")
            put("songDeletedFmt", "삭제됨: %s")
            put("noMusicFiles", "음악 파일이 없습니다")
            put("noMusicFilesHint", "MP3 또는 오디오 파일을 폰 저장소에 넣어주세요")
            put("folderHidden", "숨기기")
            put("deleteConfirmFmt", "\u201c%s\u201d을(를) 삭제하시겠습니까?\n이 작업은 되돌리기 않습니다.")
            put("noCustomScanDirs", "커스텀 스캔 디렉토리 없음")
            put("noCustomScanDirsHint", "디바이스의 모든 오디오 파일 스캔")
            put("executeScan", "스캔 시작")
            put("scanResult", "스캔 결과")
            put("scanCompleteNoSongs", "스캔 완료, 곡을 찾을 수 없습니다")
            put("scanResultFmt", "%d 디렉토리에서 %d 곡 스캔")
            put("noSongsFound", "곡을 찾을 수 없습니다")
            put("removeDir", "디렉토리 제거")
            put("scanFailedFmt", "스캔 실패: %s")
            put("startupBehavior", "시작 동작")
            put("autoScanCustomDirs", "시작 시 커스텀 디렉토리 자동 스캔")
            put("autoScanCustomDirsDesc", "시작할 때마다 커스텀 디렉토리 음악 정보 자동 업데이트")
            put("autoScanCustomDirsOff", "비활성화, 수동 스캔 필요")
            put("manualScanTip", "")
            put("sort", "정렬"); put("refresh", "새로고침")
            put("close", "닫기"); put("delete", "삭제")
            put("confirmDelete", "삭제 확인")
            put("current", "현재")
            put("playMusicFirstToast", "먼저 음악을 재생하세요")
            put("permissionRequired", "음악 접근 권한 필요")
            put("permissionDesc", "음악 라이브러리를 구축하려면 디바이스의 음악 파일 접근 권한이 필요합니다.\n\n아래 버튼을 눌러 권한을 부여하거나, 설정 → 앱 → %s → 권한에서 활성화하세요.")
            put("grantPermission", "권한 부여")
            put("manualScanManage", "음악 스캔을 수동으로 관리합니다.")
            put("manualScanDesc2", "음악 스캔 관리")
            put("clearResults", "결과 지우기")
            put("confirmClear", "지우기 확인?")
            put("confirmClearAgain", "다시 탭하여 확인")
            put("clearScanSettings", "캐시와 스캔 설정 지우기")
            put("scanLocations", "스캔 위치")
            put("addScanDir", "스캔 디렉토리 추가")
            put("addScanDirDesc", "로컬 저장소에서 음악 디렉토리 선택")
            put("addedFmt", "추가됨: %s")
            put("alreadyInList", "이미 목록에 있음")
            put("cannotParsePath", "경로를 분석할 수 없음")
            put("cleared", "지워졌습니다")
            put("loadingPageFmt", "페이지 로딩 중%s")
            put("sourceLyrics", "가사"); put("sourceInternational", "국제")
            put("playModeNormal", "일반"); put("playModeRepeatFolder", "폴더 반복")
            put("playModeRepeatOne", "한 곡 반복"); put("playModeShuffle", "셔플")
            put("ratioDefault", "기본")
            put("guideAppDesc", "方形 화면 Android 기기용 음악 플레이어.")
            put("guideMusic", "음악")
            put("guideMusicLibrary", "음악 라이브러리")
            put("guideSupportedFormats", "지원 형식")
            put("guidePlayAndLyrics", "재생 및 가사")
            put("guidePlayback", "플레이어")
            put("guideLyricsDisplay", "가사 표시")
            put("guideLyricsFetch", "가사 가져오기")
            put("guideAlbumCover", "앨범 커버")
            put("guidePlayControl", "재생 컨트롤")
            put("guidePlayMode", "재생 모드")
            put("guideSpeedPlay", "속도 재생")
            put("guideFavorites", "즐겨찾기")
            put("guideLockAndNotification", "잠금 화면 및 알림")
            put("guideLockControl", "잠금 화면 컨트롤")
            put("guideNotification", "알림")
            put("guideFullScreenLock", "전체 화면 잠금")
            put("guideGamepad", "게임패드")
            put("guideStartup", "시작")
            put("guideSettings", "설정")
            put("guideTheme", "테마 설정")
            put("guideEqualizer", "이퀄라이저")
            put("guideNas", "NAS 네트워크 음악")
        },
        listMap = mapOf(
            "guideMusicLibraryItems" to listOf(
                "곡이 폴더별로 그룹화되어 표시, 폴더를 탭하여 곡 보기",
                "상단 검색 아이콘으로 곡명/아티스트 검색",
                "폴더를 길게 눌러 숨기기, 다시 스캔으로 복원",
                "마지막으로 연 폴더를 자동 기억",
                "즐겨찾기 폴더는 항상 최상단",
                "곡에 순번이 표시되고, 재생 중인 곡/폴더에 재생 아이콘 표시"
            ),
            "guideSupportedFormatsItems" to listOf(
                "MP3, FLAC, WAV, AAC, OGG, M4A, WMA, APE 등 일반적인 오디오 형식",
                "시스템이 MediaStore에 인덱싱된 오디오 파일을 자동 스캔"
            ),
            "guidePlaybackItems" to listOf(
                "곡을 탭하면 플레이어로 이동, 하단 프로그레스 바 드래그 가능",
                "우상단 버튼으로 전체 화면, 중앙 탭으로 커버/가사 전환",
                "전체 화면에서 우측에 잠금 버튼으로 의도치 않은 터치 방지"
            ),
            "guideLyricsDisplayItems" to listOf(
                "가사 페이지 우측 시계 아이콘으로 오프셋 조절 패널 열기",
                "\"+\"는 가사가 음보다 늦게 표시됨, 탭할 때마다 0.5초 지연",
                "\"-\"는 가사가 음보다 빨리 표시됨, 탭할 때마다 0.5초 앞당김",
                "+2.0s는 가사가 2초 늦음",
                "-1.0s는 가사가 1초 빠름",
                "저장 탭 시 오프셋이 .lrc 파일에 기록되어 영구 적용",
                "\"가사 파일 쓰기\" 활성화 시 오디오 메타데이터도 업데이트",
                "설정 > \"가사 글꼴 크기\"로 가사 크기 조절 (5단계)",
                "설정 > \"가사/커버 관리\"에서 파일 쓰기 및 내장 가사 토글"
            ),
            "guideLyricsFetchItems" to listOf(
                "자동으로 온라인 가사 검색 (LRCLIB > QQ > NetEase > Kuwo > Kugou > Migu)",
                "가져온 결과는 자동 캐시, 설정에서 소스 관리",
                "곡 파일의 내장 가사 로드 지원 (ID3 USLT / FLAC)"
            ),
            "guideAlbumCoverItems" to listOf(
                "iTunes, Deezer, MusicBrainz, NetEase, QQ, Kugou에서 자동 커버 가져오기",
                "가져온 커버는 곡 메타데이터에 기록 및 옆 .jpg 파일로 저장",
                "설정에서 커버 없는 곡 일괄 스캔 및 순차 가져오기",
                "설정 > \"커버 소스\"에서 활성화된 커버 소스 관리"
            ),
            "guidePlayModeItems" to listOf("일반 > 폴더 반복 > 한 곡 반복 > 셔플"),
            "guideSpeedPlayItems" to listOf(
                "일반/전체 화면 플레이어 좌측에 속도 버튼",
                "속도: 0.5x / 0.75x / 1.0x / 1.25x / 1.5x / 1.75x / 2.0x",
                "앱 종료 시 1.0x로 자동 복귀"
            ),
            "guideFavoritesItems" to listOf(
                "각 곡 우측의 하트 버튼으로 즐겨찾기 추가",
                "즐겨찾기에서 재생 시 목록 내에서 반복"
            ),
            "guideLockControlItems" to listOf(
                "설정에서 활성화하면 화면이 켜질 때 잠금 화면 컨트롤 표시",
                "이전/다음/일시정지/프로그레스 조작 지원",
                "잠금 화면 하단에 현재 가사 표시",
                "설정에서 \"잠금 버튼 표시\"를 개별로 비활성화 가능"
            ),
            "guideNotificationItems" to listOf(
                "재생 시 알림바에 프로그레스, 곡 정보, 컨트롤 표시",
                "일시정지 시 알림 유지, 알림바에서 계속 컨트롤 가능",
                "알림 우측에 하트 버튼으로 빠른 즐겨찾기 토글"
            ),
            "guideFullScreenLockItems" to listOf(
                "전체 화면 플레이어와 가사 우측에 반투명 잠금 버튼",
                "탭하여 화면 터치 잠금, 의도치 않은 입력 방지",
                "잠금 버튼을 다시 탭하여 잠금 해제"
            ),
            "guideGamepadItems" to listOf(
                "L1/R1 = 페이지 전환 (라이브러리 / 재생 / 설정)",
                "L2/R2 = 이전 곡 / 다음 곡 (두 번 눌러 확인)",
                "START = 일시정지/재생, L1 + R1 동시 = 일시정지/재생",
                "SELECT = 전체 화면 재생 (다시 누르면 종료)",
                "X = 즐겨찾기 (라이브러리 = 정렬 전환)",
                "Y = 재생 모드 전환 (라이브러리 = 검색)",
                "MENU = 재생 모드 전환 (전체 화면 = 가사 레이어), MENU 길게 = 종료",
                "라이브러리: ↑↓ 선택, ←→ 페이지 이동, A 확인, B 뒤로 (루트에서 두 번 = 종료)",
                "재생 페이지: ↑↓ 볼륨 +/-, ←→ 10초 앞/뒤, A 일시정지/재생, B 라이브러리로",
                "전체 화면: ↑↓ 이전/다음 곡, ←→ 10초 앞/뒤, A 일시정지/재생, B 전체 화면 종료",
                "잠금 화면에서도 게임패드 작동"
            ),
            "guideStartupItems" to listOf(
                "시작 시 로딩 페이지 표시",
                "설정에서 \"시작 후 자동 재생\" 활성화 시 곡 목록이 있으면 자동 재생"
            ),
            "guideSettingsItems" to listOf(
                "음악 설정: 다시 스캔, 수동 스캔, NAS 네트워크, 자동 스캔, 곡 적은 디렉토리 건너뛰기",
                "시스템 설정: 잠금 화면, 알림, 볼륨 0 일시정지, 자동 재생, 이퀄라이저, 테마, 화면 비율, 캐시 지우기",
                "가사 및 커버: 가사/커버 소스 관리, 쓰기/내장 가사 토글, 글꼴 크기, 커버 일괄 가져오기",
                "정보: 사용 가이드, 앱 정보"
            ),
            "guideThemeItems" to listOf(
                "1:1 모드에서 여러 레트로 Walkman 테마 선택 가능",
                "테마 변경 즉시 적용",
                "커스텀 테마 색상 (프라이머리/액센트/배경/텍스트/버튼/세컨더리)"
            ),
            "guideEqualizerItems" to listOf("설정에서 \"시스템 이퀄라이저 열기\"를 탭하여 디바이스 음향 효과에 접근"),
            "guideNasItems" to listOf(
                "설정에서 활성화하고 서버 주소를 입력하여 원격 음악 파일 스캔",
                "스캔된 곡은 라이브러리의 \"NAS 네트워크\" 폴더에 표시"
            )
        )
    )
}

/** 提供当前语言字符串的 CompositionLocal */
val LocalAppStrings = staticCompositionLocalOf { zhStrings }

/** 在 Composable 中获取当前语言的字符串 */
@Composable
fun currentAppStrings(): AppStrings = LocalAppStrings.current

