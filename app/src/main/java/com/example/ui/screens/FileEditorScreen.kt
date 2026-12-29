package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PathUtils
import com.example.model.FileEditorLoadState
import com.example.ui.components.BannerTone
import com.example.ui.components.Hairline
import com.example.ui.components.OutlinedUtilityButton
import com.example.ui.components.UtilityBanner
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.MonoMetaStyle
import com.example.ui.theme.MonoPathStyle
import com.example.ui.theme.StatusDeletedInk
import com.example.ui.theme.StatusModifiedInk
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.VoidBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileEditorScreen(
    loadState: FileEditorLoadState,
    actionError: String?,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onRetry: (String) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit,
) {
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val activePath = when (loadState) {
        is FileEditorLoadState.TextReady -> loadState.path
        is FileEditorLoadState.BinaryOrTooLarge -> loadState.path
        is FileEditorLoadState.Error -> loadState.path
        else -> ""
    }
    val isDirty = (loadState as? FileEditorLoadState.TextReady)?.isDirty == true

    val handleBack = {
        if (isDirty) showDiscardDialog = true else onBack()
    }

    BackHandler(onBack = handleBack)

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = SurfaceElevated,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.editor_discard_action), color = StatusDeletedInk)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.confirm_cancel), color = InkSecondary)
                }
            },
        )
    }

    if (showRenameDialog && activePath.isNotEmpty()) {
        PathInputDialog(
            title = stringResource(R.string.editor_rename_file_title),
            label = stringResource(R.string.editor_new_path_label),
            placeholder = activePath,
            initialValue = activePath,
            confirmLabel = stringResource(R.string.editor_rename_action),
            onConfirm = { newPath ->
                showRenameDialog = false
                onRename(activePath, newPath)
            },
            onDismiss = { showRenameDialog = false },
        )
    }

    if (showDeleteDialog && activePath.isNotEmpty()) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.editor_delete_file_title),
            body = stringResource(R.string.editor_delete_file_body, activePath),
            onConfirm = {
                showDeleteDialog = false
                onDelete(activePath)
                onBack()
            },
            onDismiss = { showDeleteDialog = false },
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
                        navigationIconContentColor = InkPrimary,
                        actionIconContentColor = InkSecondary,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = handleBack,
                            modifier = Modifier.testTag("file_editor_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                            )
                        }
                    },
                    title = {
                        val fileName = activePath.substringAfterLast('/')
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = fileName.ifEmpty { "File" },
                                    style = MonoPathStyle.copy(
                                        color = InkPrimary,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isDirty) {
                                    Text(
                                        text = "●",
                                        style = MonoMetaStyle.copy(color = StatusModifiedInk),
                                    )
                                }
                            }
                            if (activePath.contains('/')) {
                                Text(
                                    text = activePath.substringBeforeLast('/'),
                                    style = MonoMetaStyle.copy(color = InkTertiary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        if (loadState is FileEditorLoadState.TextReady) {
                            TextButton(
                                onClick = onSave,
                                enabled = isDirty,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("file_editor_save_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_stage_save),
                                    color = if (isDirty) InkPrimary else InkTertiary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (activePath.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = stringResource(R.string.editor_more_actions),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    containerColor = SurfaceElevated,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.editor_rename_action), color = InkPrimary) },
                                        onClick = {
                                            menuExpanded = false
                                            showRenameDialog = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.editor_delete_action), color = StatusDeletedInk) },
                                        onClick = {
                                            menuExpanded = false
                                            showDeleteDialog = true
                                        },
                                    )
                                }
                            }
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
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 800.dp),
            ) {
                if (actionError != null) {
                    UtilityBanner(
                        tone = BannerTone.ERROR,
                        message = actionError,
                        modifier = Modifier.padding(16.dp),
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

                when (loadState) {
                    FileEditorLoadState.Idle,
                    FileEditorLoadState.Loading -> {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = InkPrimary,
                            trackColor = HairlineDivider,
                        )
                        Text(
                            text = stringResource(R.string.editor_loading_file),
                            style = MonoMetaStyle.copy(color = InkSecondary),
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    is FileEditorLoadState.TextReady -> {
                        // Compact info bar
                        val lineCount = remember(loadState.draftText) {
                            if (loadState.draftText.isEmpty()) 1 else loadState.draftText.count { it == '\n' } + 1
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceElevated)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "$lineCount lines · ${PathUtils.formatBytes(loadState.byteCount)}",
                                style = MonoMetaStyle.copy(color = InkTertiary),
                            )
                            Text(
                                text = if (isDirty) "unsaved" else "staged",
                                style = MonoMetaStyle.copy(
                                    color = if (isDirty) StatusModifiedInk else InkTertiary,
                                ),
                            )
                        }
                        Hairline()

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            BasicTextField(
                                value = loadState.draftText,
                                onValueChange = onTextChange,
                                textStyle = MonoPathStyle.copy(color = InkPrimary),
                                cursorBrush = SolidColor(InkPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 320.dp)
                                    .testTag("file_editor_text_field"),
                                decorationBox = { innerTextField ->
                                    if (loadState.draftText.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.editor_empty_file_placeholder),
                                            style = MonoPathStyle.copy(color = InkTertiary),
                                        )
                                    }
                                    innerTextField()
                                },
                            )
                        }
                    }
                    is FileEditorLoadState.BinaryOrTooLarge -> {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UtilityBanner(
                                tone = BannerTone.WARNING,
                                title = loadState.path.substringAfterLast('/'),
                                message = loadState.reason,
                            )
                            if (loadState.sizeBytes != null) {
                                Text(
                                    text = "Size: ${PathUtils.formatBytes(loadState.sizeBytes)}",
                                    style = MonoMetaStyle.copy(color = InkTertiary),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedUtilityButton(
                                    label = stringResource(R.string.editor_rename_action),
                                    onClick = { showRenameDialog = true },
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedUtilityButton(
                                    label = stringResource(R.string.editor_delete_action),
                                    onClick = { showDeleteDialog = true },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    is FileEditorLoadState.Error -> {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UtilityBanner(
                                tone = BannerTone.ERROR,
                                message = loadState.message,
                                action = {
                                    TextButton(
                                        onClick = { onRetry(loadState.path) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(stringResource(R.string.action_retry), color = InkPrimary)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
