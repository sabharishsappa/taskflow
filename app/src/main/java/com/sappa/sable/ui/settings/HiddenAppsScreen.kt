package com.sappa.sable.ui.settings

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sappa.sable.LauncherViewModel
import com.sappa.sable.R
import com.sappa.sable.model.AppDisplay
import com.sappa.sable.model.Catalog
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.AppLabel
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable

/** Hidden apps can be opened and restored here. The page can ask for the phone's own screen lock first. */
@Composable
fun HiddenAppsScreen(
    viewModel: LauncherViewModel,
    settings: LauncherSettings,
    catalog: Catalog,
    go: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val canLock = context.keyguard().isDeviceSecure
    // Not asked again after adding an app or turning the phone, only on a new visit.
    var unlocked by rememberSaveable { mutableStateOf(!settings.hiddenLock || !canLock) }
    val prompt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) unlocked = true else onBack()
    }
    val promptTitle = stringResource(R.string.settings_hidden)
    val promptText = stringResource(R.string.hidden_unlock)
    if (!unlocked) {
        LaunchedEffect(Unit) {
            // Deprecated in favour of BiometricPrompt, which would add a permission for the same result.
            @Suppress("DEPRECATION")
            val intent = context.keyguard().createConfirmDeviceCredentialIntent(promptTitle, promptText)
            if (intent != null) prompt.launch(intent) else unlocked = true
        }
        PageFrame(promptTitle, onBack) {}
        return
    }

    SettingsPage(promptTitle, onBack) {
        if (catalog.hidden.isEmpty()) Note(stringResource(R.string.hidden_empty))
        catalog.hidden.forEach { app ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = PageMargin, end = PageMargin - 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppLabel(
                    app = app,
                    style = Sable.type.body,
                    showIcon = settings.drawerDisplay == AppDisplay.ICON_AND_TEXT,
                    greyIcon = settings.greyIcons,
                    modifier = Modifier.weight(1f).pressable { viewModel.open(app.key) }.padding(vertical = 14.dp),
                )
                Label(
                    text = stringResource(R.string.restore),
                    color = Sable.colors.secondary,
                    modifier = Modifier.pressable { viewModel.restore(app) }.padding(12.dp),
                )
            }
        }
        NavRow(stringResource(R.string.hidden_add)) { go(Routes.ADD_HIDDEN) }
        if (canLock) {
            SwitchRow(
                stringResource(R.string.hidden_lock),
                settings.hiddenLock,
                stringResource(R.string.hidden_lock_note),
            ) { value -> viewModel.update { it.copy(hiddenLock = value) } }
        }
        Note(stringResource(R.string.hidden_note))
    }
}

private fun Context.keyguard() = getSystemService(KeyguardManager::class.java)
