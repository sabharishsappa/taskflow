package com.sappa.sable.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Label

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    SettingsPage(stringResource(R.string.settings_privacy), onBack) {
        Fact(R.string.privacy_internet, R.string.privacy_internet_note)
        Fact(R.string.privacy_tracking, R.string.privacy_tracking_note)
        Fact(R.string.privacy_storage, R.string.privacy_storage_note)
        Fact(R.string.privacy_counts, R.string.privacy_counts_note)
        Fact(R.string.privacy_inbox, R.string.privacy_inbox_note)
        SectionTitle(stringResource(R.string.section_permissions))
        Fact(R.string.permission_panel, R.string.permission_panel_note)
        Fact(R.string.permission_delete, R.string.permission_delete_note)
        SectionTitle(stringResource(R.string.section_licences))
        Fact(R.string.licence_font, R.string.licence_font_note)
        Fact(R.string.licence_pixel, R.string.licence_pixel_note)
    }
}

@Composable
private fun Fact(title: Int, note: Int) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Label(stringResource(title))
        Label(stringResource(note), style = Sable.type.caption, color = Sable.colors.secondary)
    }
}
