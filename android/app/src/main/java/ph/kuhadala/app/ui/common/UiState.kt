package ph.kuhadala.app.ui.common

/** Screen data state: first load, loaded (possibly refreshing), or failed. */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T, val refreshing: Boolean = false) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

val <T> UiState<T>.dataOrNull: T? get() = (this as? UiState.Success)?.data

/** One-shot messages shown in a snackbar. */
data class UserMessage(val text: String, val isError: Boolean = false, val id: Long = System.nanoTime())
