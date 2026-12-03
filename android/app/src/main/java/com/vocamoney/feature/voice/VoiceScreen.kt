package com.vocamoney.feature.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.vocamoney.R
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.MicButton
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors

/**
 * S04/S05 entry point in the Figma style. The mic stays disabled (grey) until slice L1 wires the
 * fake recognizer and parser; it never records in L0.
 */
@Composable
fun VoiceScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(
            text = stringResource(R.string.tab_voice),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        MicButton(
            icon = Icons.Rounded.Mic,
            contentDescription = stringResource(R.string.voice_mic_description),
            enabled = false,
            onClick = {},
            modifier = Modifier.padding(top = Spacing.l, bottom = Spacing.s),
        )
        Text(
            text = stringResource(R.string.voice_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.voice_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = VocaColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        StatusPill(stringResource(R.string.voice_building), PillTone.Pending, Modifier.padding(top = Spacing.s))
        Text(
            text = stringResource(R.string.voice_not_ready),
            style = MaterialTheme.typography.bodyMedium,
            color = VocaColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        SectionLabel(stringResource(R.string.voice_examples_title), Modifier.fillMaxWidth())
        GlassCard {
            listOf(R.string.voice_example_1, R.string.voice_example_2, R.string.voice_example_3).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
