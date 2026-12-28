package com.kalai73.lifemapp.widgets.ui.coach

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalai73.lifemapp.widgets.R
import com.kalai73.lifemapp.widgets.core.designsystem.LucideIcons
import com.kalai73.lifemapp.widgets.ui.Ic
import com.kalai73.lifemapp.widgets.ui.LocalTok
import com.kalai73.lifemapp.widgets.ui.framed

/** Compact admin-only Coach CTA card placed inside Integrity above Reception (fd18470a / 050df3d4). */
@Composable
internal fun CoachCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTok.current
    Row(
        modifier
            .fillMaxWidth()
            .framed(t, if (t.predator) t.pd.accentTint else t.accent.copy(alpha = 0.1f), edge = t.accent.copy(alpha = 0.55f), cut = if (t.predator) 6.dp else 12.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Ic(LucideIcons.MESSAGE_SQUARE, 16.dp, t.accent)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.s(stringResource(R.string.coach_title)),
                style = if (t.predator) t.label(13.sp, t.ink) else t.body(13.sp, t.ink, FontWeight.Bold),
            )
            Text(
                stringResource(R.string.coach_cta_subtitle),
                style = t.caption(10.sp, t.dim),
            )
        }
        Ic(LucideIcons.CHEVRON_RIGHT, 15.dp, t.accent)
    }
}
