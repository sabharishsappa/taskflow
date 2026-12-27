package com.sappa.sable.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sappa.sable.R
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable

/** One screen, shown once: the three gestures worth knowing, and the choice to make Sable the home app. */
@Composable
fun Welcome(isDefaultHome: Boolean, onSetDefault: () -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Sable.colors.background)
            // Keeps touches from reaching the home screen underneath.
            .pointerInput(Unit) {}
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = HomeMargin, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Label(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = Sable.type.title)
        Label(stringResource(R.string.welcome_intro), color = Sable.colors.secondary)
        Spacer(Modifier.height(4.dp))
        Hint(stringResource(R.string.welcome_up), stringResource(R.string.welcome_up_does))
        Hint(stringResource(R.string.welcome_down), stringResource(R.string.welcome_down_does))
        Hint(stringResource(R.string.welcome_hold), stringResource(R.string.welcome_hold_does))
        Hint(stringResource(R.string.welcome_hold_app), stringResource(R.string.welcome_hold_app_does))
        Spacer(Modifier.height(12.dp))
        if (!isDefaultHome) {
            Label(
                text = stringResource(R.string.set_default),
                style = Sable.type.heading,
                modifier = Modifier.pressable(onClick = onSetDefault).heightIn(min = 48.dp).wrapContentHeight(),
            )
        }
        Label(
            text = stringResource(if (isDefaultHome) R.string.welcome_start else R.string.welcome_later),
            style = Sable.type.heading,
            color = if (isDefaultHome) Sable.colors.text else Sable.colors.secondary,
            modifier = Modifier.pressable(onClick = onDone).heightIn(min = 48.dp).wrapContentHeight(),
        )
    }
}

@Composable
private fun Hint(gesture: String, result: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Label(gesture, Modifier.weight(1f))
        Label(result, Modifier.weight(1f), color = Sable.colors.secondary)
    }
}
