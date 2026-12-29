package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PathUtils
import com.example.model.DiffItem
import com.example.model.DiffResult
import com.example.model.PushMode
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
import com.example.ui.theme.StatusUnchangedInk
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.VoidBg

@Composable
fun DiffPreviewList(
    diff: DiffResult,
    pushMode: PushMode,
    skippedPaths: Set<String>,
    onToggleFile: (String) -> Unit,
    onSetPathsIncluded: (List<String>, Boolean) -> Unit,
) {
    var expandAdded by rememberSaveable { mutableStateOf(diff.added.isNotEmpty() && diff.added.size <= 20) }
    var expandModified by rememberSaveable { mutableStateOf(diff.modified.isNotEmpty() && diff.modified.size <= 20) }
    var expandDeleted by rememberSaveable { mutableStateOf(diff.deleted.isNotEmpty()) }
    var expandUnchanged by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Compact monospaced summary row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DiffCountChip(prefix = "+", count = diff.added.size, color = StatusAddedInk)
            DiffCountChip(prefix = "~", count = diff.modified.size, color = StatusModifiedInk)
            DiffCountChip(prefix = "=", count = diff.unchanged.size, color = StatusUnchangedInk)
            if (pushMode == PushMode.MIRROR) {
                DiffCountChip(prefix = "-", count = diff.deleted.size, color = StatusDeletedInk)
            }
        }

        if (diff.isEmptyRepo) {
            UtilityBanner(
                tone = BannerTone.NEUTRAL,
                message = stringResource(R.string.diff_empty_repo_info),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        if (diff.isTruncated) {
            UtilityBanner(
                tone = BannerTone.WARNING,
                message = stringResource(R.string.diff_truncated_warning),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        if (!diff.hasAnyPotentialChanges && diff.unchanged.isNotEmpty()) {
            UtilityBanner(
                tone = BannerTone.NEUTRAL,
                message = stringResource(R.string.diff_no_changes),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        if (diff.added.isNotEmpty()) {
            DiffGroup(
                glyph = "+",
                label = stringResource(R.string.diff_added),
                glyphColor = StatusAddedInk,
                items = diff.added,
                expanded = expandAdded,
                onToggleExpand = { expandAdded = !expandAdded },
                selectable = true,
                skippedPaths = skippedPaths,
                onToggleFile = onToggleFile,
                onSetPathsIncluded = onSetPathsIncluded,
                testTag = "diff_group_added",
            )
        }

        if (diff.modified.isNotEmpty()) {
            DiffGroup(
                glyph = "~",
                label = stringResource(R.string.diff_modified),
                glyphColor = StatusModifiedInk,
                items = diff.modified,
                expanded = expandModified,
                onToggleExpand = { expandModified = !expandModified },
                selectable = true,
                skippedPaths = skippedPaths,
                onToggleFile = onToggleFile,
                onSetPathsIncluded = onSetPathsIncluded,
                testTag = "diff_group_modified",
            )
        }

        if (pushMode == PushMode.MIRROR && diff.deleted.isNotEmpty()) {
            DiffGroup(
                glyph = "-",
                label = stringResource(R.string.diff_deleted),
                glyphColor = StatusDeletedInk,
                items = diff.deleted,
                expanded = expandDeleted,
                onToggleExpand = { expandDeleted = !expandDeleted },
                selectable = true,
                skippedPaths = skippedPaths,
                onToggleFile = onToggleFile,
                onSetPathsIncluded = onSetPathsIncluded,
                testTag = "diff_group_deleted",
            )
        }

        if (diff.unchanged.isNotEmpty()) {
            DiffGroup(
                glyph = "=",
                label = stringResource(R.string.diff_unchanged),
                glyphColor = StatusUnchangedInk,
                items = diff.unchanged,
                expanded = expandUnchanged,
                onToggleExpand = { expandUnchanged = !expandUnchanged },
                selectable = false,
                skippedPaths = skippedPaths,
                onToggleFile = onToggleFile,
                onSetPathsIncluded = onSetPathsIncluded,
                testTag = "diff_group_unchanged",
            )
        }
    }
}

@Composable
private fun DiffCountChip(prefix: String, count: Int, color: Color) {
    Text(
        text = "$prefix$count",
        style = MonoMetaStyle.copy(color = if (count > 0) color else InkTertiary),
    )
}

@Composable
private fun DiffGroup(
    glyph: String,
    label: String,
    glyphColor: Color,
    items: List<DiffItem>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    selectable: Boolean,
    skippedPaths: Set<String>,
    onToggleFile: (String) -> Unit,
    onSetPathsIncluded: (List<String>, Boolean) -> Unit,
    testTag: String,
) {
    val selectedCount = if (selectable) items.count { it.path !in skippedPaths } else items.size
    val allSelected = selectedCount == items.size

    Column(modifier = Modifier.fillMaxWidth()) {
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(SurfaceElevated)
                .clickable(onClick = onToggleExpand)
                .padding(start = 10.dp, end = 4.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = glyph,
                style = MonoMetaStyle.copy(color = glyphColor),
                modifier = Modifier.width(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(color = InkPrimary),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (selectable) "$selectedCount/${items.size}" else "${items.size}",
                style = MonoMetaStyle.copy(color = InkSecondary),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = stringResource(R.string.cd_expand_section),
                tint = InkSecondary,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(20.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(VoidBg),
            ) {
                if (selectable && items.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                onSetPathsIncluded(items.map { it.path }, !allSelected)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (allSelected) R.string.diff_select_none else R.string.diff_select_all
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(color = InkSecondary),
                            )
                        }
                    }
                }

                val displayLimit = 200
                items.take(displayLimit).forEach { item ->
                    val included = !selectable || item.path !in skippedPaths
                    DiffFileRow(
                        item = item,
                        glyph = glyph,
                        glyphColor = glyphColor,
                        selectable = selectable,
                        included = included,
                        onToggle = { onToggleFile(item.path) },
                    )
                }
                if (items.size > displayLimit) {
                    Text(
                        text = "… and ${items.size - displayLimit} more files",
                        style = MonoPathStyle.copy(color = InkTertiary),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiffFileRow(
    item: DiffItem,
    glyph: String,
    glyphColor: Color,
    selectable: Boolean,
    included: Boolean,
    onToggle: () -> Unit,
) {
    val sizeLabel = (item.localSizeBytes ?: item.remoteSizeBytes)?.let { PathUtils.formatBytes(it) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (selectable) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectable) {
            Checkbox(
                checked = included,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = InkPrimary,
                    uncheckedColor = HairlineStrong,
                    checkmarkColor = VoidBg,
                ),
            )
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = glyph,
            style = MonoMetaStyle.copy(color = if (included) glyphColor else InkTertiary),
            modifier = Modifier.width(14.dp),
        )
        Text(
            text = item.path,
            style = MonoPathStyle.copy(color = if (included) InkPrimary else InkTertiary),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
        )
        if (sizeLabel != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = sizeLabel,
                style = MonoMetaStyle.copy(color = InkTertiary),
            )
        }
    }
}
