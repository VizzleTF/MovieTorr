package vizzletf.movietorr

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import vizzletf.movietorr.ui.App

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()
    private val askNotifications = registerForActivityResult(RequestPermission()) { model.refreshPermissions() }
    private val askLocalNetwork = registerForActivityResult(RequestPermission()) { model.onLocalNetworkAnswer() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) {
                // the system ignores an app that opens another one from the background
                repeatOnLifecycle(Lifecycle.State.STARTED) { model.effects.collect(::run) }
            }
            BackHandler(enabled = state.settings.ready && state.stack.size > 1) {
                if (model.leaveOrBack()) moveTaskToBack(true)
            }
            App(state, model)
        }
    }

    override fun onStart() {
        super.onStart()
        model.onStart()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        // reopening from the recent apps list replays the old intent
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        when (intent.action) {
            Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT) ?: intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            else -> null
        }?.let { model.openShared(it.toString()) }
        intent.data?.takeIf { it.scheme == Notifier.SCHEME }?.let { model.openWatch(it.schemeSpecificPart) }
    }

    private fun run(effect: Effect) {
        when (effect) {
            is Effect.Open -> open(effect)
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
            Effect.AskNotifications ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            Effect.AskLocalNetwork -> if (Build.VERSION.SDK_INT >= 37) askLocalNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            Effect.OpenNotificationSettings -> startActivity(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName)
                } else {
                    Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri())
                },
            )
            Effect.OpenLanguage ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    startActivity(Intent(SystemSettings.ACTION_APP_LOCALE_SETTINGS, packageUri()))
                }
        }
    }

    private fun open(effect: Effect.Open) {
        val uri = Uri.parse(effect.url)
        val view = Intent(Intent.ACTION_VIEW)
        if (effect.type == null) view.data = uri else view.setDataAndType(uri, effect.type)
        try {
            startActivity(view)
        } catch (_: ActivityNotFoundException) {
            if (effect.helper != null) model.lacks(effect.helper) else say(R.string.no_browser)
        }
    }

    private fun packageUri() = Uri.fromParts("package", packageName, null)

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
