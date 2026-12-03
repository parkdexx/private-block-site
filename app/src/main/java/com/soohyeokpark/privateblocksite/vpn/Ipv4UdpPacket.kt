package com.soohyeokpark.privateblocksite.vpn

import java.net.InetAddress

/**
 * Minimal IPv4 + UDP (no options) packet parser/builder used by [BlockVpnService]
 * to relay DNS traffic through the TUN interface.
 */
class Ipv4UdpPacket private constructor(
    val sourceAddress: InetAddress,
    val sourcePort: Int,
    val destinationAddress: InetAddress,
    val destinationPort: Int,
    val payload: ByteArray,
) {
    companion object {
        private const val IPV4_HEADER_LENGTH = 20
        private const val UDP_HEADER_LENGTH = 8
        private const val PROTOCOL_UDP = 17

        fun parse(buffer: ByteArray, length: Int): Ipv4UdpPacket? {
            if (length < IPV4_HEADER_LENGTH + UDP_HEADER_LENGTH) return null

            val versionAndIhl = buffer[0].toInt() and 0xFF
            val version = versionAndIhl shr 4
            val ihl = (versionAndIhl and 0x0F) * 4
            if (version != 4 || ihl != IPV4_HEADER_LENGTH) return null

            val protocol = buffer[9].toInt() and 0xFF
            if (protocol != PROTOCOL_UDP) return null

            val sourceAddress = InetAddress.getByAddress(buffer.copyOfRange(12, 16))
            val destinationAddress = InetAddress.getByAddress(buffer.copyOfRange(16, 20))

            val udpOffset = ihl
            val sourcePort = readUInt16(buffer, udpOffset)
            val destinationPort = readUInt16(buffer, udpOffset + 2)
            val udpLength = readUInt16(buffer, udpOffset + 4)

            val payloadOffset = udpOffset + UDP_HEADER_LENGTH
            val payloadLength = (udpLength - UDP_HEADER_LENGTH).coerceAtMost(length - payloadOffset)
            if (payloadLength < 0 || payloadOffset + payloadLength > length) return null

            val payload = buffer.copyOfRange(payloadOffset, payloadOffset + payloadLength)
            return Ipv4UdpPacket(sourceAddress, sourcePort, destinationAddress, destinationPort, payload)
        }

        fun build(
            sourceAddress: InetAddress,
            sourcePort: Int,
            destinationAddress: InetAddress,
            destinationPort: Int,
            payload: ByteArray,
        ): ByteArray {
            val totalLength = IPV4_HEADER_LENGTH + UDP_HEADER_LENGTH + payload.size
            val packet = ByteArray(totalLength)

            packet[0] = 0x45 // version 4, IHL 5 (20 bytes)
            packet[1] = 0 // DSCP/ECN
            writeUInt16(packet, 2, totalLength)
            writeUInt16(packet, 4, 0) // identification
            writeUInt16(packet, 6, 0) // flags/fragment offset
            packet[8] = 64 // TTL
            packet[9] = PROTOCOL_UDP.toByte()
            writeUInt16(packet, 10, 0) // checksum placeholder
            System.arraycopy(sourceAddress.address, 0, packet, 12, 4)
            System.arraycopy(destinationAddress.address, 0, packet, 16, 4)
            writeUInt16(packet, 10, ipv4HeaderChecksum(packet))

            val udpOffset = IPV4_HEADER_LENGTH
            writeUInt16(packet, udpOffset, sourcePort)
            writeUInt16(packet, udpOffset + 2, destinationPort)
            writeUInt16(packet, udpOffset + 4, UDP_HEADER_LENGTH + payload.size)
            writeUInt16(packet, udpOffset + 6, 0) // UDP checksum: 0 = unused (valid for IPv4)
            System.arraycopy(payload, 0, packet, udpOffset + UDP_HEADER_LENGTH, payload.size)

            return packet
        }

        private fun readUInt16(buffer: ByteArray, offset: Int): Int =
            ((buffer[offset].toInt() and 0xFF) shl 8) or (buffer[offset + 1].toInt() and 0xFF)

        private fun writeUInt16(buffer: ByteArray, offset: Int, value: Int) {
            buffer[offset] = ((value shr 8) and 0xFF).toByte()
            buffer[offset + 1] = (value and 0xFF).toByte()
        }

        private fun ipv4HeaderChecksum(packet: ByteArray): Int {
            var sum = 0
            var i = 0
            while (i < IPV4_HEADER_LENGTH) {
                sum += readUInt16(packet, i)
                i += 2
            }
            while (sum shr 16 != 0) {
                sum = (sum and 0xFFFF) + (sum shr 16)
            }
            return sum.inv() and 0xFFFF
        }
    }
}
