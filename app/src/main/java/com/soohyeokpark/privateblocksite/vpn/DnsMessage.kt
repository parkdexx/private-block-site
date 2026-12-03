package com.soohyeokpark.privateblocksite.vpn

/**
 * Minimal DNS message reader/writer — only handles the first question.
 * Used for query logging (Step 2) and NXDOMAIN synthesis (Step 4).
 */
object DnsMessage {
    private const val HEADER_SIZE = 12

    data class Query(val name: String, val questionSectionEnd: Int)

    fun parseQuery(payload: ByteArray): Query? {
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
        if (labels.isEmpty()) return null

        val questionSectionEnd = offset + 4 // QTYPE (2) + QCLASS (2)
        if (questionSectionEnd > payload.size) return null

        return Query(labels.joinToString("."), questionSectionEnd)
    }

    fun parseQueryName(payload: ByteArray): String? = parseQuery(payload)?.name

    /** Builds an NXDOMAIN response that mirrors the query's id/opcode/question section. */
    fun buildNxDomainResponse(query: ByteArray, parsed: Query): ByteArray {
        val response = query.copyOf(parsed.questionSectionEnd)

        val originalFlags = ((query[2].toInt() and 0xFF) shl 8) or (query[3].toInt() and 0xFF)
        val recursionDesired = originalFlags and 0x0100
        val opcode = originalFlags and 0x7800
        val newFlags = 0x8000 or opcode or recursionDesired or 0x0003 // QR=1, RCODE=3 (NXDOMAIN)
        response[2] = ((newFlags shr 8) and 0xFF).toByte()
        response[3] = (newFlags and 0xFF).toByte()

        for (i in 6..11) response[i] = 0 // ANCOUNT = NSCOUNT = ARCOUNT = 0

        return response
    }
}
