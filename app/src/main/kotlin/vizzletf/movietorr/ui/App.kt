package vizzletf.movietorr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import vizzletf.movietorr.Actions
import vizzletf.movietorr.Screen
import vizzletf.movietorr.UiState

@Composable
fun App(state: UiState, actions: Actions) = AppTheme(state.settings.theme) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.padding(WindowInsets.safeDrawing.asPaddingValues())) {
            if (!state.settings.ready) {
                SettingsScreen(state, actions, isSetup = true)
                return@Box
            }
            // coming back finds the list where it was left
            val places = rememberSaveableStateHolder()
            val screen = state.screen
            places.SaveableStateProvider(if (screen == Screen.Results) "${state.search?.movie?.id} ${state.search?.text}" else "${screen::class.simpleName} ${screen.hashCode()}") {
                when (screen) {
                    Screen.Home -> HomeScreen(state, actions)
                    Screen.Settings -> SettingsScreen(state, actions, isSetup = false)
                    is Screen.Lines -> LinesScreen(screen, actions)
                    is Screen.Choose -> ChooseScreen(screen, actions)
                    Screen.Results -> state.search?.let { ResultsScreen(state, it, actions) }
                    is Screen.Details -> DetailsScreen(state, screen.release, actions)
                }
            }
            state.episodes?.let { EpisodesDialog(it, actions) }
            state.missing?.let { MissingDialog(it, actions) }
        }
    }
}

/** One scrolling column, kept to a readable width on large screens. */
@Composable
fun Page(content: LazyListScope.() -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
        Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.Top,
        content = content,
    )
}
