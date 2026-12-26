package com.personal.minimalistlauncher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.personal.minimalistlauncher.MinimalistApp
import com.personal.minimalistlauncher.ui.MainActivity
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local-only DNS sinkhole VPN for website blocking.
 * Routes only DNS traffic to our virtual interface (10.111.222.2:53).
 * Blocked domains get an immediate local NXDOMAIN response.
 * Allowed domains are forwarded to 1.1.1.1 over a protected UDP socket.
 */
class WebsiteFilterVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null
    private var workerThread: Thread? = null
    private val running = AtomicBoolean(false)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundNotification()
        if (!running.get()) {
            startVpnLoop()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Website Blocker",
            NotificationManager.IMPORTANCE_LOW,
        )
        nm.createNotificationChannel(channel)
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Stillness Website Blocker")
            .setContentText("Filtering blocked domains locally on device")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notification)
    }

    private fun startVpnLoop() {
        val builder = Builder()
            .setSession("Stillness DNS Filter")
            .addAddress(VPN_ADDRESS, 32)
            .addDnsServer(FAKE_DNS)
            .addRoute(FAKE_DNS, 32)
            .setMtu(1500)

        runCatching { builder.addDisallowedApplication(packageName) }

        val pfd = runCatching { builder.establish() }.getOrNull() ?: run {
            stopSelf()
            return
        }
        vpnInterface = pfd
        running.set(true)
        isVpnRunning = true

        workerThread = Thread({
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val buffer = ByteArray(32767)
            while (running.get()) {
                val len = runCatching { input.read(buffer) }.getOrDefault(-1)
                if (len <= 0) break
                val packet = buffer.copyOf(len)
                handleIpPacket(packet, output)
            }
        }, "StillnessDnsVpn").apply {
            isDaemon = true
            start()
        }
    }

    private fun stopVpn() {
        running.set(false)
        isVpnRunning = false
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        workerThread = null
    }

    private fun handleIpPacket(packet: ByteArray, output: FileOutputStream) {
        if (packet.size < 28) return
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return
        val ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return // UDP only
        if (packet.size < ipHeaderLen + 8) return

        val dstPort = ((packet[ipHeaderLen + 2].toInt() and 0xFF) shl 8) or
            (packet[ipHeaderLen + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsOffset = ipHeaderLen + 8
        val dnsLen = packet.size - dnsOffset
        if (dnsLen < 12) return
        val dnsQuery = packet.copyOfRange(dnsOffset, packet.size)

        val domain = parseQueryDomain(dnsQuery)?.lowercase().orEmpty()
        val config = MinimalistApp.instance.store.config.value
        val shouldBlock = config.shouldBlockWebsites() && isDomainBlocked(domain, config.blockedDomains)

        val dnsResponse = if (shouldBlock) {
            buildNxDomainResponse(dnsQuery)
        } else {
            forwardDnsQuery(dnsQuery) ?: return
        }

        val responseIpPacket = buildUdpIpResponse(packet, ipHeaderLen, dnsResponse)
        synchronized(output) {
            runCatching { output.write(responseIpPacket) }
        }
    }

    private fun isDomainBlocked(domain: String, blocked: Set<String>): Boolean {
        if (domain.isBlank()) return false
        return blocked.any { raw ->
            val rule = raw.trim().lowercase().removePrefix("http://").removePrefix("https://")
                .removePrefix("www.").substringBefore("/")
            rule.isNotBlank() && (domain == rule || domain.endsWith(".$rule"))
        }
    }

    private fun parseQueryDomain(dns: ByteArray): String? {
        var idx = 12
        val parts = mutableListOf<String>()
        while (idx < dns.size) {
            val len = dns[idx].toInt() and 0xFF
            if (len == 0) break
            if (idx + 1 + len > dns.size) return null
            parts.add(String(dns, idx + 1, len, Charsets.UTF_8))
            idx += 1 + len
        }
        return if (parts.isEmpty()) null else parts.joinToString(".")
    }

    private fun buildNxDomainResponse(query: ByteArray): ByteArray {
        val resp = query.copyOf()
        // Flags: QR=1 (response), RD=1, RA=1, RCODE=3 (NXDOMAIN)
        resp[2] = (0x81).toByte()
        resp[3] = (0x83).toByte()
        // Zero answer/authority/additional counts
        resp[6] = 0; resp[7] = 0
        resp[8] = 0; resp[9] = 0
        resp[10] = 0; resp[11] = 0
        return resp
    }

    private fun forwardDnsQuery(query: ByteArray): ByteArray? = runCatching {
        DatagramSocket().use { socket ->
            protect(socket)
            socket.soTimeout = 3000
            val upstream = InetAddress.getByName(UPSTREAM_DNS)
            socket.send(DatagramPacket(query, query.size, upstream, 53))
            val recvBuf = ByteArray(4096)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPacket)
            recvBuf.copyOf(recvPacket.length)
        }
    }.getOrNull()

    private fun buildUdpIpResponse(
        origPacket: ByteArray,
        origIpHeaderLen: Int,
        udpPayload: ByteArray,
    ): ByteArray {
        val totalLen = 20 + 8 + udpPayload.size
        val out = ByteBuffer.allocate(totalLen)

        // IPv4 header
        out.put(0x45.toByte()) // version 4, IHL 5
        out.put(0x00.toByte()) // DSCP/ECN
        out.putShort(totalLen.toShort())
        out.putShort(0.toShort()) // ID
        out.putShort(0.toShort()) // flags/fragment
        out.put(64.toByte()) // TTL
        out.put(17.toByte()) // UDP
        out.putShort(0.toShort()) // checksum placeholder
        // Swap src and dst IP
        out.put(origPacket, 16, 4)
        out.put(origPacket, 12, 4)

        // UDP header (swap src/dst ports)
        val origSrcPort = ((origPacket[origIpHeaderLen].toInt() and 0xFF) shl 8) or
            (origPacket[origIpHeaderLen + 1].toInt() and 0xFF)
        val origDstPort = ((origPacket[origIpHeaderLen + 2].toInt() and 0xFF) shl 8) or
            (origPacket[origIpHeaderLen + 3].toInt() and 0xFF)
        out.putShort(origDstPort.toShort())
        out.putShort(origSrcPort.toShort())
        out.putShort((8 + udpPayload.size).toShort())
        out.putShort(0.toShort()) // UDP checksum optional for IPv4
        out.put(udpPayload)

        val bytes = out.array()
        val ipChecksum = calculateIpChecksum(bytes, 20)
        bytes[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        bytes[11] = (ipChecksum and 0xFF).toByte()
        return bytes
    }

    private fun calculateIpChecksum(data: ByteArray, len: Int): Int {
        var sum = 0
        var i = 0
        while (i < len) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            if (sum and 0xFFFF0000.toInt() != 0) {
                sum = (sum and 0xFFFF) + (sum ushr 16)
            }
            i += 2
        }
        return sum.inv() and 0xFFFF
    }

    companion object {
        const val ACTION_START = "com.personal.minimalistlauncher.vpn.START"
        const val ACTION_STOP = "com.personal.minimalistlauncher.vpn.STOP"
        private const val CHANNEL_ID = "stillness_vpn_channel"
        private const val NOTIF_ID = 4201
        private const val VPN_ADDRESS = "10.111.222.1"
        private const val FAKE_DNS = "10.111.222.2"
        private const val UPSTREAM_DNS = "1.1.1.1"

        @Volatile
        var isVpnRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, WebsiteFilterVpnService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WebsiteFilterVpnService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
