package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GitHubApiClient
import com.example.data.PushRepository
import com.example.data.SourceReader
import com.example.data.TokenStore
import com.example.domain.DiffEngine
import com.example.domain.PathUtils
import com.example.model.DiffItem
import com.example.model.DiffResult
import com.example.model.GitHubBranch
import com.example.model.GitHubError
import com.example.model.GitHubRepo
import com.example.model.GitHubUser
import com.example.model.PushMode
import com.example.model.PushProgress
import com.example.model.PushResult
import com.example.model.RemoteBranchSnapshot
import com.example.model.SourceKind
import com.example.model.SourceScanResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ZipPushUiState(
    // 1. Auth & Repositories
    val tokenInput: String = "",
    val isConnecting: Boolean = false,
    val authError: String? = null,
    val user: GitHubUser? = null,
    val repos: List<GitHubRepo> = emptyList(),
    val isLoadingRepos: Boolean = false,
    val reposError: String? = null,
    val repoSearchQuery: String = "",
    val selectedRepo: GitHubRepo? = null,

    // 2. Branches
    val branches: List<GitHubBranch> = emptyList(),
    val isLoadingBranches: Boolean = false,
    val branchesError: String? = null,
    val branchSearchQuery: String = "",
    val selectedBranch: String? = null,
    val isCreatingBranch: Boolean = false,
    val createBranchError: String? = null,
    val isEmptyRepo: Boolean = false,

    // 3. Source
    val isScanningSource: Boolean = false,
    val sourceError: String? = null,
    val sourceResult: SourceScanResult? = null,
    val stripRootFolder: Boolean = true,

    // 4. Remote Tree & Diff
    val remoteSnapshot: RemoteBranchSnapshot? = null,
    val isFetchingTree: Boolean = false,
    val treeError: String? = null,
    val pushMode: PushMode = PushMode.OVERLAY,
    val diffResult: DiffResult? = null,
    val skippedPaths: Set<String> = emptySet(),

    // 5. Commit & Push
    val commitMessage: String = "",
    val commitMessageEditedManually: Boolean = false,
    val pushProgress: PushProgress = PushProgress.Idle,
    val pushError: String? = null,
    val conflictBranch: String? = null,
    val pushResult: PushResult? = null,
    val showMirrorConfirmDialog: Boolean = false,
) {
    val isConnected: Boolean get() = user != null
    val isPushing: Boolean get() = pushProgress !is PushProgress.Idle

    val filteredRepos: List<GitHubRepo>
        get() {
            val q = repoSearchQuery.trim()
            if (q.isEmpty()) return repos
            return repos.filter {
                it.fullName.contains(q, ignoreCase = true) ||
                    it.defaultBranch.contains(q, ignoreCase = true)
            }
        }

    val filteredBranches: List<GitHubBranch>
        get() {
            val q = branchSearchQuery.trim()
            if (q.isEmpty()) return branches
            return branches.filter { it.name.contains(q, ignoreCase = true) }
        }

    val selectedUploadItems: List<DiffItem>
        get() = diffResult?.let { diff ->
            (diff.added + diff.modified).filter { it.path !in skippedPaths }
        }.orEmpty()

    val selectedDeleteItems: List<DiffItem>
        get() = diffResult?.let { diff ->
            if (pushMode == PushMode.MIRROR && !diff.isTruncated && !diff.isEmptyRepo) {
                diff.deleted.filter { it.path !in skippedPaths }
            } else {
                emptyList()
            }
        }.orEmpty()

    val totalSelectedChangeCount: Int
        get() = selectedUploadItems.size + selectedDeleteItems.size

    val canPush: Boolean
        get() = isConnected &&
            selectedRepo != null &&
            selectedBranch != null &&
            sourceResult != null &&
            remoteSnapshot != null &&
            !isScanningSource &&
            !isFetchingTree &&
            !isPushing &&
            totalSelectedChangeCount > 0 &&
            commitMessage.isNotBlank()
}

class ZipPushViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val apiClient = GitHubApiClient()
    private val sourceReader = SourceReader(application)
    private val pushRepository = PushRepository(apiClient)

    private val _uiState = MutableStateFlow(ZipPushUiState())
    val uiState: StateFlow<ZipPushUiState> = _uiState.asStateFlow()

    private var activeToken: String? = null

    init {
        restoreSession()
    }

    private fun restoreSession() {
        val savedToken = tokenStore.getToken() ?: return
        val cachedLogin = tokenStore.getCachedUserLogin()
        activeToken = savedToken
        if (cachedLogin != null) {
            _uiState.update { it.copy(user = GitHubUser(login = cachedLogin), isConnecting = true) }
        } else {
            _uiState.update { it.copy(isConnecting = true) }
        }
        viewModelScope.launch {
            try {
                val user = apiClient.getAuthenticatedUser(savedToken)
                tokenStore.saveCachedUserLogin(user.login)
                _uiState.update { it.copy(user = user, isConnecting = false, authError = null) }
                loadRepositoriesInternal(savedToken)
            } catch (e: GitHubError.Unauthorized) {
                tokenStore.clearToken()
                activeToken = null
                _uiState.update {
                    it.copy(
                        user = null,
                        isConnecting = false,
                        authError = e.message,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        authError = if (cachedLogin == null) e.message ?: "Could not verify saved token." else null,
                        reposError = if (cachedLogin != null) e.message ?: "Could not reach GitHub." else null,
                    )
                }
            }
        }
    }

    fun onTokenInputChange(value: String) {
        _uiState.update { it.copy(tokenInput = value, authError = null) }
    }

    fun connectWithToken() {
        val token = _uiState.value.tokenInput.trim()
        if (token.isEmpty()) {
            _uiState.update { it.copy(authError = "Enter a GitHub Personal Access Token.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isConnecting = true, authError = null) }
            try {
                val user = apiClient.getAuthenticatedUser(token)
                tokenStore.saveToken(token)
                tokenStore.saveCachedUserLogin(user.login)
                activeToken = token
                _uiState.update {
                    it.copy(
                        user = user,
                        tokenInput = "",
                        isConnecting = false,
                        authError = null,
                    )
                }
                loadRepositoriesInternal(token)
                // If a shared zip arrived before connecting and we have a snapshot later, diff auto-runs
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        authError = e.message ?: "Token validation failed.",
                    )
                }
            }
        }
    }

    fun disconnect() {
        tokenStore.clearToken()
        activeToken = null
        _uiState.update { current ->
            // Preserve staged source if user is mid-workflow and reconnecting a token
            ZipPushUiState(
                sourceResult = current.sourceResult,
                stripRootFolder = current.stripRootFolder,
                pushMode = current.pushMode,
            )
        }
    }

    fun refreshRepositories() {
        val token = activeToken ?: return
        viewModelScope.launch { loadRepositoriesInternal(token) }
    }

    private suspend fun loadRepositoriesInternal(token: String) {
        _uiState.update { it.copy(isLoadingRepos = true, reposError = null) }
        try {
            val repos = apiClient.listRepositories(token)
            _uiState.update { it.copy(repos = repos, isLoadingRepos = false, reposError = null) }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isLoadingRepos = false,
                    reposError = e.message ?: "Failed to load repositories.",
                )
            }
        }
    }

    fun onRepoSearchChange(query: String) {
        _uiState.update { it.copy(repoSearchQuery = query) }
    }

    fun selectRepository(repo: GitHubRepo) {
        val defaultBranch = repo.defaultBranch.ifBlank { "main" }
        _uiState.update {
            it.copy(
                selectedRepo = repo,
                selectedBranch = defaultBranch,
                branches = emptyList(),
                branchesError = null,
                createBranchError = null,
                branchSearchQuery = "",
                remoteSnapshot = null,
                diffResult = null,
                skippedPaths = emptySet(),
                treeError = null,
                pushError = null,
                conflictBranch = null,
                pushResult = null,
                isEmptyRepo = false,
            )
        }
        val token = activeToken ?: return
        viewModelScope.launch {
            loadBranchesInternal(token, repo, preferredBranch = defaultBranch)
        }
    }

    fun refreshBranches() {
        val token = activeToken ?: return
        val repo = _uiState.value.selectedRepo ?: return
        val currentBranch = _uiState.value.selectedBranch ?: repo.defaultBranch
        viewModelScope.launch {
            loadBranchesInternal(token, repo, preferredBranch = currentBranch)
        }
    }

    private suspend fun loadBranchesInternal(token: String, repo: GitHubRepo, preferredBranch: String) {
        _uiState.update { it.copy(isLoadingBranches = true, branchesError = null) }
        try {
            val branches = apiClient.listBranches(token, repo.ownerLogin, repo.name)
            val chosenBranch = when {
                branches.any { it.name == preferredBranch } -> preferredBranch
                branches.any { it.name == repo.defaultBranch } -> repo.defaultBranch
                branches.isNotEmpty() -> branches.first().name
                else -> repo.defaultBranch.ifBlank { "main" }
            }
            _uiState.update {
                it.copy(
                    branches = branches,
                    selectedBranch = chosenBranch,
                    isEmptyRepo = branches.isEmpty(),
                    isLoadingBranches = false,
                    branchesError = null,
                )
            }
            fetchBranchSnapshotInternal(token, repo, chosenBranch)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isLoadingBranches = false,
                    branchesError = e.message ?: "Failed to load branches.",
                )
            }
        }
    }

    fun onBranchSearchChange(query: String) {
        _uiState.update { it.copy(branchSearchQuery = query) }
    }

    fun selectBranch(branchName: String) {
        val repo = _uiState.value.selectedRepo ?: return
        val token = activeToken ?: return
        _uiState.update {
            it.copy(
                selectedBranch = branchName,
                remoteSnapshot = null,
                diffResult = null,
                skippedPaths = emptySet(),
                treeError = null,
                pushError = null,
                conflictBranch = null,
                pushResult = null,
            )
        }
        viewModelScope.launch {
            fetchBranchSnapshotInternal(token, repo, branchName)
        }
    }

    fun createBranchFromCurrent(newBranchName: String, onCreated: () -> Unit) {
        val trimmed = newBranchName.trim()
        if (!PathUtils.isValidBranchName(trimmed)) {
            _uiState.update { it.copy(createBranchError = "Invalid branch name. Avoid spaces, .., or special chars.") }
            return
        }
        val token = activeToken ?: return
        val repo = _uiState.value.selectedRepo ?: return
        val sourceBranch = _uiState.value.selectedBranch
        val baseSha = _uiState.value.branches.firstOrNull { it.name == sourceBranch }?.commitSha
            ?: _uiState.value.remoteSnapshot?.commitSha

        if (baseSha == null) {
            // Empty repo: just target the new branch name for the initial commit
            _uiState.update {
                it.copy(
                    selectedBranch = trimmed,
                    createBranchError = null,
                    isCreatingBranch = false,
                )
            }
            viewModelScope.launch { fetchBranchSnapshotInternal(token, repo, trimmed) }
            onCreated()
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingBranch = true, createBranchError = null) }
            try {
                val created = apiClient.createBranch(
                    token = token,
                    owner = repo.ownerLogin,
                    repo = repo.name,
                    newBranchName = trimmed,
                    sourceCommitSha = baseSha,
                )
                _uiState.update { state ->
                    state.copy(
                        branches = (state.branches + created).sortedBy { it.name },
                        selectedBranch = created.name,
                        isCreatingBranch = false,
                        createBranchError = null,
                        pushError = null,
                        conflictBranch = null,
                        pushResult = null,
                    )
                }
                fetchBranchSnapshotInternal(token, repo, created.name)
                onCreated()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isCreatingBranch = false,
                        createBranchError = e.message ?: "Could not create branch.",
                    )
                }
            }
        }
    }

    fun clearCreateBranchError() {
        _uiState.update { it.copy(createBranchError = null) }
    }

    fun onZipSelected(uri: Uri, isShared: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningSource = true,
                    sourceError = null,
                    pushError = null,
                    pushResult = null,
                    conflictBranch = null,
                    skippedPaths = emptySet(),
                    commitMessageEditedManually = false,
                )
            }
            try {
                val result = sourceReader.readZipUri(
                    uri = uri,
                    sourceKind = if (isShared) SourceKind.SHARED_ZIP else SourceKind.ZIP,
                )
                _uiState.update {
                    it.copy(
                        isScanningSource = false,
                        sourceResult = result,
                        stripRootFolder = result.detectedRootFolder != null,
                        sourceError = null,
                    )
                }
                recomputeDiff()
                ensureRemoteSnapshotLoaded()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningSource = false,
                        sourceError = e.message ?: "Could not read zip archive.",
                    )
                }
            }
        }
    }

    fun onFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningSource = true,
                    sourceError = null,
                    pushError = null,
                    pushResult = null,
                    conflictBranch = null,
                    skippedPaths = emptySet(),
                    commitMessageEditedManually = false,
                )
            }
            try {
                val result = sourceReader.readFolderUri(treeUri)
                _uiState.update {
                    it.copy(
                        isScanningSource = false,
                        sourceResult = result,
                        stripRootFolder = result.detectedRootFolder != null,
                        sourceError = null,
                    )
                }
                recomputeDiff()
                ensureRemoteSnapshotLoaded()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningSource = false,
                        sourceError = e.message ?: "Could not read selected folder.",
                    )
                }
            }
        }
    }

    fun clearSource() {
        sourceReader.clearAllStaging()
        _uiState.update {
            it.copy(
                sourceResult = null,
                sourceError = null,
                diffResult = null,
                skippedPaths = emptySet(),
                commitMessage = "",
                commitMessageEditedManually = false,
                pushResult = null,
                pushError = null,
                conflictBranch = null,
            )
        }
    }

    fun onToggleStripRootFolder(strip: Boolean) {
        _uiState.update {
            it.copy(
                stripRootFolder = strip,
                skippedPaths = emptySet(),
                pushResult = null,
            )
        }
        recomputeDiff()
    }

    fun onPushModeSelected(mode: PushMode) {
        _uiState.update {
            it.copy(
                pushMode = mode,
                pushResult = null,
            )
        }
        recomputeDiff()
    }

    fun onToggleFileIncluded(path: String) {
        _uiState.update { state ->
            val updated = if (path in state.skippedPaths) {
                state.skippedPaths - path
            } else {
                state.skippedPaths + path
            }
            applyDefaultCommitMessage(state.copy(skippedPaths = updated))
        }
    }

    fun onSetPathsIncluded(paths: List<String>, include: Boolean) {
        _uiState.update { state ->
            val updated = if (include) {
                state.skippedPaths - paths.toSet()
            } else {
                state.skippedPaths + paths.toSet()
            }
            applyDefaultCommitMessage(state.copy(skippedPaths = updated))
        }
    }

    fun onCommitMessageChange(message: String) {
        _uiState.update {
            it.copy(
                commitMessage = message,
                commitMessageEditedManually = true,
            )
        }
    }

    fun refreshRemoteTree() {
        val token = activeToken ?: return
        val repo = _uiState.value.selectedRepo ?: return
        val branch = _uiState.value.selectedBranch ?: return
        viewModelScope.launch {
            fetchBranchSnapshotInternal(token, repo, branch)
        }
    }

    private fun ensureRemoteSnapshotLoaded() {
        val state = _uiState.value
        val token = activeToken ?: return
        val repo = state.selectedRepo ?: return
        val branch = state.selectedBranch ?: return
        if (state.remoteSnapshot == null && !state.isFetchingTree) {
            viewModelScope.launch {
                fetchBranchSnapshotInternal(token, repo, branch)
            }
        }
    }

    private suspend fun fetchBranchSnapshotInternal(
        token: String,
        repo: GitHubRepo,
        branch: String,
    ) {
        _uiState.update { it.copy(isFetchingTree = true, treeError = null, conflictBranch = null) }
        try {
            val snapshot = apiClient.fetchBranchSnapshot(token, repo.ownerLogin, repo.name, branch)
            _uiState.update {
                it.copy(
                    remoteSnapshot = snapshot,
                    isEmptyRepo = snapshot.isEmptyRepo,
                    isFetchingTree = false,
                    treeError = null,
                )
            }
            recomputeDiff()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isFetchingTree = false,
                    treeError = e.message ?: "Failed to fetch remote branch tree.",
                )
            }
        }
    }

    private fun recomputeDiff() {
        _uiState.update { state ->
            val source = state.sourceResult
            val snapshot = state.remoteSnapshot
            if (source == null || snapshot == null) {
                return@update state.copy(diffResult = null)
            }
            val resolvedLocal = PathUtils.resolveLocalFiles(
                rawFiles = source.rawFiles,
                detectedRootFolder = source.detectedRootFolder,
                stripRoot = state.stripRootFolder,
            )
            val diff = DiffEngine.computeDiff(
                localFiles = resolvedLocal,
                remoteTree = snapshot.entries,
                mode = state.pushMode,
                isEmptyRepo = snapshot.isEmptyRepo,
                isTruncated = snapshot.isTruncated,
            )
            val validPaths = diff.allItems.map { it.path }.toSet()
            val cleanedSkipped = state.skippedPaths.intersect(validPaths)
            applyDefaultCommitMessage(
                state.copy(
                    diffResult = diff,
                    skippedPaths = cleanedSkipped,
                )
            )
        }
    }

    private fun applyDefaultCommitMessage(state: ZipPushUiState): ZipPushUiState {
        if (state.commitMessageEditedManually) return state
        val count = state.totalSelectedChangeCount
        val msg = if (count > 0) "Update from zip ($count files)" else ""
        return state.copy(commitMessage = msg)
    }

    fun requestPush() {
        val state = _uiState.value
        if (!state.canPush) return
        if (state.pushMode == PushMode.MIRROR && state.selectedDeleteItems.isNotEmpty()) {
            _uiState.update { it.copy(showMirrorConfirmDialog = true) }
        } else {
            executePush()
        }
    }

    fun dismissMirrorConfirmDialog() {
        _uiState.update { it.copy(showMirrorConfirmDialog = false) }
    }

    fun confirmMirrorPush() {
        _uiState.update { it.copy(showMirrorConfirmDialog = false) }
        executePush()
    }

    private fun executePush() {
        val state = _uiState.value
        val token = activeToken ?: return
        val repo = state.selectedRepo ?: return
        val snapshot = state.remoteSnapshot ?: return
        val toUpload = state.selectedUploadItems
        val toDelete = state.selectedDeleteItems
        val message = state.commitMessage.trim().ifEmpty { "Update from zip (${toUpload.size + toDelete.size} files)" }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pushProgress = PushProgress.UploadingBlobs(0, toUpload.size, toUpload.firstOrNull()?.path),
                    pushError = null,
                    conflictBranch = null,
                    pushResult = null,
                )
            }
            try {
                val result = pushRepository.pushChanges(
                    token = token,
                    owner = repo.ownerLogin,
                    repo = repo.name,
                    snapshot = snapshot,
                    commitMessage = message,
                    filesToUpload = toUpload,
                    filesToDelete = toDelete,
                    onProgress = { progress ->
                        _uiState.update { it.copy(pushProgress = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        pushProgress = PushProgress.Idle,
                        pushResult = result,
                        pushError = null,
                        conflictBranch = null,
                        isEmptyRepo = false,
                        commitMessageEditedManually = false,
                    )
                }
                // Refresh snapshot so diff immediately reflects the new commit state
                fetchBranchSnapshotInternal(token, repo, snapshot.branchName)
            } catch (e: GitHubError.ConflictNonFastForward) {
                _uiState.update {
                    it.copy(
                        pushProgress = PushProgress.Idle,
                        conflictBranch = e.branchName,
                        pushError = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        pushProgress = PushProgress.Idle,
                        pushError = e.message ?: "Push failed.",
                    )
                }
            }
        }
    }

    fun dismissPushError() {
        _uiState.update { it.copy(pushError = null) }
    }

    fun onRefreshAfterConflict() {
        val token = activeToken ?: return
        val repo = _uiState.value.selectedRepo ?: return
        val branch = _uiState.value.conflictBranch ?: _uiState.value.selectedBranch ?: return
        viewModelScope.launch {
            fetchBranchSnapshotInternal(token, repo, branch)
        }
    }

    override fun onCleared() {
        super.onCleared()
        sourceReader.clearAllStaging()
    }
}
