package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryEntity
import com.example.data.model.ColorPalette
import com.example.data.model.IconCatalog
import com.example.ui.components.Eyebrow
import com.example.ui.components.contentOn

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorSheet(
    initialCategory: CategoryEntity?,
    nextSortOrder: Int,
    onDismiss: () -> Unit,
    onSave: (CategoryEntity) -> Unit
) {
    var name by remember(initialCategory) { mutableStateOf(initialCategory?.name ?: "") }
    var iconKey by remember(initialCategory) { mutableStateOf(initialCategory?.iconKey ?: "spark") }
    var colorArgb by remember(initialCategory) { mutableLongStateOf(initialCategory?.colorArgb ?: ColorPalette.swatches[5]) }
    var nameError by remember { mutableStateOf(false) }
    val accent = ColorPalette.colorFromArgb(colorArgb)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 20.dp)
                .testTag("category_editor"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(IconCatalog.resolve(iconKey), null, tint = contentOn(accent), modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Eyebrow(if (initialCategory == null) "New category" else "Edit category")
                    Text(name.ifBlank { "Untitled" }, style = MaterialTheme.typography.headlineSmall)
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; if (nameError) nameError = false },
                label = { Text("Category name") },
                placeholder = { Text("e.g. Fitness, Learning") },
                isError = nameError,
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_name_input")
            )
            Eyebrow("Icon")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IconCatalog.allIcons.forEach { opt ->
                    val sel = opt.key == iconKey
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (sel) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow)
                            .then(if (sel) Modifier.border(2.dp, accent, RoundedCornerShape(16.dp)) else Modifier)
                            .clickable { iconKey = opt.key },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(opt.icon, opt.label, tint = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Eyebrow("Colour")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ColorPalette.swatches.forEach { sw ->
                    val c = ColorPalette.colorFromArgb(sw)
                    val sel = sw == colorArgb
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable { colorArgb = sw },
                        contentAlignment = Alignment.Center
                    ) {
                        if (sel) Icon(Icons.Rounded.Check, null, tint = contentOn(c), modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .clickable {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            nameError = true
                        } else {
                            onSave(
                                CategoryEntity(
                                    id = initialCategory?.id ?: 0L,
                                    name = trimmed,
                                    iconKey = iconKey,
                                    colorArgb = colorArgb,
                                    isDefault = initialCategory?.isDefault ?: false,
                                    sortOrder = initialCategory?.sortOrder ?: nextSortOrder
                                )
                            )
                        }
                    }
                    .testTag("save_category_button"),
                shape = CircleShape,
                color = accent
            ) {
                Text(
                    if (initialCategory == null) "Create category" else "Save category",
                    style = MaterialTheme.typography.titleSmall,
                    color = contentOn(accent),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 17.dp)
                )
            }
        }
    }
}
