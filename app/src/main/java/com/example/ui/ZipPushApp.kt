package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.BranchPickerScreen
import com.example.ui.screens.FileEditorScreen
import com.example.ui.screens.GitCliScreen
import com.example.ui.screens.RepoBrowserScreen
import com.example.ui.screens.RepoChangesScreen
import com.example.ui.screens.RepoPickerScreen
import com.example.ui.screens.WorkflowScreen
import kotlinx.serialization.Serializable

@Serializable
data object WorkflowRoute

@Serializable
data object RepoPickerRoute

@Serializable
data object BranchPickerRoute

@Serializable
data object RepoBrowserRoute

@Serializable
data object FileEditorRoute

@Serializable
data object RepoChangesRoute

@Serializable
data object GitCliRoute

@Composable
fun ZipPushApp(
    viewModel: ZipPushViewModel,
    repoEditorViewModel: RepoEditorViewModel,
    gitCliViewModel: GitCliViewModel,
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val editorState by repoEditorViewModel.uiState.collectAsStateWithLifecycle()
    val cliState by gitCliViewModel.uiState.collectAsStateWithLifecycle()

    val openRepoCli: () -> Unit = {
        val repo = uiState.selectedRepo
        val snapshot = uiState.remoteSnapshot
        if (repo != null && snapshot != null) {
            repoEditorViewModel.openOrSyncSession(repo, snapshot)
            gitCliViewModel.ensureBanner(repo.fullName, snapshot.branchName)
            navController.navigate(GitCliRoute)
        }
    }

    NavHost(
        navController = navController,
        startDestination = WorkflowRoute,
    ) {
        composable<WorkflowRoute> {
            val sameTargetEdits = if (
                editorState.repo?.id == uiState.selectedRepo?.id &&
                editorState.branchName == uiState.selectedBranch
            ) editorState.pendingChanges.size else 0

            WorkflowScreen(
                uiState = uiState,
                onTokenChange = viewModel::onTokenInputChange,
                onConnect = viewModel::connectWithToken,
                onDisconnect = viewModel::disconnect,
                onOpenRepoPicker = { navController.navigate(RepoPickerRoute) },
                onOpenBranchPicker = { navController.navigate(BranchPickerRoute) },
                onOpenRepoEditor = {
                    val repo = uiState.selectedRepo
                    val snapshot = uiState.remoteSnapshot
                    if (repo != null && snapshot != null) {
                        repoEditorViewModel.openOrSyncSession(repo, snapshot)
                        navController.navigate(RepoBrowserRoute)
                    }
                },
                onOpenCli = openRepoCli,
                stagedRepoEditCount = sameTargetEdits,
                onZipPicked = { uri -> viewModel.onZipSelected(uri, isShared = false) },
                onFolderPicked = viewModel::onFolderSelected,
                onClearSource = viewModel::clearSource,
                onToggleStripRoot = viewModel::onToggleStripRootFolder,
                onPushModeSelected = viewModel::onPushModeSelected,
                onToggleFileIncluded = viewModel::onToggleFileIncluded,
                onSetPathsIncluded = viewModel::onSetPathsIncluded,
                onRefreshTree = viewModel::refreshRemoteTree,
                onCommitMessageChange = viewModel::onCommitMessageChange,
                onRequestPush = viewModel::requestPush,
                onConfirmMirrorPush = viewModel::confirmMirrorPush,
                onDismissMirrorDialog = viewModel::dismissMirrorConfirmDialog,
                onRefreshAfterConflict = viewModel::onRefreshAfterConflict,
                onDismissPushError = viewModel::dismissPushError,
            )
        }

        composable<RepoPickerRoute> {
            RepoPickerScreen(
                uiState = uiState,
                onSearchChange = viewModel::onRepoSearchChange,
                onSelectRepo = { repo ->
                    viewModel.selectRepository(repo)
                    navController.popBackStack()
                },
                onRefresh = viewModel::refreshRepositories,
                onBack = { navController.popBackStack() },
            )
        }

        composable<BranchPickerRoute> {
            BranchPickerScreen(
                uiState = uiState,
                onSearchChange = viewModel::onBranchSearchChange,
                onSelectBranch = { branch ->
                    viewModel.selectBranch(branch)
                    navController.popBackStack()
                },
                onCreateBranch = { name ->
                    viewModel.createBranchFromCurrent(name) {
                        navController.popBackStack()
                    }
                },
                onClearCreateError = viewModel::clearCreateBranchError,
                onRefresh = viewModel::refreshBranches,
                onBack = { navController.popBackStack() },
            )
        }

        composable<RepoBrowserRoute> {
            RepoBrowserScreen(
                uiState = editorState,
                onNavigateFolder = repoEditorViewModel::navigateToFolder,
                onNavigateUpFolder = repoEditorViewModel::navigateUpFolder,
                onSearchChange = repoEditorViewModel::onSearchChange,
                onToggleSelect = repoEditorViewModel::toggleSelection,
                onSelectAllVisible = repoEditorViewModel::selectAllVisible,
                onClearSelection = repoEditorViewModel::clearSelection,
                onCreateFile = { name ->
                    repoEditorViewModel.createFile(name) { createdPath ->
                        repoEditorViewModel.openFileInEditor(createdPath)
                        navController.navigate(FileEditorRoute)
                    }
                },
                onCreateFolder = repoEditorViewModel::createFolder,
                onOpenFile = { path ->
                    repoEditorViewModel.openFileInEditor(path)
                    navController.navigate(FileEditorRoute)
                },
                onRenameFile = { oldPath, newPath ->
                    repoEditorViewModel.renameFile(oldPath, newPath)
                },
                onRenameFolder = { oldFolder, newFolder ->
                    repoEditorViewModel.renameFolder(oldFolder, newFolder)
                },
                onDeleteFile = repoEditorViewModel::deleteFile,
                onDeleteFolder = repoEditorViewModel::deleteFolder,
                onDeleteSelected = repoEditorViewModel::deleteSelected,
                onClearError = repoEditorViewModel::clearActionError,
                onOpenChanges = { navController.navigate(RepoChangesRoute) },
                onOpenCli = openRepoCli,
                onBack = { navController.popBackStack() },
            )
        }

        composable<FileEditorRoute> {
            FileEditorScreen(
                loadState = editorState.editorLoadState,
                actionError = editorState.actionError,
                onTextChange = repoEditorViewModel::onEditorTextChange,
                onSave = { repoEditorViewModel.saveEditorBuffer() },
                onRename = { oldPath, newPath ->
                    repoEditorViewModel.renameFile(oldPath, newPath)
                },
                onDelete = repoEditorViewModel::deleteFile,
                onRetry = repoEditorViewModel::openFileInEditor,
                onClearError = repoEditorViewModel::clearActionError,
                onBack = { navController.popBackStack() },
            )
        }

        composable<RepoChangesRoute> {
            RepoChangesScreen(
                uiState = editorState,
                onRevertChange = repoEditorViewModel::revertChange,
                onDiscardAll = repoEditorViewModel::discardAllChanges,
                onCommitMessageChange = repoEditorViewModel::onCommitMessageChange,
                onPush = {
                    repoEditorViewModel.pushEdits {
                        viewModel.refreshRemoteTree()
                    }
                },
                onRefreshAfterConflict = repoEditorViewModel::refreshSnapshotAfterConflict,
                onDismissError = repoEditorViewModel::dismissPushError,
                onBack = { navController.popBackStack() },
            )
        }

        composable<GitCliRoute> {
            GitCliScreen(
                cliState = cliState,
                editorState = editorState,
                onInputChange = gitCliViewModel::onInputChange,
                onRunCommand = { cmd ->
                    gitCliViewModel.runCommand(
                        rawInput = cmd,
                        repoEditor = repoEditorViewModel,
                        userLogin = uiState.user?.login,
                        onBranchSelectedOnMain = { branch ->
                            viewModel.selectBranch(branch)
                        },
                        onRefreshMainSnapshot = {
                            viewModel.refreshRemoteTree()
                        },
                    )
                },
                onHistoryUp = gitCliViewModel::historyUp,
                onHistoryDown = gitCliViewModel::historyDown,
                onClearOutput = gitCliViewModel::clearOutput,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
