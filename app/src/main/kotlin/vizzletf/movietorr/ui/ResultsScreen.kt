package vizzletf.movietorr.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import movietorr.core.AddResult
import movietorr.core.HiddenReason
import movietorr.core.Movie
import movietorr.core.Ranked
import movietorr.core.Release
import vizzletf.movietorr.Actions
import vizzletf.movietorr.Episodes
import vizzletf.movietorr.R
import vizzletf.movietorr.Search
import vizzletf.movietorr.SendState
import vizzletf.movietorr.UiState

@Composable
fun ResultsScreen(state: UiState, search: Search, actions: Actions) {
    val preferences = state.settings.preferences
    val ranked = remember(search, preferences) { search.ranked(preferences) }
    val seasons = remember(search.movie, search.releases) { search.seasons() }
    val asksSeason = seasons.size > 1 && search.season == null
    var showHidden by rememberSaveable(search.movie?.id, search.season) { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 600.dp) {
            Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(vertical = 14.dp)) {
                    top(state, search, ranked, seasons, asksSeason, actions)
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(vertical = 14.dp)) {
                    if (!asksSeason) list(search, ranked, showHidden, { showHidden = !showHidden }, actions)
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp)) {
                top(state, search, ranked, seasons, asksSeason, actions)
                if (!asksSeason) list(search, ranked, showHidden, { showHidden = !showHidden }, actions)
            }
        }
    }
}

