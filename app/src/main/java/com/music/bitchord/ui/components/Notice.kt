package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A line that says something happened. [id] tells two alike apart, so the second one shows too. */
data class Notice(val id: Int, val message: String)

/** Where [notice] comes up and goes, with an action when there is one to offer. */
@Composable
fun NoticeHost(notice: Notice?, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: () -> Unit = {}) {
    AnimatedContent(
        targetState = notice,
        transitionSpec = { fadeIn() + slideInVertically { it / 2 } togetherWith fadeOut() },
        contentKey = { it?.id },
        label = "notice",
        modifier = modifier.fillMaxWidth(),
    ) { shown ->
        if (shown == null) return@AnimatedContent
        Surface(
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shown.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
                if (actionLabel != null) {
                    TextButton(onAction) { Text(actionLabel, color = MaterialTheme.colorScheme.inversePrimary) }
                }
            }
        }
    }
}
