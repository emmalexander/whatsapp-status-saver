package com.statussaver.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.statussaver.app.data.MediaFilter
import com.statussaver.app.data.Prefs
import com.statussaver.app.data.StatusItem
import com.statussaver.app.data.StatusRepository
import com.statussaver.app.data.WaApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val app: WaApp,
    val dynamicColor: Boolean,
    val hasAccess: Boolean = false,
    /** Starts true so the Saved banner doesn't flash before the first check. */
    val savedAccess: Boolean = true,
    val savedBannerDismissed: Boolean = false,
    val appInstalled: Boolean = true,
    val initialized: Boolean = false,
    val refreshing: Boolean = false,
    val statuses: List<StatusItem> = emptyList(),
    val saved: List<StatusItem> = emptyList(),
    val savedNames: Set<String> = emptySet(),
    val recentFilter: MediaFilter = MediaFilter.ALL,
    val savedFilter: MediaFilter = MediaFilter.ALL,
)

class StatusViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = Prefs(application)
    val repo = StatusRepository(application, prefs)

    private val _state = MutableStateFlow(
        UiState(
            app = prefs.selectedApp,
            dynamicColor = prefs.dynamicColor,
            savedBannerDismissed = prefs.savedBannerDismissed,
        )
    )
    val state = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private var loadJob: Job? = null

    /** Rescans statuses and saved files. Called on every resume, so it must stay cheap. */
    fun refresh(userInitiated: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val app = _state.value.app
            val access = repo.hasAccess(app)
            _state.update {
                it.copy(
                    hasAccess = access,
                    savedAccess = repo.hasFullSavedAccess(),
                    appInstalled = repo.isInstalled(app),
                    refreshing = userInitiated,
                )
            }
            val statuses = async {
                if (access) runCatching { repo.loadStatuses(app) }.getOrDefault(emptyList()) else emptyList()
            }
            val saved = async { repo.loadSaved() }
            val savedList = saved.await()
            _state.update {
                it.copy(
                    statuses = statuses.await(),
                    saved = savedList,
                    savedNames = savedList.mapTo(HashSet()) { s -> s.name },
                    refreshing = false,
                    initialized = true,
                )
            }
        }
    }

    fun selectApp(app: WaApp) {
        if (app == _state.value.app) return
        prefs.selectedApp = app
        _state.update { it.copy(app = app, statuses = emptyList()) }
        refresh()
    }

    fun setRecentFilter(filter: MediaFilter) = _state.update { it.copy(recentFilter = filter) }
    fun setSavedFilter(filter: MediaFilter) = _state.update { it.copy(savedFilter = filter) }

    fun dismissSavedBanner() {
        prefs.savedBannerDismissed = true
        _state.update { it.copy(savedBannerDismissed = true) }
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.dynamicColor = enabled
        _state.update { it.copy(dynamicColor = enabled) }
    }

    fun onFolderPicked(uri: Uri?) {
        if (uri == null) return
        if (!repo.onFolderPicked(_state.value.app, uri)) {
            _messages.tryEmit("That isn't the .Statuses folder. Try again and tap \"Use this folder\".")
        }
        refresh()
    }

    fun save(items: List<StatusItem>) {
        val names = _state.value.savedNames
        val toSave = items.filter { it.name !in names }
        if (toSave.isEmpty()) {
            _messages.tryEmit(if (items.size == 1) "Already saved" else "All already saved")
            return
        }
        viewModelScope.launch {
            val ok = toSave.count { repo.save(it) }
            val failed = toSave.size - ok
            _messages.tryEmit(
                when {
                    failed == 0 && ok == 1 -> "Saved to gallery"
                    failed == 0 -> "Saved $ok statuses"
                    else -> "Saved $ok, $failed failed"
                }
            )
            reloadSaved()
        }
    }

    fun delete(items: List<StatusItem>) {
        viewModelScope.launch {
            val deleted = repo.delete(items)
            _messages.tryEmit(if (deleted == items.size) "Deleted" else "Deleted $deleted of ${items.size}")
            reloadSaved()
        }
    }

    private suspend fun reloadSaved() {
        val saved = repo.loadSaved()
        _state.update { it.copy(saved = saved, savedNames = saved.mapTo(HashSet()) { s -> s.name }) }
    }
}
