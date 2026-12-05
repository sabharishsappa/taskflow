package com.taskflow.app.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.AppContainer

@Composable
fun TaskEditorScreen(container: AppContainer, mainViewModel: MainViewModel, taskId: Long?, parentId: Long?, initialDate: Long?, initialCategoryId: Long?, onClose: () -> Unit) { Text("TODO") }
