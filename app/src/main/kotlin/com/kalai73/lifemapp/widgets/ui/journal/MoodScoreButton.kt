package com.kalai73.lifemapp.widgets.ui.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalai73.lifemapp.widgets.R
import com.kalai73.lifemapp.widgets.core.designsystem.LucideIcons
import com.kalai73.lifemapp.widgets.ui.Ic
import com.kalai73.lifemapp.widgets.ui.LocalTok
import com.kalai73.lifemapp.widgets.ui.framed

internal data class MoodOption(
    val score: Int,
    val icon: Int,
    val labelRes: Int,
    val color: Color,
)

internal val MOOD_OPTIONS = listOf(
    MoodOption(1, LucideIcons.CLOUD_LIGHTNING, R.string.mood_label_1, Color(0xFFEF4444)),
    MoodOption(2, LucideIcons.CLOUD_RAIN, R.string.mood_label_2, Color(0xFFF97316)),
    MoodOption(3, LucideIcons.CLOUD, R.string.mood_label_3, Color(0xFFEAB308)),
    MoodOption(4, LucideIcons.CLOUD_SUN, R.string.mood_label_4, Color(0xFF22C55E)),
    MoodOption(5, LucideIcons.SUN, R.string.mood_label_5, Color(0xFF10B981)),
)

/**
 * Compact 5-icon Mood Scorer placed inside Integrity directly above Reception / Coach (fd545871 / 62d8d580).
 * Tapping any icon opens the native Journal panel for today with that mood pre-selected.
 */
@Composable
internal fun MoodScoreButton(
    currentScore: Int?,
    onSelectMood: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = LocalTok.current
    Column(
        modifier
            .fillMaxWidth()
            .framed(t, if (t.predator) t.pd.panel else t.tint.copy(alpha = 0.5f), edge = t.accent.copy(alpha = 0.35f), cut = if (t.predator) 6.dp else 12.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            t.s(stringResource(R.string.mood_section_title)),
            style = if (t.predator) t.label(11.sp, t.dim) else t.caption(11.sp, t.dim).copy(fontWeight = FontWeight.SemiBold),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MOOD_OPTIONS.forEach { option ->
                val selected = currentScore == option.score
                val label = stringResource(option.labelRes)
                val shape = if (t.predator) t.shape(4.dp) else RoundedCornerShape(8.dp)
                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(shape)
                        .background(if (selected) option.color.copy(alpha = 0.18f) else Color.Transparent)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) option.color else t.line.copy(alpha = 0.4f),
                            shape = shape,
                        )
                        .clickable { onSelectMood(option.score) }
                        .semantics { contentDescription = "$label (${option.score}/5)" },
                    contentAlignment = Alignment.Center,
                ) {
                    Ic(
                        res = option.icon,
                        size = 20.dp,
                        tint = if (selected) option.color else option.color.copy(alpha = 0.72f),
                    )
                }
            }
        }
    }
}
