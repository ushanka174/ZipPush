package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PathUtils
import com.example.model.PushMode
import com.example.model.PushProgress
import com.example.ui.ZipPushUiState
import com.example.ui.components.BannerTone
import com.example.ui.components.BranchSection
import com.example.ui.components.ConnectSection
import com.example.ui.components.DiffPreviewList
import com.example.ui.components.Hairline
import com.example.ui.components.OutlinedUtilityButton
import com.example.ui.components.PushModeSegmentedToggle
import com.example.ui.components.RefreshTreeIconButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.SourceSection
import com.example.ui.components.UtilityBanner
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.HairlineStrong
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.MonoMetaStyle
import com.example.ui.theme.MonoPathStyle
import com.example.ui.theme.PushAccent
import com.example.ui.theme.PushAccentDisabledBg
import com.example.ui.theme.PushAccentDisabledInk
import com.example.ui.theme.PushAccentOn
import com.example.ui.theme.StatusDeletedInk
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.VoidBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowScreen(
    uiState: ZipPushUiState,
    onTokenChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenRepoPicker: () -> Unit,
    onOpenBranchPicker: () -> Unit,
    onOpenRepoEditor: () -> Unit,
    onOpenCli: () -> Unit,
    stagedRepoEditCount: Int,
    onZipPicked: (Uri) -> Unit,
    onFolderPicked: (Uri) -> Unit,
    onClearSource: () -> Unit,
    onToggleStripRoot: (Boolean) -> Unit,
    onPushModeSelected: (PushMode) -> Unit,
    onToggleFileIncluded: (String) -> Unit,
    onSetPathsIncluded: (List<String>, Boolean) -> Unit,
    onRefreshTree: () -> Unit,
    onCommitMessageChange: (String) -> Unit,
    onRequestPush: () -> Unit,
    onConfirmMirrorPush: () -> Unit,
    onDismissMirrorDialog: () -> Unit,
    onRefreshAfterConflict: () -> Unit,
    onDismissPushError: () -> Unit,
) {
    val context = LocalContext.current

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onZipPicked(uri)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) onFolderPicked(uri)
    }

    if (uiState.showMirrorConfirmDialog) {
        AlertDialog(
            onDismissRequest = onDismissMirrorDialog,
            containerColor = SurfaceElevated,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = {
                Text(
                    text = stringResource(R.string.confirm_mirror_title),
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.confirm_mirror_body,
                        uiState.selectedDeleteItems.size,
                        uiState.selectedRepo?.fullName.orEmpty(),
                        uiState.selectedBranch.orEmpty(),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmMirrorPush,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_mirror_push_button"),
                ) {
                    Text(
                        text = stringResource(R.string.confirm_mirror_proceed),
                        color = StatusDeletedInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissMirrorDialog,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.confirm_cancel),
                        color = InkSecondary,
                    )
                }
            },
        )
    }

    Scaffold(
        containerColor = VoidBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(VoidBg)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = VoidBg,
                        titleContentColor = InkPrimary,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "GIT DATA API",
                                style = MonoMetaStyle.copy(color = InkTertiary),
                            )
                        }
                    },
                    actions = {
                        Text(
                            text = uiState.user?.let { "@${it.login}" }
                                ?: stringResource(R.string.status_not_connected),
                            style = MonoMetaStyle.copy(
                                color = if (uiState.isConnected) InkSecondary else InkTertiary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    },
                )
                Hairline()
            }
        },
        bottomBar = {
            PushFooterBar(
                uiState = uiState,
                onPushClick = onRequestPush,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // 1. Connect GitHub
                ConnectSection(
                    uiState = uiState,
                    onTokenChange = onTokenChange,
                    onConnect = onConnect,
                    onDisconnect = onDisconnect,
                    onOpenRepoPicker = onOpenRepoPicker,
                )
                Hairline()

                // 2. Target Branch
                BranchSection(
                    uiState = uiState,
                    onOpenBranchPicker = onOpenBranchPicker,
                    onOpenRepoEditor = onOpenRepoEditor,
                    onOpenCli = onOpenCli,
                    stagedRepoEditCount = stagedRepoEditCount,
                )
                Hairline()

                // 3. Source (.zip or Folder)
                SourceSection(
                    uiState = uiState,
                    onPickZip = {
                        zipPickerLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream",
                            )
                        )
                    },
                    onPickFolder = { folderPickerLauncher.launch(null) },
                    onClearSource = onClearSource,
                    onToggleStripRoot = onToggleStripRoot,
                )
                Hairline()

                // 4. Diff Preview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SectionHeader(
                        title = stringResource(R.string.section_diff),
                        trailing = {
                            if (uiState.isConnected && uiState.selectedRepo != null && uiState.selectedBranch != null) {
                                RefreshTreeIconButton(
                                    enabled = !uiState.isFetchingTree && !uiState.isPushing,
                                    onClick = onRefreshTree,
                                )
                            }
                        },
                    )

                    PushModeSegmentedToggle(
                        mode = uiState.pushMode,
                        onSelect = onPushModeSelected,
                        overlayLabel = stringResource(R.string.diff_mode_overlay),
                        mirrorLabel = stringResource(R.string.diff_mode_mirror),
                    )

                    if (uiState.pushMode == PushMode.MIRROR) {
                        UtilityBanner(
                            tone = BannerTone.WARNING,
                            message = stringResource(R.string.diff_mirror_warning),
                        )
                    }

                    when {
                        uiState.isFetchingTree -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.diff_computing),
                                    style = MaterialTheme.typography.bodySmall.copy(color = InkSecondary),
                                )
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = InkPrimary,
                                    trackColor = HairlineDivider,
                                )
                            }
                        }

                        uiState.treeError != null -> {
                            UtilityBanner(
                                tone = BannerTone.ERROR,
                                message = uiState.treeError,
                                action = {
                                    TextButton(
                                        onClick = onRefreshTree,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_retry),
                                            color = InkPrimary,
                                        )
                                    }
                                },
                            )
                        }

                        uiState.diffResult != null -> {
                            DiffPreviewList(
                                diff = uiState.diffResult,
                                pushMode = uiState.pushMode,
                                skippedPaths = uiState.skippedPaths,
                                onToggleFile = onToggleFileIncluded,
                                onSetPathsIncluded = onSetPathsIncluded,
                            )
                        }

                        else -> {
                            Text(
                                text = stringResource(R.string.diff_locked_hint),
                                style = MaterialTheme.typography.bodySmall.copy(color = InkTertiary),
                            )
                        }
                    }
                }
                Hairline()

                // 5. Commit & Push Status
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SectionHeader(title = stringResource(R.string.section_push))

                    OutlinedTextField(
                        value = uiState.commitMessage,
                        onValueChange = onCommitMessageChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("commit_message_input"),
                        label = { Text(stringResource(R.string.commit_message_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(
                                    R.string.commit_message_default,
                                    uiState.totalSelectedChangeCount,
                                ),
                                style = MonoPathStyle.copy(color = InkTertiary),
                            )
                        },
                        enabled = !uiState.isPushing,
                        maxLines = 3,
                        textStyle = MonoPathStyle.copy(color = InkPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput,
                            focusedBorderColor = HairlineStrong,
                            unfocusedBorderColor = HairlineDivider,
                            focusedLabelColor = InkSecondary,
                            unfocusedLabelColor = InkTertiary,
                            cursorColor = InkPrimary,
                        ),
                    )

                    if (uiState.conflictBranch != null) {
                        UtilityBanner(
                            tone = BannerTone.WARNING,
                            title = stringResource(R.string.push_conflict_title),
                            message = stringResource(R.string.push_conflict_body, uiState.conflictBranch),
                            action = {
                                OutlinedUtilityButton(
                                    label = stringResource(R.string.push_conflict_action),
                                    onClick = onRefreshAfterConflict,
                                    modifier = Modifier.testTag("conflict_refresh_button"),
                                )
                            },
                        )
                    }

                    if (uiState.pushError != null) {
                        UtilityBanner(
                            tone = BannerTone.ERROR,
                            message = uiState.pushError,
                            action = {
                                TextButton(
                                    onClick = onDismissPushError,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_dismiss),
                                        color = InkSecondary,
                                    )
                                }
                            },
                        )
                    }

                    val result = uiState.pushResult
                    if (result != null) {
                        UtilityBanner(
                            tone = BannerTone.SUCCESS,
                            title = stringResource(R.string.push_success_title, result.branchName),
                            message = buildString {
                                append(result.commitSha.take(7))
                                append(" · ")
                                append("${result.filesUploaded} uploaded")
                                if (result.filesDeleted > 0) {
                                    append(" · ${result.filesDeleted} deleted")
                                }
                            },
                            action = {
                                OutlinedUtilityButton(
                                    label = stringResource(R.string.push_success_open),
                                    onClick = {
                                        if (PathUtils.isSafeGitHubHttpsUrl(result.commitUrl)) {
                                            try {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(result.commitUrl))
                                                )
                                            } catch (_: Exception) {
                                                Toast.makeText(
                                                    context,
                                                    R.string.error_cannot_open_browser,
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_commit_button"),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                            contentDescription = stringResource(R.string.cd_open_github),
                                            tint = InkPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PushFooterBar(
    uiState: ZipPushUiState,
    onPushClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceElevated)
            .navigationBarsPadding(),
    ) {
        Hairline()
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (val progress = uiState.pushProgress) {
                    is PushProgress.Idle -> Unit
                    is PushProgress.UploadingBlobs -> {
                        val fraction = if (progress.total > 0) {
                            progress.uploaded.toFloat() / progress.total.toFloat()
                        } else 1f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.push_uploading_progress,
                                    progress.uploaded,
                                    progress.total,
                                ),
                                style = MonoMetaStyle.copy(color = InkPrimary),
                            )
                            Text(
                                text = "${(fraction * 100).toInt()}%",
                                style = MonoMetaStyle.copy(color = InkSecondary),
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                            color = PushAccent,
                            trackColor = HairlineDivider,
                        )
                    }
                    is PushProgress.CreatingTree -> {
                        Text(
                            text = stringResource(R.string.push_stage_tree),
                            style = MonoMetaStyle.copy(color = InkSecondary),
                        )
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = PushAccent,
                            trackColor = HairlineDivider,
                        )
                    }
                    is PushProgress.CreatingCommit -> {
                        Text(
                            text = stringResource(R.string.push_stage_commit),
                            style = MonoMetaStyle.copy(color = InkSecondary),
                        )
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = PushAccent,
                            trackColor = HairlineDivider,
                        )
                    }
                    is PushProgress.UpdatingRef -> {
                        Text(
                            text = stringResource(R.string.push_stage_ref),
                            style = MonoMetaStyle.copy(color = InkSecondary),
                        )
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = PushAccent,
                            trackColor = HairlineDivider,
                        )
                    }
                }

                // Sole primary accent button reserved exclusively for the Push action
                Button(
                    onClick = onPushClick,
                    enabled = uiState.canPush,
                    shape = RoundedCornerShape(6.dp),
                    border = if (uiState.canPush) null else BorderStroke(1.dp, HairlineDivider),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PushAccent,
                        contentColor = PushAccentOn,
                        disabledContainerColor = PushAccentDisabledBg,
                        disabledContentColor = PushAccentDisabledInk,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("push_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Publish,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.totalSelectedChangeCount > 0) {
                            stringResource(R.string.push_action_count, uiState.totalSelectedChangeCount)
                        } else {
                            stringResource(R.string.push_action)
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}
