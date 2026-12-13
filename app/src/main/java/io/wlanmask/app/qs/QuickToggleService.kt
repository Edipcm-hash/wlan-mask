package io.wlanmask.app.qs

import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.wlanmask.app.MaskApp
import io.wlanmask.app.R
import io.wlanmask.app.data.SettingsCodec
import io.wlanmask.app.ui.MainActivity
import io.wlanmask.app.vpn.MaskVpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** One-tap connect/disconnect from the notification shade. */
class QuickToggleService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as MaskApp
        if (app.tunnelState.isRunning() || MaskVpnService.instance != null) {
            startFg(Intent(this, MaskVpnService::class.java).setAction(MaskVpnService.ACTION_STOP))
            updateTile()
            return
        }
        if (VpnService.prepare(this) != null) {
            // Consent is missing: send the user to the app, which owns the consent flow.
            unlockAndRun {
                val i = Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(MainActivity.EXTRA_START_ON_OPEN, true)
                startActivityAndCollapse(i)
            }
            return
        }
        CoroutineScope(Dispatchers.Default).launch {
            val settings = app.settings.ensureLoaded()
            val intent = Intent(this@QuickToggleService, MaskVpnService::class.java)
                .setAction(MaskVpnService.ACTION_START)
                .putExtra(MaskVpnService.EXTRA_SETTINGS, SettingsCodec.encode(settings))
            startFg(intent)
            updateTile()
        }
    }

    private fun updateTile() {
        val tile: Tile = qsTile ?: return
        val app = applicationContext as MaskApp
        val running = app.tunnelState.isRunning() || MaskVpnService.instance != null
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_shield)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(if (running) R.string.tile_connected else R.string.tile_disconnected)
        }
        tile.updateTile()
    }

    private fun startFg(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }
}