private fun LazyListScope.top(
    state: UiState,
    search: Search,
    ranked: Ranked,
    seasons: List<Int>,
    asksSeason: Boolean,
    actions: Actions,
) {
    val movie = search.movie
    item { BackBar(if (movie == null) search.text else null, actions::back) }
    if (movie != null) item { MovieHead(movie, actions) }
    state.recents.firstOrNull { it.movie.id == movie?.id }?.let { recent ->
        val sent = recent.sent
        // the release card itself already says so for what was sent just now
        if (sent != null && state.sends.values.none { it is SendState.Done && it.hash == sent.hash }) {
            item {
                Panel(Modifier.padding(bottom = 12.dp)) {
                    Quiet(stringResource(R.string.sent_before, dateWords(sent.at)))
                    Text(sent.title, fontSize = 15.sp, lineHeight = 20.sp)
                    QuietButton(stringResource(R.string.remove), Modifier.fillMaxWidth()) { actions.forget(recent) }
                }
            }
        }
    }
    if (search.loading) {
        item {
            Panel {
                Strong(stringResource(R.string.loading_releases))
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
        }
        return
    }
    if (search.isSilent) {
        item { Silent(actions) }
        return
    }
    if (seasons.size > 1) {
        item {
            Column(Modifier.padding(bottom = 8.dp)) {
                if (asksSeason) Strong(stringResource(R.string.which_season))
                Chips {
                    seasons.forEach { number ->
                        Chip(stringResource(R.string.season, number), search.season == number) { actions.season(number) }
                    }
                }
            }
        }
    }
    if (movie == null || asksSeason) return
    val best = ranked.best
    item {
        if (best != null) {
            ReleaseCard(state, best, actions, stringResource(R.string.best), withDetails = true)
        } else {
            NothingSuits(ranked)
        }
    }
    item { FilterChips(state, search, actions) }
}

private fun LazyListScope.list(
    search: Search,
    ranked: Ranked,
    showHidden: Boolean,
    onHidden: () -> Unit,
    actions: Actions,
) {
    if (search.loading) return
    val others = if (search.movie == null) ranked.shown else ranked.shown.drop(1)
    if (others.isNotEmpty()) {
        item { Label(stringResource(if (search.movie == null) R.string.all_releases else R.string.others)) }
        releases(others, actions)
    } else if (search.movie == null && !search.isSilent) {
        item { Panel { Strong(stringResource(R.string.none_at_all)) } }
    }
    if (ranked.hiddenCount > 0) {
        item {
            Box(Modifier.padding(top = 14.dp, bottom = 4.dp)) {
                ListRow(
                    stringResource(R.string.hidden, ranked.hiddenCount),
                    ranked.hidden.map { (reason, found) -> "${reason.word()}: ${found.size}" }.joinToString(),
                    index = 0,
                    count = 1,
                    onClick = onHidden,
                )
            }
        }
        if (showHidden) {
            ranked.hidden.forEach { (reason, found) ->
                item { Label(reason.word()) }
                releases(found, actions)
            }
        }
    }
}

private fun LazyListScope.releases(found: List<Release>, actions: Actions) =
    itemsIndexed(found, key = { _, release -> release.torrent.key }) { index, release ->
        ListRow(release.headline(), release.facts(), index, found.size, onClick = { actions.details(release) })
    }

@Composable
private fun MovieHead(movie: Movie, actions: Actions) = Row(
    Modifier.padding(top = 4.dp, bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    FilmMark(Modifier.size(54.dp, 80.dp))
    Column(Modifier.weight(1f)) {
        Text(movie.name, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
        Quiet(movie.facts())
        Text(
            stringResource(if (movie.isSeries) R.string.wrong_series else R.string.wrong_film),
            Modifier.clickable(role = Role.Button, onClick = actions::wrongMovie).heightIn(min = 40.dp).padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            textDecoration = TextDecoration.Underline,
        )
    }
}

@Composable
private fun Silent(actions: Actions) = Panel {
    Strong(stringResource(R.string.source_silent))
    Quiet(stringResource(R.string.source_silent_text))
    MainButton(stringResource(R.string.retry), Modifier.padding(top = 8.dp), onClick = actions::retry)
}

@Composable
private fun NothingSuits(ranked: Ranked) = Panel {
    when {
        ranked.hiddenCount == 0 -> Strong(stringResource(R.string.none_at_all))
        ranked.hidden.keys == setOf(HiddenReason.CAM) -> Strong(stringResource(R.string.only_cam))
        else -> Strong(stringResource(R.string.none_yet))
    }
    if (ranked.hiddenCount > 0) Quiet(stringResource(R.string.none_text))
}

@Composable
private fun FilterChips(state: UiState, search: Search, actions: Actions) {
    val preferences = state.settings.preferences
    val filters = search.filters
    val isSeries = search.movie?.isSeries == true
    Box(Modifier.padding(top = 10.dp)) {
        Chips {
            Chip(
                if (isSeries) stringResource(R.string.up_to_gb_episode, preferences.maxEpisodeGb)
                else stringResource(R.string.up_to_gb, preferences.maxFilmGb),
                filters.size,
            ) { actions.filters(filters.copy(size = it)) }
            Chip(
                preferences.voices.singleOrNull()?.word() ?: stringResource(R.string.my_voices),
                filters.voice,
            ) { actions.filters(filters.copy(voice = it)) }
            Chip(stringResource(R.string.only_hdr), filters.hdrOnly) { actions.filters(filters.copy(hdrOnly = it)) }
        }
    }
}

@Composable
fun ReleaseCard(state: UiState, release: Release, actions: Actions, caption: String?, withDetails: Boolean) = Panel {
    val send = state.sends[release.torrent.key]
    if (send is SendState.Done) {
        val there = send.result == AddResult.ALREADY_THERE
        Strong(stringResource(if (there) R.string.already_there else R.string.sent), MaterialTheme.colorScheme.tertiary)
    } else if (caption != null) {
        Quiet(caption)
    }
    Strong(release.headline())
    Quiet(release.facts())
    when (send) {
        is SendState.Done -> {
            Quiet(
                stringResource(
                    when (send.result) {
                        AddResult.SAVED -> R.string.sent_text
                        AddResult.WAITING_FOR_PEERS -> R.string.sent_waiting
                        AddResult.ALREADY_THERE -> R.string.already_there_text
                    },
                ),
            )
        }
        is SendState.Failed -> Text(
            stringResource(send.reason),
            color = MaterialTheme.colorScheme.error,
            fontSize = 14.sp,
            lineHeight = 19.sp,
        )
        else -> Unit
    }
    if (state.hasServer && send !is SendState.Done) {
        MainButton(
            stringResource(if (send == SendState.Working) R.string.sending else R.string.to_server),
            Modifier.padding(top = 8.dp),
            enabled = send != SendState.Working,
        ) { actions.send(release) }
    }
    if (!state.hasServer) {
        MainButton(stringResource(R.string.open_magnet), Modifier.padding(top = 8.dp)) { actions.openMagnet(release) }
    }
    Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.hasServer) {
            QuietButton(stringResource(R.string.watch_here), Modifier.weight(1.3f), enabled = send != SendState.Working) {
                actions.watch(release)
            }
        }
        if (send is SendState.Done && send.result != AddResult.ALREADY_THERE) {
            QuietButton(stringResource(R.string.undo), Modifier.weight(1f)) { actions.undo(release) }
        } else {
            Box(Modifier.weight(1f)) { MoreButton(release, actions, withDetails, withMagnet = state.hasServer) }
        }
    }
}

@Composable
private fun MoreButton(release: Release, actions: Actions, withDetails: Boolean, withMagnet: Boolean) {
    var open by remember { mutableStateOf(false) }
    QuietButton(stringResource(R.string.more), Modifier.fillMaxWidth()) { open = true }
    DropdownMenu(open, { open = false }) {
        @Composable
        fun entry(text: String, onClick: (Release) -> Unit) = DropdownMenuItem(
            text = { Text(text, fontSize = 16.sp) },
            onClick = {
                open = false
                onClick(release)
            },
        )
        if (withDetails) entry(stringResource(R.string.release_details), actions::details)
        if (withMagnet) entry(stringResource(R.string.open_magnet), actions::openMagnet)
        entry(stringResource(R.string.copy_magnet), actions::copyMagnet)
        if (release.torrent.hash != null) entry(stringResource(R.string.copy_hash), actions::copyHash)
        entry(stringResource(R.string.share), actions::shareMagnet)
        if (release.torrent.url.isNotEmpty()) {
            entry(stringResource(R.string.tracker_page), actions::openPage)
        }
    }
}

@Composable
fun DetailsScreen(state: UiState, release: Release, actions: Actions) = Page {
    item { BackBar(null, actions::back) }
    item { ReleaseCard(state, release, actions, caption = null, withDetails = false) }
    item {
        Panel(Modifier.padding(top = 14.dp)) {
            Text(release.torrent.title, fontSize = 15.sp, lineHeight = 21.sp)
            Quiet((release.torrent.trackers + release.torrent.date).filter { it.isNotEmpty() }.joinToString())
        }
    }
}

@Composable
fun EpisodesDialog(episodes: Episodes, actions: Actions) = AlertDialog(
    onDismissRequest = actions::closeEpisodes,
    confirmButton = { TextButton(actions::closeEpisodes) { Text(stringResource(R.string.close)) } },
    title = { Text(stringResource(R.string.which_episode)) },
    text = {
        LazyColumn {
            itemsIndexed(episodes.files) { _, file ->
                Text(
                    file.name,
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { actions.play(episodes.hash, file) }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 12.dp),
                )
            }
        }
    },
)
