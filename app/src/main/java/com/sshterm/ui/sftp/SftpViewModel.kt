package com.sshterm.ui.sftp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sshterm.data.Host
import com.sshterm.ssh.SftpSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

data class SftpEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val mtime: Long,
    val permissions: String,
)

class SftpViewModel(private val host: Host) : ViewModel() {

    private val session = SftpSession(host)

    val path = MutableStateFlow(".")
    val entries = MutableStateFlow<List<SftpEntry>>(emptyList())
    val loading = MutableStateFlow(true)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    val currentPath: String get() = path.value

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val dir = withContext(Dispatchers.IO) {
                    session.list(path.value).map { r ->
                        val attrs = r.attributes
                        SftpEntry(
                            name = r.name,
                            path = if (path.value == ".") r.name else "${path.value}/${r.name}",
                            isDirectory = r.isDirectory,
                            size = attrs.size ?: 0L,
                            mtime = attrs.mtime ?: 0L,
                            permissions = attrs.permissions?.let { it.toString() } ?: "",
                        )
                    }
                }
                entries.value = dir
            } catch (e: Throwable) {
                error.value = e.message ?: e.javaClass.simpleName
                com.sshterm.util.CrashLogger.log("sshterm-sftp.log", "${host.endpoint}\n${e.stackTraceToString()}\n")
            } finally {
                loading.value = false
            }
        }
    }

    fun open(entry: SftpEntry) {
        if (!entry.isDirectory) return
        path.value = entry.path
        refresh()
    }

    fun goUp() {
        val p = path.value
        if (p == "." || p == "/") return
        val parent = if (p.contains('/')) p.substringBeforeLast('/').ifEmpty { "/" } else "."
        path.value = parent
        refresh()
    }

    fun goRoot() {
        path.value = "."
        refresh()
    }

    fun mkdir(name: String, onDone: () -> Unit) {
        viewModelScope.launch {
            busy.value = true; error.value = null
            try {
                val target = if (path.value == ".") name else "${path.value}/${name}"
                withContext(Dispatchers.IO) { session.mkdir(target) }
                refresh()
                onDone()
            } catch (e: Throwable) {
                error.value = e.message ?: e.javaClass.simpleName
            } finally { busy.value = false }
        }
    }

    fun delete(entry: SftpEntry) {
        viewModelScope.launch {
            busy.value = true; error.value = null
            try {
                withContext(Dispatchers.IO) { session.delete(entry.path, entry.isDirectory) }
                refresh()
            } catch (e: Throwable) {
                error.value = e.message ?: e.javaClass.simpleName
            } finally { busy.value = false }
        }
    }

    fun rename(entry: SftpEntry, newName: String) {
        viewModelScope.launch {
            busy.value = true; error.value = null
            try {
                val parent = entry.path.substringBeforeLast('/').ifEmpty { "." }
                val to = if (parent == ".") newName else "$parent/$newName"
                withContext(Dispatchers.IO) { session.rename(entry.path, to) }
                refresh()
            } catch (e: Throwable) {
                error.value = e.message ?: e.javaClass.simpleName
            } finally { busy.value = false }
        }
    }

    fun upload(name: String, input: InputStream) {
        viewModelScope.launch {
            busy.value = true; error.value = null
            try {
                val target = if (path.value == ".") name else "${path.value}/${name}"
                withContext(Dispatchers.IO) {
                    input.use { session.upload(target, it) }
                }
                refresh()
            } catch (e: Throwable) {
                error.value = e.message ?: e.javaClass.simpleName
            } finally { busy.value = false }
        }
    }

    fun download(entry: SftpEntry, out: OutputStream) {
        viewModelScope.launch {
            busy.value = true; error.value = null
            try {
                withContext(Dispatchers.IO) {
                    out.use { session.download(entry.path, it) }
                }
            } catch (e: Throwable) {
                error.value = e.message ?: e.javaClass.simpleName
            } finally { busy.value = false }
        }
    }

    override fun onCleared() {
        session.close()
    }
}
