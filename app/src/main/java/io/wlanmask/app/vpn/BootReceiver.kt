package io.wlanmask.app.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import io.wlanmask.app.MaskApp
import io.wlanmask.app.Logs
import io.wlanmask.app.data.SettingsCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Starts the tunnel after a reboot when the user opted in. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.applicationContext as MaskApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app.settings.ensureLoaded()
                if (!settings.autoStart) return@launch
                if (VpnService.prepare(context) != null) {
                    Logs.w("Boot", "auto-start skipped: VPN consent missing")
                    return@launch
                }
                val i = Intent(context, MaskVpnService::class.java)
                    .setAction(MaskVpnService.ACTION_START)
                    .putExtra(MaskVpnService.EXTRA_SETTINGS, SettingsCodec.encode(settings))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(i)
                } else {
                    context.startService(i)
                }
                Logs.i("Boot", "auto-start requested")
            } catch (t: Throwable) {
                Logs.w("Boot", "auto-start failed: ${t.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
