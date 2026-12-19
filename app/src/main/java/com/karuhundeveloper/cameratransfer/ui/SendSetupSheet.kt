package com.karuhundeveloper.cameratransfer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.codec.TransferProfile
import com.karuhundeveloper.cameratransfer.core.FileGateway
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import com.karuhundeveloper.cameratransfer.util.formatBytes
import com.karuhundeveloper.cameratransfer.util.formatDuration
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendSetupSheet(
    selectedFile: FileGateway.ReadFile?,
    initialProfile: TransferProfile,
    onPickFile: () -> Unit,
    onStartStream: (profile: TransferProfile, compress: Boolean, passphrase: String?) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val palette = AirGapTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var profile by remember { mutableStateOf(initialProfile) }
    var compress by remember { mutableStateOf(true) }
    var encrypt by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    val emptyPassMsg = stringResource(R.string.msg_passphrase_empty)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.send_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.send_sheet_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // File picker card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surfaceMuted,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedFile?.fileName ?: "No file selected",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selectedFile != null) {
                            Text(
                                text = "${formatBytes(selectedFile.bytes.size)} · ${selectedFile.mimeType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onPickFile,
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = stringResource(
                                if (selectedFile == null) R.string.action_choose_file else R.string.action_change_file,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            ProfileSegmentedPill(
                selected = profile,
                enabled = true,
                onSelect = { profile = it },
            )

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.send_opt_compress), style = MaterialTheme.typography.bodyLarge, color = palette.text)
                    Text(stringResource(R.string.send_opt_compress_desc), style = MaterialTheme.typography.labelSmall, color = palette.muted)
                }
                Switch(checked = compress, onCheckedChange = { compress = it })
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.send_opt_encrypt), style = MaterialTheme.typography.bodyLarge, color = palette.text)
                    }
                    Text(stringResource(R.string.send_opt_encrypt_desc), style = MaterialTheme.typography.labelSmall, color = palette.muted)
                }
                Switch(checked = encrypt, onCheckedChange = { encrypt = it })
            }

            if (encrypt) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text(stringResource(R.string.send_passphrase_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (selectedFile != null) {
                val estEnv = selectedFile.bytes.size + 64 + (if (encrypt) 44 else 0)
                val estK = maxOf(1, ceil(estEnv.toDouble() / profile.symbolSize).toInt())
                val est0 = estK.toFloat() / profile.targetFps.toFloat()
                val est35 = est0 / 0.65f

                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selectedFile.bytes.size > FileGateway.MAX_RECOMMENDED_BYTES) {
                        palette.warningBackground
                    } else {
                        palette.accentSoft
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.send_estimate_label),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selectedFile.bytes.size > FileGateway.MAX_RECOMMENDED_BYTES) {
                                palette.warningText
                            } else {
                                palette.accent
                            },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.send_estimate_value,
                                estK,
                                formatBytes(estEnv),
                                formatDuration(est0),
                                formatDuration(est35),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.text,
                        )
                        if (selectedFile.bytes.size > FileGateway.MAX_RECOMMENDED_BYTES) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.send_size_warning),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.warningText,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = {
                    if (selectedFile == null) {
                        onPickFile()
                    } else if (encrypt && passphrase.isBlank()) {
                        onShowMessage(emptyPassMsg)
                    } else {
                        onStartStream(profile, compress, if (encrypt) passphrase else null)
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (selectedFile == null) R.string.action_choose_file else R.string.action_start_stream,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
