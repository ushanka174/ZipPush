package com.example.domain

import com.example.model.BrowserNode
import com.example.model.RemoteTreeEntry
import com.example.model.RepoChangeItem
import com.example.model.RepoChangeKind
import com.example.model.VirtualFile

/**
 * Pure immutable virtual filesystem layered on top of a GitHub branch's recursive tree.
 * Supports browsing, creating files/folders, renaming files/folders (preserving original blob SHAs
 * so untouched files never need to be downloaded or re-uploaded), editing file contents,
 * deleting files/folders, and computing the exact minimal Git Data API tree delta.
 */
data class RepoTreeState(
    val baseEntries: Map<String, RemoteTreeEntry>,
    val files: Map<String, VirtualFile>,
    val emptyFolders: Set<String> = emptySet(),
) {

    fun listFolder(folderPath: String, searchQuery: String = ""): List<BrowserNode> {
        val normalizedQuery = searchQuery.trim()
        val prefix = if (folderPath.isEmpty()) "" else "$folderPath/"

        if (normalizedQuery.isNotEmpty()) {
            // Flat search across all matching files & explicit empty folders
            val matchingFiles = files.entries
                .filter { (path, _) ->
                    (prefix.isEmpty() || path.startsWith(prefix)) &&
                        path.contains(normalizedQuery, ignoreCase = true)
                }
                .sortedBy { it.key.lowercase() }
                .map { (path, vf) ->
                    val isRenamed = vf.originPath != null && vf.originPath != path
                    val isEdited = isFileContentChanged(path, vf)
                    BrowserNode.FileNode(
                        name = path,
                        fullPath = path,
                        sizeBytes = vf.editedBytes?.size?.toLong() ?: vf.sizeBytes,
                        isNew = vf.isNew,
                        isRenamed = isRenamed,
                        isModified = vf.isNew || isRenamed || isEdited,
                    )
                }

            val allFolders = collectAllFolders()
            val matchingFolders = allFolders
                .filter { folder ->
                    (prefix.isEmpty() || folder.startsWith(prefix)) &&
                        folder.contains(normalizedQuery, ignoreCase = true)
                }
                .sortedBy { it.lowercase() }
                .map { folder ->
                    val folderPrefix = "$folder/"
                    val descendants = files.entries.filter { it.key.startsWith(folderPrefix) }
                    val modified = folder in emptyFolders || descendants.any { (p, vf) ->
                        vf.isNew || (vf.originPath != null && vf.originPath != p) || isFileContentChanged(p, vf)
                    }
                    BrowserNode.Folder(
                        name = folder,
                        fullPath = folder,
                        fileCount = descendants.size,
                        isModified = modified,
                        isEmpty = descendants.isEmpty(),
                    )
                }

            return matchingFolders + matchingFiles
        }

        val childFolders = linkedMapOf<String, MutableList<Pair<String, VirtualFile>>>()
        val childFiles = mutableListOf<BrowserNode.FileNode>()

        for ((path, vf) in files) {
            if (prefix.isNotEmpty() && !path.startsWith(prefix)) continue
            val remainder = if (prefix.isEmpty()) path else path.removePrefix(prefix)
            val slashIdx = remainder.indexOf('/')
            if (slashIdx >= 0) {
                val folderName = remainder.substring(0, slashIdx)
                childFolders.getOrPut(folderName) { mutableListOf() }.add(path to vf)
            } else {
                val isRenamed = vf.originPath != null && vf.originPath != path
                val isEdited = isFileContentChanged(path, vf)
                childFiles.add(
                    BrowserNode.FileNode(
                        name = remainder,
                        fullPath = path,
                        sizeBytes = vf.editedBytes?.size?.toLong() ?: vf.sizeBytes,
                        isNew = vf.isNew,
                        isRenamed = isRenamed,
                        isModified = vf.isNew || isRenamed || isEdited,
                    )
                )
            }
        }

        for (emptyFolder in emptyFolders) {
            if (prefix.isNotEmpty() && !emptyFolder.startsWith(prefix)) continue
            val remainder = if (prefix.isEmpty()) emptyFolder else emptyFolder.removePrefix(prefix)
            if (remainder.isEmpty()) continue
            val slashIdx = remainder.indexOf('/')
            val folderName = if (slashIdx >= 0) remainder.substring(0, slashIdx) else remainder
            childFolders.putIfAbsent(folderName, mutableListOf())
        }

        val folderNodes = childFolders.entries
            .sortedBy { it.key.lowercase() }
            .map { (name, entries) ->
                val fullPath = if (prefix.isEmpty()) name else "$prefix$name"
                val modified = fullPath in emptyFolders || entries.any { (p, vf) ->
                    vf.isNew || (vf.originPath != null && vf.originPath != p) || isFileContentChanged(p, vf)
                }
                BrowserNode.Folder(
                    name = name,
                    fullPath = fullPath,
                    fileCount = entries.size,
                    isModified = modified,
                    isEmpty = entries.isEmpty(),
                )
            }

        return folderNodes + childFiles.sortedBy { it.name.lowercase() }
    }

    fun hasFolder(path: String): Boolean {
        val clean = path.trim('/')
        if (clean.isEmpty()) return true
        val prefix = "$clean/"
        return clean in emptyFolders ||
            emptyFolders.any { it.startsWith(prefix) } ||
            files.keys.any { it.startsWith(prefix) }
    }

    fun createFile(rawPath: String, initialBytes: ByteArray = ByteArray(0)): Result<Pair<RepoTreeState, String>> {
        val path = validateGitPath(rawPath)
            ?: return Result.failure(IllegalArgumentException("Invalid file path."))
        if (path in files || hasFolder(path)) {
            return Result.failure(IllegalArgumentException("'$path' already exists."))
        }
        val parentConflict = findFileParentConflict(path)
        if (parentConflict != null) {
            return Result.failure(IllegalArgumentException("'$parentConflict' is a file, not a folder."))
        }
        val newFiles = files.toMutableMap()
        newFiles[path] = VirtualFile(
            originPath = null,
            originSha = null,
            mode = "100644",
            editedBytes = initialBytes,
            sizeBytes = initialBytes.size.toLong(),
        )
        val cleanedEmpty = removeAncestorEmptyFolders(emptyFolders, path)
        return Result.success(copy(files = newFiles, emptyFolders = cleanedEmpty) to path)
    }

    fun createFolder(rawPath: String): Result<Pair<RepoTreeState, String>> {
        val path = validateGitPath(rawPath)
            ?: return Result.failure(IllegalArgumentException("Invalid folder name."))
        if (path in files || hasFolder(path)) {
            return Result.failure(IllegalArgumentException("'$path' already exists."))
        }
        val parentConflict = findFileParentConflict(path)
        if (parentConflict != null) {
            return Result.failure(IllegalArgumentException("'$parentConflict' is a file, not a folder."))
        }
        val cleanedEmpty = removeAncestorEmptyFolders(emptyFolders, path).toMutableSet()
        cleanedEmpty.add(path)
        return Result.success(copy(emptyFolders = cleanedEmpty) to path)
    }

    fun saveFileContent(path: String, newBytes: ByteArray): Result<RepoTreeState> {
        val existing = files[path]
            ?: return Result.failure(IllegalArgumentException("File '$path' not found."))
        val newFiles = files.toMutableMap()
        val sha = GitBlobHasher.hashBytes(newBytes)
        val revertedToOrigin = existing.originSha != null && sha.equals(existing.originSha, ignoreCase = true)
        newFiles[path] = if (revertedToOrigin) {
            existing.copy(editedBytes = null, sizeBytes = newBytes.size.toLong())
        } else {
            existing.copy(editedBytes = newBytes, sizeBytes = newBytes.size.toLong())
        }
        return Result.success(copy(files = newFiles))
    }

    fun renameFile(oldPath: String, rawNewPath: String): Result<Pair<RepoTreeState, String>> {
        val existing = files[oldPath]
            ?: return Result.failure(IllegalArgumentException("File '$oldPath' not found."))
        val newPath = validateGitPath(rawNewPath)
            ?: return Result.failure(IllegalArgumentException("Invalid destination path."))
        if (newPath == oldPath) return Result.success(this to newPath)
        if (newPath in files || hasFolder(newPath)) {
            return Result.failure(IllegalArgumentException("'$newPath' already exists."))
        }
        val parentConflict = findFileParentConflict(newPath)
        if (parentConflict != null) {
            return Result.failure(IllegalArgumentException("'$parentConflict' is a file, not a folder."))
        }

        val newFiles = files.toMutableMap()
        newFiles.remove(oldPath)
        newFiles[newPath] = existing

        val updatedEmpty = removeAncestorEmptyFolders(emptyFolders, newPath).toMutableSet()
        return Result.success(copy(files = newFiles, emptyFolders = updatedEmpty) to newPath)
    }

    fun renameFolder(oldFolderRaw: String, rawNewFolder: String): Result<Pair<RepoTreeState, String>> {
        val oldFolder = validateGitPath(oldFolderRaw)
            ?: return Result.failure(IllegalArgumentException("Invalid source folder."))
        val newFolder = validateGitPath(rawNewFolder)
            ?: return Result.failure(IllegalArgumentException("Invalid destination folder name."))
        if (newFolder == oldFolder) return Result.success(this to newFolder)
        if (!hasFolder(oldFolder)) {
            return Result.failure(IllegalArgumentException("Folder '$oldFolder' not found."))
        }
        if (newFolder.startsWith("$oldFolder/")) {
            return Result.failure(IllegalArgumentException("Cannot move a folder inside itself."))
        }
        if (newFolder in files || hasFolder(newFolder)) {
            return Result.failure(IllegalArgumentException("'$newFolder' already exists."))
        }
        val parentConflict = findFileParentConflict(newFolder)
        if (parentConflict != null) {
            return Result.failure(IllegalArgumentException("'$parentConflict' is a file, not a folder."))
        }

        val oldPrefix = "$oldFolder/"
        val newPrefix = "$newFolder/"

        val newFiles = linkedMapOf<String, VirtualFile>()
        for ((path, vf) in files) {
            if (path.startsWith(oldPrefix)) {
                val movedPath = newPrefix + path.removePrefix(oldPrefix)
                if (movedPath in files && !movedPath.startsWith(oldPrefix)) {
                    return Result.failure(IllegalArgumentException("Destination collision at '$movedPath'."))
                }
                newFiles[movedPath] = vf
            } else {
                newFiles[path] = vf
            }
        }

        val newEmpty = emptyFolders.mapTo(linkedSetOf()) { folder ->
            when {
                folder == oldFolder -> newFolder
                folder.startsWith(oldPrefix) -> newPrefix + folder.removePrefix(oldPrefix)
                else -> folder
            }
        }

        return Result.success(copy(files = newFiles, emptyFolders = newEmpty) to newFolder)
    }

    fun deleteFile(path: String): RepoTreeState {
        val newFiles = files.toMutableMap()
        newFiles.remove(path)
        return copy(files = newFiles)
    }

    fun deleteFolder(folderPath: String): RepoTreeState {
        val clean = folderPath.trim('/')
        val prefix = "$clean/"
        val newFiles = files.filterKeys { !it.startsWith(prefix) }
        val newEmpty = emptyFolders.filterNotTo(linkedSetOf()) { it == clean || it.startsWith(prefix) }
        return copy(files = newFiles, emptyFolders = newEmpty)
    }

    fun deleteMultiple(paths: Collection<String>): RepoTreeState {
        var next = this
        for (path in paths) {
            next = if (path in next.files) {
                next.deleteFile(path)
            } else {
                next.deleteFolder(path)
            }
        }
        return next
    }

    fun revertChange(item: RepoChangeItem): RepoTreeState {
        val newFiles = files.toMutableMap()
        when (item.kind) {
            RepoChangeKind.ADDED -> {
                newFiles.remove(item.path)
            }
            RepoChangeKind.MODIFIED -> {
                val base = baseEntries[item.path]
                if (base != null) {
                    newFiles[item.path] = VirtualFile(
                        originPath = base.path,
                        originSha = base.sha,
                        mode = base.mode,
                        editedBytes = null,
                        sizeBytes = base.size,
                    )
                }
            }
            RepoChangeKind.RENAMED -> {
                val prev = item.previousPath
                val current = newFiles.remove(item.path)
                if (prev != null) {
                    val base = baseEntries[prev]
                    if (base != null) {
                        // Restore original path; keep content untouched if it was pure rename, or restore base
                        newFiles[prev] = VirtualFile(
                            originPath = base.path,
                            originSha = base.sha,
                            mode = base.mode,
                            editedBytes = null,
                            sizeBytes = base.size,
                        )
                    } else if (current != null) {
                        newFiles[prev] = current
                    }
                }
            }
            RepoChangeKind.DELETED -> {
                val base = baseEntries[item.path]
                if (base != null) {
                    newFiles[item.path] = VirtualFile(
                        originPath = base.path,
                        originSha = base.sha,
                        mode = base.mode,
                        editedBytes = null,
                        sizeBytes = base.size,
                    )
                }
            }
        }
        return copy(files = newFiles)
    }

    /**
     * Computes minimal ordered list of changes to submit to GitHub's Git Data API.
     */
    fun computeChanges(): List<RepoChangeItem> {
        val changes = mutableListOf<RepoChangeItem>()
        val activeOrigins = HashSet<String>()

        for ((path, vf) in files.entries.sortedBy { it.key }) {
            val origin = vf.originPath
            val contentEdited = isFileContentChanged(path, vf)

            when {
                origin == null -> {
                    val bytes = vf.editedBytes ?: ByteArray(0)
                    changes.add(
                        RepoChangeItem(
                            kind = RepoChangeKind.ADDED,
                            path = path,
                            mode = vf.mode,
                            uploadBytes = bytes,
                            sizeBytes = bytes.size.toLong(),
                        )
                    )
                }
                origin != path -> {
                    activeOrigins.add(origin)
                    changes.add(
                        RepoChangeItem(
                            kind = RepoChangeKind.RENAMED,
                            path = path,
                            previousPath = origin,
                            mode = vf.mode,
                            reuseSha = if (contentEdited) null else vf.originSha,
                            uploadBytes = if (contentEdited) vf.editedBytes else null,
                            sizeBytes = vf.editedBytes?.size?.toLong() ?: vf.sizeBytes,
                        )
                    )
                }
                contentEdited -> {
                    activeOrigins.add(origin)
                    val bytes = vf.editedBytes ?: ByteArray(0)
                    changes.add(
                        RepoChangeItem(
                            kind = RepoChangeKind.MODIFIED,
                            path = path,
                            mode = vf.mode,
                            uploadBytes = bytes,
                            sizeBytes = bytes.size.toLong(),
                        )
                    )
                }
                else -> {
                    activeOrigins.add(origin)
                }
            }
        }

        // Deleted original blobs (not present anywhere in virtualFiles)
        for ((originPath, baseEntry) in baseEntries.entries.sortedBy { it.key }) {
            if (originPath !in activeOrigins) {
                changes.add(
                    RepoChangeItem(
                        kind = RepoChangeKind.DELETED,
                        path = originPath,
                        mode = baseEntry.mode,
                        sizeBytes = baseEntry.size,
                    )
                )
            }
        }

        return changes
    }

    fun defaultCommitMessage(changes: List<RepoChangeItem> = computeChanges()): String {
        if (changes.isEmpty()) return ""
        if (changes.size == 1) {
            val single = changes.first()
            return when (single.kind) {
                RepoChangeKind.ADDED -> "Add ${single.path}"
                RepoChangeKind.MODIFIED -> "Update ${single.path}"
                RepoChangeKind.RENAMED -> "Rename ${single.previousPath} to ${single.path}"
                RepoChangeKind.DELETED -> "Delete ${single.path}"
            }
        }
        val parts = mutableListOf<String>()
        val added = changes.count { it.kind == RepoChangeKind.ADDED }
        val modified = changes.count { it.kind == RepoChangeKind.MODIFIED }
        val renamed = changes.count { it.kind == RepoChangeKind.RENAMED }
        val deleted = changes.count { it.kind == RepoChangeKind.DELETED }
        if (added > 0) parts.add("add $added")
        if (modified > 0) parts.add("update $modified")
        if (renamed > 0) parts.add("rename $renamed")
        if (deleted > 0) parts.add("delete $deleted")
        return "Edit repo: ${parts.joinToString(", ")} (${changes.size} changes)"
    }

    private fun isFileContentChanged(path: String, vf: VirtualFile): Boolean {
        val edited = vf.editedBytes ?: return false
        val originSha = vf.originSha ?: return true
        if (vf.originPath == path) {
            return !GitBlobHasher.hashBytes(edited).equals(originSha, ignoreCase = true)
        }
        return !GitBlobHasher.hashBytes(edited).equals(originSha, ignoreCase = true)
    }

    private fun collectAllFolders(): Set<String> {
        val result = linkedSetOf<String>()
        result.addAll(emptyFolders)
        for (path in files.keys) {
            var slash = path.indexOf('/')
            while (slash >= 0) {
                result.add(path.substring(0, slash))
                slash = path.indexOf('/', slash + 1)
            }
        }
        return result
    }

    private fun findFileParentConflict(targetPath: String): String? {
        val segments = targetPath.split('/')
        if (segments.size <= 1) return null
        val builder = StringBuilder()
        for (i in 0 until segments.size - 1) {
            if (i > 0) builder.append('/')
            builder.append(segments[i])
            val ancestor = builder.toString()
            if (ancestor in files) return ancestor
        }
        return null
    }

    private fun removeAncestorEmptyFolders(current: Set<String>, path: String): Set<String> {
        if (current.isEmpty()) return current
        val ancestors = mutableSetOf<String>()
        var slash = path.indexOf('/')
        while (slash >= 0) {
            ancestors.add(path.substring(0, slash))
            slash = path.indexOf('/', slash + 1)
        }
        return if (ancestors.isEmpty()) current else current - ancestors
    }

    companion object {
        const val MAX_EDITABLE_TEXT_BYTES = 2L * 1024L * 1024L // 2 MB

        fun fromRemoteEntries(entries: List<RemoteTreeEntry>): RepoTreeState {
            val blobs = entries
                .filter { it.type == "blob" }
                .associateBy { it.path }
            val vFiles = blobs.mapValues { (_, entry) ->
                VirtualFile(
                    originPath = entry.path,
                    originSha = entry.sha,
                    mode = entry.mode,
                    editedBytes = null,
                    sizeBytes = entry.size,
                )
            }
            return RepoTreeState(baseEntries = blobs, files = vFiles, emptyFolders = emptySet())
        }

        fun validateGitPath(raw: String): String? {
            val normalized = PathUtils.normalizeRelativePath(raw.trim()) ?: return null
            val segments = normalized.split('/')
            if (segments.any { it == ".git" }) return null
            return normalized
        }

        fun isLikelyBinary(bytes: ByteArray): Boolean {
            val sampleLen = minOf(bytes.size, 8192)
            for (i in 0 until sampleLen) {
                if (bytes[i].toInt() == 0) return true
            }
            return false
        }
    }
}
