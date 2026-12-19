package com.karuhundeveloper.cameratransfer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(
    onRunLoopback: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenHelp: () -> Unit,
    onRequestClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AirGapTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                text = stringResource(R.string.menu_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            MenuRow(
                icon = Icons.Rounded.Science,
                title = stringResource(R.string.menu_loopback),
                subtitle = stringResource(R.string.menu_loopback_desc),
                onClick = { onDismiss(); onRunLoopback() },
            )
            MenuRow(
                icon = Icons.Outlined.History,
                title = stringResource(R.string.menu_history),
                subtitle = stringResource(R.string.menu_history_desc),
                onClick = { onDismiss(); onOpenHistory() },
            )
            MenuRow(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.menu_help),
                subtitle = stringResource(R.string.menu_help_desc),
                onClick = { onDismiss(); onOpenHelp() },
            )
            HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 6.dp))
            MenuRow(
                icon = Icons.Outlined.DeleteOutline,
                title = stringResource(R.string.menu_clear),
                subtitle = null,
                onClick = { onDismiss(); onRequestClear() },
            )
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    val palette = AirGapTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = palette.text)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.muted)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpSheet(onDismiss: () -> Unit) {
    val palette = AirGapTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.help_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
            )
            Spacer(modifier = Modifier.height(14.dp))
            HelpSection(stringResource(R.string.help_fountain_title), stringResource(R.string.help_fountain_body))
            Spacer(modifier = Modifier.height(12.dp))
            HelpSection(stringResource(R.string.help_optical_title), stringResource(R.string.help_optical_body))
            Spacer(modifier = Modifier.height(12.dp))
            HelpSection(stringResource(R.string.help_privacy_title), stringResource(R.string.help_privacy_body))
        }
    }
}

@Composable
private fun HelpSection(title: String, body: String) {
    val palette = AirGapTheme.palette
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.accent,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.text,
        )
    }
}

@Composable
fun ClearLogDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_log_title)) },
        text = { Text(stringResource(R.string.clear_log_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_clear))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
