package com.sappa.sable.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sappa.sable.R
import com.sappa.sable.model.ClockFormat
import com.sappa.sable.model.LauncherSettings
import com.sappa.sable.model.TextAlignment
import com.sappa.sable.theme.Sable
import com.sappa.sable.ui.common.Label
import com.sappa.sable.ui.common.pressable
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The current time. It wakes exactly when the display has to change, once a minute or once a second,
 * and not at all while the home screen is out of sight.
 */
@Composable
fun rememberTime(everySecond: Boolean): State<ZonedDateTime> {
    val time = remember { mutableStateOf(ZonedDateTime.now()) }
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    LaunchedEffect(everySecond, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Setting the clock or changing time zone moves the time without waiting for the next tick.
            val changed = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    time.value = ZonedDateTime.now()
                }
            }
            val filter = IntentFilter(Intent.ACTION_TIME_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED) }
            ContextCompat.registerReceiver(context, changed, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                while (true) {
                    time.value = ZonedDateTime.now()
                    val period = if (everySecond) 1_000L else 60_000L
                    delay(period - System.currentTimeMillis() % period)
                }
            } finally {
                context.unregisterReceiver(changed)
            }
        }
    }
    return time
}

@Composable
fun ClockBlock(
    settings: LauncherSettings,
    accessibilityActions: List<CustomAccessibilityAction>,
    onClock: () -> Unit,
    onDate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time by rememberTime(settings.showSeconds)
    val locale = LocalLocale.current.platformLocale
    val spoken = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "hmma"), locale) }
    val align = when (settings.homeAlignment) {
        TextAlignment.START -> Alignment.Start
        TextAlignment.CENTER -> Alignment.CenterHorizontally
        TextAlignment.END -> Alignment.End
    }
    Column(modifier, horizontalAlignment = align) {
        val description = stringResource(R.string.clock_description, spoken.format(time))
        BasicText(
            text = clockText(time, settings, locale),
            style = Sable.type.clock.copy(color = Sable.colors.text),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .semantics {
                    contentDescription = description
                    customActions = accessibilityActions
                }
                .pressable(label = stringResource(R.string.open), onClick = onClock),
        )
        if (settings.showDate) {
            val format = remember(locale) { DateTimeFormatter.ofPattern("EEE, MMM d", locale) }
            Label(
                text = format.format(time),
                style = Sable.type.date,
                color = Sable.colors.secondary,
                modifier = Modifier
                    .pressable(label = stringResource(R.string.open), onClick = onDate)
                    .heightIn(min = 48.dp)
                    .wrapContentHeight(),
            )
        }
    }
}

private fun clockText(time: ZonedDateTime, settings: LauncherSettings, locale: Locale) = buildAnnotatedString {
    val seconds = if (settings.showSeconds) ":ss" else ""
    if (settings.clockFormat == ClockFormat.H24) {
        append(DateTimeFormatter.ofPattern("HH:mm$seconds", locale).format(time))
    } else {
        append(DateTimeFormatter.ofPattern("h:mm$seconds", locale).format(time))
        withStyle(SpanStyle(fontSize = 0.28.em, letterSpacing = 0.em)) {
            append(" " + DateTimeFormatter.ofPattern("a", locale).format(time))
        }
    }
}
