package com.sappa.sable.ui.settings

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R

@Composable
fun BackupScreen(viewModel: LauncherViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    fun say(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        if (file != null) viewModel.saveBackup(file) { say(if (it) R.string.backup_saved else R.string.backup_failed) }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) viewModel.loadBackup(file) { say(if (it) R.string.backup_loaded else R.string.backup_invalid) }
    }
    fun <T> ActivityResultLauncher<T>.launchOrSay(input: T) = try {
        launch(input)
    } catch (_: ActivityNotFoundException) {
        say(R.string.not_available)
    }

    SettingsPage(stringResource(R.string.settings_backup), onBack) {
        NavRow(stringResource(R.string.backup_save), stringResource(R.string.backup_save_note)) {
            save.launchOrSay("sable-backup.json")
        }
        NavRow(stringResource(R.string.backup_load), stringResource(R.string.backup_load_note)) {
            // Some file apps don't label .json files, so any file can be picked and is checked afterwards.
            load.launchOrSay(arrayOf("*/*"))
        }
        Note(stringResource(R.string.backup_note))
    }
}
