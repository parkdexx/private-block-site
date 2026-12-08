package com.soohyeokpark.privateblocksite.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import com.soohyeokpark.privateblocksite.R
import com.soohyeokpark.privateblocksite.blocklist.BlockListStore
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Local VPN that captures only DNS traffic (UDP/53) by advertising a fake DNS
 * server address inside the TUN's own subnet. Everything else never enters the
 * tunnel, so regular browsing traffic is unaffected.
 *
 * Queries for domains in [BlockListStore] get an NXDOMAIN reply synthesized
 * locally; everything else is relayed to the upstream DNS server verbatim.
 */
class BlockVpnService : VpnService() {

    private var tunInterface: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private var relayThread: Thread? = null
    private lateinit var blockListStore: BlockListStore

    override fun onCreate() {
        super.onCreate()
        blockListStore = BlockListStore(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                return START_NOT_STICKY
            }
            else -> startVpn()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    override fun onRevoke() {
        // Another VPN took over or the user revoked consent in system settings:
        // don't try to come back on the next boot.
        VpnStateStore(this).isEnabled = false
        stopVpn()
        super.onRevoke()
    }

    private fun startVpn() {
        if (running.get()) return

        // Enter the foreground before anything can fail: when started via
        // startForegroundService (boot), skipping this crashes the app.
        startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)

        val builder = Builder()
            .setSession("private-block-site")
            .setMtu(MTU)
            .addAddress(TUN_CLIENT_ADDRESS, 24)
            .addDnsServer(FAKE_DNS_ADDRESS)

        val established = builder.establish()
        if (established == null) {
            Log.e(TAG, "Failed to establish VPN interface")
            stopVpn()
            return
        }
        tunInterface = established
        running.set(true)
        relayThread = thread(name = "dns-relay") { relayLoop(established) }
    }

    private fun stopVpn() {
        running.set(false)
        relayThread?.interrupt()
        relayThread = null
        tunInterface?.close()
        tunInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "VPN 차단 서비스",
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("private-block-site")
            .setContentText("지정한 사이트를 차단하는 중입니다")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()

    private fun relayLoop(tun: ParcelFileDescriptor) {
        val input = FileInputStream(tun.fileDescriptor)
        val output = FileOutputStream(tun.fileDescriptor)
        val buffer = ByteArray(MTU)

        while (running.get()) {
            val length = try {
                input.read(buffer)
            } catch (e: Exception) {
                if (running.get()) Log.e(TAG, "TUN read failed", e)
                break
            }
            if (length <= 0) continue

            val packet = Ipv4UdpPacket.parse(buffer, length) ?: continue
            if (packet.destinationPort != 53) continue

            val payload = packet.payload.copyOf()
            val query = DnsMessage.parseQuery(payload)
            Log.i(TAG, "DNS query: ${query?.name ?: "(unparsed)"}")

            if (query != null && isBlocked(query.name)) {
                Log.i(TAG, "Blocking ${query.name}")
                try {
                    val reply = Ipv4UdpPacket.build(
                        sourceAddress = packet.destinationAddress,
                        sourcePort = 53,
                        destinationAddress = packet.sourceAddress,
                        destinationPort = packet.sourcePort,
                        payload = DnsMessage.buildNxDomainResponse(payload, query),
                    )
                    output.write(reply)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to write NXDOMAIN response", e)
                }
                continue
            }

            thread(name = "dns-query") {
                try {
                    forwardDnsQuery(packet, payload, output)
                } catch (e: Exception) {
                    Log.w(TAG, "DNS relay failed", e)
                }
            }
        }
    }

    private fun isBlocked(queryName: String): Boolean {
        val domains = blockListStore.getDomains()
        return domains.any { blocked ->
            queryName.equals(blocked, ignoreCase = true) ||
                queryName.endsWith(".$blocked", ignoreCase = true)
        }
    }

    private fun forwardDnsQuery(packet: Ipv4UdpPacket, payload: ByteArray, output: FileOutputStream) {
        val socket = DatagramSocket()
        protect(socket)
        socket.soTimeout = DNS_TIMEOUT_MS
        socket.use {
            val upstream = InetAddress.getByName(UPSTREAM_DNS)
            it.send(DatagramPacket(payload, payload.size, upstream, 53))

            val responseBuffer = ByteArray(MTU)
            val responsePacket = DatagramPacket(responseBuffer, responseBuffer.size)
            it.receive(responsePacket)

            val reply = Ipv4UdpPacket.build(
                sourceAddress = packet.destinationAddress,
                sourcePort = 53,
                destinationAddress = packet.sourceAddress,
                destinationPort = packet.sourcePort,
                payload = responsePacket.data.copyOf(responsePacket.length),
            )
            output.write(reply)
        }
    }

    companion object {
        const val ACTION_START = "com.soohyeokpark.privateblocksite.vpn.START"
        const val ACTION_STOP = "com.soohyeokpark.privateblocksite.vpn.STOP"

        private const val TAG = "BlockVpnService"
        private const val NOTIFICATION_CHANNEL_ID = "block_vpn_service"
        private const val NOTIFICATION_ID = 1
        private const val TUN_CLIENT_ADDRESS = "10.111.222.1"
        private const val FAKE_DNS_ADDRESS = "10.111.222.2"
        private const val UPSTREAM_DNS = "8.8.8.8"
        private const val DNS_TIMEOUT_MS = 5000
        private const val MTU = 1500
    }
}
