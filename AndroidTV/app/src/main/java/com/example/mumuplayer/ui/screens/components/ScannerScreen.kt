package com.example.mumuplayer.ui.screens.components

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import com.example.mumuplayer.data.LogManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mumuplayer.ui.viewmodel.LibraryViewModel
import com.example.mumuplayer.data.localization.currentAppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ManualScan"
private const val PREFS_SCAN = "manual_scan_settings"
private const val KEY_SCAN_PATHS = "scan_paths"
private const val KEY_SAF_URI_MAP = "saf_uri_map"

/** 获取保存的扫描路径列表 */
private fun getScanPaths(context: Context): MutableList<String> {
    val set = context.getSharedPreferences(PREFS_SCAN, Context.MODE_PRIVATE)
        .getStringSet(KEY_SCAN_PATHS, emptySet()) ?: emptySet()
    return set.toMutableList()
}

/** 保存扫描路径列表 */
private fun setScanPaths(context: Context, paths: List<String>) {
    context.getSharedPreferences(PREFS_SCAN, Context.MODE_PRIVATE)
        .edit()
        .putStringSet(KEY_SCAN_PATHS, paths.toSet())
        .apply()
}

/** 获取已保存的 SAF tree URI 映射 (filePath -> uriString) */
private fun getSafUriMap(context: Context): Map<String, String> {
    val json = context.getSharedPreferences(PREFS_SCAN, Context.MODE_PRIVATE)
        .getString(KEY_SAF_URI_MAP, "{}") ?: "{}"
    return try {
        val obj = org.json.JSONObject(json)
        obj.keys().asSequence().associateWith { obj.getString(it) }
    } catch (e: Exception) {
        emptyMap()
    }
}

/** 保存单条 SAF tree URI 映射 */
private fun saveSafUri(context: Context, path: String, uri: String) {
    val prefs = context.getSharedPreferences(PREFS_SCAN, Context.MODE_PRIVATE)
    val existing = getSafUriMap(context).toMutableMap()
    existing[path] = uri
    val json = org.json.JSONObject(existing.toMap()).toString()
    prefs.edit().putString(KEY_SAF_URI_MAP, json).apply()
}

/** 删除单条 SAF tree URI 映射 */
private fun removeSafUri(context: Context, path: String) {
    val prefs = context.getSharedPreferences(PREFS_SCAN, Context.MODE_PRIVATE)
    val existing = getSafUriMap(context).toMutableMap()
    existing.remove(path)
    val json = org.json.JSONObject(existing.toMap()).toString()
    prefs.edit().putString(KEY_SAF_URI_MAP, json).apply()
}

/** 清空所有 SAF tree URI 映射 */
private fun clearSafUris(context: Context) {
    context.getSharedPreferences(PREFS_SCAN, Context.MODE_PRIVATE)
        .edit().remove(KEY_SAF_URI_MAP).apply()
}

