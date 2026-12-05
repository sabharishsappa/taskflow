package com.taskflow.app.ui.screens.calendar

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import com.taskflow.app.ui.state.MainViewModel

@Composable
fun CalendarScreen(viewModel: MainViewModel, selectedDate: Long, onSelectDate: (Long) -> Unit, onOpenTask: (Long) -> Unit) { Text("TODO") }
