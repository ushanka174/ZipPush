package com.example.domain

import com.example.model.DiffItem
import com.example.model.DiffResult
import com.example.model.DiffStatus
import com.example.model.PushMode
import com.example.model.RemoteTreeEntry
import com.example.model.ResolvedLocalFile

object DiffEngine {

    /**
     * Computes deterministic diff between [localFiles] and [remoteTree].
     * Only remote entries with type == "blob" are compared as files.
     * In [PushMode.MIRROR], remote blobs absent locally are marked [DiffStatus.DELETED]
     * unless [isTruncated] is true (safety guard against partial trees >100k entries).
     */
    fun computeDiff(
        localFiles: List<ResolvedLocalFile>,
        remoteTree: List<RemoteTreeEntry>,
        mode: PushMode,
        isEmptyRepo: Boolean = false,
        isTruncated: Boolean = false,
    ): DiffResult {
        val remoteBlobsByPath = remoteTree
            .filter { it.type == "blob" }
            .associateBy { it.path }

        val localPaths = HashSet<String>(localFiles.size * 2)
        val added = mutableListOf<DiffItem>()
        val modified = mutableListOf<DiffItem>()
        val unchanged = mutableListOf<DiffItem>()

        for (local in localFiles) {
            localPaths.add(local.path)
            val remote = remoteBlobsByPath[local.path]
            when {
                remote == null -> {
                    added.add(
                        DiffItem(
                            path = local.path,
                            status = DiffStatus.ADDED,
                            localSizeBytes = local.sizeBytes,
                            localSha = local.gitBlobSha,
                            stagedFilePath = local.stagedFilePath,
                            gitMode = local.gitMode,
                        )
                    )
                }
                remote.sha.equals(local.gitBlobSha, ignoreCase = true) -> {
                    unchanged.add(
                        DiffItem(
                            path = local.path,
                            status = DiffStatus.UNCHANGED,
                            localSizeBytes = local.sizeBytes,
                            remoteSizeBytes = remote.size,
                            localSha = local.gitBlobSha,
                            remoteSha = remote.sha,
                            stagedFilePath = local.stagedFilePath,
                            gitMode = local.gitMode,
                        )
                    )
                }
                else -> {
                    modified.add(
                        DiffItem(
                            path = local.path,
                            status = DiffStatus.MODIFIED,
                            localSizeBytes = local.sizeBytes,
                            remoteSizeBytes = remote.size,
                            localSha = local.gitBlobSha,
                            remoteSha = remote.sha,
                            stagedFilePath = local.stagedFilePath,
                            gitMode = local.gitMode,
                        )
                    )
                }
            }
        }

        val deleted = if (mode == PushMode.MIRROR && !isEmptyRepo && !isTruncated) {
            remoteBlobsByPath.values
                .filter { it.path !in localPaths }
                .sortedBy { it.path }
                .map { remote ->
                    DiffItem(
                        path = remote.path,
                        status = DiffStatus.DELETED,
                        remoteSizeBytes = remote.size,
                        remoteSha = remote.sha,
                        gitMode = remote.mode,
                    )
                }
        } else {
            emptyList()
        }

        return DiffResult(
            added = added.sortedBy { it.path },
            modified = modified.sortedBy { it.path },
            unchanged = unchanged.sortedBy { it.path },
            deleted = deleted,
            isEmptyRepo = isEmptyRepo,
            isTruncated = isTruncated,
        )
    }
}
