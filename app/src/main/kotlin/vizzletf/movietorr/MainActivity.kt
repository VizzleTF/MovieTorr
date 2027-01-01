package vizzletf.movietorr

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vizzletf.movietorr.ui.App

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { model.effects.collect(::run) }
            BackHandler(enabled = state.settings.ready && state.stack.size > 1) {
                if (model.leaveOrBack()) moveTaskToBack(true)
            }
            App(state, model)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        // reopening from the recent apps list replays the old intent
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val text = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> null
        }
        text?.let(model::openShared)
    }

    private fun run(effect: Effect) {
        when (effect) {
            is Effect.Open -> {
                val uri = Uri.parse(effect.url)
                val view = Intent(Intent.ACTION_VIEW)
                if (effect.type == null) view.data = uri else view.setDataAndType(uri, effect.type)
                try {
                    startActivity(view)
                } catch (_: ActivityNotFoundException) {
                    say(effect.noApp)
                }
            }
            is Effect.Share -> startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, effect.text),
                    null,
                ),
            )
            is Effect.Copy -> {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, effect.text))
                // newer systems show their own notice
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(R.string.copied)
            }
            is Effect.Message -> say(effect.text)
        }
    }

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
