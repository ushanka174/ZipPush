package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CliLineKind
import com.example.ui.GitCliUiState
import com.example.ui.RepoEditorUiState
import com.example.ui.components.Hairline
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.HairlineStrong
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.MonoMetaStyle
import com.example.ui.theme.MonoPathStyle
import com.example.ui.theme.PushAccent
import com.example.ui.theme.StatusAddedInk
import com.example.ui.theme.StatusDeletedInk
import com.example.ui.theme.StatusModifiedInk
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.VoidBg

private val QUICK_COMMANDS = listOf(
    "git status",
    "ls",
    "git log -n 5",
    "git diff",
    "git branch",
    "git push",
    "help",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitCliScreen(
    cliState: GitCliUiState,
    editorState: RepoEditorUiState,
    onInputChange: (String) -> Unit,
    onRunCommand: (String) -> Unit,
    onHistoryUp: () -> Unit,
    onHistoryDown: () -> Unit,
    onClearOutput: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val listState = rememberLazyListState()

    LaunchedEffect(cliState.lines.size) {
        if (cliState.lines.isNotEmpty()) {
            listState.animateScrollToItem(cliState.lines.lastIndex)
        }
    }

    val branch = editorState.branchName ?: "HEAD"
    val folderDisplay = if (editorState.currentFolder.isEmpty()) "/" else "/${editorState.currentFolder}"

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
                            onClick = onBack,
                            modifier = Modifier.testTag("cli_back_button"),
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
                                text = stringResource(R.string.cli_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${editorState.repo?.fullName.orEmpty()}@$branch",
                                style = MonoMetaStyle.copy(color = InkTertiary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onClearOutput,
                            modifier = Modifier.testTag("cli_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.cli_clear_output),
                            )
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
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Hairline()
                // Quick-run chips for mobile ergonomics
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QUICK_COMMANDS.forEach { cmd ->
                        val isPushChip = cmd == "git push"
                        Surface(
                            onClick = { onRunCommand(cmd) },
                            enabled = !cliState.isRunning,
                            shape = RoundedCornerShape(6.dp),
                            color = SurfaceInput,
                            border = BorderStroke(
                                1.dp,
                                if (isPushChip && editorState.hasPendingChanges) PushAccent else HairlineDivider,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            ) {
                                Text(
                                    text = cmd,
                                    style = MonoMetaStyle.copy(
                                        color = if (isPushChip && editorState.hasPendingChanges) {
                                            StatusAddedInk
                                        } else {
                                            InkSecondary
                                        }
                                    ),
                                )
                            }
                        }
                    }
                }
                Hairline()
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "$branch:$folderDisplay $",
                            style = MonoMetaStyle.copy(color = InkTertiary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .background(VoidBg, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                BasicTextField(
                                    value = cliState.input,
                                    onValueChange = onInputChange,
                                    singleLine = true,
                                    enabled = !cliState.isRunning,
                                    textStyle = MonoPathStyle.copy(color = InkPrimary),
                                    cursorBrush = SolidColor(InkPrimary),
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.None,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Send,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSend = { onRunCommand(cliState.input) },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cli_command_input"),
                                    decorationBox = { inner ->
                                        if (cliState.input.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.cli_input_placeholder),
                                                style = MonoPathStyle.copy(color = InkTertiary),
                                            )
                                        }
                                        inner()
                                    },
                                )
                            }
                            IconButton(
                                onClick = onHistoryUp,
                                modifier = Modifier.testTag("cli_history_up_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.cli_history_prev),
                                    tint = InkSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = onHistoryDown,
                                modifier = Modifier.testTag("cli_history_down_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.cli_history_next),
                                    tint = InkSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { onRunCommand(cliState.input) },
                                enabled = !cliState.isRunning && cliState.input.isNotBlank(),
                                modifier = Modifier.testTag("cli_run_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = stringResource(R.string.cli_run_command),
                                    tint = if (cliState.input.isNotBlank()) InkPrimary else HairlineStrong,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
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
                    .widthIn(max = 720.dp),
            ) {
                if (cliState.isRunning) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = InkPrimary,
                        trackColor = HairlineDivider,
                    )
                }
                SelectionContainer(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        items(cliState.lines, key = { it.id }) { line ->
                            val color = when (line.kind) {
                                CliLineKind.COMMAND -> InkPrimary
                                CliLineKind.OUTPUT -> InkSecondary
                                CliLineKind.SUCCESS -> StatusAddedInk
                                CliLineKind.WARNING -> StatusModifiedInk
                                CliLineKind.ERROR -> StatusDeletedInk
                                CliLineKind.MUTED -> InkTertiary
                            }
                            Text(
                                text = line.text,
                                style = MonoPathStyle.copy(
                                    color = color,
                                    fontWeight = if (line.kind == CliLineKind.COMMAND) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                            )
                        }
                        item { Spacer(modifier = Modifier.size(12.dp)) }
                    }
                }
            }
        }
    }
}
