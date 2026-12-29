package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PathUtils
import com.example.model.BrowserNode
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
import com.example.ui.theme.StatusAddedInk
import com.example.ui.theme.StatusDeletedInk
import com.example.ui.theme.StatusModifiedInk
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.VoidBg

private sealed interface BrowserDialog {
    data object NewFile : BrowserDialog
    data object NewFolder : BrowserDialog
    data class RenameNode(val node: BrowserNode) : BrowserDialog
    data class DeleteNode(val node: BrowserNode) : BrowserDialog
    data object DeleteSelected : BrowserDialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoBrowserScreen(
    uiState: RepoEditorUiState,
    onNavigateFolder: (String) -> Unit,
    onNavigateUpFolder: () -> Boolean,
    onSearchChange: (String) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onRenameFile: (String, String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onDeleteSelected: () -> Unit,
    onClearError: () -> Unit,
    onOpenChanges: () -> Unit,
    onOpenCli: () -> Unit,
    onBack: () -> Unit,
) {
    var activeDialog by remember { mutableStateOf<BrowserDialog?>(null) }

    BackHandler {
        when {
            uiState.isSelectionMode -> onClearSelection()
            onNavigateUpFolder() -> Unit
            else -> onBack()
        }
    }

    // Dialogs
    when (val dialog = activeDialog) {
        BrowserDialog.NewFile -> {
            PathInputDialog(
                title = stringResource(R.string.editor_new_file_title),
                label = stringResource(R.string.editor_path_label),
                placeholder = "notes.md or docs/guide.md",
                initialValue = "",
                confirmLabel = stringResource(R.string.editor_create_open),
                onConfirm = { input ->
                    activeDialog = null
                    onCreateFile(input)
                },
                onDismiss = { activeDialog = null },
            )
        }
        BrowserDialog.NewFolder -> {
            PathInputDialog(
                title = stringResource(R.string.editor_new_folder_title),
                label = stringResource(R.string.editor_folder_label),
                placeholder = "assets or src/components",
                initialValue = "",
                confirmLabel = stringResource(R.string.branch_create_action),
                onConfirm = { input ->
                    activeDialog = null
                    onCreateFolder(input)
                },
                onDismiss = { activeDialog = null },
            )
        }
        is BrowserDialog.RenameNode -> {
            val isFolder = dialog.node is BrowserNode.Folder
            PathInputDialog(
                title = stringResource(
                    if (isFolder) R.string.editor_rename_folder_title else R.string.editor_rename_file_title
                ),
                label = stringResource(R.string.editor_new_path_label),
                placeholder = dialog.node.fullPath,
                initialValue = dialog.node.fullPath,
                confirmLabel = stringResource(R.string.editor_rename_action),
                onConfirm = { input ->
                    activeDialog = null
                    if (isFolder) {
                        onRenameFolder(dialog.node.fullPath, input)
                    } else {
                        onRenameFile(dialog.node.fullPath, input)
                    }
                },
                onDismiss = { activeDialog = null },
            )
        }
        is BrowserDialog.DeleteNode -> {
            val isFolder = dialog.node is BrowserNode.Folder
            ConfirmDeleteDialog(
                title = stringResource(
                    if (isFolder) R.string.editor_delete_folder_title else R.string.editor_delete_file_title
                ),
                body = if (isFolder) {
                    stringResource(
                        R.string.editor_delete_folder_body,
                        dialog.node.fullPath,
                        dialog.node.fileCount,
                    )
                } else {
                    stringResource(R.string.editor_delete_file_body, dialog.node.fullPath)
                },
                onConfirm = {
                    activeDialog = null
                    if (isFolder) onDeleteFolder(dialog.node.fullPath) else onDeleteFile(dialog.node.fullPath)
                },
                onDismiss = { activeDialog = null },
            )
        }
        BrowserDialog.DeleteSelected -> {
            ConfirmDeleteDialog(
                title = stringResource(R.string.editor_delete_selected_title, uiState.selectedPaths.size),
                body = stringResource(R.string.editor_delete_selected_body, uiState.selectedPaths.size),
                onConfirm = {
                    activeDialog = null
                    onDeleteSelected()
                },
                onDismiss = { activeDialog = null },
            )
        }
        null -> Unit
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
                        navigationIconContentColor = InkPrimary,
                        actionIconContentColor = InkSecondary,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (uiState.isSelectionMode) onClearSelection() else onBack()
                            },
                            modifier = Modifier.testTag("repo_browser_back_button"),
                        ) {
                            Icon(
                                imageVector = if (uiState.isSelectionMode) Icons.Outlined.Close
                                else Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                            )
                        }
                    },
                    title = {
                        if (uiState.isSelectionMode) {
                            Text(
                                text = stringResource(R.string.editor_selected_count, uiState.selectedPaths.size),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        } else {
                            Column {
                                Text(
                                    text = uiState.repo?.name ?: stringResource(R.string.editor_browser_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = uiState.branchName.orEmpty(),
                                    style = MonoMetaStyle.copy(color = InkTertiary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        if (uiState.isSelectionMode) {
                            IconButton(
                                onClick = onSelectAllVisible,
                                modifier = Modifier.testTag("browser_select_all_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SelectAll,
                                    contentDescription = stringResource(R.string.editor_select_all),
                                )
                            }
                            if (uiState.selectedPaths.size == 1) {
                                val onlyPath = uiState.selectedPaths.first()
                                val node = uiState.browserNodes.firstOrNull { it.fullPath == onlyPath }
                                if (node != null) {
                                    IconButton(
                                        onClick = {
                                            onClearSelection()
                                            activeDialog = BrowserDialog.RenameNode(node)
                                        },
                                        modifier = Modifier.testTag("browser_rename_selected_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DriveFileRenameOutline,
                                            contentDescription = stringResource(R.string.editor_rename_action),
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { activeDialog = BrowserDialog.DeleteSelected },
                                modifier = Modifier.testTag("browser_delete_selected_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.editor_delete_action),
                                    tint = StatusDeletedInk,
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onOpenCli,
                                modifier = Modifier.testTag("browser_open_cli_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Terminal,
                                    contentDescription = stringResource(R.string.cli_title),
                                )
                            }
                            IconButton(
                                onClick = { activeDialog = BrowserDialog.NewFile },
                                modifier = Modifier.testTag("browser_new_file_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NoteAdd,
                                    contentDescription = stringResource(R.string.editor_new_file_title),
                                )
                            }
                            IconButton(
                                onClick = { activeDialog = BrowserDialog.NewFolder },
                                modifier = Modifier.testTag("browser_new_folder_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CreateNewFolder,
                                    contentDescription = stringResource(R.string.editor_new_folder_title),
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.hasPendingChanges) {
                                    stringResource(
                                        R.string.editor_staged_summary,
                                        uiState.pendingChanges.size,
                                    )
                                } else {
                                    stringResource(R.string.editor_no_staged_changes)
                                },
                                style = MonoMetaStyle.copy(
                                    color = if (uiState.hasPendingChanges) InkPrimary else InkTertiary,
                                ),
                            )
                        }
                        OutlinedUtilityButton(
                            label = stringResource(
                                R.string.editor_review_push_button,
                                uiState.pendingChanges.size,
                            ),
                            onClick = onOpenChanges,
                            enabled = uiState.hasPendingChanges,
                            modifier = Modifier.testTag("open_repo_changes_button"),
                        )
                    }
                }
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
                // Monospace breadcrumb bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(SurfaceElevated)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    uiState.breadcrumbs.forEachIndexed { index, (label, path) ->
                        val isLast = index == uiState.breadcrumbs.lastIndex
                        Text(
                            text = label,
                            style = MonoMetaStyle.copy(
                                color = if (isLast) InkPrimary else InkSecondary,
                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            modifier = Modifier
                                .clickable { onNavigateFolder(path) }
                                .padding(horizontal = 6.dp, vertical = 14.dp),
                        )
                        if (!isLast && label != "/") {
                            Text(
                                text = "/",
                                style = MonoMetaStyle.copy(color = InkTertiary),
                            )
                        }
                    }
                }
                Hairline()

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("browser_search_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.editor_search_placeholder),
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
                        if (uiState.searchQuery.isNotEmpty()) {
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

                if (uiState.actionError != null) {
                    UtilityBanner(
                        tone = BannerTone.ERROR,
                        message = uiState.actionError,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        action = {
                            TextButton(
                                onClick = onClearError,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.action_dismiss), color = InkSecondary)
                            }
                        },
                    )
                }

                Hairline()

                if (uiState.browserNodes.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (uiState.searchQuery.isNotBlank()) R.string.editor_empty_search
                                else R.string.editor_empty_folder
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(color = InkTertiary),
                        )
                        if (uiState.searchQuery.isBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedUtilityButton(
                                    label = stringResource(R.string.editor_new_file_title),
                                    onClick = { activeDialog = BrowserDialog.NewFile },
                                )
                                OutlinedUtilityButton(
                                    label = stringResource(R.string.editor_new_folder_title),
                                    onClick = { activeDialog = BrowserDialog.NewFolder },
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(uiState.browserNodes, key = { it.fullPath }) { node ->
                            BrowserNodeRow(
                                node = node,
                                checked = node.fullPath in uiState.selectedPaths,
                                onToggleCheck = { onToggleSelect(node.fullPath) },
                                onOpen = {
                                    when (node) {
                                        is BrowserNode.Folder -> onNavigateFolder(node.fullPath)
                                        is BrowserNode.FileNode -> onOpenFile(node.fullPath)
                                    }
                                },
                                onRename = { activeDialog = BrowserDialog.RenameNode(node) },
                                onDelete = { activeDialog = BrowserDialog.DeleteNode(node) },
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
private fun BrowserNodeRow(
    node: BrowserNode,
    checked: Boolean,
    onToggleCheck: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(if (checked) SurfaceInput else VoidBg)
            .clickable(onClick = onOpen)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggleCheck() },
            colors = CheckboxDefaults.colors(
                checkedColor = InkPrimary,
                uncheckedColor = HairlineStrong,
                checkmarkColor = VoidBg,
            ),
        )

        Icon(
            imageVector = when (node) {
                is BrowserNode.Folder -> Icons.Outlined.Folder
                is BrowserNode.FileNode -> Icons.AutoMirrored.Outlined.InsertDriveFile
            },
            contentDescription = null,
            tint = when {
                node is BrowserNode.Folder -> InkPrimary
                node.isModified -> StatusModifiedInk
                else -> InkSecondary
            },
            modifier = Modifier.size(18.dp),
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = node.name,
                style = MonoPathStyle.copy(color = InkPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = when (node) {
                is BrowserNode.Folder -> buildString {
                    if (node.isEmpty) append("empty folder") else append("${node.fileCount} files")
                    if (node.isModified) append(" · modified")
                }
                is BrowserNode.FileNode -> buildString {
                    node.sizeBytes?.let { append(PathUtils.formatBytes(it)) }
                    when {
                        node.isNew -> append(if (isNotEmpty()) " · new" else "new")
                        node.isRenamed -> append(if (isNotEmpty()) " · renamed" else "renamed")
                        node.isModified -> append(if (isNotEmpty()) " · modified" else "modified")
                    }
                }
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MonoMetaStyle.copy(
                        color = when {
                            node is BrowserNode.FileNode && node.isNew -> StatusAddedInk
                            node.isModified -> StatusModifiedInk
                            else -> InkTertiary
                        }
                    ),
                )
            }
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.editor_more_actions),
                    tint = InkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = SurfaceElevated,
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(
                                if (node is BrowserNode.Folder) R.string.editor_open_action
                                else R.string.editor_edit_action
                            ),
                            color = InkPrimary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onOpen()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_rename_action), color = InkPrimary) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_delete_action), color = StatusDeletedInk) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
fun PathInputDialog(
    title: String,
    label: String,
    placeholder: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        titleContentColor = InkPrimary,
        textContentColor = InkSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                placeholder = { Text(placeholder, style = MonoPathStyle.copy(color = InkTertiary)) },
                singleLine = true,
                textStyle = MonoPathStyle.copy(color = InkPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceInput,
                    unfocusedContainerColor = SurfaceInput,
                    focusedBorderColor = HairlineStrong,
                    unfocusedBorderColor = HairlineDivider,
                    cursorColor = InkPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialog_path_input"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dialog_confirm_button"),
            ) {
                Text(confirmLabel, color = InkPrimary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.confirm_cancel), color = InkSecondary)
            }
        },
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    body: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        titleContentColor = InkPrimary,
        textContentColor = InkSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_delete_button"),
            ) {
                Text(
                    text = stringResource(R.string.editor_delete_action),
                    color = StatusDeletedInk,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.confirm_cancel), color = InkSecondary)
            }
        },
    )
}
