package com.soohyeokpark.privateblocksite.vpn

import android.content.Context

/**
 * Remembers whether the user wants blocking on, so the choice survives app
 * restarts and device reboots until the user explicitly turns it off.
 */
class VpnStateStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_VPN_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_VPN_ENABLED, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "private_block_site_prefs"
        private const val KEY_VPN_ENABLED = "vpn_enabled"
    }
}
