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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.GitHubRepo
import com.example.ui.ZipPushUiState
import com.example.ui.components.BannerTone
import com.example.ui.components.Hairline
import com.example.ui.components.UtilityBanner
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.HairlineStrong
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.MonoMetaStyle
import com.example.ui.theme.MonoPathStyle
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.VoidBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoPickerScreen(
    uiState: ZipPushUiState,
    onSearchChange: (String) -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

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
                            text = stringResource(R.string.repo_picker_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("repo_picker_back_button"),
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
                            enabled = !uiState.isLoadingRepos,
                            modifier = Modifier.testTag("repo_picker_refresh_button"),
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
                if (uiState.isLoadingRepos) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = InkPrimary,
                        trackColor = HairlineDivider,
                    )
                }

                OutlinedTextField(
                    value = uiState.repoSearchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("repo_search_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.repo_search_placeholder),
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
                        if (uiState.repoSearchQuery.isNotEmpty()) {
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

                if (uiState.reposError != null) {
                    UtilityBanner(
                        tone = BannerTone.ERROR,
                        message = uiState.reposError,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                Hairline()

                val repos = uiState.filteredRepos
                if (repos.isEmpty() && !uiState.isLoadingRepos) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                if (uiState.repos.isEmpty()) R.string.repo_empty_list
                                else R.string.repo_empty_search
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(color = InkTertiary),
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(repos, key = { it.id }) { repo ->
                            val isSelected = uiState.selectedRepo?.id == repo.id
                            RepoRow(
                                repo = repo,
                                isSelected = isSelected,
                                onClick = { onSelectRepo(repo) },
                            )
                            Hairline()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoRow(
    repo: GitHubRepo,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(if (isSelected) SurfaceInput else VoidBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("repo_row_${repo.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (repo.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
            contentDescription = stringResource(
                if (repo.isPrivate) R.string.cd_private_repo else R.string.cd_public_repo
            ),
            tint = InkSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = repo.fullName,
                style = MonoPathStyle.copy(color = InkPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = repo.defaultBranch,
                    style = MonoMetaStyle.copy(color = InkTertiary),
                )
                if (repo.updatedAt.length >= 10) {
                    Text(
                        text = repo.updatedAt.take(10),
                        style = MonoMetaStyle.copy(color = InkTertiary),
                    )
                }
            }
        }
        if (isSelected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = InkPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
