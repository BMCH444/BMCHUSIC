package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.icons.AppIcons

/** Which of the user's playlists something goes into: tick any number, then add. */
@Composable
fun PlaylistPickerSheet(
    playlists: List<UserPlaylist>,
    loading: Boolean,
    onAdd: (List<UserPlaylist>) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var query by remember { mutableStateOf("") }
    val shown = remember(playlists, query) { filterPlaylists(playlists, query) { it.title } }
    AppSheet(onDismiss, title = stringResource(R.string.add_to_playlist), scrolls = false) {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            item { SheetRow(stringResource(R.string.new_playlist), closing(onNew), icon = AppIcons.Add, tint = MaterialTheme.colorScheme.primary) }
            if (playlists.size > SEARCHABLE_FROM) {
                item {
                    SearchField(query, { query = it }, stringResource(R.string.find_a_playlist), Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
                }
            }
            when {
                loading && playlists.isEmpty() -> item {
                    Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    }
                }
                playlists.isEmpty() -> item { Note(stringResource(R.string.no_playlists_yet)) }
                shown.isEmpty() -> item { Note(stringResource(R.string.no_playlists_match, query.trim())) }
            }
            items(shown, key = { it.playlistId }) { playlist ->
                val ticked = playlist.playlistId in chosen
                MediaRow(
                    title = playlist.title,
                    subtitle = playlist.subtitle,
                    thumbnailUrl = playlist.thumbnailUrl.artworkAt(ROW_ART_PX),
                    onClick = { chosen = if (ticked) chosen - playlist.playlistId else chosen + playlist.playlistId },
                    selected = ticked,
                )
            }
        }
        Button(
            onClick = closing { onAdd(playlists.filter { it.playlistId in chosen }) },
            enabled = chosen.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 10.dp),
        ) {
            Text(
                if (chosen.isEmpty()) stringResource(R.string.add_to_playlist)
                else pluralStringResource(R.plurals.add_to_playlists_count, chosen.size, chosen.size),
            )
        }
    }
}

/** A list shorter than this is quicker to look through than to search. */
private const val SEARCHABLE_FROM = 6

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
    )
}

/**
 * Names a new playlist.
 *
 * @param onDevice it is kept on the phone rather than on the account, where
 *   there is no question of who can see it.
 */
@Composable
fun NewPlaylistSheet(onDevice: Boolean, onCreate: (String, PlaylistPrivacy) -> Unit, onDismiss: () -> Unit) {
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    NameSheet(
        title = stringResource(R.string.new_playlist),
        initial = "",
        confirm = stringResource(R.string.create_playlist),
        onConfirm = { onCreate(it, privacy) },
        onDismiss = onDismiss,
        note = stringResource(if (onDevice) R.string.saved_on_this_device else R.string.saved_to_youtube_music_account),
    ) {
        if (!onDevice) {
            Text(
                stringResource(R.string.who_can_see_it),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
            )
            ChoiceBar(
                PlaylistPrivacy.entries.map { stringResource(it.label()) },
                privacy.ordinal,
                { privacy = PlaylistPrivacy.entries[it] },
            )
        }
    }
}

private fun PlaylistPrivacy.label(): Int = when (this) {
    PlaylistPrivacy.PRIVATE -> R.string.privacy_private
    PlaylistPrivacy.UNLISTED -> R.string.privacy_unlisted
    PlaylistPrivacy.PUBLIC -> R.string.privacy_public
}

/** Asks for one name, with the keyboard already up. */
@Composable
internal fun NameSheet(
    title: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    note: String? = null,
    extra: @Composable () -> Unit = {},
) {
    var name by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val valid = name.text.isNotBlank() && name.text != initial
    AppSheet(onDismiss, title = title) {
        val submit = closing { onConfirm(name.text.trim()) }
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 24.dp)) {
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            TextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text(stringResource(R.string.playlist_name)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                trailingIcon = if (name.text.isEmpty()) null else {
                    {
                        IconButton({ name = TextFieldValue("") }) {
                            Icon(AppIcons.Close, contentDescription = stringResource(R.string.clear_name), modifier = Modifier.size(20.dp))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { if (valid) submit() },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            extra()
            Button(submit, Modifier.fillMaxWidth().padding(top = 16.dp), enabled = valid) { Text(confirm) }
        }
    }
}
