package com.vocamoney.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.VocaMoneyApp
import com.vocamoney.domain.parser.ParseContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.ListRow
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.SectionScreen
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.glass

/**
 * S10 in the Figma style. Shows the seeded category count as proof the database is wired;
 * toggles for bank notifications and AI arrive with their slices, so they are not shown yet.
 */
/** What a privacy action reported, shown under the buttons. */
sealed interface SettingsMessage {
    data class Exported(val count: Int) : SettingsMessage
    data class TranscriptsCleared(val count: Int) : SettingsMessage
    data object AllDeleted : SettingsMessage
    data object Failed : SettingsMessage
}

@Composable
fun SettingsRoute(app: VocaMoneyApp, categoryCount: Int, onReplayIntro: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<SettingsMessage?>(null) }
    val zone = ZoneId.of(ParseContext.DEFAULT_ZONE)
    // The user picks where the file goes (Storage Access Framework); the app needs no storage permission.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                message = try {
                    val result = app.ledgerRepository.exportCsv(zone)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(result.csv.toByteArray(Charsets.UTF_8)) }
                            ?: error("no output stream")
                    }
                    SettingsMessage.Exported(result.count)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SettingsMessage.Failed
                }
            }
        }
    }
    SettingsScreen(
        categoryCount = categoryCount,
        message = message,
        onExport = { exportLauncher.launch("vocamoney-${java.time.LocalDate.now(zone)}.csv") },
        onClearTranscripts = {
            scope.launch {
                message = runCatching { SettingsMessage.TranscriptsCleared(app.ledgerRepository.clearAllTranscripts()) }
                    .getOrDefault(SettingsMessage.Failed)
            }
        },
        onDeleteAll = {
            scope.launch {
                message = runCatching { app.ledgerRepository.deleteAllData(); SettingsMessage.AllDeleted }
                    .getOrDefault(SettingsMessage.Failed)
            }
        },
        onReplayIntro = onReplayIntro,
    )
}

/**
 * S10: permission status, privacy promises and the user's data controls (L6): export to CSV,
 * clear saved sentences, delete everything.
 */
@Composable
fun SettingsScreen(
    categoryCount: Int,
    message: SettingsMessage? = null,
    onExport: () -> Unit = {},
    onClearTranscripts: () -> Unit = {},
    onDeleteAll: () -> Unit = {},
    onReplayIntro: () -> Unit = {},
) {
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.settings_delete_all_title)) },
            text = { Text(stringResource(R.string.settings_delete_all_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    onDeleteAll()
                }) { Text(stringResource(R.string.settings_delete_all_confirm), color = VocaColors.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
    val context = LocalContext.current
    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    SectionScreen(title = stringResource(R.string.settings_title)) {
        SectionLabel(stringResource(R.string.settings_group_permissions))
        Column(Modifier.fillMaxWidth().glass().padding(vertical = Spacing.xs)) {
            ListRow(
                glyph = DuoGlyph.MIC,
                title = stringResource(R.string.settings_mic),
                subtitle = stringResource(R.string.settings_mic_note),
                trailing = {
                    if (micGranted) {
                        StatusPill(stringResource(R.string.settings_granted), PillTone.Success)
                    } else {
                        StatusPill(stringResource(R.string.settings_not_requested), PillTone.Neutral)
                    }
                },
            )
        }

        SectionLabel(stringResource(R.string.settings_group_privacy))
        Column(Modifier.fillMaxWidth().glass().padding(vertical = Spacing.xs)) {
            ListRow(
                glyph = DuoGlyph.LOCK,
                title = stringResource(R.string.settings_raw_audio),
                subtitle = stringResource(R.string.settings_raw_audio_note),
                trailing = { DuoIcon(DuoGlyph.CHECK, contentDescription = null, color = VocaColors.BrandGreen, modifier = Modifier.size(22.dp)) },
            )
            ListRow(
                glyph = DuoGlyph.PHONE,
                title = stringResource(R.string.settings_local_data),
                subtitle = stringResource(R.string.settings_privacy_note),
            )
            ListRow(
                glyph = DuoGlyph.CLOCK,
                title = stringResource(R.string.settings_transcript_retention),
                subtitle = stringResource(R.string.settings_transcript_retention_note),
            )
            ListRow(
                glyph = DuoGlyph.WALLET,
                title = stringResource(R.string.settings_no_backup),
                subtitle = stringResource(R.string.settings_no_backup_note),
            )
        }

        SectionLabel(stringResource(R.string.settings_group_data))
        Column(Modifier.fillMaxWidth().glass().padding(vertical = Spacing.xs)) {
            ListRow(
                glyph = DuoGlyph.CATEGORY,
                title = stringResource(R.string.settings_categories_title),
                subtitle = stringResource(R.string.settings_categories, categoryCount),
            )
            ListRow(
                modifier = Modifier.clickable(role = Role.Button, onClick = onExport),
                glyph = DuoGlyph.SEND,
                title = stringResource(R.string.settings_export),
                subtitle = stringResource(R.string.settings_export_note),
            )
            ListRow(
                modifier = Modifier.clickable(role = Role.Button, onClick = onClearTranscripts),
                glyph = DuoGlyph.X,
                title = stringResource(R.string.settings_clear_transcripts),
                subtitle = stringResource(R.string.settings_clear_transcripts_note),
            )
            ListRow(
                modifier = Modifier.clickable(role = Role.Button) { confirmDeleteAll = true },
                glyph = DuoGlyph.TRASH,
                title = stringResource(R.string.settings_delete_all),
                subtitle = stringResource(R.string.settings_delete_all_note),
                titleColor = VocaColors.Danger,
            )
            ListRow(
                modifier = Modifier.clickable(role = Role.Button, onClick = onReplayIntro),
                glyph = DuoGlyph.INFO,
                title = stringResource(R.string.settings_replay_intro),
                subtitle = null,
            )
        }

        if (message != null) {
            Text(
                text = when (message) {
                    is SettingsMessage.Exported -> stringResource(R.string.settings_exported, message.count)
                    is SettingsMessage.TranscriptsCleared -> stringResource(R.string.settings_transcripts_cleared, message.count)
                    SettingsMessage.AllDeleted -> stringResource(R.string.settings_all_deleted)
                    SettingsMessage.Failed -> stringResource(R.string.settings_action_failed)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (message == SettingsMessage.Failed) VocaColors.Danger else VocaColors.BrandGreen,
                modifier = Modifier
                    .padding(top = Spacing.m, start = Spacing.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Text(
            stringResource(R.string.settings_later_note),
            style = MaterialTheme.typography.bodyMedium,
            color = VocaColors.TextMuted,
            modifier = Modifier.padding(top = Spacing.m, start = Spacing.xs),
        )
    }
}
