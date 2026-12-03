package com.soohyeokpark.privateblocksite.vpn

/**
 * Minimal DNS message reader — only extracts the first question's QNAME.
 * Used for logging (Step 2) and later for block-list matching (Step 4).
 */
object DnsMessage {
    private const val HEADER_SIZE = 12

    fun parseQueryName(payload: ByteArray): String? {
        if (payload.size <= HEADER_SIZE) return null

        val qdCount = ((payload[4].toInt() and 0xFF) shl 8) or (payload[5].toInt() and 0xFF)
        if (qdCount < 1) return null

        val labels = mutableListOf<String>()
        var offset = HEADER_SIZE
        while (offset < payload.size) {
            val length = payload[offset].toInt() and 0xFF
            if (length == 0) {
                offset += 1
                break
            }
            if (length and 0xC0 == 0xC0) return null // compression pointer: not expected in a query name
            offset += 1
            if (offset + length > payload.size) return null
            labels.add(String(payload, offset, length, Charsets.US_ASCII))
            offset += length
        }

        return if (labels.isEmpty()) null else labels.joinToString(".")
    }
}
