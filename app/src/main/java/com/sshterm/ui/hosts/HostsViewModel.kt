package com.sshterm.ui.hosts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sshterm.data.Host
import com.sshterm.data.HostRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HostsViewModel(private val repo: HostRepository) : ViewModel() {

    private val _hosts = MutableStateFlow<List<Host>>(emptyList())
    val hosts: StateFlow<List<Host>> = _hosts

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _selectedTag = MutableStateFlow<String?>(null)
    val selectedTag: StateFlow<String?> = _selectedTag

    private val _liveSessions = MutableStateFlow(0)
    val liveSessions: StateFlow<Int> = _liveSessions

    init { refresh() }

    fun refresh() {
        viewModelScope.launch { _hosts.value = repo.loadAll() }
    }

    fun setQuery(q: String) { _query.value = q }
    fun toggleTag(tag: String) {
        _selectedTag.value = if (_selectedTag.value == tag) null else tag
    }
    fun clearFilters() { _query.value = ""; _selectedTag.value = null }

    val allTags: List<String>
        get() = _hosts.value.flatMap { it.tags }.distinct().sorted()

    fun filtered(): List<Host> {
        val q = _query.value.trim().lowercase()
        val tag = _selectedTag.value
        return _hosts.value.filter { h ->
            (q.isEmpty() ||
                h.name.lowercase().contains(q) ||
                h.host.lowercase().contains(q) ||
                h.username.lowercase().contains(q) ||
                h.tags.any { it.lowercase().contains(q) }) &&
                (tag == null || tag in h.tags)
        }
    }

    fun upsert(host: Host) {
        repo.upsert(host)
        refresh()
    }

    fun delete(id: String) {
        repo.delete(id)
        refresh()
    }

    fun duplicate(host: Host) {
        val copy = host.copy(
            id = java.util.UUID.randomUUID().toString(),
            name = "${host.name} Copy",
        )
        repo.upsert(copy)
        refresh()
    }

    fun touchConnected(id: String) {
        repo.touchLastConnected(id)
        refresh()
    }

    fun setLiveSessions(n: Int) { _liveSessions.value = n }

    /** Replace the whole host list (used by backup import merge). */
    fun replaceAll(hosts: List<Host>) {
        repo.saveAll(hosts)
        _hosts.value = hosts
    }
}
