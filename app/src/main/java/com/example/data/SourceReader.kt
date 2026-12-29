package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.domain.GitBlobHasher
import com.example.domain.PathUtils
import com.example.model.LocalFileEntry
import com.example.model.SourceKind
import com.example.model.SourceScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/**
 * Safely extracts .zip archives or traverses SAF folders into UUID-named staged files inside
 * `context.cacheDir/zippush_staging/` so archive paths never touch the real filesystem (no Zip Slip)
 * and Git blob SHA-1 hashing + base64 uploads can stream from disk with bounded memory.
 */
class SourceReader(private val context: Context) {

    private val stagingRoot: File
        get() = File(context.cacheDir, STAGING_ROOT_NAME)

    suspend fun readZipUri(uri: Uri, sourceKind: SourceKind): SourceScanResult = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "archive.zip"
        val sessionDir = createFreshSessionDir()
        val rawFiles = mutableListOf<LocalFileEntry>()
        val ignoredPaths = mutableListOf<String>()
        var totalBytes = 0L
        var fileCount = 0

        try {
            val rawStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open the selected archive.")

            rawStream.use { stream ->
                ZipInputStream(BufferedInputStream(stream, 64 * 1024)).use { zis ->
                    var entry: ZipEntry? = zis.nextEntry
                    while (entry != null) {
                        coroutineContext.ensureActive()
                        if (!entry.isDirectory) {
                            val normalized = PathUtils.normalizeRelativePath(entry.name)
                            if (normalized == null) {
                                ignoredPaths.add(entry.name)
                            } else if (PathUtils.shouldIgnorePath(normalized)) {
                                ignoredPaths.add(normalized)
                            } else {
                                fileCount++
                                if (fileCount > MAX_FILE_COUNT) {
                                    throw IllegalStateException("Archive exceeds $MAX_FILE_COUNT files limit.")
                                }
                                val stagedFile = File(sessionDir, UUID.randomUUID().toString())
                                val bytesWritten = FileOutputStream(stagedFile).use { out ->
                                    GitBlobHasher.copyWithLimit(
                                        input = zis,
                                        output = out,
                                        maxFileBytes = MAX_SINGLE_FILE_BYTES,
                                    )
                                }
                                totalBytes += bytesWritten
                                if (totalBytes > MAX_TOTAL_BYTES) {
                                    throw IllegalStateException(
                                        "Archive exceeds ${PathUtils.formatBytes(MAX_TOTAL_BYTES)} uncompressed limit."
                                    )
                                }
                                val gitSha = GitBlobHasher.hashFile(stagedFile)
                                rawFiles.add(
                                    LocalFileEntry(
                                        rawPath = normalized,
                                        sizeBytes = bytesWritten,
                                        gitBlobSha = gitSha,
                                        stagedFilePath = stagedFile.absolutePath,
                                    )
                                )
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            sessionDir.deleteRecursively()
            throw e
        }

        val detectedRoot = PathUtils.detectSingleRootFolder(rawFiles.map { it.rawPath })
        SourceScanResult(
            sourceName = displayName,
            sourceKind = sourceKind,
            rawFiles = rawFiles,
            ignoredPaths = ignoredPaths,
            detectedRootFolder = detectedRoot,
            totalSizeBytes = totalBytes,
            stagingDirPath = sessionDir.absolutePath,
        )
    }

    suspend fun readFolderUri(treeUri: Uri): SourceScanResult = withContext(Dispatchers.IO) {
        val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("Could not open the selected folder.")
        val folderName = rootDoc.name ?: "folder"
        val sessionDir = createFreshSessionDir()
        val rawFiles = mutableListOf<LocalFileEntry>()
        val ignoredPaths = mutableListOf<String>()
        var totalBytes = 0L

        suspend fun walk(doc: DocumentFile, prefix: String) {
            coroutineContext.ensureActive()
            val children = doc.listFiles()
            for (child in children) {
                coroutineContext.ensureActive()
                val childName = child.name ?: continue
                val combined = if (prefix.isEmpty()) childName else "$prefix/$childName"

                if (child.isDirectory) {
                    if (PathUtils.shouldIgnorePath("$combined/.keep")) {
                        ignoredPaths.add("$combined/")
                        continue
                    }
                    walk(child, combined)
                } else {
                    val normalized = PathUtils.normalizeRelativePath(combined) ?: continue
                    if (PathUtils.shouldIgnorePath(normalized)) {
                        ignoredPaths.add(normalized)
                        continue
                    }
                    if (rawFiles.size >= MAX_FILE_COUNT) {
                        throw IllegalStateException("Folder exceeds $MAX_FILE_COUNT files limit.")
                    }
                    val input = context.contentResolver.openInputStream(child.uri) ?: continue
                    val stagedFile = File(sessionDir, UUID.randomUUID().toString())
                    val bytesWritten = input.use { stream ->
                        FileOutputStream(stagedFile).use { out ->
                            GitBlobHasher.copyWithLimit(
                                input = BufferedInputStream(stream, 64 * 1024),
                                output = out,
                                maxFileBytes = MAX_SINGLE_FILE_BYTES,
                            )
                        }
                    }
                    totalBytes += bytesWritten
                    if (totalBytes > MAX_TOTAL_BYTES) {
                        throw IllegalStateException(
                            "Folder exceeds ${PathUtils.formatBytes(MAX_TOTAL_BYTES)} total limit."
                        )
                    }
                    val gitSha = GitBlobHasher.hashFile(stagedFile)
                    rawFiles.add(
                        LocalFileEntry(
                            rawPath = normalized,
                            sizeBytes = bytesWritten,
                            gitBlobSha = gitSha,
                            stagedFilePath = stagedFile.absolutePath,
                        )
                    )
                }
            }
        }

        try {
            walk(rootDoc, "")
        } catch (e: Exception) {
            sessionDir.deleteRecursively()
            throw e
        }

        val detectedRoot = PathUtils.detectSingleRootFolder(rawFiles.map { it.rawPath })
        SourceScanResult(
            sourceName = folderName,
            sourceKind = SourceKind.FOLDER,
            rawFiles = rawFiles,
            ignoredPaths = ignoredPaths,
            detectedRootFolder = detectedRoot,
            totalSizeBytes = totalBytes,
            stagingDirPath = sessionDir.absolutePath,
        )
    }

    fun clearAllStaging() {
        runCatching {
            if (stagingRoot.exists()) stagingRoot.deleteRecursively()
        }
    }

    private fun createFreshSessionDir(): File {
        clearAllStaging()
        val sessionDir = File(stagingRoot, UUID.randomUUID().toString())
        check(sessionDir.mkdirs()) { "Could not create staging directory." }
        return sessionDir
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    companion object {
        private const val STAGING_ROOT_NAME = "zippush_staging"
        private const val MAX_SINGLE_FILE_BYTES = 100L * 1024L * 1024L // GitHub hard blob limit (100 MB)
        private const val MAX_TOTAL_BYTES = 500L * 1024L * 1024L // 500 MB uncompressed safety guard
        private const val MAX_FILE_COUNT = 20_000
    }
}
