package com.kalai73.lifemapp.widgets.ui.sidepanel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kalai73.lifemapp.widgets.R
import com.kalai73.lifemapp.widgets.core.designsystem.LifeMappColors
import com.kalai73.lifemapp.widgets.core.designsystem.LucideIcons
import com.kalai73.lifemapp.widgets.core.model.Shortcut
import com.kalai73.lifemapp.widgets.core.presentation.ShortcutUi
import com.kalai73.lifemapp.widgets.core.presentation.panel.LinkExtractor
import com.kalai73.lifemapp.widgets.core.presentation.panel.PanelQuickLinkDomain
import com.kalai73.lifemapp.widgets.core.weblauncher.WebLauncher
import com.kalai73.lifemapp.widgets.ui.Ic
import com.kalai73.lifemapp.widgets.ui.LocalTok
import com.kalai73.lifemapp.widgets.ui.domainName
import com.kalai73.lifemapp.widgets.ui.framed
import java.util.UUID

/** Curated bundled Lucide icons offered in the quick link picker. */
private val QUICK_LINK_ICONS = listOf(
    "link", "globe", "mail", "calendar", "list-checks", "book-open",
    "music", "youtube", "video", "folder", "file-text", "code",
    "terminal", "briefcase", "wallet", "credit-card", "shopping-cart", "heart",
    "activity", "flame", "zap", "star", "house", "plane",
    "car", "coffee", "message-circle", "phone", "search", "shield",
    "key", "lightbulb", "target", "bookmark", "users", "graduation-cap",
)

/** Curated accent colors matching Life Mapp's palette; null means default theme ink. */
private val QUICK_LINK_COLORS = listOf(
    null,
    "#10B981",
    "#3B82F6",
    "#8B5CF6",
    "#EC4899",
    "#EF4444",
    "#F97316",
    "#F59E0B",
    "#84CC16",
    "#06B6D4",
    "#6366F1",
    "#14B8A6",
)

/**
 * Native dialog for creating or editing a quick link on a life domain (`lm_life_domains.quick_links`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickLinkEditorDialog(
    domains: List<PanelQuickLinkDomain>,
    initialDomainId: String,
    existing: ShortcutUi? = null,
    onSave: (domainId: String, link: Shortcut) -> Unit,
    onDelete: ((domainId: String, linkId: String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val t = LocalTok.current
    val editing = existing != null
    var selectedDomainId by rememberSaveable { mutableStateOf(initialDomainId) }
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(existing?.url.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(existing?.icon?.ifBlank { "link" } ?: "link") }
    var color by rememberSaveable { mutableStateOf(existing?.color) }

    val trimmedLabel = label.trim()
    val trimmedUrl = url.trim()
    val normalizedUrl = remember(trimmedUrl) {
        if (trimmedUrl.isBlank()) null
        else LinkExtractor.normalizeExternalUrl(trimmedUrl) ?: WebLauncher.normalizeUrl(trimmedUrl).takeIf { it.contains('.') || it.contains("://") }
    }
    val canSave = selectedDomainId.isNotBlank() && trimmedLabel.isNotEmpty() && normalizedUrl != null

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 440.dp)
                .heightIn(max = 660.dp)
                .imePadding()
                .framed(t, t.card, edge = t.line, cut = 12.dp)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (editing) R.string.quick_links_edit else R.string.quick_links_add),
                    style = t.label(16.sp, t.ink),
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Ic(LucideIcons.CLOSE, 16.dp, t.dim, stringResource(R.string.panel_close))
                }
            }

            // Domain selector (when adding and multiple domains exist)
            if (!editing && domains.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t.s(stringResource(R.string.quick_links_domain)), style = t.caption(11.sp, t.dim))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        domains.forEach { d ->
                            val selected = d.id == selectedDomainId
                            val title = "${d.position.toString().padStart(2, '0')} ${domainName(d.name, d.position)}"
                            PanelChip(title, selected) { selectedDomainId = d.id }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.quick_links_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text(stringResource(R.string.quick_links_url)) },
                singleLine = true,
                isError = trimmedUrl.isNotEmpty() && normalizedUrl == null,
                supportingText = if (trimmedUrl.isNotEmpty() && normalizedUrl == null) {
                    { Text(stringResource(R.string.panel_link_invalid)) }
                } else null,
                modifier = Modifier.fillMaxWidth(),
            )

            // Icon picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t.s(stringResource(R.string.quick_links_icon)), style = t.caption(11.sp, t.dim))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QUICK_LINK_ICONS.forEach { name ->
                        val selected = icon.equals(name, ignoreCase = true)
                        val drawable = LucideIcons.resolve(name) ?: LucideIcons.LINK
                        val tint = if (selected) {
                            LifeMappColors.parseHex(color) ?: t.accent
                        } else {
                            t.dim
                        }
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) t.tint else t.well.copy(alpha = 0.4f))
                                .border(1.dp, if (selected) t.accent else t.line, RoundedCornerShape(8.dp))
                                .clickable { icon = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            Ic(drawable, 16.dp, tint)
                        }
                    }
                }
                OutlinedTextField(
                    value = icon,
                    onValueChange = { icon = it },
                    label = { Text(stringResource(R.string.quick_links_icon_custom)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Color picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t.s(stringResource(R.string.quick_links_color)), style = t.caption(11.sp, t.dim))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QUICK_LINK_COLORS.forEach { hex ->
                        val selected = color.equals(hex, ignoreCase = true) || (color == null && hex == null)
                        val swatch = hex?.let { LifeMappColors.parseHex(it) } ?: t.dim
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (hex != null) swatch else t.well)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) t.ink else t.line,
                                    shape = CircleShape,
                                )
                                .clickable { color = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (hex == null) {
                                Text("×", style = t.caption(12.sp, t.dim))
                            }
                        }
                    }
                }
            }

            // Actions
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (editing && onDelete != null) {
                    TextButton(onClick = { onDelete(selectedDomainId, existing.id) }) {
                        Text(stringResource(R.string.item_remove), color = t.destructive)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.panel_cancel))
                }
                Spacer(Modifier.width(4.dp))
                TextButton(
                    enabled = canSave,
                    onClick = {
                        val finalUrl = normalizedUrl ?: return@TextButton
                        val shortcut = Shortcut(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            label = trimmedLabel,
                            url = finalUrl,
                            icon = icon.trim().ifBlank { "link" },
                            color = color,
                        )
                        onSave(selectedDomainId, shortcut)
                    },
                ) {
                    Text(stringResource(R.string.panel_save), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
