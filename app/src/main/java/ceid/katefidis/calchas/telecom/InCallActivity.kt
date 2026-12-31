package ceid.katefidis.calchas.telecom

import ceid.katefidis.calchas.MainActivity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ceid.katefidis.calchas.ui.incall.InCallScreen
import ceid.katefidis.calchas.data.UserSettings
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.ui.theme.CalchasTheme
import ceid.katefidis.calchas.ui.theme.ThemeChoice

/**
 * The in-call screen. Shows over the lock screen and turns the screen on. The service darkens the
 * display against the ear.
 */
class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        if (savedInstanceState == null) answerIfAsked(intent)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(UserSettings())
            CalchasTheme(ThemeChoice.of(settings)) {
                val calls by CallManager.ui.collectAsStateWithLifecycle()
                val audio by CallManager.audio.collectAsStateWithLifecycle()
                LaunchedEffect(calls.isEmpty()) { if (calls.isEmpty()) finish() }
                InCallScreen(calls, audio, onAddCall = {
                    // The keypad of the app; the notification leads back to the call.
                    startActivity(Intent(Intent.ACTION_DIAL).setClass(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        answerIfAsked(intent)
    }

    /** The Answer button of the notification. */
    private fun answerIfAsked(intent: Intent) {
        if (intent.action == ANSWER) CallManager.answer(intent.getIntExtra(CallActionReceiver.EXTRA_ID, 0))
    }

    companion object {
        const val ANSWER = "ceid.katefidis.calchas.ANSWER"

        fun intent(context: Context) = Intent(context, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
    }
}
