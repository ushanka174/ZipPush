package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.GitHubBranch
import com.example.ui.ZipPushUiState
import com.example.ui.components.BannerTone
import com.example.ui.components.Hairline
import com.example.ui.components.OutlinedUtilityButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.UtilityBanner
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.HairlineStrong
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.MonoMetaStyle
import com.example.ui.theme.MonoPathStyle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.VoidBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BranchPickerScreen(
    uiState: ZipPushUiState,
    onSearchChange: (String) -> Unit,
    onSelectBranch: (String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onClearCreateError: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var newBranchName by rememberSaveable { mutableStateOf("") }
    val defaultBranch = uiState.selectedRepo?.defaultBranch
    val sourceBranch = uiState.selectedBranch ?: defaultBranch ?: "main"

    Scaffold(
        containerColor = VoidBg,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = VoidBg,
                        titleContentColor = InkPrimary,
                        navigationIconContentColor = InkPrimary,
                        actionIconContentColor = InkSecondary,
                    ),
                    title = {
                        Text(
                            text = stringResource(R.string.branch_picker_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("branch_picker_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !uiState.isLoadingBranches,
                            modifier = Modifier.testTag("branch_picker_refresh_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.cd_refresh),
                            )
                        }
                    },
                )
                Hairline()
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
            ) {
                if (uiState.isLoadingBranches || uiState.isCreatingBranch) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = InkPrimary,
                        trackColor = HairlineDivider,
                    )
                }

                // Inline branch creation section
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceElevated)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionHeader(
                        title = stringResource(R.string.branch_create_title, sourceBranch),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newBranchName,
                            onValueChange = {
                                newBranchName = it
                                onClearCreateError()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("new_branch_name_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.branch_name_placeholder),
                                    style = MonoPathStyle.copy(color = InkTertiary),
                                )
                            },
                            singleLine = true,
                            textStyle = MonoPathStyle.copy(color = InkPrimary),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceInput,
                                unfocusedContainerColor = SurfaceInput,
                                focusedBorderColor = HairlineStrong,
                                unfocusedBorderColor = HairlineDivider,
                                cursorColor = InkPrimary,
                            ),
                        )
                        OutlinedUtilityButton(
                            label = stringResource(
                                if (uiState.isCreatingBranch) R.string.branch_creating
                                else R.string.branch_create_action
                            ),
                            enabled = newBranchName.isNotBlank() && !uiState.isCreatingBranch,
                            onClick = { onCreateBranch(newBranchName) },
                            modifier = Modifier.testTag("create_branch_button"),
                        )
                    }
                    if (uiState.createBranchError != null) {
                        UtilityBanner(
                            tone = BannerTone.ERROR,
                            message = uiState.createBranchError,
                        )
                    }
                }

                Hairline()

                if (uiState.isEmptyRepo) {
                    UtilityBanner(
                        tone = BannerTone.NEUTRAL,
                        message = stringResource(R.string.branch_empty_repo_notice, sourceBranch),
                        modifier = Modifier.padding(16.dp),
                    )
                }

                OutlinedTextField(
                    value = uiState.branchSearchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("branch_search_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.branch_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium.copy(color = InkTertiary),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = InkTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (uiState.branchSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = InkSecondary,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = MonoPathStyle.copy(color = InkPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput,
                        focusedBorderColor = HairlineStrong,
                        unfocusedBorderColor = HairlineDivider,
                        cursorColor = InkPrimary,
                    ),
                )

                if (uiState.branchesError != null) {
                    UtilityBanner(
                        tone = BannerTone.ERROR,
                        message = uiState.branchesError,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                Hairline()

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(uiState.filteredBranches, key = { it.name }) { branch ->
                        BranchRow(
                            branch = branch,
                            isSelected = branch.name == uiState.selectedBranch,
                            isDefault = branch.name == defaultBranch,
                            onClick = { onSelectBranch(branch.name) },
                        )
                        Hairline()
                    }
                }
            }
        }
    }
}

@Composable
private fun BranchRow(
    branch: GitHubBranch,
    isSelected: Boolean,
    isDefault: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(if (isSelected) SurfaceInput else VoidBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("branch_row_${branch.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.AccountTree,
            contentDescription = null,
            tint = InkSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = branch.name,
                    style = MonoPathStyle.copy(color = InkPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isDefault) {
                    Text(
                        text = stringResource(R.string.repo_default_badge),
                        style = MonoMetaStyle.copy(color = InkTertiary),
                    )
                }
                if (branch.isProtected) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = InkTertiary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Text(
                text = branch.commitSha.take(7),
                style = MonoMetaStyle.copy(color = InkTertiary),
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = InkPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
