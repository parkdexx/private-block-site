package com.soohyeokpark.privateblocksite.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log

/**
 * Restarts the VPN after a reboot (or app update) if the user left blocking on.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Unit
            else -> return
        }
        if (!VpnStateStore(context).isEnabled) return

        // VPN consent can be revoked (e.g. another VPN app took over). Starting
        // without it would fail, so only restart when consent is still in place.
        if (VpnService.prepare(context) != null) {
            Log.w(TAG, "VPN consent missing; not restarting after ${intent.action}")
            return
        }

        context.startForegroundService(
            Intent(context, BlockVpnService::class.java).setAction(BlockVpnService.ACTION_START),
        )
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
