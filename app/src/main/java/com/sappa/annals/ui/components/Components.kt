package com.sappa.annals.ui.components

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckBox
import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sappa.annals.core.text.RichText
import com.sappa.annals.core.time.Dates
import com.sappa.annals.data.db.AttachmentEntity
import com.sappa.annals.data.db.CategoryEntity
import com.sappa.annals.data.db.EntrySummary
import com.sappa.annals.data.db.TagEntity
import com.sappa.annals.data.files.AttachmentStore
import com.sappa.annals.export.formatSize
import com.sappa.annals.ui.theme.LocalAnnalsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

val CategoryIcons: Map<String, ImageVector> = linkedMapOf(
    "health" to Icons.Outlined.MedicalServices,
    "hospital" to Icons.Outlined.LocalHospital,
    "family" to Icons.Outlined.FamilyRestroom,
    "finance" to Icons.Outlined.Payments,
    "bank" to Icons.Outlined.AccountBalance,
    "home" to Icons.Outlined.Home,
    "vehicle" to Icons.Outlined.DirectionsCar,
    "shield" to Icons.Outlined.Shield,
    "work" to Icons.Outlined.Work,
    "business" to Icons.Outlined.Business,
    "document" to Icons.Outlined.Description,
    "id" to Icons.Outlined.Badge,
    "travel" to Icons.Outlined.Flight,
    "education" to Icons.Outlined.School,
    "heart" to Icons.Outlined.Favorite,
    "star" to Icons.Outlined.Star,
    "other" to Icons.Outlined.Category,
)

fun categoryIcon(key: String?): ImageVector = CategoryIcons[key] ?: Icons.Outlined.Category

fun Long.asColor() = Color(this.toInt())

