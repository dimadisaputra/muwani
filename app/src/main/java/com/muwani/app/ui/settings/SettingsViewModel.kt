package com.muwani.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muwani.app.data.AppContainer
import com.muwani.app.data.AppSettings
import com.muwani.app.data.BackupException
import com.muwani.app.data.BackupFile
import com.muwani.app.data.ThemeMode
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** A parsed backup awaiting user confirmation before it replaces local data. */
    private val _pendingImport = MutableStateFlow<BackupFile?>(null)
    val pendingImport: StateFlow<BackupFile?> = _pendingImport.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun setCurrency(code: String) = viewModelScope.launch { c.settings.setCurrency(code) }
    fun setTheme(mode: ThemeMode) = viewModelScope.launch { c.settings.setTheme(mode) }
    fun setDynamic(enabled: Boolean) = viewModelScope.launch { c.settings.setDynamicColor(enabled) }

    fun exportJson(uri: Uri) = run("Export failed") {
        val n = c.backup.exportJson(uri, settings.value.currencyCode)
        "Backup saved · $n transactions"
    }

    fun exportCsv(uri: Uri) = run("Export failed") {
        val n = c.backup.exportCsv(uri)
        "CSV saved · $n transactions"
    }

    fun readImport(uri: Uri) = run("Import failed") {
        _pendingImport.value = c.backup.read(uri)
        null
    }

    fun confirmImport() {
        val backup = _pendingImport.value ?: return
        _pendingImport.value = null
        run("Import failed") {
            c.backup.restore(backup)
            "Restored ${backup.transactions.size} transactions"
        }
    }

    fun cancelImport() { _pendingImport.value = null }

    private fun run(fallback: String, block: suspend () -> String?) {
        viewModelScope.launch {
            _busy.value = true
            val msg = try {
                block()
            } catch (e: BackupException) {
                e.message
            } catch (e: Exception) {
                "$fallback: ${e.localizedMessage ?: e.javaClass.simpleName}"
            } finally {
                _busy.value = false
            }
            msg?.let { _messages.send(it) }
        }
    }
}
