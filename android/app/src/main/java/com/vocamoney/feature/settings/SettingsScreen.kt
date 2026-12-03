package com.vocamoney.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.CardTone
import com.vocamoney.core.designsystem.Icon3D
import com.vocamoney.core.designsystem.ListRow
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.SectionScreen
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.ToneCard
import com.vocamoney.core.designsystem.VocaColors

/**
 * S10 in the Figma style. Shows the seeded category count as proof the database is wired;
 * toggles for bank notifications and AI arrive with their slices, so they are not shown yet.
 */
@Composable
fun SettingsScreen(categoryCount: Int) {
    SectionScreen(title = stringResource(R.string.settings_title)) {
        SectionLabel(stringResource(R.string.settings_group_permissions))
        ToneCard(CardTone.Sky, contentPadding = PaddingValues(vertical = Spacing.xs)) {
            ListRow(
                icon = R.drawable.ic3d_mic,
                title = stringResource(R.string.settings_mic),
                subtitle = stringResource(R.string.settings_mic_note),
                trailing = { StatusPill(stringResource(R.string.settings_not_requested), PillTone.OnAccent) },
            )
        }

        SectionLabel(stringResource(R.string.settings_group_privacy))
        ToneCard(CardTone.Lavender, contentPadding = PaddingValues(vertical = Spacing.xs)) {
            ListRow(
                icon = R.drawable.ic3d_lock,
                title = stringResource(R.string.settings_raw_audio),
                subtitle = stringResource(R.string.settings_raw_audio_note),
                trailing = { Icon3D(R.drawable.ic3d_check, size = 24.dp) },
            )
            ListRow(
                icon = R.drawable.ic3d_phone,
                title = stringResource(R.string.settings_local_data),
                subtitle = stringResource(R.string.settings_privacy_note),
            )
        }

        SectionLabel(stringResource(R.string.settings_group_data))
        ToneCard(CardTone.Mint, contentPadding = PaddingValues(vertical = Spacing.xs)) {
            ListRow(
                icon = R.drawable.ic3d_tag,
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
