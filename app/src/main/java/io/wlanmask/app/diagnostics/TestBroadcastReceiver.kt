package io.wlanmask.app.diagnostics

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.wlanmask.app.ui.MainActivity

/**
 * QA helper: `adb shell am broadcast -a io.wlanmask.app.RUN_TEST` opens the app and
 * runs the tunnel self test. `-e screen game|settings|terminal|secret` navigates.
 */
class TestBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val screen = intent.getStringExtra("screen") ?: "test"
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_DEBUG_SCREEN, screen),
        )
    }

    companion object {
        const val ACTION = "io.wlanmask.app.RUN_TEST"
    }
}
