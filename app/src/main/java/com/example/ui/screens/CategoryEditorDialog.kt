package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.CategoryEntity
import com.example.data.model.ColorPalette
import com.example.data.model.IconCatalog

@Composable
fun CategoryEditorDialog(
    initialCategory: CategoryEntity?,
    nextSortOrder: Int,
    onDismiss: () -> Unit,
    onSave: (CategoryEntity) -> Unit
) {
    var name by remember(initialCategory) { mutableStateOf(initialCategory?.name ?: "") }
    var iconKey by remember(initialCategory) { mutableStateOf(initialCategory?.iconKey ?: "spark") }
    var colorArgb by remember(initialCategory) {
        mutableLongStateOf(initialCategory?.colorArgb ?: ColorPalette.swatches[5])
    }
    var nameError by remember { mutableStateOf(false) }

    var showIconMenu by remember { mutableStateOf(false) }
    var showColorMenu by remember { mutableStateOf(false) }

    val selectedIconOption = IconCatalog.allIcons.firstOrNull { it.key == iconKey }
        ?: IconCatalog.allIcons.first()
    val accent = ColorPalette.colorFromArgb(colorArgb)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (initialCategory != null) "Edit Category" else "New Category",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text("Category name") },
                    placeholder = { Text("e.g., Reading, Hydration, Study") },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text("Please enter a category name") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("category_name_input")
                )

                EditorOptionGroup(title = "Style") {
                    EditorDropdownRow(
                        label = "Icon",
                        valueText = selectedIconOption.label,
                        expanded = showIconMenu,
                        onExpandedChange = { showIconMenu = it },
                        dropdownTag = "category_icon_dropdown",
                        leadingPreview = {
                            Icon(
                                imageVector = selectedIconOption.icon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    ) {
                        IconCatalog.allIcons.forEach { opt ->
                            val selected = opt.key == iconKey
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = opt.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = opt.icon,
                                        contentDescription = null,
                                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (selected) {
                                    { SelectedCheckIcon() }
                                } else null,
                                onClick = {
                                    iconKey = opt.key
                                    showIconMenu = false
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    EditorDropdownRow(
                        label = "Colour",
                        valueText = swatchDisplayName(colorArgb),
                        expanded = showColorMenu,
                        onExpandedChange = { showColorMenu = it },
                        dropdownTag = "category_color_dropdown",
                        leadingPreview = {
                            ColorSwatchDot(color = accent, size = 16.dp)
                        }
                    ) {
                        ColorPalette.swatches.forEach { swatch ->
                            val selected = swatch == colorArgb
                            val swatchColor = ColorPalette.colorFromArgb(swatch)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = swatchDisplayName(swatch),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    ColorSwatchDot(color = swatchColor, size = 18.dp)
                                },
                                trailingIcon = if (selected) {
                                    { SelectedCheckIcon() }
                                } else null,
                                onClick = {
                                    colorArgb = swatch
                                    showColorMenu = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            val trimmed = name.trim()
                            if (trimmed.isEmpty()) {
                                nameError = true
                                return@Button
                            }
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
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_category_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
    }
}
