package com.psk.videoplayer.data.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.psk.videoplayer.core.database.dao.LibraryDao
import com.psk.videoplayer.core.database.dao.MediaConfigDao
import com.psk.videoplayer.core.database.dao.VideoDao
import com.psk.videoplayer.core.database.entity.FolderEntity
import com.psk.videoplayer.core.database.entity.ScanRecordEntity
import com.psk.videoplayer.core.database.entity.SubtitleEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import com.psk.videoplayer.core.datastore.PskPreferencesRepository
import com.psk.videoplayer.core.diagnostics.DiagnosticLogger
import com.psk.videoplayer.core.permissions.MediaAccessLevel
import com.psk.videoplayer.core.permissions.PermissionManager
import com.psk.videoplayer.core.subtitles.SubtitleMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Pure guard ensuring partial permissions, cancelled scans, or failed scans
 * never delete existing library records from Room.
 */
object ScanReconciler {
    fun shouldDeleteMissing(
        accessLevel: MediaAccessLevel,
        scanCancelled: Boolean,
        hadErrors: Boolean
    ): Boolean = accessLevel == MediaAccessLevel.FULL && !scanCancelled && !hadErrors
}

data class ScanProgressState(
    val isScanning: Boolean = false,
    val scannedFiles: Int = 0,
    val videosFound: Int = 0,
    val foldersFound: Int = 0,
    val currentFolder: String = "",
    val lastError: String? = null
)

