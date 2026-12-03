package com.soohyeokpark.privateblocksite.blocklist

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only persistence for the blocked domain list (PROPOSAL.md section 4.2
 * format: {"version":1,"domains":[...]}). No VPN dependency — testable on its own.
 */
class BlockListStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDomains(): List<String> {
        val json = prefs.getString(KEY_BLOCK_LIST, null) ?: return emptyList()
        return try {
            val array = JSONObject(json).optJSONArray(FIELD_DOMAINS) ?: JSONArray()
            (0 until array.length()).map { array.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addDomain(domain: String): List<String> {
        val normalized = domain.trim().lowercase()
        val current = getDomains()
        if (normalized.isEmpty() || current.contains(normalized)) return current
        val updated = current + normalized
        saveDomains(updated)
        return updated
    }

    fun removeDomain(domain: String): List<String> {
        val updated = getDomains() - domain
        saveDomains(updated)
        return updated
    }

    private fun saveDomains(domains: List<String>) {
        val root = JSONObject()
        root.put("version", FORMAT_VERSION)
        root.put(FIELD_DOMAINS, JSONArray(domains))
        prefs.edit().putString(KEY_BLOCK_LIST, root.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "private_block_site_prefs"
        private const val KEY_BLOCK_LIST = "block_list_json"
        private const val FIELD_DOMAINS = "domains"
        private const val FORMAT_VERSION = 1
    }
}
