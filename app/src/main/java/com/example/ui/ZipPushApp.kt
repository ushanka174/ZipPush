package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.BranchPickerScreen
import com.example.ui.screens.RepoPickerScreen
import com.example.ui.screens.WorkflowScreen
import kotlinx.serialization.Serializable

@Serializable
data object WorkflowRoute

@Serializable
data object RepoPickerRoute

@Serializable
data object BranchPickerRoute

@Composable
fun ZipPushApp(viewModel: ZipPushViewModel) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = WorkflowRoute,
    ) {
        composable<WorkflowRoute> {
            WorkflowScreen(
                uiState = uiState,
                onTokenChange = viewModel::onTokenInputChange,
                onConnect = viewModel::connectWithToken,
                onDisconnect = viewModel::disconnect,
                onOpenRepoPicker = { navController.navigate(RepoPickerRoute) },
                onOpenBranchPicker = { navController.navigate(BranchPickerRoute) },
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
    }
}
