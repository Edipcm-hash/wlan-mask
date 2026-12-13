package io.wlanmask.app

import android.app.Application
import io.wlanmask.app.data.SettingsRepository
import io.wlanmask.app.state.DnsQueryLog
import io.wlanmask.app.state.TunnelState

class MaskApp : Application() {
    val settings by lazy { SettingsRepository(this) }
    val tunnelState by lazy { TunnelState() }
    val dnsLog by lazy { DnsQueryLog() }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: MaskApp
            private set

        fun get(): MaskApp = instance
    }
}
