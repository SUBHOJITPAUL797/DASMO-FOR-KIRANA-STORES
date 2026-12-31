package com.example.ui.hisab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldGreenDeep
import com.example.ui.theme.ZomatoCrimson
import com.example.voice.ModelDownloadProgress
import com.example.voice.TinyAsrLanguagePack

private val ModelIndigo = Color(0xFF4F46E5)
private val ModelIndigoBg = Color(0xFFEEF2FF)

@Composable
fun TinyAsrLanguageStrip(
    selectedPack: TinyAsrLanguagePack,
    readyPacks: Set<TinyAsrLanguagePack>,
    downloadingPack: TinyAsrLanguagePack?,
    onSelectPack: (TinyAsrLanguagePack) -> Unit,
    onManageModelsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OfflinePin,
                    contentDescription = null,
                    tint = if (selectedPack in readyPacks) EmeraldGreenDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (selectedPack in readyPacks) {
                        "TinyASR Offline • ${selectedPack.displayName}"
                    } else {
                        "TinyASR On-Device Language"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selectedPack in readyPacks) EmeraldGreenDeep else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onManageModelsClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tinyasr_manage_models_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Packs",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TinyAsrLanguagePack.entries.forEach { pack ->
                val isSelected = pack == selectedPack
                val isReady = pack in readyPacks
                val isDownloading = pack == downloadingPack
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) ModelIndigoBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) ModelIndigo else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectPack(pack) }
                        .testTag("tinyasr_lang_${pack.languageCode}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            isDownloading -> CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = ModelIndigo,
                                modifier = Modifier.size(13.dp)
                            )
                            isReady -> Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldGreenDeep)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = if (isSelected) ModelIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = pack.nativeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) ModelIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TinyAsrDownloadCard(
    pack: TinyAsrLanguagePack,
    progress: ModelDownloadProgress?,
    errorMessage: String?,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDownloading = progress != null && progress.pack == pack

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (errorMessage != null) CrimsonContainer else ModelIndigoBg,
        border = BorderStroke(
            1.dp,
            if (errorMessage != null) ZomatoCrimson.copy(alpha = 0.35f) else ModelIndigo.copy(alpha = 0.25f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (errorMessage != null) Icons.Rounded.ErrorOutline else Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = if (errorMessage != null) ZomatoCrimson else ModelIndigo,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isDownloading) {
                            progress.statusLabel
                        } else {
                            "Download ${pack.displayName} (${pack.nativeLabel}) offline model"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (errorMessage != null) ZomatoCrimson else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            errorMessage != null -> errorMessage
                            isDownloading -> {
                                val doneMb = progress.downloadedBytes / 1_048_576f
                                val totalMb = (progress.totalBytes.coerceAtLeast(1L)) / 1_048_576f
                                "%.1f / %.1f MB • Telegram TinyASR".format(doneMb, totalMb)
                            }
                            else -> "One-time ~${pack.approxDownloadMb} MB download from Telegram TinyASR. Runs 100% offline on your phone after."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isDownloading) {
                if (progress.fraction > 0f) {
                    LinearProgressIndicator(
                        progress = { progress.fraction },
                        color = ModelIndigo,
                        trackColor = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        color = ModelIndigo,
                        trackColor = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onCancelClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tinyasr_cancel_download_button")
                    ) {
                        Text("Cancel")
                    }
                }
            } else {
                Button(
                    onClick = onDownloadClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ModelIndigo),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tinyasr_download_pack_button")
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (errorMessage != null) "Retry Download" else "Download ${pack.displayName} (~${pack.approxDownloadMb} MB)",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun TinyAsrModelManagerDialog(
    readyPacks: Set<TinyAsrLanguagePack>,
    downloadingPack: TinyAsrLanguagePack?,
    progress: ModelDownloadProgress?,
    diskSizeMbProvider: (TinyAsrLanguagePack) -> Int,
    onDownloadPack: (TinyAsrLanguagePack) -> Unit,
    onDeletePack: (TinyAsrLanguagePack) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "TinyASR Offline Packs",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Powered by Telegram's quantized INT4 TinyASR models + Silero VAD. Download once and speak offline anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                TinyAsrLanguagePack.entries.forEach { pack ->
                    val isReady = pack in readyPacks
                    val isBusy = downloadingPack == pack
                    val mbLabel = if (isReady) "${diskSizeMbProvider(pack)} MB on device" else "~${pack.approxDownloadMb} MB download"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isReady) EmeraldContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${pack.displayName} (${pack.nativeLabel})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isBusy && progress != null && progress.totalBytes > 0L) {
                                        "Downloading ${(progress.fraction * 100).toInt()}%…"
                                    } else {
                                        mbLabel
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isReady) EmeraldGreenDeep else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            when {
                                isBusy -> CircularProgressIndicator(
                                    strokeWidth = 2.5.dp,
                                    color = ModelIndigo,
                                    modifier = Modifier.size(22.dp)
                                )
                                isReady -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Ready offline",
                                        tint = EmeraldGreenDeep,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    IconButton(
                                        onClick = { onDeletePack(pack) },
                                        modifier = Modifier.testTag("tinyasr_delete_${pack.languageCode}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove ${pack.displayName} pack",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                else -> TextButton(
                                    onClick = { onDownloadPack(pack) },
                                    enabled = downloadingPack == null,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tinyasr_dialog_download_${pack.languageCode}")
                                ) {
                                    Text("Download", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    )
}