@Composable
fun CategoryBadge(category: CategoryEntity?, size: Dp = 36.dp) {
    val color = category?.color?.asColor() ?: MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(color.copy(alpha = if (LocalAnnalsColors.current.isDark) 0.22f else 0.13f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(categoryIcon(category?.icon), null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun TagPill(tag: TagEntity, selected: Boolean = false, onClick: (() -> Unit)? = null, small: Boolean = false) {
    val c = tag.color.asColor()
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(shape)
            .background(if (selected) c.copy(alpha = 0.9f) else c.copy(alpha = if (LocalAnnalsColors.current.isDark) 0.2f else 0.1f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (small) 8.dp else 10.dp, vertical = if (small) 2.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!selected) Box(Modifier.size(if (small) 6.dp else 7.dp).clip(CircleShape).background(c))
        if (!selected) Spacer(Modifier.width(5.dp))
        Text(
            tag.name,
            style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagRow(tags: List<TagEntity>, max: Int = 4) {
    if (tags.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.take(max).forEach { TagPill(it, small = true) }
        if (tags.size > max) Text("+${tags.size - max}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(6.dp))
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

/** Card used in every list: category badge, title, date, snippet, tags and indicators. */
@Composable
fun EntryCard(
    e: EntrySummary,
    category: CategoryEntity?,
    tags: List<TagEntity>,
    dateText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlightTerms: List<String> = emptyList(),
    compact: Boolean = false,
    timeText: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest),
        border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp)) {
            CategoryBadge(category, if (compact) 30.dp else 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        highlight(e.title.ifBlank { "Untitled entry" }, highlightTerms),
                        style = MaterialTheme.typography.titleMedium, color = colors.onSurface,
                        maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (e.isPinned) Icon(Icons.Outlined.PushPin, "Pinned", Modifier.padding(start = 6.dp).size(14.dp), tint = LocalAnnalsColors.current.gold)
                    if (e.isFavorite) Icon(Icons.Outlined.Star, "Favourite", Modifier.padding(start = 4.dp).size(14.dp), tint = LocalAnnalsColors.current.gold)
                    if (e.isSensitive) Icon(Icons.Outlined.Lock, "Sensitive", Modifier.padding(start = 4.dp).size(14.dp), tint = colors.onSurfaceVariant)
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(dateText, timeText, category?.name).joinToString("  ·  "),
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (e.attachmentCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Outlined.AttachFile, "Attachments", Modifier.size(14.dp), tint = colors.primary)
                        Text("${e.attachmentCount}", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    }
                    if (e.isDraft) {
                        Spacer(Modifier.width(8.dp))
                        Text("DRAFT", style = MaterialTheme.typography.labelSmall, color = colors.tertiary,
                            modifier = Modifier.border(1.dp, colors.tertiary, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp))
                    }
                }
                if (!compact) {
                    val snippet = if (e.isSensitive) "Sensitive entry — open to view" else RichText.snippet(e.snippet ?: "", highlightTerms, 150)
                    if (snippet.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(highlight(snippet, if (e.isSensitive) emptyList() else highlightTerms), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (tags.isNotEmpty()) { Spacer(Modifier.height(8.dp)); TagRow(tags) }
                }
            }
        }
    }
}

@Composable
fun highlight(text: String, terms: List<String>): AnnotatedString {
    if (terms.isEmpty()) return AnnotatedString(text)
    val bg = MaterialTheme.colorScheme.tertiaryContainer
    val fg = MaterialTheme.colorScheme.onTertiaryContainer
    return remember(text, terms, bg) {
        buildAnnotatedString {
            append(text)
            RichText.matchRanges(text, terms).forEach { r ->
                addStyle(SpanStyle(background = bg, color = fg, fontWeight = FontWeight.SemiBold), r.first, r.last + 1)
            }
        }
    }
}

/** Asynchronously decrypted thumbnail (cached in memory by the store). */
@Composable
fun AttachmentThumb(store: AttachmentStore, a: AttachmentEntity, size: Dp = 72.dp, onClick: (() -> Unit)? = null) {
    val bmp by produceState<Bitmap?>(null, a.blobHash) {
        value = withContext(Dispatchers.IO) { runCatching { store.thumbnail(a.blobHash) }.getOrNull() }
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), a.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(fileIcon(a.mime, a.name), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size * 0.4f))
        }
    }
}

fun fileIcon(mime: String, name: String): ImageVector {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("image/") -> Icons.Outlined.Image
        mime == "application/pdf" -> Icons.Outlined.PictureAsPdf
        ext in setOf("xls", "xlsx", "csv", "ods") || mime.contains("spreadsheet") || mime.contains("excel") -> Icons.Outlined.GridOn
        ext in setOf("doc", "docx", "odt", "rtf") || mime.contains("word") -> Icons.Outlined.Article
        mime.startsWith("text/") -> Icons.Outlined.TextSnippet
        else -> Icons.Outlined.InsertDriveFile
    }
}

fun fileTypeLabel(mime: String, name: String): String {
    val ext = name.substringAfterLast('.', "").uppercase()
    return when {
        ext.isNotEmpty() && ext.length <= 5 -> ext
        mime == "application/pdf" -> "PDF"
        mime.startsWith("image/") -> "Image"
        else -> "File"
    }
}

@Composable
fun AttachmentRow(store: AttachmentStore, a: AttachmentEntity, onClick: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    Surface(
        onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder), modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AttachmentThumb(store, a, 52.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${fileTypeLabel(a.mime, a.name)} · ${formatSize(a.size)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing?.invoke()
        }
    }
}

/** Renders the Markdown subset with Material typography. */
@Composable
fun RichTextView(markdown: String, modifier: Modifier = Modifier, highlightTerms: List<String> = emptyList(), onToggleCheck: ((Int) -> Unit)? = null, compact: Boolean = false, maxBlocks: Int = Int.MAX_VALUE) {
    val blocks = remember(markdown, maxBlocks) { RichText.parse(markdown).let { all -> if (all.size > maxBlocks) all.take(maxBlocks) else all }.dropLastWhile { it is RichText.Block.Blank } }
    val body = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
    val gutter = if (compact) 22.dp else 28.dp
    val boxSize = if (compact) 16.dp else 20.dp
    val colors = MaterialTheme.colorScheme
    val hlBg = colors.tertiaryContainer
    Column(modifier.animateContentSize()) {
        blocks.forEachIndexed { index, b ->
            fun spans(list: List<RichText.Span>): AnnotatedString = buildAnnotatedString {
                list.forEach { s ->
                    val start = length
                    append(s.text)
                    addStyle(
                        SpanStyle(
                            fontWeight = if (s.bold) FontWeight.Bold else null,
                            fontStyle = if (s.italic) androidx.compose.ui.text.font.FontStyle.Italic else null,
                            textDecoration = if (s.strike) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                            fontFamily = if (s.code) androidx.compose.ui.text.font.FontFamily.Monospace else null,
                            background = if (s.code) colors.surfaceContainerHigh else Color.Unspecified,
                        ), start, length,
                    )
                }
                val full = toString()
                RichText.matchRanges(full, highlightTerms).forEach { r -> addStyle(SpanStyle(background = hlBg), r.first, r.last + 1) }
            }
            val first = index == 0
            when (b) {
                is RichText.Block.Heading -> Text(
                    spans(b.spans),
                    style = (if (compact) MaterialTheme.typography.titleSmall else when (b.level) { 1 -> MaterialTheme.typography.titleLarge; else -> MaterialTheme.typography.titleMedium })
                        .copy(fontFamily = com.sappa.annals.ui.theme.Sans, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(top = if (first) 0.dp else if (compact) 6.dp else 12.dp, bottom = if (compact) 2.dp else 4.dp),
                )
                is RichText.Block.Paragraph -> Text(spans(b.spans), style = body, modifier = Modifier.padding(vertical = if (compact) 1.dp else 2.dp))
                is RichText.Block.Bullet -> Row(Modifier.padding(vertical = if (compact) 1.dp else 3.dp)) {
                    Text("•", style = body, color = colors.primary, fontWeight = FontWeight.Bold, modifier = Modifier.width(gutter).padding(start = 4.dp))
                    Text(spans(b.spans), style = body, modifier = Modifier.weight(1f))
                }
                is RichText.Block.Numbered -> Row(Modifier.padding(vertical = if (compact) 1.dp else 3.dp)) {
                    Text("${b.number}.", style = body.copy(fontFeatureSettings = "tnum"), color = colors.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(gutter))
                    Text(spans(b.spans), style = body, modifier = Modifier.weight(1f))
                }
                is RichText.Block.Check -> Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .then(if (onToggleCheck != null) Modifier.clickable { onToggleCheck(index) } else Modifier)
                        .padding(vertical = if (compact) 1.dp else 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    val lineH = with(androidx.compose.ui.platform.LocalDensity.current) { body.lineHeight.toDp() }
                    Box(Modifier.width(gutter).height(lineH), contentAlignment = Alignment.CenterStart) {
                        Icon(
                            if (b.checked) androidx.compose.material.icons.Icons.Filled.CheckBox else androidx.compose.material.icons.Icons.Outlined.CheckBoxOutlineBlank,
                            if (b.checked) "Ticked" else "Not ticked", Modifier.size(boxSize),
                            tint = if (b.checked) colors.primary.copy(alpha = 0.7f) else colors.onSurfaceVariant,
                        )
                    }
                    Text(spans(b.spans), style = body.copy(textDecoration = if (b.checked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null),
                        color = if (b.checked) colors.onSurfaceVariant.copy(alpha = 0.8f) else colors.onSurface, modifier = Modifier.weight(1f))
                }
                is RichText.Block.Quote -> Row(Modifier.padding(vertical = 4.dp).height(IntrinsicSize.Min)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(LocalAnnalsColors.current.gold))
                    Spacer(Modifier.width(10.dp))
                    Text(spans(b.spans), style = body.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), color = colors.onSurfaceVariant)
                }
                RichText.Block.Blank -> Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = false) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun InfoBanner(icon: ImageVector, text: String, modifier: Modifier = Modifier, tone: Color = MaterialTheme.colorScheme.secondaryContainer) {
    Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(tone).padding(12.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

fun relativeOrDate(epochDay: Long, format: (LocalDate) -> String): String {
    val rel = Dates.relative(epochDay)
    return if (rel.isNotEmpty()) rel else format(LocalDate.ofEpochDay(epochDay))
}

val ScreenPadding = PaddingValues(horizontal = 20.dp)

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Outlined.EditNote) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, LocalAnnalsColors.current.cardBorder)) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
