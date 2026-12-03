package com.vocamoney.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.EmptyHalo
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.GlowBackground
import com.vocamoney.core.designsystem.ListRow
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors

private const val PAGES = 3

/**
 * S01–S03: what the app does, one spoken example, and the privacy promise, before anything
 * is asked for. No permission is requested here; the microphone is asked for on first tap.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    GlowBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (page < PAGES - 1) {
                    TextButton(onClick = onDone) {
                        Text(stringResource(R.string.onboarding_skip), color = VocaColors.TextSecondary)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterVertically),
            ) {
                when (page) {
                    0 -> Page(DuoGlyph.MIC, R.string.onboarding_1_title, R.string.onboarding_1_body) {
                        GlassCard {
                            Text(stringResource(R.string.onboarding_1_example), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.onboarding_1_result), style = MaterialTheme.typography.bodyLarge, color = VocaColors.BrandGreen)
                        }
                    }
                    1 -> Page(DuoGlyph.CHECK, R.string.onboarding_2_title, R.string.onboarding_2_body) {}
                    else -> Page(DuoGlyph.LOCK, R.string.onboarding_3_title, R.string.onboarding_3_body) {
                        GlassCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = Spacing.xs)) {
                            ListRow(DuoGlyph.PHONE, stringResource(R.string.onboarding_privacy_local), null)
                            ListRow(DuoGlyph.MIC, stringResource(R.string.onboarding_privacy_audio), null)
                            ListRow(DuoGlyph.CLOCK, stringResource(R.string.onboarding_privacy_transcript), null)
                            ListRow(DuoGlyph.TRASH, stringResource(R.string.onboarding_privacy_delete), null)
                        }
                    }
                }
            }
            Dots(page)
            Spacer(Modifier.height(Spacing.m))
            NeonButton(
                text = stringResource(if (page < PAGES - 1) R.string.onboarding_next else R.string.onboarding_start),
                onClick = { if (page < PAGES - 1) page++ else onDone() },
                modifier = Modifier.fillMaxWidth(),
            )
            if (page > 0) {
                TextButton(onClick = { page-- }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.onboarding_back), color = VocaColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun Page(glyph: DuoGlyph, title: Int, body: Int, extra: @Composable () -> Unit) {
    EmptyHalo(glyph)
    Text(
        stringResource(title),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary, textAlign = TextAlign.Center)
    extra()
}

@Composable
private fun Dots(page: Int) {
    val label = stringResource(R.string.onboarding_page, page + 1, PAGES)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        repeat(PAGES) { i ->
            Box(
                Modifier
                    .size(if (i == page) 18.dp else 6.dp, 6.dp)
                    .clip(CircleShape)
                    .background(if (i == page) VocaColors.BrandGreen else VocaColors.Surface3),
            )
        }
    }
}
