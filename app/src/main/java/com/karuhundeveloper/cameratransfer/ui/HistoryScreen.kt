package com.karuhundeveloper.cameratransfer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.core.TransferDirection
import com.karuhundeveloper.cameratransfer.core.TransferEntry
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import com.karuhundeveloper.cameratransfer.util.formatBytes
import com.karuhundeveloper.cameratransfer.util.formatDuration
import com.karuhundeveloper.cameratransfer.util.formatRate
import com.karuhundeveloper.cameratransfer.util.formatTime
import kotlin.math.roundToInt

private enum class LogFilter { ALL, RX, TX, LOOPBACK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    entries: List<TransferEntry>,
    onBack: () -> Unit,
    onRequestClear: () -> Unit,
) {
    val palette = AirGapTheme.palette
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var inspected by remember { mutableStateOf<TransferEntry?>(null) }

    val filtered = remember(entries, filter) {
        when (filter) {
            LogFilter.ALL -> entries
            LogFilter.RX -> entries.filter { it.direction == TransferDirection.RX }
            LogFilter.TX -> entries.filter { it.direction == TransferDirection.TX }
            LogFilter.LOOPBACK -> entries.filter { it.direction == TransferDirection.LOOPBACK }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), tint = palette.text)
            }
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
                modifier = Modifier.weight(1f),
            )
            if (entries.isNotEmpty()) {
                IconButton(onClick = onRequestClear) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_clear), tint = palette.muted)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LogFilter.entries.forEach { f ->
                val label = when (f) {
                    LogFilter.ALL -> stringResource(R.string.filter_all)
                    LogFilter.RX -> stringResource(R.string.filter_rx)
                    LogFilter.TX -> stringResource(R.string.filter_tx)
                    LogFilter.LOOPBACK -> stringResource(R.string.filter_loopback)
                }
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accentSoft,
                        selectedLabelColor = palette.accent,
                    ),
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { entry ->
                    TransferRowCard(entry = entry, onClick = { inspected = entry })
                }
            }
        }
    }

    inspected?.let { entry ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { inspected = null },
            sheetState = sheetState,
            containerColor = palette.surface,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            ) {
                Text(
                    text = stringResource(R.string.inspector_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = entry.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.accent,
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(10.dp))

                val elapsedSec = (entry.elapsedMs / 1000f).coerceAtLeast(0.01f)
                StatRow(stringResource(R.string.stat_profile), "${entry.profile.name} (${entry.profile.colorCount}c)")
                StatRow(stringResource(R.string.stat_size), formatBytes(entry.payloadBytes))
                StatRow(stringResource(R.string.stat_blocks), "${entry.sourceBlocks}")
                StatRow(stringResource(R.string.stat_frames), "${entry.framesSeen}")
                StatRow(stringResource(R.string.stat_dropped), "${entry.framesDropped}")
                StatRow(stringResource(R.string.stat_rs_fixed), "${entry.rsErrorsCorrected}")
                StatRow(stringResource(R.string.stat_overhead), "+${String.format("%.1f", entry.overheadPercent)}%")
                entry.avgCalibration?.let {
                    StatRow(stringResource(R.string.stat_calibration), "${(it * 100f).roundToInt()}%")
                }
                StatRow(stringResource(R.string.stat_elapsed), formatDuration(elapsedSec))
                StatRow(stringResource(R.string.stat_rate), formatRate(entry.payloadBytes / elapsedSec))
                StatRow(stringResource(R.string.stat_sha256), entry.sha256Short)
            }
        }
    }
}

@Composable
private fun TransferRowCard(
    entry: TransferEntry,
    onClick: () -> Unit,
) {
    val palette = AirGapTheme.palette
    val badgeColor = when (entry.direction) {
        TransferDirection.RX -> palette.success
        TransferDirection.TX -> palette.accent
        TransferDirection.LOOPBACK -> palette.warningText
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeColor.copy(alpha = 0.14f),
            ) {
                Text(
                    text = entry.direction.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatBytes(entry.payloadBytes)} · ${entry.sourceBlocks} blk · +${String.format("%.1f", entry.overheadPercent)}% oh",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = palette.muted,
                )
            }
            Text(
                text = formatTime(entry.timestampMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = palette.muted,
            )
        }
    }
}
