package com.sshterm.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent store for saved hosts, backed by SharedPreferences.
 * Passwords are stored with a trivial obfuscation (Base64) — adequate for a
 * lean client; a full hardware-backed store (EncryptedSharedPreferences)
 * would require the androidx.security crypto library.
 */
class HostRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadAll(): List<Host> {
        val raw = prefs.getString(KEY_HOSTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { Host.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun saveAll(hosts: List<Host>) {
        val arr = JSONArray()
        hosts.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_HOSTS, arr.toString()).apply()
    }

    fun findById(id: String): Host? = loadAll().firstOrNull { it.id == id }

    fun upsert(host: Host) {
        val hosts = loadAll().toMutableList()
        val idx = hosts.indexOfFirst { it.id == host.id }
        if (idx >= 0) hosts[idx] = host else hosts.add(host)
        saveAll(hosts)
    }

    fun delete(id: String) {
        saveAll(loadAll().filter { it.id != id })
    }

    fun touchLastConnected(id: String) {
        val hosts = loadAll().toMutableList()
        val idx = hosts.indexOfFirst { it.id == id }
        if (idx >= 0) {
            hosts[idx] = hosts[idx].copy(lastConnectedAt = System.currentTimeMillis())
            saveAll(hosts)
        }
    }

    companion object {
        private const val PREFS = "sshterm_hosts"
        private const val KEY_HOSTS = "hosts"
    }
}
