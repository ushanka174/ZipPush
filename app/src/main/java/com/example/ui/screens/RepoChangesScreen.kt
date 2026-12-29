package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.model.PushProgress
import com.example.model.RepoChangeItem
import com.example.model.RepoChangeKind
import com.example.ui.RepoEditorUiState
import com.example.ui.components.BannerTone
import com.example.ui.components.Hairline
import com.example.ui.components.OutlinedUtilityButton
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
import com.example.ui.theme.StatusAddedInk
import com.example.ui.theme.StatusDeletedInk
import com.example.ui.theme.StatusModifiedInk
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.VoidBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoChangesScreen(
    uiState: RepoEditorUiState,
    onRevertChange: (RepoChangeItem) -> Unit,
    onDiscardAll: () -> Unit,
    onCommitMessageChange: (String) -> Unit,
    onPush: () -> Unit,
    onRefreshAfterConflict: () -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = VoidBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(VoidBg)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = VoidBg,
                        titleContentColor = InkPrimary,
                        navigationIconContentColor = InkPrimary,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("repo_changes_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.editor_review_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${uiState.repo?.fullName.orEmpty()} · ${uiState.branchName.orEmpty()}",
                                style = MonoMetaStyle.copy(color = InkTertiary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        if (uiState.hasPendingChanges && !uiState.isPushing) {
                            TextButton(
                                onClick = onDiscardAll,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("repo_changes_discard_all_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_discard_all),
                                    color = InkSecondary,
                                )
                            }
                        }
                    },
                )
                Hairline()
            }
        },
        bottomBar = {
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
                            PushProgress.Idle -> Unit
                            is PushProgress.UploadingBlobs -> {
                                val fraction = if (progress.total > 0) {
                                    progress.uploaded.toFloat() / progress.total.toFloat()
                                } else 1f
                                Text(
                                    text = stringResource(
                                        R.string.push_uploading_progress,
                                        progress.uploaded,
                                        progress.total,
                                    ),
                                    style = MonoMetaStyle.copy(color = InkPrimary),
                                )
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = PushAccent,
                                    trackColor = HairlineDivider,
                                )
                            }
                            PushProgress.CreatingTree -> {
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
                            PushProgress.CreatingCommit -> {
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
                            PushProgress.UpdatingRef -> {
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

                        Button(
                            onClick = onPush,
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
                                .testTag("repo_changes_push_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Publish,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.pendingChanges.isNotEmpty()) {
                                    stringResource(R.string.push_action_count, uiState.pendingChanges.size)
                                } else {
                                    stringResource(R.string.push_action)
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
            ) {
                if (uiState.treeState.emptyFolders.isNotEmpty()) {
                    item {
                        UtilityBanner(
                            tone = BannerTone.NEUTRAL,
                            message = stringResource(R.string.editor_empty_folder_git_note),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = uiState.commitMessage,
                        onValueChange = onCommitMessageChange,
                        label = { Text(stringResource(R.string.commit_message_label)) },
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("repo_changes_commit_input"),
                    )
                }

                if (uiState.conflictBranch != null) {
                    item {
                        UtilityBanner(
                            tone = BannerTone.WARNING,
                            title = stringResource(R.string.push_conflict_title),
                            message = stringResource(R.string.push_conflict_body, uiState.conflictBranch),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            action = {
                                OutlinedUtilityButton(
                                    label = stringResource(R.string.push_conflict_action),
                                    onClick = onRefreshAfterConflict,
                                )
                            },
                        )
                    }
                }

                if (uiState.pushError != null) {
                    item {
                        UtilityBanner(
                            tone = BannerTone.ERROR,
                            message = uiState.pushError,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            action = {
                                TextButton(
                                    onClick = onDismissError,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.action_dismiss), color = InkSecondary)
                                }
                            },
                        )
                    }
                }

                val result = uiState.pushResult
                if (result != null) {
                    item {
                        UtilityBanner(
                            tone = BannerTone.SUCCESS,
                            title = stringResource(R.string.push_success_title, result.branchName),
                            message = buildString {
                                append(result.commitSha.take(7))
                                append(" · ")
                                append("${result.filesUploaded} uploaded")
                                if (result.filesDeleted > 0) append(" · ${result.filesDeleted} deleted")
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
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
                                    modifier = Modifier.fillMaxWidth(),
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

                item { Hairline() }

                if (uiState.pendingChanges.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.editor_no_staged_changes),
                                style = MaterialTheme.typography.bodyMedium.copy(color = InkTertiary),
                            )
                        }
                    }
                } else {
                    items(uiState.pendingChanges, key = { "${it.kind}_${it.path}_${it.previousPath}" }) { item ->
                        ChangeRow(
                            item = item,
                            canRevert = !uiState.isPushing,
                            onRevert = { onRevertChange(item) },
                        )
                        Hairline()
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangeRow(
    item: RepoChangeItem,
    canRevert: Boolean,
    onRevert: () -> Unit,
) {
    val (glyph, color) = when (item.kind) {
        RepoChangeKind.ADDED -> "+" to StatusAddedInk
        RepoChangeKind.MODIFIED -> "~" to StatusModifiedInk
        RepoChangeKind.RENAMED -> "→" to InkPrimary
        RepoChangeKind.DELETED -> "-" to StatusDeletedInk
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = glyph,
            style = MonoMetaStyle.copy(color = color),
            modifier = Modifier.width(20.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (item.kind == RepoChangeKind.RENAMED && item.previousPath != null) {
                    "${item.previousPath} → ${item.path}"
                } else {
                    item.path
                },
                style = MonoPathStyle.copy(color = InkPrimary),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = buildString {
                append(item.kind.name.lowercase())
                if (item.kind == RepoChangeKind.RENAMED && item.uploadBytes != null) {
                    append(" + edited")
                } else if (item.kind == RepoChangeKind.RENAMED) {
                    append(" (reuses remote blob)")
                }
                item.sizeBytes?.let { append(" · ${PathUtils.formatBytes(it)}") }
            }
            Text(
                text = detail,
                style = MonoMetaStyle.copy(color = InkTertiary),
            )
        }
        IconButton(
            onClick = onRevert,
            enabled = canRevert,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Undo,
                contentDescription = stringResource(R.string.editor_revert_action),
                tint = InkSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
