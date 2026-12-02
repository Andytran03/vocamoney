package com.vocamoney.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.vocamoney.R
import com.vocamoney.core.designsystem.EmptyHalo
import com.vocamoney.core.designsystem.PillButton
import com.vocamoney.core.designsystem.SectionScreen
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors

/** S08b empty state in the Figma style. The entry list arrives in slice L1, filters in L4. */
@Composable
fun HistoryScreen(onStartVoice: () -> Unit) {
    SectionScreen(title = stringResource(R.string.history_title)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            EmptyHalo(Icons.Outlined.Inbox)
            Spacer(Modifier.height(Spacing.s))
            Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.history_empty_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = VocaColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.s))
            PillButton(text = stringResource(R.string.history_first_entry), onClick = onStartVoice)
            Spacer(Modifier.height(Spacing.s))
            Text(stringResource(R.string.coming_in_slice), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextMuted)
        }
    }
}
