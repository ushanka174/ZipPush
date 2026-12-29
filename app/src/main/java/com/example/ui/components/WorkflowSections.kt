package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PathUtils
import com.example.model.SourceKind
import com.example.ui.ZipPushUiState
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.HairlineStrong
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.MonoMetaStyle
import com.example.ui.theme.MonoPathStyle
import com.example.ui.theme.NeutralControlActive
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.VoidBg

@Composable
fun ConnectSection(
    uiState: ZipPushUiState,
    onTokenChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenRepoPicker: () -> Unit,
) {
    var showToken by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionHeader(
            title = stringResource(R.string.section_connect),
            trailing = {
                if (uiState.isConnected) {
                    TextButton(
                        onClick = onDisconnect,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("disconnect_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_disconnect),
                            style = MaterialTheme.typography.labelMedium.copy(color = InkSecondary),
                        )
                    }
                }
            },
        )

        if (!uiState.isConnected) {
            OutlinedTextField(
                value = uiState.tokenInput,
                onValueChange = onTokenChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("token_input"),
                label = { Text(stringResource(R.string.token_label)) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.token_placeholder),
                        style = MonoPathStyle.copy(color = InkTertiary),
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_token_visibility),
                            tint = InkSecondary,
                        )
                    }
                },
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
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

            Text(
                text = stringResource(R.string.token_hint),
                style = MaterialTheme.typography.bodySmall.copy(color = InkTertiary),
            )

            if (uiState.authError != null) {
                UtilityBanner(
                    tone = BannerTone.ERROR,
                    message = uiState.authError,
                )
            }

            OutlinedUtilityButton(
                label = stringResource(
                    if (uiState.isConnecting) R.string.action_connecting else R.string.action_connect
                ),
                onClick = onConnect,
                enabled = !uiState.isConnecting && uiState.tokenInput.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connect_button"),
                leadingIcon = if (uiState.isConnecting) {
                    {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = InkPrimary,
                        )
                    }
                } else null,
            )
        } else {
            // Connected user line
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.status_connected_as, uiState.user?.login.orEmpty()),
                    style = MonoMetaStyle.copy(color = InkSecondary),
                )
                if (uiState.isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = InkSecondary,
                    )
                }
            }

            // Repo selector row
            Surface(
                onClick = onOpenRepoPicker,
                shape = RoundedCornerShape(6.dp),
                color = SurfaceInput,
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("select_repo_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val repo = uiState.selectedRepo
                    if (repo != null) {
                        Icon(
                            imageVector = if (repo.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = repo.fullName,
                            style = MonoPathStyle.copy(color = InkPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.repo_change),
                            style = MaterialTheme.typography.labelMedium.copy(color = InkSecondary),
                        )
                    } else {
                        Text(
                            text = if (uiState.isLoadingRepos) {
                                "Loading repositories…"
                            } else {
                                stringResource(R.string.repo_select_prompt)
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(color = InkSecondary),
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = InkSecondary,
                        )
                    }
                }
            }

            if (uiState.reposError != null) {
                UtilityBanner(
                    tone = BannerTone.ERROR,
                    message = uiState.reposError,
                )
            }
            if (uiState.selectedRepo != null && !uiState.selectedRepo.permissionsPush) {
                UtilityBanner(
                    tone = BannerTone.WARNING,
                    message = "Your token appears to have read-only access to this repository.",
                )
            }
        }
    }
}

