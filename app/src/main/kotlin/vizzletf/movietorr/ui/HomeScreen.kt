package vizzletf.movietorr.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import movietorr.core.Movie
import vizzletf.movietorr.Actions
import vizzletf.movietorr.R
import vizzletf.movietorr.Screen
import vizzletf.movietorr.UiState

@Composable
fun HomeScreen(state: UiState, actions: Actions) = Page {
    item {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Title(stringResource(R.string.app_name), Modifier.weight(1f))
            IconButton(actions::openSettings) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
            }
        }
    }
    item { SearchField("", actions) }
    val watches = state.saved.watches
    if (watches.isNotEmpty()) {
        item { Label(stringResource(R.string.waiting)) }
        // news first
        val sorted = watches.sortedBy { it.news == null }
        itemsIndexed(sorted, key = { _, watch -> "wait ${watch.key}" }) { index, watch ->
            ListRow(
                title = watch.name(LocalResources.current),
                subtitle = watch.facts(),
                index = index,
                count = sorted.size,
                onClick = { actions.openWatch(watch.key) },
                film = watch.movie,
                badge = when {
                    watch.news == null -> null
                    watch.isDone -> stringResource(R.string.news)
                    else -> stringResource(R.string.new_episode)
                },
            )
        }
        if (!state.hasNotifications) {
            item {
                Panel(Modifier.padding(top = 12.dp)) {
                    Quiet(stringResource(R.string.notifications_off))
                    QuietButton(stringResource(R.string.turn_on), Modifier.fillMaxWidth(), onClick = actions::turnOnNotifications)
                }
            }
        }
    }
    val queue = state.saved.queue
    if (queue.isNotEmpty()) {
        item { Label(stringResource(R.string.queue)) }
        item {
            Panel {
                queue.forEach { queued ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(queued.torrent.title, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp)
                        TextButton({ actions.cancelQueued(queued.torrent.key) }) { Text(stringResource(R.string.cancel_queued)) }
                    }
                }
                Quiet(stringResource(R.string.queue_text))
                QuietButton(stringResource(R.string.send_now), Modifier.fillMaxWidth(), onClick = actions::sendQueued)
            }
        }
    }
    val recents = state.saved.recents
    if (recents.isEmpty() && watches.isEmpty()) {
        item {
            Panel(Modifier.padding(top = 16.dp)) {
                Strong(stringResource(R.string.home_title))
                Quiet(stringResource(R.string.home_text))
            }
        }
    } else if (recents.isNotEmpty()) {
        item { Label(stringResource(R.string.recent)) }
        itemsIndexed(recents, key = { _, recent -> recent.movie.id }) { index, recent ->
            ListRow(
                title = listOfNotNull(recent.movie.name, recent.movie.year).joinToString(),
                subtitle = recent.sent?.let { stringResource(R.string.on_server_since, dateWords(it.at)) }
                    ?: stringResource(R.string.opened_on, dateWords(recent.openedAt)),
                index = index,
                count = recents.size,
                onClick = { actions.pick(recent.movie) },
                film = recent.movie,
            )
        }
    }
}

@Composable
fun LinesScreen(screen: Screen.Lines, actions: Actions) = Page {
    item { BackBar(stringResource(R.string.which_line), actions::back) }
    rows(screen.lines) { line, index ->
        ListRow(line, null, index, screen.lines.size, onClick = { actions.find(line) })
    }
}

@Composable
fun ChooseScreen(screen: Screen.Choose, actions: Actions) = Page {
    item {
        BackBar(
            when {
                screen.loading -> stringResource(R.string.looking_for_film)
                screen.failed -> stringResource(R.string.lookup_failed)
                screen.movies.isEmpty() -> stringResource(if (screen.isOther) R.string.no_others else R.string.not_found)
                else -> stringResource(R.string.which_film)
            },
            actions::back,
        )
        Spacer(Modifier.height(8.dp))
    }
    item { SearchField(screen.text, actions) }
    if (screen.loading) {
        item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 20.dp)) }
        return@Page
    }
    if (screen.failed) {
        item {
            Panel(Modifier.padding(top = 12.dp)) {
                Quiet(stringResource(R.string.lookup_failed_text))
                MainButton(stringResource(R.string.retry), onClick = actions::retry)
            }
        }
    }
    item { Spacer(Modifier.height(12.dp)) }
    rows(screen.movies) { movie, index -> MovieRow(movie, index, screen.movies.size, actions) }
    item {
        QuietButton(stringResource(R.string.find_as_is), Modifier.fillMaxWidth().padding(top = 12.dp)) {
            actions.findAsIs(screen.text)
        }
    }
}

@Composable
private fun MovieRow(movie: Movie, index: Int, count: Int, actions: Actions) =
    ListRow(movie.name, movie.facts(), index, count, onClick = { actions.pick(movie) }, film = movie)

@Composable
private fun SearchField(initial: String, actions: Actions) {
    var text by rememberSaveable(initial) { mutableStateOf(initial) }
    Field(
        text,
        { text = it },
        stringResource(R.string.search_hint),
        options = KeyboardOptions(imeAction = ImeAction.Search),
        isSearch = true,
        onDone = { actions.find(text) },
    )
}

private fun <T> LazyListScope.rows(items: List<T>, row: @Composable (T, Int) -> Unit) =
    itemsIndexed(items) { index, item -> row(item, index) }
