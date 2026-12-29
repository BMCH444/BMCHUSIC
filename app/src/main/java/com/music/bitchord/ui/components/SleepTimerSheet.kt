package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.ui.icons.AppIcons
import java.util.Locale
import kotlinx.coroutines.delay

/** Stops the music later: after this song, or after a while. */
@Composable
fun SleepTimerSheet(onDismiss: () -> Unit) {
    val chosen by SleepTimer.minutes.collectAsStateWithLifecycle()
    val afterTrack by SleepTimer.afterTrack.collectAsStateWithLifecycle()
    val countdown = sleepTimerCountdown()
    val custom = chosen?.takeIf { it !in SleepTimer.PRESETS }
    var picking by remember { mutableStateOf(false) }
    AppSheet(onDismiss, title = stringResource(R.string.sleep_timer)) {
        Text(
            when {
                countdown != null -> stringResource(R.string.pause_countdown, countdown)
                afterTrack -> stringResource(R.string.pause_after_song)
                else -> stringResource(R.string.pause_after_a_while)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
        )
        if (picking) {
            CustomTimer(initial = custom ?: 90) { minutes ->
                SleepTimer.start(minutes)
                close()
            }
            return@AppSheet
        }
        SheetRow(stringResource(R.string.after_this_song), closing(SleepTimer::startAfterTrack), selected = afterTrack)
        SleepTimer.PRESETS.forEach { minutes ->
            SheetRow(
                if (minutes == 60) stringResource(R.string.one_hour) else pluralStringResource(R.plurals.minute_count, minutes, minutes),
                closing { SleepTimer.start(minutes) },
                selected = minutes == chosen,
            )
        }
        SheetRow(
            stringResource(R.string.sleep_timer_custom),
            { picking = true },
            value = custom?.let { durationText(it) },
            selected = custom != null,
        )
        if (chosen != null || afterTrack) {
            SheetRow(stringResource(R.string.turn_off_timer), closing(SleepTimer::cancel), icon = AppIcons.Close)
        }
    }
}

@Composable
private fun CustomTimer(initial: Int, onStart: (Int) -> Unit) {
    var minutes by remember { mutableIntStateOf(initial) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(durationText(minutes), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(vertical = 8.dp))
        Slider(
            value = SleepTimer.fractionOf(minutes),
            onValueChange = { minutes = SleepTimer.minutesAt(it) },
            modifier = Modifier.fillMaxWidth(),
        )
        Button({ onStart(minutes) }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(stringResource(R.string.start_sleep_timer))
        }
    }
}

@Composable
private fun durationText(minutes: Int): String = if (minutes >= 60) {
    stringResource(R.string.hours_minutes_short, minutes / 60, minutes % 60)
} else {
    stringResource(R.string.minutes_short, minutes)
}

/** "12:30" while a timer is counting down, null while none is. */
@Composable
private fun sleepTimerCountdown(): String? {
    val deadline by SleepTimer.deadline.collectAsStateWithLifecycle()
    val remaining by produceState(SleepTimer.remainingMs(), deadline) {
        while (deadline != null) {
            value = SleepTimer.remainingMs()
            delay(1_000)
        }
        value = null
    }
    return remaining?.let { "%d:%02d".format(Locale.ROOT, it / 60_000, it / 1000 % 60) }
}
