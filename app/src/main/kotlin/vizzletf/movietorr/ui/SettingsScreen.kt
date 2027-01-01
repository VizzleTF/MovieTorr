package vizzletf.movietorr.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import movietorr.core.Preferences
import movietorr.core.Voice
import vizzletf.movietorr.Actions
import vizzletf.movietorr.BuildConfig
import vizzletf.movietorr.Check
import vizzletf.movietorr.R
import vizzletf.movietorr.Settings
import vizzletf.movietorr.ThemeMode
import vizzletf.movietorr.UiState

/** The same screen greets a new user, without the parts that have a good default. */
@Composable
fun SettingsScreen(state: UiState, actions: Actions, isSetup: Boolean) {
    val settings = state.settings
    val preferences = settings.preferences
    fun prefer(change: Preferences.() -> Preferences) = actions.change(settings.copy(preferences = preferences.change()))

    Page {
        item {
            if (isSetup) {
                Title(stringResource(R.string.app_name), Modifier.padding(vertical = 8.dp))
                Quiet(stringResource(R.string.setup_text))
            } else {
                BackBar(stringResource(R.string.settings), actions::back)
            }
        }
        item { Label(stringResource(R.string.quality)) }
        item {
            Choice(listOf(720, 1080, 2160), preferences.resolution, { "${it}p" }) { prefer { copy(resolution = it) } }
        }
        item { Label(stringResource(R.string.voices)) }
        item {
            Several(Voice.entries, preferences.voices, { it.word() }) { prefer { copy(voices = it) } }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp)
                    .toggleable(preferences.preferHdr, role = Role.Switch) { prefer { copy(preferHdr = it) } }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.prefer_hdr), fontSize = 17.sp)
                Switch(preferences.preferHdr, onCheckedChange = null)
            }
        }
        item { Label(stringResource(R.string.film_limit)) }
        item {
            Choice(listOf(5, 15, 30, 60, 100), preferences.maxFilmGb, { stringResource(R.string.gb, "$it") }) {
                prefer { copy(maxFilmGb = it) }
            }
        }
        item { Label(stringResource(R.string.episode_limit)) }
        item {
            Choice(listOf(1, 3, 6, 12, 25), preferences.maxEpisodeGb, { stringResource(R.string.gb, "$it") }) {
                prefer { copy(maxEpisodeGb = it) }
            }
        }
        item { Label(stringResource(R.string.torrserver)) }
        item {
            Address(
                settings.torrServer,
                stringResource(R.string.torrserver_hint),
                stringResource(R.string.torrserver_text),
                state.serverCheck,
                onChange = { actions.change(settings.copy(torrServer = it)) },
                onCheck = actions::checkServer,
            )
        }
        if (isSetup) {
            item {
                MainButton(stringResource(R.string.done), Modifier.padding(top = 24.dp)) {
                    actions.change(settings.copy(ready = true))
                }
            }
        } else {
            source(state, settings, actions)
        }
    }
}

private fun LazyListScope.source(state: UiState, settings: Settings, actions: Actions) {
    item { Label(stringResource(R.string.source)) }
    item {
        Address(
            settings.source,
            stringResource(R.string.source_hint),
            stringResource(R.string.source_text),
            state.sourceCheck,
            onChange = { actions.change(settings.copy(source = it)) },
            onCheck = actions::checkSource,
            canBeEmpty = true,
        )
    }
    item { Label(stringResource(R.string.theme)) }
    item {
        Choice(
            ThemeMode.entries,
            settings.theme,
            {
                stringResource(
                    when (it) {
                        ThemeMode.SYSTEM -> R.string.theme_system
                        ThemeMode.LIGHT -> R.string.theme_light
                        ThemeMode.DARK -> R.string.theme_dark
                    },
                )
            },
        ) { actions.change(settings.copy(theme = it)) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        item {
            Column(Modifier.padding(top = 20.dp)) {
                ListRow(stringResource(R.string.language), null, index = 0, count = 1, onClick = actions::openLanguage)
            }
        }
    }
    item { Label(stringResource(R.string.legal)) }
    item {
        Panel {
            Quiet(stringResource(R.string.legal_text))
            Quiet(stringResource(R.string.version, BuildConfig.VERSION_NAME))
        }
    }
}

@Composable
private fun <T> Choice(all: List<T>, chosen: T, name: @Composable (T) -> String, onChoose: (T) -> Unit) = Chips {
    all.forEach { option -> Chip(name(option), option == chosen, Role.RadioButton) { onChoose(option) } }
}

/** At least one option stays chosen. */
@Composable
private fun <T> Several(all: List<T>, chosen: Set<T>, name: @Composable (T) -> String, onChoose: (Set<T>) -> Unit) = Chips {
    all.forEach { option ->
        Chip(name(option), option in chosen) { on ->
            val next = if (on) chosen + option else chosen - option
            if (next.isNotEmpty()) onChoose(next)
        }
    }
}

@Composable
private fun Address(
    value: String,
    hint: String,
    text: String,
    check: Check?,
    onChange: (String) -> Unit,
    onCheck: () -> Unit,
    canBeEmpty: Boolean = false,
) = Panel {
    val canCheck = (canBeEmpty || value.isNotEmpty()) && check != Check.Working
    val focus = LocalFocusManager.current
    Field(
        value,
        { onChange(it.trim()) },
        hint,
        options = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
        ),
        onDone = {
            focus.clearFocus()
            if (canCheck) onCheck()
        },
    )
    Quiet(text)
    when (check) {
        is Check.Good -> {
            Text(
                stringResource(R.string.check_good, check.text),
                color = MaterialTheme.colorScheme.tertiary,
                fontSize = 14.sp,
            )
        }
        is Check.Bad -> Text(stringResource(check.reason), color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
        else -> Unit
    }
    QuietButton(
        stringResource(if (check == Check.Working) R.string.checking else R.string.check),
        Modifier.fillMaxWidth(),
        enabled = canCheck,
        onClick = onCheck,
    )
}
