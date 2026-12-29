package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.PushMode
import com.example.ui.theme.ErrorBg
import com.example.ui.theme.ErrorBorder
import com.example.ui.theme.ErrorInk
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.HairlineStrong
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.NeutralControlActive
import com.example.ui.theme.StatusAddedInk
import com.example.ui.theme.SuccessBannerBg
import com.example.ui.theme.SuccessBannerBorder
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.WarningBg
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningInk

@Composable
fun Hairline() {
    HorizontalDivider(thickness = 1.dp, color = HairlineDivider)
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                color = InkTertiary,
            ),
        )
        if (trailing != null) {
            trailing()
        }
    }
}

enum class BannerTone { WARNING, ERROR, SUCCESS, NEUTRAL }

@Composable
fun UtilityBanner(
    tone: BannerTone,
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    action: @Composable (() -> Unit)? = null,
) {
    val (bg, border, ink, icon) = when (tone) {
        BannerTone.WARNING -> BannerPalette(WarningBg, WarningBorder, WarningInk, Icons.Outlined.WarningAmber)
        BannerTone.ERROR -> BannerPalette(ErrorBg, ErrorBorder, ErrorInk, Icons.Outlined.ErrorOutline)
        BannerTone.SUCCESS -> BannerPalette(SuccessBannerBg, SuccessBannerBorder, StatusAddedInk, Icons.Outlined.CheckCircle)
        BannerTone.NEUTRAL -> BannerPalette(SurfaceInput, HairlineDivider, InkSecondary, Icons.Outlined.WarningAmber)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(BorderStroke(1.dp, border), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (tone != BannerTone.NEUTRAL) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(color = ink),
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall.copy(color = if (title != null) InkPrimary else ink),
                )
            }
        }
        if (action != null) {
            action()
        }
    }
}

private data class BannerPalette(
    val bg: Color,
    val border: Color,
    val ink: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

@Composable
fun PushModeSegmentedToggle(
    mode: PushMode,
    onSelect: (PushMode) -> Unit,
    overlayLabel: String,
    mirrorLabel: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(6.dp),
        color = SurfaceInput,
        border = BorderStroke(1.dp, HairlineDivider),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            ModeSegment(
                label = overlayLabel,
                selected = mode == PushMode.OVERLAY,
                onClick = { onSelect(PushMode.OVERLAY) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_overlay_button"),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(48.dp)
                    .background(HairlineDivider),
            )
            ModeSegment(
                label = mirrorLabel,
                selected = mode == PushMode.MIRROR,
                onClick = { onSelect(PushMode.MIRROR) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_mirror_button"),
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .background(if (selected) NeutralControlActive else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(InkPrimary),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = if (selected) InkPrimary else InkSecondary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
fun OutlinedUtilityButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.heightIn(min = 48.dp),
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(6.dp),
        color = SurfaceInput,
        border = BorderStroke(1.dp, if (enabled) HairlineStrong else HairlineDivider),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = if (enabled) InkPrimary else InkTertiary,
                ),
            )
        }
    }
}
