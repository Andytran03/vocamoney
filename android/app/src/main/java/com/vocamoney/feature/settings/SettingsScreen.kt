package com.vocamoney.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import com.vocamoney.R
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
@Composable
fun SettingsScreen(categoryCount: Int) {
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
        }

        SectionLabel(stringResource(R.string.settings_group_data))
        Column(Modifier.fillMaxWidth().glass().padding(vertical = Spacing.xs)) {
            ListRow(
                glyph = DuoGlyph.CATEGORY,
                title = stringResource(R.string.settings_categories_title),
                subtitle = stringResource(R.string.settings_categories, categoryCount),
            )
        }

        Text(
            stringResource(R.string.coming_in_slice),
            style = MaterialTheme.typography.bodyMedium,
            color = VocaColors.TextMuted,
            modifier = Modifier.padding(top = Spacing.m, start = Spacing.xs),
        )
    }
}
