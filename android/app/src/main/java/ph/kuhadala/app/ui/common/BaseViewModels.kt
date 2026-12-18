package ph.kuhadala.app.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ph.kuhadala.app.data.remote.userMessage

/**
 * Loads one piece of data for a screen, with pull-to-refresh and silent
 * background refresh (used by polling) that keeps the current content visible.
 */
open class LoadViewModel<T>(private val loader: suspend () -> Result<T>) : ViewModel() {
    var state by mutableStateOf<UiState<T>>(UiState.Loading)
        protected set
    var message by mutableStateOf<UserMessage?>(null)
    private var loadJob: Job? = null

    init {
        load()
    }

    /** First load, or retry after an error. */
    fun load() {
        loadJob?.cancel()
        state = UiState.Loading
        loadJob = viewModelScope.launch { state = loader().toUiState() }
    }

    /** Pull-to-refresh: keeps content, shows the refresh indicator. */
    fun refresh() = reload(showIndicator = true)

    /** Polling: keeps content, no indicator, errors are ignored so a flaky network doesn't wipe the screen. */
    fun refreshSilently() = reload(showIndicator = false)

    private fun reload(showIndicator: Boolean) {
        val current = state
        if (current !is UiState.Success) {
            if (showIndicator) load()
            return
        }
        if (loadJob?.isActive == true) return
        if (showIndicator) state = current.copy(refreshing = true)
        loadJob = viewModelScope.launch {
            loader()
                .onSuccess { state = UiState.Success(it) }
                .onFailure {
                    state = current.copy(refreshing = false)
                    if (showIndicator) message = UserMessage(it.userMessage, isError = true)
                }
        }
    }

    /** Replaces the loaded data, e.g. with the result of an action. */
    protected fun setData(data: T) {
        state = UiState.Success(data)
    }

    var busyAction by mutableStateOf<String?>(null)
        private set

    /**
     * Runs a mutating call once at a time. On success the returned data
     * replaces the screen data and [successMessage] is shown.
     */
    protected fun runAction(
        name: String,
        successMessage: String?,
        call: suspend () -> Result<T>,
        onSuccess: (T) -> Unit = {},
        onFailure: (Throwable) -> Unit = {},
    ) {
        if (busyAction != null) return
        busyAction = name
        viewModelScope.launch {
            call()
                .onSuccess {
                    setData(it)
                    successMessage?.let { text -> message = UserMessage(text) }
                    onSuccess(it)
                }
                .onFailure {
                    message = UserMessage(it.userMessage, isError = true)
                    onFailure(it)
                }
            busyAction = null
        }
    }

    private fun Result<T>.toUiState(): UiState<T> = fold({ UiState.Success(it) }, { UiState.Error(it.userMessage) })
}
