package ph.kuhadala.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * Calls [onTick] every [intervalMillis] while the screen is visible (resumed).
 * The first call happens one interval after the screen resumes, since screens
 * load their own data on open.
 */
@Composable
fun PollingEffect(intervalMillis: Long = 15_000, onTick: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val tick by rememberUpdatedState(onTick)
    LaunchedEffect(lifecycle, intervalMillis) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(intervalMillis)
                tick()
            }
        }
    }
}

/**
 * Refreshes when the screen comes back into view (e.g. returning from a detail
 * screen or from another app). Not called for the first appearance, since
 * screens load their own data on open. The flag is saved with the destination:
 * Navigation rebuilds a screen's composition when you return to it, so a plain
 * remembered flag would treat every return as a first appearance.
 */
@Composable
fun OnResumeEffect(onResume: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val callback by rememberUpdatedState(onResume)
    var shownBefore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (shownBefore) callback() else shownBefore = true
        }
    }
}

/**
 * Keeps an order screen current without a manual refresh: reloads when a new
 * notification arrives, when the screen is resumed, and every [pollMillis]
 * while visible (null turns polling off, e.g. for finished orders).
 */
@Composable
fun LiveRefresh(pollMillis: Long? = 15_000, onRefresh: () -> Unit) {
    val updates by LocalAppContainer.current.notificationRepository.updates.collectAsStateWithLifecycle()
    val refresh by rememberUpdatedState(onRefresh)
    // Last notification signal this screen reacted to, so entering the screen
    // (or returning to it) does not count as a new notification.
    var handled by rememberSaveable { mutableLongStateOf(updates) }
    LaunchedEffect(updates) {
        if (updates != handled) {
            handled = updates
            refresh()
        }
    }
    if (pollMillis != null) PollingEffect(pollMillis) { refresh() }
    OnResumeEffect {
        handled = updates
        refresh()
    }
}