@Composable
fun BranchSection(
    uiState: ZipPushUiState,
    onOpenBranchPicker: () -> Unit,
    onOpenRepoEditor: () -> Unit,
    onOpenCli: () -> Unit,
    stagedRepoEditCount: Int,
) {
    val enabled = uiState.isConnected && uiState.selectedRepo != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHeader(title = stringResource(R.string.section_branch))

        Surface(
            onClick = onOpenBranchPicker,
            enabled = enabled,
            shape = RoundedCornerShape(6.dp),
            color = if (enabled) SurfaceInput else VoidBg,
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("select_branch_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountTree,
                    contentDescription = null,
                    tint = if (enabled) InkSecondary else InkTertiary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                if (enabled && uiState.selectedBranch != null) {
                    Text(
                        text = uiState.selectedBranch,
                        style = MonoPathStyle.copy(color = InkPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (uiState.selectedBranch == uiState.selectedRepo?.defaultBranch) {
                        Text(
                            text = stringResource(R.string.repo_default_badge),
                            style = MonoMetaStyle.copy(color = InkTertiary),
                            modifier = Modifier.padding(end = 10.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.branch_switch),
                        style = MaterialTheme.typography.labelMedium.copy(color = InkSecondary),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.branch_locked_hint),
                        style = MaterialTheme.typography.bodyMedium.copy(color = InkTertiary),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (uiState.isLoadingBranches) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = InkSecondary,
                trackColor = HairlineDivider,
            )
        }

        if (enabled && uiState.isEmptyRepo && uiState.selectedBranch != null) {
            UtilityBanner(
                tone = BannerTone.NEUTRAL,
                message = stringResource(R.string.branch_empty_repo_notice, uiState.selectedBranch),
            )
        }

        if (uiState.branchesError != null) {
            UtilityBanner(
                tone = BannerTone.ERROR,
                message = uiState.branchesError,
            )
        }

        if (enabled && uiState.remoteSnapshot != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedUtilityButton(
                    label = if (stagedRepoEditCount > 0) {
                        stringResource(R.string.editor_open_repo_pending, stagedRepoEditCount)
                    } else {
                        stringResource(R.string.editor_open_repo_button)
                    },
                    onClick = onOpenRepoEditor,
                    enabled = !uiState.isFetchingTree && !uiState.isPushing,
                    modifier = Modifier
                        .weight(1.6f)
                        .testTag("open_repo_editor_button"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                OutlinedUtilityButton(
                    label = stringResource(R.string.cli_open_button),
                    onClick = onOpenCli,
                    enabled = !uiState.isFetchingTree && !uiState.isPushing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_git_cli_button"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun SourceSection(
    uiState: ZipPushUiState,
    onPickZip: () -> Unit,
    onPickFolder: () -> Unit,
    onClearSource: () -> Unit,
    onToggleStripRoot: (Boolean) -> Unit,
) {
    var showIgnored by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionHeader(
            title = stringResource(R.string.section_source),
            trailing = {
                if (uiState.sourceResult != null && !uiState.isScanningSource) {
                    IconButton(
                        onClick = onClearSource,
                        modifier = Modifier.testTag("clear_source_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_clear_source),
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedUtilityButton(
                label = stringResource(R.string.source_pick_zip),
                onClick = onPickZip,
                enabled = !uiState.isScanningSource && !uiState.isPushing,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pick_zip_button"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Archive,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            OutlinedUtilityButton(
                label = stringResource(R.string.source_pick_folder),
                onClick = onPickFolder,
                enabled = !uiState.isScanningSource && !uiState.isPushing,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pick_folder_button"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }

        if (uiState.isScanningSource) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.source_scanning),
                    style = MaterialTheme.typography.bodySmall.copy(color = InkSecondary),
                )
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = InkPrimary,
                    trackColor = HairlineDivider,
                )
            }
        }

        if (uiState.sourceError != null) {
            UtilityBanner(
                tone = BannerTone.ERROR,
                message = uiState.sourceError,
            )
        }

        val source = uiState.sourceResult
        if (source != null) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = source.sourceName,
                        style = MonoPathStyle.copy(color = InkPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (source.sourceKind == SourceKind.SHARED_ZIP) {
                        Text(
                            text = stringResource(R.string.source_shared_badge),
                            style = MonoMetaStyle.copy(color = InkSecondary),
                        )
                    }
                }

                Text(
                    text = stringResource(
                        R.string.source_files_summary,
                        source.rawFiles.size,
                        PathUtils.formatBytes(source.totalSizeBytes),
                    ),
                    style = MonoMetaStyle.copy(color = InkSecondary),
                )

                if (source.rawFiles.isEmpty()) {
                    UtilityBanner(
                        tone = BannerTone.WARNING,
                        message = stringResource(R.string.source_empty_warning),
                    )
                }

                // Root folder strip toggle
                val detectedRoot = source.detectedRootFolder
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .then(
                            if (detectedRoot != null) {
                                Modifier.clickable { onToggleStripRoot(!uiState.stripRootFolder) }
                            } else Modifier
                        )
                        .testTag("strip_root_toggle_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (detectedRoot != null) {
                            stringResource(R.string.source_strip_root, detectedRoot)
                        } else {
                            stringResource(R.string.source_strip_root_disabled)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (detectedRoot != null) InkPrimary else InkTertiary,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    )
                    Switch(
                        checked = detectedRoot != null && uiState.stripRootFolder,
                        onCheckedChange = onToggleStripRoot,
                        enabled = detectedRoot != null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = InkPrimary,
                            checkedTrackColor = NeutralControlActive,
                            checkedBorderColor = HairlineStrong,
                            uncheckedThumbColor = InkSecondary,
                            uncheckedTrackColor = VoidBg,
                            uncheckedBorderColor = HairlineDivider,
                        ),
                    )
                }

                // Ignored files summary (expandable)
                if (source.ignoredPaths.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showIgnored = !showIgnored }
                            .testTag("ignored_summary_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.source_ignored_summary, source.ignoredPaths.size),
                            style = MonoMetaStyle.copy(color = InkTertiary),
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (showIgnored) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = stringResource(R.string.action_show_ignored),
                            tint = InkTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    AnimatedVisibility(visible = showIgnored) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceInput)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            source.ignoredPaths.take(40).forEach { path ->
                                Text(
                                    text = path,
                                    style = MonoPathStyle.copy(color = InkTertiary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (source.ignoredPaths.size > 40) {
                                Text(
                                    text = "… and ${source.ignoredPaths.size - 40} more",
                                    style = MonoPathStyle.copy(color = InkTertiary),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RefreshTreeIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag("refresh_diff_button"),
    ) {
        Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = stringResource(R.string.cd_refresh),
            tint = if (enabled) InkSecondary else InkTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}
