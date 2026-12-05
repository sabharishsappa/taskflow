package com.taskflow.app.ui.screens.tasks

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import com.taskflow.app.ui.state.MainViewModel

@Composable
fun TasksScreen(viewModel: MainViewModel, onOpenTask: (Long) -> Unit) { Text("TODO") }
