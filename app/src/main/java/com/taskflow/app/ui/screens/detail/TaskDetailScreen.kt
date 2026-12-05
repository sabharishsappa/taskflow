package com.taskflow.app.ui.screens.detail

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.AppContainer

@Composable
fun TaskDetailScreen(taskId: Long, container: AppContainer, mainViewModel: MainViewModel, onBack: () -> Unit, onEdit: () -> Unit, onOpenTask: (Long) -> Unit, onAddSubtaskDetailed: () -> Unit) { Text("TODO") }
