package com.karuhundeveloper.cameratransfer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.codec.TransferProfile
import com.karuhundeveloper.cameratransfer.core.TransferDirection
import com.karuhundeveloper.cameratransfer.core.TransferEntry
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import com.karuhundeveloper.cameratransfer.util.formatBytes

/**
 * Distinct AirGapStream home screen: cool Optical Indigo identity with a dual-action
 * Send (Screen) / Receive (Camera) grid, profile selector, and bottom session card.
 */
@Composable
fun HomeScreen(
    profile: TransferProfile,
    history: List<TransferEntry>,
    loopbackRunning: Boolean,
    onSelectProfile: (TransferProfile) -> Unit,
    onOpenSend: () -> Unit,
    onOpenReceive: () -> Unit,
    onRunLoopback: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val palette = AirGapTheme.palette
    val lastEntry = history.firstOrNull()

    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 6.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AirGapMark(modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = palette.text,
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenGitHub) {
                Icon(
                    painter = painterResource(R.drawable.ic_github),
                    contentDescription = stringResource(R.string.github),
                    tint = palette.text,
                )
            }
            IconButton(onClick = onOpenHelp) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.help),
                    tint = palette.text,
                )
            }
            IconButton(onClick = onOpenMenu) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = stringResource(R.string.menu),
                    tint = palette.text,
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val compact = maxHeight < 580.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = 20.dp),
                verticalArrangement = if (compact) Arrangement.Top else Arrangement.Center,
            ) {
                if (compact) Spacer(modifier = Modifier.height(16.dp))

                // Optical lab hero header (left-aligned, distinct from ToneDrop's centered mark)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AirGapMark(modifier = Modifier.size(58.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp),
                            color = palette.text,
                        )
                        Text(
                            text = stringResource(R.string.brand_tagline),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.6.sp,
                            ),
                            color = palette.accent,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.brand_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                )

                Spacer(modifier = Modifier.height(28.dp))

                // Dual primary action cards: Send (Screen) vs Receive (Camera)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PrimaryActionCard(
                        title = stringResource(R.string.action_send_file),
                        subtitle = stringResource(R.string.action_send_desc),
                        icon = Icons.AutoMirrored.Rounded.ScreenShare,
                        filled = true,
                        onClick = onOpenSend,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryActionCard(
                        title = stringResource(R.string.action_receive),
                        subtitle = stringResource(R.string.action_receive_desc),
                        icon = Icons.Rounded.QrCodeScanner,
                        filled = false,
                        onClick = onOpenReceive,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Optical density profile selector
                ProfileSegmentedPill(
                    selected = profile,
                    enabled = true,
                    onSelect = onSelectProfile,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(
                        R.string.profile_meta,
                        profile.colorCount,
                        profile.gridSize,
                        profile.targetFps,
                        formatBytes(profile.nominalBytesPerSec),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )

                if (compact) Spacer(modifier = Modifier.height(20.dp))
            }
        }

        // Bottom session card with quick Loopback button
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = 1.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenHistory)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (lastEntry == null) {
                            stringResource(R.string.card_label_session)
                        } else {
                            when (lastEntry.direction) {
                                TransferDirection.RX -> stringResource(R.string.card_label_last_rx)
                                TransferDirection.TX -> stringResource(R.string.card_label_last_tx)
                                TransferDirection.LOOPBACK -> stringResource(R.string.card_label_last_loop)
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.muted,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = lastEntry?.fileName ?: "${history.size}",
                        style = if (lastEntry == null) {
                            MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp)
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        color = palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (lastEntry == null) {
                            stringResource(R.string.card_hint_offline)
                        } else {
                            stringResource(
                                R.string.card_meta_entry,
                                formatBytes(lastEntry.payloadBytes),
                                lastEntry.sourceBlocks,
                                lastEntry.sha256Short,
                            )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Button(
                    onClick = onRunLoopback,
                    enabled = !loopbackRunning,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentSoft,
                        contentColor = palette.accent,
                        disabledContainerColor = palette.surfaceMuted,
                        disabledContentColor = palette.muted,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = if (loopbackRunning) {
                            stringResource(R.string.action_loopback_running)
                        } else {
                            stringResource(R.string.action_loopback)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AirGapTheme.palette
    val bg = if (filled) palette.accent else palette.surface
    val fg = if (filled) palette.onAccent else palette.text
    val subFg = if (filled) palette.onAccent.copy(alpha = 0.82f) else palette.muted
    val iconTint = if (filled) palette.onAccent else palette.accent
    val iconBg = if (filled) palette.onAccent.copy(alpha = 0.16f) else palette.accentSoft
    val border = if (filled) null else BorderStroke(1.dp, palette.border)

    Surface(
        modifier = modifier.height(176.dp),
        shape = RoundedCornerShape(24.dp),
        color = bg,
        border = border,
        shadowElevation = if (filled) 2.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onClick)
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = iconBg,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
                    color = fg,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                    color = subFg,
                    maxLines = 2,
                )
            }
        }
    }
}
