package com.example.data

import com.example.model.DiffItem
import com.example.model.GitHubError
import com.example.model.PushProgress
import com.example.model.PushResult
import com.example.model.RemoteBranchSnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class PushRepository(
    private val apiClient: GitHubApiClient,
) {

    /**
     * Uploads only Added and Modified files as Git blobs (bounded concurrency = 5),
     * constructs a single Git tree (using `sha: null` for Mirror-mode deletions),
     * creates a commit on top of branch HEAD, and updates the branch ref in one atomic push.
     */
    suspend fun pushChanges(
        token: String,
        owner: String,
        repo: String,
        snapshot: RemoteBranchSnapshot,
        commitMessage: String,
        filesToUpload: List<DiffItem>,
        filesToDelete: List<DiffItem>,
        onProgress: (PushProgress) -> Unit,
    ): PushResult {
        val totalUploadCount = filesToUpload.size
        val completedCount = AtomicInteger(0)

        if (totalUploadCount > 0) {
            onProgress(PushProgress.UploadingBlobs(0, totalUploadCount, filesToUpload.firstOrNull()?.path))
        }

        val semaphore = Semaphore(BLOB_UPLOAD_CONCURRENCY)
        val uploadedTreeEntries = coroutineScope {
            filesToUpload.map { item ->
                async {
                    semaphore.withPermit {
                        val stagedPath = item.stagedFilePath
                            ?: throw GitHubError.Validation("Staged file missing for ${item.path}.")
                        val file = File(stagedPath)
                        if (!file.exists()) {
                            throw GitHubError.Validation("Staged file was cleaned up. Re-select your source.")
                        }
                        val remoteBlobSha = apiClient.createBlobFromFile(token, owner, repo, file)
                        val done = completedCount.incrementAndGet()
                        onProgress(PushProgress.UploadingBlobs(done, totalUploadCount, item.path))
                        TreeUpdateEntry(
                            path = item.path,
                            mode = item.gitMode,
                            sha = remoteBlobSha,
                        )
                    }
                }
            }.awaitAll()
        }

        val deletionTreeEntries = filesToDelete.map { item ->
            TreeUpdateEntry(
                path = item.path,
                mode = item.gitMode,
                sha = null,
            )
        }

        val allTreeEntries = uploadedTreeEntries + deletionTreeEntries
        if (allTreeEntries.isEmpty()) {
            throw GitHubError.Validation("No changes selected to push.")
        }

        onProgress(PushProgress.CreatingTree)
        val baseTreeSha = if (snapshot.isEmptyRepo) null else snapshot.baseTreeSha
        val newTreeSha = apiClient.createTree(
            token = token,
            owner = owner,
            repo = repo,
            baseTreeSha = baseTreeSha,
            entries = allTreeEntries,
        )

        onProgress(PushProgress.CreatingCommit)
        val parentCommitSha = if (snapshot.isEmptyRepo) null else snapshot.commitSha
        val commit = apiClient.createCommit(
            token = token,
            owner = owner,
            repo = repo,
            message = commitMessage.trim(),
            treeSha = newTreeSha,
            parentCommitSha = parentCommitSha,
        )

        onProgress(PushProgress.UpdatingRef)
        apiClient.updateBranchRef(
            token = token,
            owner = owner,
            repo = repo,
            branch = snapshot.branchName,
            newCommitSha = commit.sha,
            isNewInitialRef = snapshot.isEmptyRepo,
        )

        val commitUrl = commit.htmlUrl
            ?: "https://github.com/$owner/$repo/commit/${commit.sha}"

        return PushResult(
            commitSha = commit.sha,
            commitUrl = commitUrl,
            branchName = snapshot.branchName,
            filesUploaded = uploadedTreeEntries.size,
            filesDeleted = deletionTreeEntries.size,
        )
    }

    companion object {
        private const val BLOB_UPLOAD_CONCURRENCY = 5
    }
}
