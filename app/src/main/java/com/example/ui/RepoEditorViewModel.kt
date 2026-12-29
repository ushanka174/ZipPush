package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GitHubApiClient
import com.example.data.PushRepository
import com.example.data.TokenStore
import com.example.domain.PathUtils
import com.example.domain.RepoTreeState
import com.example.model.BrowserNode
import com.example.model.FileEditorLoadState
import com.example.model.GitHubError
import com.example.model.GitHubRepo
import com.example.model.PushProgress
import com.example.model.PushResult
import com.example.model.RemoteBranchSnapshot
import com.example.model.RepoChangeItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RepoEditorUiState(
    val repo: GitHubRepo? = null,
    val branchName: String? = null,
    val snapshot: RemoteBranchSnapshot? = null,
    val treeState: RepoTreeState = RepoTreeState(emptyMap(), emptyMap()),
    val currentFolder: String = "",
    val searchQuery: String = "",
    val selectedPaths: Set<String> = emptySet(),
    val actionError: String? = null,

    // Cached changes & derived browser list
    val pendingChanges: List<RepoChangeItem> = emptyList(),
    val browserNodes: List<BrowserNode> = emptyList(),

    // Text editor state
    val editorLoadState: FileEditorLoadState = FileEditorLoadState.Idle,

    // Review & Push state
    val commitMessage: String = "",
    val commitMessageEditedManually: Boolean = false,
    val pushProgress: PushProgress = PushProgress.Idle,
    val pushError: String? = null,
    val conflictBranch: String? = null,
    val pushResult: PushResult? = null,
    val isRefreshing: Boolean = false,
) {
    val isPushing: Boolean get() = pushProgress !is PushProgress.Idle
    val isSelectionMode: Boolean get() = selectedPaths.isNotEmpty()
    val hasPendingChanges: Boolean get() = pendingChanges.isNotEmpty()
    val canPush: Boolean get() = hasPendingChanges && !isPushing && !isRefreshing && commitMessage.isNotBlank()

    val breadcrumbs: List<Pair<String, String>>
        get() {
            val crumbs = mutableListOf<Pair<String, String>>()
            crumbs.add("/" to "")
            if (currentFolder.isEmpty()) return crumbs
            val parts = currentFolder.split('/')
            val builder = StringBuilder()
            for (part in parts) {
                if (builder.isNotEmpty()) builder.append('/')
                builder.append(part)
                crumbs.add(part to builder.toString())
            }
            return crumbs
        }
}

class RepoEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val apiClient = GitHubApiClient()
    private val pushRepository = PushRepository(apiClient)

    private val _uiState = MutableStateFlow(RepoEditorUiState())
    val uiState: StateFlow<RepoEditorUiState> = _uiState.asStateFlow()

    fun openOrSyncSession(repo: GitHubRepo, snapshot: RemoteBranchSnapshot) {
        val current = _uiState.value
        val sameTarget = current.repo?.id == repo.id &&
            current.branchName == snapshot.branchName &&
            current.snapshot?.commitSha == snapshot.commitSha

        if (sameTarget && current.hasPendingChanges) {
            // Preserve user's staged edits on return
            return
        }
        if (sameTarget && current.snapshot != null) {
            return
        }

        val initialTree = RepoTreeState.fromRemoteEntries(snapshot.entries)
        val initialNodes = initialTree.listFolder("")
        _uiState.value = RepoEditorUiState(
            repo = repo,
            branchName = snapshot.branchName,
            snapshot = snapshot,
            treeState = initialTree,
            browserNodes = initialNodes,
        )
    }

    fun navigateToFolder(folderPath: String) {
        _uiState.update { state ->
            val nodes = state.treeState.listFolder(folderPath, state.searchQuery)
            state.copy(
                currentFolder = folderPath,
                selectedPaths = emptySet(),
                browserNodes = nodes,
                actionError = null,
            )
        }
    }

    fun navigateUpFolder(): Boolean {
        val current = _uiState.value.currentFolder
        if (current.isEmpty()) return false
        val parent = current.substringBeforeLast('/', "")
        navigateToFolder(parent)
        return true
    }

    fun onSearchChange(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                browserNodes = state.treeState.listFolder(state.currentFolder, query),
            )
        }
    }

    fun toggleSelection(path: String) {
        _uiState.update { state ->
            val updated = if (path in state.selectedPaths) {
                state.selectedPaths - path
            } else {
                state.selectedPaths + path
            }
            state.copy(selectedPaths = updated)
        }
    }

    fun selectAllVisible() {
        _uiState.update { state ->
            val allVisible = state.browserNodes.map { it.fullPath }.toSet()
            val updated = if (state.selectedPaths.containsAll(allVisible)) {
                emptySet()
            } else {
                allVisible
            }
            state.copy(selectedPaths = updated)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun createFile(nameOrRelativePath: String, onCreated: (String) -> Unit) {
        val state = _uiState.value
        val combined = joinWithCurrentFolder(state.currentFolder, nameOrRelativePath)
        val result = state.treeState.createFile(combined, ByteArray(0))
        result.fold(
            onSuccess = { (nextTree, createdPath) ->
                applyTreeUpdate(nextTree)
                onCreated(createdPath)
            },
            onFailure = { err ->
                _uiState.update { it.copy(actionError = err.message ?: "Invalid file path.") }
            },
        )
    }

    fun stageFileBytes(fullRepoPath: String, bytes: ByteArray): Result<String> {
        val state = _uiState.value
        val result = if (fullRepoPath in state.treeState.files) {
            state.treeState.saveFileContent(fullRepoPath, bytes).map { it to fullRepoPath }
        } else {
            state.treeState.createFile(fullRepoPath, bytes)
        }
        return result.map { (nextTree, path) ->
            applyTreeUpdate(nextTree)
            path
        }
    }

    fun createFolder(nameOrRelativePath: String) {
        val state = _uiState.value
        val combined = joinWithCurrentFolder(state.currentFolder, nameOrRelativePath)
        val result = state.treeState.createFolder(combined)
        result.fold(
            onSuccess = { (nextTree, createdFolder) ->
                applyTreeUpdate(nextTree, navigateTo = createdFolder)
            },
            onFailure = { err ->
                _uiState.update { it.copy(actionError = err.message ?: "Invalid folder name.") }
            },
        )
    }

    fun renameFile(oldPath: String, newNameOrPath: String): String? {
        val state = _uiState.value
        val parent = oldPath.substringBeforeLast('/', "")
        val target = if (newNameOrPath.contains('/')) {
            newNameOrPath.trim()
        } else {
            joinWithCurrentFolder(parent, newNameOrPath)
        }
        val result = state.treeState.renameFile(oldPath, target)
        return result.fold(
            onSuccess = { (nextTree, renamedPath) ->
                applyTreeUpdate(nextTree)
                // If editor is currently showing this file, update its path cleanly
                _uiState.update { cur ->
                    val ed = cur.editorLoadState
                    when (ed) {
                        is FileEditorLoadState.TextReady -> if (ed.path == oldPath) {
                            cur.copy(editorLoadState = ed.copy(path = renamedPath))
                        } else cur
                        is FileEditorLoadState.BinaryOrTooLarge -> if (ed.path == oldPath) {
                            cur.copy(editorLoadState = ed.copy(path = renamedPath))
                        } else cur
                        else -> cur
                    }
                }
                renamedPath
            },
            onFailure = { err ->
                _uiState.update { it.copy(actionError = err.message ?: "Rename failed.") }
                null
            },
        )
    }

    fun renameFolder(oldFolder: String, newNameOrPath: String): Boolean {
        val state = _uiState.value
        val parent = oldFolder.substringBeforeLast('/', "")
        val target = if (newNameOrPath.contains('/')) {
            newNameOrPath.trim()
        } else {
            joinWithCurrentFolder(parent, newNameOrPath)
        }
        val result = state.treeState.renameFolder(oldFolder, target)
        return result.fold(
            onSuccess = { (nextTree, newFolder) ->
                val curFolder = state.currentFolder
                val adjustedFolder = when {
                    curFolder == oldFolder -> newFolder
                    curFolder.startsWith("$oldFolder/") -> newFolder + curFolder.removePrefix(oldFolder)
                    else -> curFolder
                }
                applyTreeUpdate(nextTree, navigateTo = adjustedFolder)
                true
            },
            onFailure = { err ->
                _uiState.update { it.copy(actionError = err.message ?: "Folder rename failed.") }
                false
            },
        )
    }

    fun deleteFile(path: String) {
        val nextTree = _uiState.value.treeState.deleteFile(path)
        applyTreeUpdate(nextTree)
    }

    fun deleteFolder(folderPath: String) {
        val cur = _uiState.value.currentFolder
        val nextFolder = if (cur == folderPath || cur.startsWith("$folderPath/")) {
            folderPath.substringBeforeLast('/', "")
        } else cur
        val nextTree = _uiState.value.treeState.deleteFolder(folderPath)
        applyTreeUpdate(nextTree, navigateTo = nextFolder)
    }

    fun deleteSelected() {
        val selected = _uiState.value.selectedPaths
        if (selected.isEmpty()) return
        val nextTree = _uiState.value.treeState.deleteMultiple(selected)
        applyTreeUpdate(nextTree)
    }

    fun revertChange(item: RepoChangeItem) {
        val nextTree = _uiState.value.treeState.revertChange(item)
        applyTreeUpdate(nextTree)
    }

    fun discardAllChanges() {
        val snapshot = _uiState.value.snapshot ?: return
        val fresh = RepoTreeState.fromRemoteEntries(snapshot.entries)
        _uiState.update {
            it.copy(
                treeState = fresh,
                browserNodes = fresh.listFolder(it.currentFolder, it.searchQuery),
                pendingChanges = emptyList(),
                selectedPaths = emptySet(),
                commitMessage = "",
                commitMessageEditedManually = false,
                pushError = null,
                conflictBranch = null,
                actionError = null,
            )
        }
    }

    fun clearActionError() {
        _uiState.update { it.copy(actionError = null) }
    }

    fun openFileInEditor(path: String) {
        val state = _uiState.value
        val vFile = state.treeState.files[path] ?: run {
            _uiState.update {
                it.copy(editorLoadState = FileEditorLoadState.Error(path, "File not found."))
            }
            return
        }

        // If already created or edited locally, open straight from memory
        val localBytes = vFile.editedBytes
        if (localBytes != null) {
            setEditorFromBytes(path, localBytes)
            return
        }

        val size = vFile.sizeBytes
        if (size != null && size > RepoTreeState.MAX_EDITABLE_TEXT_BYTES) {
            _uiState.update {
                it.copy(
                    editorLoadState = FileEditorLoadState.BinaryOrTooLarge(
                        path = path,
                        reason = "File exceeds ${PathUtils.formatBytes(RepoTreeState.MAX_EDITABLE_TEXT_BYTES)} text editor limit. You can still rename or delete it.",
                        sizeBytes = size,
                    )
                )
            }
            return
        }

        val sha = vFile.originSha ?: run {
            setEditorFromBytes(path, ByteArray(0))
            return
        }
        val token = tokenStore.getToken() ?: run {
            _uiState.update {
                it.copy(editorLoadState = FileEditorLoadState.Error(path, "GitHub token missing."))
            }
            return
        }
        val repo = state.repo ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(editorLoadState = FileEditorLoadState.Loading) }
            try {
                val bytes = apiClient.fetchBlobBytes(
                    token = token,
                    owner = repo.ownerLogin,
                    repo = repo.name,
                    blobSha = sha,
                    maxBytes = RepoTreeState.MAX_EDITABLE_TEXT_BYTES,
                )
                setEditorFromBytes(path, bytes)
            } catch (e: GitHubError.Validation) {
                _uiState.update {
                    it.copy(
                        editorLoadState = FileEditorLoadState.BinaryOrTooLarge(
                            path = path,
                            reason = e.message,
                            sizeBytes = size,
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        editorLoadState = FileEditorLoadState.Error(
                            path = path,
                            message = e.message ?: "Failed to load file contents.",
                        )
                    )
                }
            }
        }
    }

    private fun setEditorFromBytes(path: String, bytes: ByteArray) {
        if (RepoTreeState.isLikelyBinary(bytes)) {
            _uiState.update {
                it.copy(
                    editorLoadState = FileEditorLoadState.BinaryOrTooLarge(
                        path = path,
                        reason = "Binary file detected. Rename or delete is supported; text editing is disabled to prevent corruption.",
                        sizeBytes = bytes.size.toLong(),
                    )
                )
            }
            return
        }
        val text = bytes.toString(Charsets.UTF_8)
        _uiState.update {
            it.copy(
                editorLoadState = FileEditorLoadState.TextReady(
                    path = path,
                    originalText = text,
                    draftText = text,
                    byteCount = bytes.size.toLong(),
                )
            )
        }
    }

    fun onEditorTextChange(newText: String) {
        _uiState.update { state ->
            val current = state.editorLoadState
            if (current is FileEditorLoadState.TextReady) {
                state.copy(
                    editorLoadState = current.copy(
                        draftText = newText,
                        byteCount = newText.toByteArray(Charsets.UTF_8).size.toLong(),
                    )
                )
            } else state
        }
    }

    fun saveEditorBuffer(): Boolean {
        val state = _uiState.value
        val ed = state.editorLoadState as? FileEditorLoadState.TextReady ?: return false
        val bytes = ed.draftText.toByteArray(Charsets.UTF_8)
        val result = state.treeState.saveFileContent(ed.path, bytes)
        return result.fold(
            onSuccess = { nextTree ->
                applyTreeUpdate(nextTree)
                _uiState.update {
                    it.copy(
                        editorLoadState = ed.copy(
                            originalText = ed.draftText,
                            byteCount = bytes.size.toLong(),
                        )
                    )
                }
                true
            },
            onFailure = { err ->
                _uiState.update { it.copy(actionError = err.message ?: "Failed to stage file.") }
                false
            },
        )
    }

    fun onCommitMessageChange(value: String) {
        _uiState.update {
            it.copy(commitMessage = value, commitMessageEditedManually = true)
        }
    }

    fun pushEdits(onPushSucceeded: () -> Unit) {
        val state = _uiState.value
        val token = tokenStore.getToken() ?: run {
            _uiState.update { it.copy(pushError = "GitHub token missing. Reconnect on main screen.") }
            return
        }
        val repo = state.repo ?: return
        val snapshot = state.snapshot ?: return
        val changes = state.pendingChanges
        if (changes.isEmpty()) return

        val message = state.commitMessage.trim()
            .ifEmpty { state.treeState.defaultCommitMessage(changes) }

        viewModelScope.launch {
            val uploadTotal = changes.count { it.uploadBytes != null }
            _uiState.update {
                it.copy(
                    pushProgress = PushProgress.UploadingBlobs(0, uploadTotal, null),
                    pushError = null,
                    conflictBranch = null,
                    pushResult = null,
                )
            }
            try {
                val result = pushRepository.pushRepoEdits(
                    token = token,
                    owner = repo.ownerLogin,
                    repo = repo.name,
                    snapshot = snapshot,
                    commitMessage = message,
                    changes = changes,
                    onProgress = { progress ->
                        _uiState.update { it.copy(pushProgress = progress) }
                    },
                )
                // Reload remote snapshot so editor reflects the new commit cleanly
                val freshSnapshot = try {
                    apiClient.fetchBranchSnapshot(token, repo.ownerLogin, repo.name, snapshot.branchName)
                } catch (_: Exception) {
                    null
                }
                _uiState.update { cur ->
                    val nextSnapshot = freshSnapshot ?: cur.snapshot
                    val nextTree = if (freshSnapshot != null) {
                        RepoTreeState.fromRemoteEntries(freshSnapshot.entries)
                    } else {
                        cur.treeState
                    }
                    cur.copy(
                        snapshot = nextSnapshot,
                        treeState = nextTree,
                        browserNodes = nextTree.listFolder(cur.currentFolder, cur.searchQuery),
                        pendingChanges = if (freshSnapshot != null) emptyList() else cur.pendingChanges,
                        selectedPaths = emptySet(),
                        commitMessage = "",
                        commitMessageEditedManually = false,
                        pushProgress = PushProgress.Idle,
                        pushResult = result,
                        pushError = null,
                        conflictBranch = null,
                    )
                }
                onPushSucceeded()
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

    fun refreshSnapshotAfterConflict() {
        val state = _uiState.value
        val token = tokenStore.getToken() ?: return
        val repo = state.repo ?: return
        val branch = state.branchName ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, pushError = null) }
            try {
                val fresh = apiClient.fetchBranchSnapshot(token, repo.ownerLogin, repo.name, branch)
                val freshTree = RepoTreeState.fromRemoteEntries(fresh.entries)
                _uiState.update {
                    it.copy(
                        snapshot = fresh,
                        treeState = freshTree,
                        browserNodes = freshTree.listFolder(it.currentFolder, it.searchQuery),
                        pendingChanges = emptyList(),
                        selectedPaths = emptySet(),
                        commitMessage = "",
                        commitMessageEditedManually = false,
                        conflictBranch = null,
                        isRefreshing = false,
                        actionError = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        pushError = e.message ?: "Failed to refresh remote branch.",
                    )
                }
            }
        }
    }

    fun dismissPushError() {
        _uiState.update { it.copy(pushError = null) }
    }

    private fun applyTreeUpdate(nextTree: RepoTreeState, navigateTo: String? = null) {
        _uiState.update { state ->
            val targetFolder = navigateTo ?: state.currentFolder
            val changes = nextTree.computeChanges()
            val message = if (state.commitMessageEditedManually && changes.isNotEmpty()) {
                state.commitMessage
            } else {
                nextTree.defaultCommitMessage(changes)
            }
            state.copy(
                treeState = nextTree,
                currentFolder = targetFolder,
                browserNodes = nextTree.listFolder(targetFolder, state.searchQuery),
                pendingChanges = changes,
                selectedPaths = state.selectedPaths.filterTo(linkedSetOf()) { path ->
                    path in nextTree.files || nextTree.hasFolder(path)
                },
                commitMessage = message,
                commitMessageEditedManually = if (changes.isEmpty()) false else state.commitMessageEditedManually,
                actionError = null,
                pushResult = if (changes.isNotEmpty()) null else state.pushResult,
            )
        }
    }

    private fun joinWithCurrentFolder(currentFolder: String, nameOrRelative: String): String {
        val trimmed = nameOrRelative.trim().removePrefix("/")
        return if (currentFolder.isEmpty()) trimmed else "$currentFolder/$trimmed"
    }
}