@Singleton
class MediaScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoDao: VideoDao,
    private val libraryDao: LibraryDao,
    private val mediaConfigDao: MediaConfigDao,
    private val preferencesRepository: PskPreferencesRepository,
    private val permissionManager: PermissionManager,
    private val diagnostics: DiagnosticLogger
) {
    private val _progress = MutableStateFlow(ScanProgressState())
    val progress: StateFlow<ScanProgressState> = _progress.asStateFlow()

    private val scanMutex = Mutex()

    @Volatile
    private var activeJob: Job? = null

    fun cancelScan() {
        activeJob?.cancel()
    }

    suspend fun scanAll(forceFullMetadata: Boolean = false): Result<ScanProgressState> =
        withContext(Dispatchers.IO) {
            if (!scanMutex.tryLock()) {
                return@withContext Result.failure(IllegalStateException("A library scan is already in progress."))
            }

            activeJob = coroutineContext[Job]
            val startedAt = System.currentTimeMillis()
            val scanRecordId = try {
                mediaConfigDao.insertScanRecord(
                    ScanRecordEntity(
                        startedAt = startedAt,
                        completedAt = null,
                        scannedFiles = 0,
                        videosFound = 0,
                        foldersFound = 0,
                        status = "RUNNING"
                    )
                )
            } catch (ce: CancellationException) {
                scanMutex.unlock()
                activeJob = null
                throw ce
            } catch (e: Exception) {
                scanMutex.unlock()
                activeJob = null
                return@withContext Result.failure(e)
            }
            _progress.value = ScanProgressState(isScanning = true)

            try {
                val prefs = preferencesRepository.preferences.first()
                val existingById = videoDao.getAllVideosOnce().associateBy { it.mediaId }

                val discoveredVideos = mutableListOf<VideoEntity>()
                val discoveredFolders = mutableMapOf<String, FolderEntity>()
                var scannedFiles = 0

                // 1. MediaStore incremental scan (when READ_MEDIA_VIDEO / partial / legacy granted)
                val accessLevel = permissionManager.mediaAccessLevel()
                if (accessLevel != MediaAccessLevel.NONE) {
                    scanMediaStore(
                        existingById = existingById,
                        showHidden = prefs.showHiddenFiles,
                        forceMetadata = forceFullMetadata,
                        onFileScanned = { folderName ->
                            scannedFiles++
                            _progress.value = _progress.value.copy(
                                scannedFiles = scannedFiles,
                                videosFound = discoveredVideos.size,
                                foldersFound = discoveredFolders.size,
                                currentFolder = folderName
                            )
                        },
                        outVideos = discoveredVideos,
                        outFolders = discoveredFolders
                    )
                }

                // 2. SAF user-selected trees (supports nested directories, SD cards, USB OTG)
                prefs.safFolderUris.forEach { treeUriStr ->
                    if (!coroutineContext.isActive) throw CancellationException("Scan cancelled")
                    val treeUri = Uri.parse(treeUriStr)
                    scanSafTree(
                        treeUri = treeUri,
                        existingById = existingById,
                        showHidden = prefs.showHiddenFiles,
                        outVideos = discoveredVideos,
                        outFolders = discoveredFolders,
                        onFileScanned = { folderName ->
                            scannedFiles++
                            _progress.value = _progress.value.copy(
                                scannedFiles = scannedFiles,
                                videosFound = discoveredVideos.size,
                                foldersFound = discoveredFolders.size,
                                currentFolder = folderName
                            )
                        }
                    )
                }

                // 3. Reconcile database incrementally (never delete on partial permission or cancelled scans)
                val discoveredIds = discoveredVideos.map { it.mediaId }.toSet()
                val removedIds = existingById.keys.filter { it !in discoveredIds }
                if (removedIds.isNotEmpty() &&
                    ScanReconciler.shouldDeleteMissing(accessLevel, scanCancelled = !coroutineContext.isActive, hadErrors = false)
                ) {
                    videoDao.deleteByIds(removedIds)
                }

                if (discoveredVideos.isNotEmpty()) {
                    videoDao.upsertVideos(discoveredVideos)
                }
                if (discoveredFolders.isNotEmpty()) {
                    libraryDao.upsertFolders(discoveredFolders.values.toList())
                }

                val finalState = ScanProgressState(
                    isScanning = false,
                    scannedFiles = scannedFiles,
                    videosFound = discoveredVideos.size,
                    foldersFound = discoveredFolders.size
                )
                _progress.value = finalState
                mediaConfigDao.updateScanRecord(
                    id = scanRecordId,
                    completedAt = System.currentTimeMillis(),
                    scanned = scannedFiles,
                    videos = discoveredVideos.size,
                    folders = discoveredFolders.size,
                    status = "COMPLETED",
                    error = null
                )
                Result.success(finalState)
            } catch (ce: CancellationException) {
                withContext(NonCancellable) {
                    mediaConfigDao.updateScanRecord(
                        id = scanRecordId,
                        completedAt = System.currentTimeMillis(),
                        scanned = _progress.value.scannedFiles,
                        videos = _progress.value.videosFound,
                        folders = _progress.value.foldersFound,
                        status = "CANCELLED",
                        error = null
                    )
                }
                _progress.value = _progress.value.copy(isScanning = false)
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Scanner failed"
                diagnostics.log("MediaScanner", msg)
                withContext(NonCancellable) {
                    mediaConfigDao.updateScanRecord(
                        id = scanRecordId,
                        completedAt = System.currentTimeMillis(),
                        scanned = _progress.value.scannedFiles,
                        videos = _progress.value.videosFound,
                        folders = _progress.value.foldersFound,
                        status = "FAILED",
                        error = msg
                    )
                }
                _progress.value = _progress.value.copy(isScanning = false, lastError = msg)
                Result.failure(e)
            } finally {
                activeJob = null
                scanMutex.unlock()
            }
        }

    private suspend fun scanMediaStore(
        existingById: Map<String, VideoEntity>,
        showHidden: Boolean,
        forceMetadata: Boolean,
        onFileScanned: (String) -> Unit,
        outVideos: MutableList<VideoEntity>,
        outFolders: MutableMap<String, FolderEntity>
    ) {
        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else -1

            while (cursor.moveToNext()) {
                if (!coroutineContext.isActive) throw CancellationException("Scan cancelled")
                val rowId = cursor.getLong(idCol)
                val displayName = cursor.getString(nameCol) ?: "video_$rowId"
                if (!showHidden && displayName.startsWith(".")) continue

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    rowId
                ).toString()
                val mediaId = "ms_$rowId"
                val folderId = "bucket_${cursor.getString(bucketIdCol) ?: "root"}"
                val folderName = cursor.getString(bucketNameCol) ?: "Internal Storage"
                val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                if (!showHidden && relPath.split("/").any { it.startsWith(".") }) continue

                val dateMod = cursor.getLong(modCol) * 1000L
                val existing = existingById[mediaId]
                val width = cursor.getInt(widthCol)
                val height = cursor.getInt(heightCol)
                val duration = cursor.getLong(durCol)
                val fileSize = cursor.getLong(sizeCol)
                val mime = cursor.getString(mimeCol) ?: "video/*"
                val container = displayName.substringAfterLast('.', "").uppercase(Locale.US).ifBlank { "VIDEO" }

                val shouldInspectMeta = forceMetadata || existing == null || existing.dateModified != dateMod
                val extraMeta = if (shouldInspectMeta && (width == 0 || existing?.frameRate == 0f)) {
                    readLightMetadata(Uri.parse(contentUri))
                } else null

                val entity = VideoEntity(
                    mediaId = mediaId,
                    contentUri = contentUri,
                    folderId = folderId,
                    folderName = folderName,
                    relativePath = relPath,
                    displayName = displayName,
                    title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.'),
                    durationMs = if (duration > 0) duration else (extraMeta?.durationMs ?: 0L),
                    fileSizeBytes = fileSize,
                    mimeType = mime,
                    container = container,
                    videoCodec = extraMeta?.videoCodec ?: existing?.videoCodec,
                    width = if (width > 0) width else (extraMeta?.width ?: 0),
                    height = if (height > 0) height else (extraMeta?.height ?: 0),
                    frameRate = extraMeta?.frameRate ?: existing?.frameRate ?: 0f,
                    bitrateBps = extraMeta?.bitrateBps ?: existing?.bitrateBps ?: 0L,
                    dateAdded = cursor.getLong(addedCol) * 1000L,
                    dateModified = dateMod,
                    thumbnailPath = existing?.thumbnailPath,
                    lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                    lastPositionMs = existing?.lastPositionMs ?: 0L,
                    isWatched = existing?.isWatched ?: false,
                    isFavourite = existing?.isFavourite ?: false,
                    isPrivate = existing?.isPrivate ?: false,
                    isDownload = relPath.contains("Download", ignoreCase = true) ||
                        folderName.equals("Download", ignoreCase = true),
                    collectionId = existing?.collectionId,
                    seriesName = existing?.seriesName,
                    seasonNumber = existing?.seasonNumber,
                    episodeNumber = existing?.episodeNumber,
                    releaseYear = existing?.releaseYear,
                    userDescription = existing?.userDescription,
                    customPosterPath = existing?.customPosterPath
                )
                outVideos.add(entity)

                val prevFolder = outFolders[folderId]
                outFolders[folderId] = FolderEntity(
                    folderId = folderId,
                    name = folderName,
                    pathOrUri = relPath.ifBlank { folderName },
                    treeUri = null,
                    storageType = "INTERNAL",
                    videoCount = (prevFolder?.videoCount ?: 0) + 1,
                    totalSizeBytes = (prevFolder?.totalSizeBytes ?: 0L) + fileSize,
                    thumbnailPath = prevFolder?.thumbnailPath ?: contentUri,
                    lastScannedAt = System.currentTimeMillis()
                )
                onFileScanned(folderName)
            }
        }
    }

    private suspend fun scanSafTree(
        treeUri: Uri,
        existingById: Map<String, VideoEntity>,
        showHidden: Boolean,
        outVideos: MutableList<VideoEntity>,
        outFolders: MutableMap<String, FolderEntity>,
        onFileScanned: (String) -> Unit
    ) {
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return
        if (!rootDoc.exists() || !rootDoc.canRead()) {
            diagnostics.log("SafScanner", "Selected folder unavailable: $treeUri")
            return
        }

        val queue = ArrayDeque<Pair<DocumentFile, String>>()
        queue.add(rootDoc to (rootDoc.name ?: "Selected Folder"))

        while (queue.isNotEmpty()) {
            if (!coroutineContext.isActive) throw CancellationException("Scan cancelled")
            val (dir, pathLabel) = queue.removeFirst()
            val dirName = dir.name ?: "Folder"
            if (!showHidden && dirName.startsWith(".")) continue

            val children = dir.listFiles()
            val videoFiles = mutableListOf<DocumentFile>()
            val subtitleFiles = mutableListOf<DocumentFile>()

            for (child in children) {
                val name = child.name ?: continue
                if (!showHidden && name.startsWith(".")) continue
                if (child.isDirectory) {
                    queue.add(child to "$pathLabel/$name")
                } else if (child.isFile) {
                    val mime = child.type.orEmpty()
                    if (mime.startsWith("video/") || isVideoExtension(name)) {
                        videoFiles.add(child)
                    } else if (SubtitleMatcher.detectFormat(name) != null) {
                        subtitleFiles.add(child)
                    }
                }
            }

            if (videoFiles.isNotEmpty()) {
                val folderId = "saf_${dir.uri.toString().hashCode()}"
                var folderBytes = 0L
                for (vf in videoFiles) {
                    val vName = vf.name ?: "video"
                    val uriStr = vf.uri.toString()
                    val mediaId = "saf_${uriStr.hashCode()}"
                    val existing = existingById[mediaId]
                    val meta = if (existing == null || existing.dateModified != vf.lastModified()) {
                        readLightMetadata(vf.uri)
                    } else null

                    val size = vf.length()
                    folderBytes += size

                    val videoEntity = VideoEntity(
                        mediaId = mediaId,
                        contentUri = uriStr,
                        folderId = folderId,
                        folderName = dirName,
                        relativePath = pathLabel,
                        displayName = vName,
                        title = vName.substringBeforeLast('.'),
                        durationMs = meta?.durationMs ?: existing?.durationMs ?: 0L,
                        fileSizeBytes = size,
                        mimeType = vf.type ?: "video/*",
                        container = vName.substringAfterLast('.', "").uppercase(Locale.US).ifBlank { "VIDEO" },
                        videoCodec = meta?.videoCodec ?: existing?.videoCodec,
                        width = meta?.width ?: existing?.width ?: 0,
                        height = meta?.height ?: existing?.height ?: 0,
                        frameRate = meta?.frameRate ?: existing?.frameRate ?: 0f,
                        bitrateBps = meta?.bitrateBps ?: existing?.bitrateBps ?: 0L,
                        dateAdded = existing?.dateAdded ?: vf.lastModified(),
                        dateModified = vf.lastModified(),
                        thumbnailPath = existing?.thumbnailPath,
                        lastPlayedAt = existing?.lastPlayedAt ?: 0L,
                        lastPositionMs = existing?.lastPositionMs ?: 0L,
                        isWatched = existing?.isWatched ?: false,
                        isFavourite = existing?.isFavourite ?: false,
                        isPrivate = existing?.isPrivate ?: false,
                        isDownload = pathLabel.contains("Download", ignoreCase = true)
                    )
                    outVideos.add(videoEntity)

                    // Match external subtitles in same folder
                    subtitleFiles.forEach { sf ->
                        val sName = sf.name ?: return@forEach
                        val matched = SubtitleMatcher.matchCandidate(vName, sName)
                        if (matched != null) {
                            mediaConfigDao.insertSubtitle(
                                SubtitleEntity(
                                    mediaId = mediaId,
                                    uri = sf.uri.toString(),
                                    displayName = sName,
                                    language = matched.language,
                                    format = matched.format,
                                    isEmbedded = false,
                                    sourceType = "LOCAL_MATCH"
                                )
                            )
                        }
                    }

                    onFileScanned(dirName)
                }

                val storageType = if (treeUri.toString().contains("primary", ignoreCase = true)) {
                    "SAF"
                } else {
                    "EXTERNAL"
                }
                outFolders[folderId] = FolderEntity(
                    folderId = folderId,
                    name = dirName,
                    pathOrUri = pathLabel,
                    treeUri = treeUri.toString(),
                    storageType = storageType,
                    videoCount = videoFiles.size,
                    totalSizeBytes = folderBytes,
                    thumbnailPath = videoFiles.firstOrNull()?.uri?.toString(),
                    lastScannedAt = System.currentTimeMillis()
                )
            }
        }
    }

    private data class LightVideoMeta(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val bitrateBps: Long,
        val frameRate: Float,
        val videoCodec: String?
    )

    private fun readLightMetadata(uri: Uri): LightVideoMeta? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val br = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            val fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f
            LightVideoMeta(dur, w, h, br, fps, null)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun isVideoExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "ts", "m2ts", "mpeg", "mpg", "flv", "m4v", "ogv")
    }
}
