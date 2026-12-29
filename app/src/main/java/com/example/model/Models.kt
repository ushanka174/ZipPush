package com.example.model

enum class PushMode {
    OVERLAY,
    MIRROR,
}

enum class DiffStatus {
    ADDED,
    MODIFIED,
    UNCHANGED,
    DELETED,
}

data class GitHubUser(
    val login: String,
    val name: String? = null,
    val avatarUrl: String? = null,
)

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val ownerLogin: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val updatedAt: String,
    val pushedAt: String? = null,
    val permissionsPush: Boolean = true,
)

data class GitHubBranch(
    val name: String,
    val commitSha: String,
    val isProtected: Boolean = false,
)

data class LocalFileEntry(
    val rawPath: String,
    val sizeBytes: Long,
    val gitBlobSha: String,
    val stagedFilePath: String? = null,
    val gitMode: String = "100644",
)

data class ResolvedLocalFile(
    val path: String,
    val sizeBytes: Long,
    val gitBlobSha: String,
    val stagedFilePath: String? = null,
    val gitMode: String = "100644",
)

enum class SourceKind {
    ZIP,
    FOLDER,
    SHARED_ZIP,
}

data class SourceScanResult(
    val sourceName: String,
    val sourceKind: SourceKind,
    val rawFiles: List<LocalFileEntry>,
    val ignoredPaths: List<String>,
    val detectedRootFolder: String?,
    val totalSizeBytes: Long,
    val stagingDirPath: String? = null,
)

data class RemoteTreeEntry(
    val path: String,
    val sha: String,
    val mode: String = "100644",
    val type: String = "blob",
    val size: Long? = null,
)

data class RemoteBranchSnapshot(
    val branchName: String,
    val commitSha: String?,
    val baseTreeSha: String?,
    val entries: List<RemoteTreeEntry>,
    val isEmptyRepo: Boolean,
    val isTruncated: Boolean,
)

data class DiffItem(
    val path: String,
    val status: DiffStatus,
    val localSizeBytes: Long? = null,
    val remoteSizeBytes: Long? = null,
    val localSha: String? = null,
    val remoteSha: String? = null,
    val stagedFilePath: String? = null,
    val gitMode: String = "100644",
)

data class DiffResult(
    val added: List<DiffItem>,
    val modified: List<DiffItem>,
    val unchanged: List<DiffItem>,
    val deleted: List<DiffItem>,
    val isEmptyRepo: Boolean = false,
    val isTruncated: Boolean = false,
) {
    val allItems: List<DiffItem>
        get() = added + modified + unchanged + deleted

    val hasAnyPotentialChanges: Boolean
        get() = added.isNotEmpty() || modified.isNotEmpty() || deleted.isNotEmpty()
}

sealed interface PushProgress {
    data object Idle : PushProgress
    data class UploadingBlobs(val uploaded: Int, val total: Int, val currentFile: String?) : PushProgress
    data object CreatingTree : PushProgress
    data object CreatingCommit : PushProgress
    data object UpdatingRef : PushProgress
}

data class PushResult(
    val commitSha: String,
    val commitUrl: String,
    val branchName: String,
    val filesUploaded: Int,
    val filesDeleted: Int,
)

sealed class GitHubError(override val message: String) : Exception(message) {
    data class Unauthorized(val detail: String = "Invalid or expired token.") : GitHubError(detail)
    data class Forbidden(val detail: String = "Token lacks permission for this repository.") : GitHubError(detail)
    data class RateLimited(val resetEpochSeconds: Long?) : GitHubError(
        if (resetEpochSeconds != null) {
            "GitHub API rate limit reached. Try again after reset."
        } else {
            "GitHub API rate limit reached. Wait a moment and retry."
        }
    )
    data class NotFound(val detail: String = "Repository or branch not found.") : GitHubError(detail)
    data class EmptyRepo(val detail: String = "Repository is empty.") : GitHubError(detail)
    data class ConflictNonFastForward(val branchName: String) : GitHubError(
        "Branch '$branchName' has new commits on GitHub (non-fast-forward conflict)."
    )
    data class Network(val detail: String = "Network error. Check your connection.") : GitHubError(detail)
    data class Validation(val detail: String) : GitHubError(detail)
    data class HttpError(val code: Int, val detail: String) : GitHubError("GitHub API error ($code): $detail")
}
