package com.taskflow.app.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import com.taskflow.app.ui.state.MainViewModel
import com.taskflow.app.domain.TaskFilter

@Composable
fun HomeScreen(viewModel: MainViewModel, onOpenTask: (Long) -> Unit, onOpenTasks: (TaskFilter?) -> Unit, onOpenCalendar: () -> Unit, onOpenSettings: () -> Unit) { Text("TODO") }