@Composable
fun ManualScanPage(
    padding: PaddingValues,
    libraryViewModel: LibraryViewModel,
    context: Context,
    scope: CoroutineScope
) {
    val strings = currentAppStrings()
    var manualScanning by remember { mutableStateOf(false) }
    var scanPaths by remember { mutableStateOf(getScanPaths(context)) }
    var safUriMap by remember { mutableStateOf(getSafUriMap(context)) }
    var isClearConfirmShow by remember { mutableStateOf(false) }
    var addPathResult by remember { mutableStateOf<String?>(null) }
    // 扫描结果：目录路径 → 歌曲数量
    var scanResults by remember { mutableStateOf<List<Pair<String, Int>>?>(null) }
    var scanResultTime by remember { mutableStateOf<String?>(null) }
    // 启动时自动扫描自定义目录开关
    var autoScanCustomDirs by remember {
        mutableStateOf(
            LibraryViewModel.isAutoScanCustomDirsEnabled(context)
        )
    }

    // 使用 SAF 选择目录的 Launcher
    val folderPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val takeFlags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            val path = resolvePathFromUri(context, uri)
            val uriString = uri.toString()
            if (path != null && path !in scanPaths) {
                scanPaths = (scanPaths + path).toMutableList()
                setScanPaths(context, scanPaths)
                // 保存 SAF tree URI
                safUriMap = safUriMap + (path to uriString)
                saveSafUri(context, path, uriString)
                addPathResult = String.format(strings.addedFmt, path)
                LogManager.i(TAG, "添加扫描路径: $path, safUri=$uriString")
                // 立即更新音乐库：有缓存则直接过滤，无缓存则全量扫描
                val repo = libraryViewModel.getRepository()
                if (repo.hasFullScanCache()) {
                    repo.filterExistingByPaths(scanPaths)
                } else {
                    val uris = safUriMap.mapValues { Uri.parse(it.value) }
                    scope.launch { repo.scanAndFilterByPaths(scanPaths, uris) }
                }
            } else if (path != null) {
                addPathResult = strings.alreadyInList
            } else {
                addPathResult = strings.cannotParsePath
            }
        }
    }

    // 扫描结果由扫描协程直接设置，移除 LaunchedEffect 监听

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ===== 说明 =====
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(12.dp)
        ) {
            Text(
                text = strings.manualScanManage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(16.dp))

        // ===== 一键清空扫描结果 =====
        SectionTitle(strings.clearResults)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (isClearConfirmShow)
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                    else
                        MaterialTheme.colorScheme.surfaceVariant
                )
                .clickable {
                    if (isClearConfirmShow) {
                        // 确认清空：清空音乐库
                        isClearConfirmShow = false
                        LogManager.i(TAG, "一键清空扫描结果")
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                setScanPaths(context, emptyList())
                                clearSafUris(context)
                            }
                            scanPaths = mutableListOf()
                            safUriMap = emptyMap()
                            scanResults = null
                            scanResultTime = null
                            libraryViewModel.getRepository().clearManualScan()
                            // 清空后自动关闭「进入音乐库时自动扫描」
                            com.example.mumuplayer.ui.viewmodel.LibraryViewModel.setAutoScanEnabled(context, false)
                            Toast.makeText(context, strings.cleared, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        isClearConfirmShow = true
                    }
                }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Delete, null,
                Modifier.size(24.dp),
                tint = if (isClearConfirmShow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isClearConfirmShow) strings.confirmClear else strings.clearResults,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isClearConfirmShow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isClearConfirmShow) strings.confirmClearAgain
                           else strings.clearScanSettings,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // ===== 手动选择扫描位置 =====
        SectionTitle(strings.scanLocations)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = !manualScanning) {
                    LogManager.d(TAG, "选择扫描目录")
                    folderPickerLauncher.launch(null)
                }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Add, null,
                Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = strings.addScanDir,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = strings.addScanDirDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        if (addPathResult != null) {
            Text(
                text = addPathResult!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        if (scanPaths.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.noCustomScanDirs + "\n" + strings.noCustomScanDirsHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            scanPaths.forEach { path ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.FolderOpen, null,
                        Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = path,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            scanPaths = scanPaths.toMutableList().apply { remove(path) }
                            setScanPaths(context, scanPaths)
                            // 同时移除对应的 SAF URI
                            safUriMap = safUriMap - path
                            removeSafUri(context, path)
                            // 移除路径后重新过滤音乐库
                            val repo = libraryViewModel.getRepository()
                            if (repo.hasFullScanCache()) {
                                repo.filterExistingByPaths(scanPaths)
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close, strings.delete,
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        Spacer(Modifier.height(20.dp))

        // ===== 执行扫描 =====
        SectionTitle(strings.executeScan)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary)
                .clickable(enabled = !manualScanning) {
                    LogManager.d(TAG, "开始手动扫描: paths=$scanPaths")
                    manualScanning = true
                    scanResults = null
                    scanResultTime = null
                    scope.launch {
                        try {
                            val repo = libraryViewModel.getRepository()
                            val uriMap = safUriMap.mapValues { Uri.parse(it.value) }
                            repo.scanAndFilterByPaths(scanPaths, uriMap)
                            // 从 _songs 提取结果
                            val allSongs = repo.songs.value
                            val grouped = allSongs.groupBy { it.folderPath }
                                .map { (path, songs) -> path to songs.size }
                                .sortedByDescending { it.second }
                            scanResults = grouped
                            scanResultTime = if (grouped.isNotEmpty()) {
                                val total = grouped.sumOf { it.second }
                                String.format(strings.scanResultFmt, total, grouped.size)
                            } else {
                                strings.noSongsFound
                            }
                            LogManager.i(TAG, "手动扫描完成: ${grouped.size} 个目录")
                        } catch (e: Exception) {
                            LogManager.e(TAG, "手动扫描异常: ${e.message}")
                            Toast.makeText(context, String.format(strings.scanFailedFmt, e.message), Toast.LENGTH_LONG).show()
                        } finally {
                            manualScanning = false
                        }
                    }
                }
                .padding(14.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            if (manualScanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
            } else {
                Icon(
                    Icons.Default.Refresh, null,
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = if (manualScanning) strings.scanning else strings.executeScan,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }

        // ===== 扫描结果展示 =====
        if (scanResults != null && scanResults!!.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            SectionTitle(strings.scanResult)
            if (scanResultTime != null) {
                Text(
                    text = scanResultTime!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            scanResults!!.forEach { (dirPath, count) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.MusicNote, null,
                        Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = dirPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(strings.songCount, count),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = {
                            scanResults = scanResults!!.filter { it.first != dirPath }
                            libraryViewModel.toggleHiddenFolder(dirPath)
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close, strings.removeDir,
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        } else if (scanResults != null && scanResults!!.isEmpty()) {
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.CheckCircle, null,
                        Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = strings.scanCompleteNoSongs,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ===== 启动行为 =====
        Spacer(Modifier.height(20.dp))
        SectionTitle(strings.startupBehavior)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Sync, null,
                Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = strings.autoScanCustomDirs,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (autoScanCustomDirs) strings.autoScanCustomDirsDesc
                           else strings.autoScanCustomDirsOff,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = autoScanCustomDirs,
                onCheckedChange = {
                    autoScanCustomDirs = it
                    LibraryViewModel.setAutoScanCustomDirsEnabled(context, it)
                },
                colors = SwitchDefaults.colors(
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            )
        }

        Spacer(Modifier.height(24.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(12.dp)
        ) {
            Text(
                text = strings.manualScanTip,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 从 SAF 返回的 URI 中提取可读路径 */
private fun resolvePathFromUri(context: Context, uri: Uri): String? {
    try {
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val parts = docId.split(":")
        if (parts.size >= 2) {
            val volume = parts[0]
            val path = parts.drop(1).joinToString(":")
            if (volume == "primary") {
                return "/storage/emulated/0/$path"
            }
            // 非 primary 卷（TF 卡 / U盘）：从 StorageManager 获取实际挂载路径
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
                    for (sv in sm.storageVolumes) {
                        val mediaName = sv.mediaStoreVolumeName
                        val dir = sv.directory?.absolutePath
                        if (mediaName == volume && dir != null) {
                            return "$dir/$path"
                        }
                    }
                } catch (_: Exception) { }
            }
            // 兜底：仍用 /storage/$volume（不一定与 MediaStore 路径一致）
            return "/storage/$volume/$path"
        }
        return docId
    } catch (e: Exception) {
        LogManager.e(TAG, "解析路径失败: ${e.message}")
        return uri.path
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}
