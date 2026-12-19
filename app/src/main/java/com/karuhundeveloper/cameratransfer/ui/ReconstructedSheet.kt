package com.karuhundeveloper.cameratransfer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.codec.PayloadEnvelope
import com.karuhundeveloper.cameratransfer.core.RxUiSnapshot
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import com.karuhundeveloper.cameratransfer.util.formatBytes
import com.karuhundeveloper.cameratransfer.util.formatDuration
import com.karuhundeveloper.cameratransfer.util.formatRate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconstructedSheet(
    rx: RxUiSnapshot,
    envelopeBytes: ByteArray,
    meta: PayloadEnvelope.Metadata,
    onSave: (PayloadEnvelope.Unpacked) -> Unit,
    onDiscard: () -> Unit,
) {
    val palette = AirGapTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var passphrase by remember { mutableStateOf("") }
    var unpacked by remember { mutableStateOf<PayloadEnvelope.Unpacked?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(envelopeBytes) {
        if (!meta.encrypted) {
            when (val res = PayloadEnvelope.unpack(envelopeBytes)) {
                is PayloadEnvelope.UnpackResult.Success -> unpacked = res.data
                is PayloadEnvelope.UnpackResult.Error -> errorMsg = res.reason
                PayloadEnvelope.UnpackResult.PassphraseRequired -> Unit
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDiscard,
        sheetState = sheetState,
        containerColor = palette.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (meta.encrypted && unpacked == null) {
                        Icons.Rounded.Lock
                    } else {
                        Icons.Rounded.CheckCircle
                    },
                    contentDescription = null,
                    tint = if (meta.encrypted && unpacked == null) palette.accent else palette.success,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(
                        if (meta.encrypted && unpacked == null) {
                            R.string.reconstructed_encrypted_title
                        } else {
                            R.string.reconstructed_title
                        },
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                )
            }

            val readyForPreview = unpacked
            if (readyForPreview != null) {
                Spacer(modifier = Modifier.height(12.dp))
                ReceivedFilePreview(
                    fileName = readyForPreview.fileName,
                    mimeType = readyForPreview.mimeType,
                    bytes = readyForPreview.payload,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.surfaceMuted,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = meta.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Text(
                        text = "${formatBytes(meta.originalSize)} · ${meta.mimeType}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.muted,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = palette.divider)
                    Spacer(modifier = Modifier.height(8.dp))

                    val prog = rx.progress
                    val drops = rx.noQuadDrops + rx.calibrationDrops + rx.rsDrops + rx.crcDrops
                    val effRate = if (rx.elapsedSec > 0f) meta.originalSize / rx.elapsedSec else 0f
                    StatRow(stringResource(R.string.stat_blocks), "${prog?.sourceBlocks ?: 0}")
                    StatRow(stringResource(R.string.stat_frames), "${rx.totalFramesSeen}")
                    StatRow(stringResource(R.string.stat_dropped), "$drops")
                    StatRow(stringResource(R.string.stat_rs_fixed), "${rx.rsErrorsCorrected}")
                    StatRow(stringResource(R.string.stat_overhead), "+${String.format("%.1f", (prog?.overheadRatio ?: 0f) * 100f)}%")
                    StatRow(stringResource(R.string.stat_elapsed), formatDuration(rx.elapsedSec))
                    StatRow(stringResource(R.string.stat_rate), formatRate(effRate))
                    StatRow(stringResource(R.string.stat_sha256), meta.shortHash)
                }
            }

            if (meta.encrypted && unpacked == null) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.reconstructed_enter_pass),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.send_passphrase_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (errorMsg != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.error,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDiscard,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(stringResource(R.string.action_discard))
                }
                Button(
                    onClick = {
                        val ready = unpacked
                        if (ready != null) {
                            onSave(ready)
                        } else if (meta.encrypted) {
                            when (val res = PayloadEnvelope.unpack(envelopeBytes, passphrase)) {
                                is PayloadEnvelope.UnpackResult.Success -> {
                                    unpacked = res.data
                                    errorMsg = null
                                }
                                is PayloadEnvelope.UnpackResult.Error -> errorMsg = res.reason
                                PayloadEnvelope.UnpackResult.PassphraseRequired -> errorMsg = "Enter passphrase"
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    modifier = Modifier.weight(1.4f).height(48.dp),
                ) {
                    Text(
                        stringResource(
                            if (meta.encrypted && unpacked == null) R.string.action_unlock else R.string.action_save_file,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatRow(label: String, value: String) {
    val palette = AirGapTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.muted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            ),
            color = palette.text,
        )
    }
}
